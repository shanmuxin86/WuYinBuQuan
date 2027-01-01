package com.musicfusion.app.sync

import com.musicfusion.app.data.db.AppDatabase
import com.musicfusion.app.data.db.AppSettingRow
import com.musicfusion.app.data.db.DownloadTaskRow
import com.musicfusion.app.data.db.FavoriteRow
import com.musicfusion.app.data.db.PlayHistoryRow
import com.musicfusion.app.data.db.PlaylistItemRow
import com.musicfusion.app.data.db.PlaylistRow
import com.musicfusion.app.data.db.RecordingRow
import com.musicfusion.app.data.db.SourceRow
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.StateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.time.Instant

/**
 * 客户端连接同步层（静态代码，未编译验证；端点联调待服务端验证脚本通过后）。
 *
 * 独立模式优先：未配置 / 服务端不可达时 syncNow 返回 Offline 结果不抛错，
 * 本地搜索、播放、插件、本地库完全不受影响。
 *
 * 合并语义（对齐 protocol/src/sync.ts MergePolicy）：
 * - envelope {entity, version, updatedAt, deleted?}；version 一期用
 *   updatedAt 的 epoch 毫秒（本地无独立计数列，LWW 以 updatedAt 为准，
 *   version 仅作单调参考，服务端若回更高 version 亦以 updatedAt 裁决）。
 * - 字段冲突 LWW：远端 updatedAt 新于本地才覆盖。
 * - 歌单成员并集：本地已有成员保留，远端新成员按序追加（不删本地成员；
 *   成员删除的墓碑语义一期未定，待协议补 deleted 成员标记）。
 * - 墓碑 deleted=true：删除本地行（FK 级联清子表）。
 * - 未知引用（source/favorite/history/歌单成员指向本地不存在的
 *   recording）跳过并计数，不中断整批。
 * - local_file 来源不上行：locator 为本机路径，对 NAS/其他设备无意义；
 *   其 Recording 本身照常同步。raw_json（插件原始对象）永不同步。
 */
sealed interface SyncResult {
    data class Success(
        val pushed: Int,
        val pulled: Int,
        val skipped: Int,
        val pendingMatches: Int,
        val syncedAt: String,
        /** fix246 同步后本机分项计数（结果文案分项报数）。 */
        val breakdown: SyncBreakdown = SyncBreakdown(),
        /** fix266子项8 待确认队列真实数（-1 旧服务端）。 */
        val matchQueuePending: Int = -1,
        /** fix266子项8 本批跳过引用明细文案（空=无）。 */
        val skippedDetail: String = "",
    ) : SyncResult

    /** 未配置或不可达：降级独立模式，本地功能不受影响。 */
    data class Offline(val reason: String) : SyncResult
    data class AuthFailed(val reason: String) : SyncResult
    data class Failed(val reason: String) : SyncResult
}

/** fix246 同步全部后分项计数：歌单/收藏/本地清单/NAS曲库/下载记录。 */
data class SyncBreakdown(
    val playlists: Int = 0,
    val favorites: Int = 0,
    val localList: Int = 0,
    val nasLibrary: Int = 0,
    val downloadRecords: Int = 0,
)

private const val KEY_DOWNLOAD_KNOWN =
    "sync.download_records.known"
private const val KEY_DOWNLOAD_TOMBSTONES =
    "sync.download_records.tombstones"
// fix253 收藏墓碑：known 快照差集判本机取消收藏
private const val KEY_FAVORITE_KNOWN = "sync.favorites.known"
private const val KEY_FAVORITE_TOMBSTONES =
    "sync.favorites.tombstones"
// fix266子项8 本地现存收藏被下行墓碑挡下时记待复活，
// 下次上行以新时刻强制服务器向本地对齐
private const val KEY_FAVORITE_REVIVE =
    "sync.favorites.revive"
// fix266复核阻断1 重提下载命中 duplicate（NAS库已有
// 同曲文件）确认集：记录对齐后不再计任务缺失防死循环
private const val KEY_DOWNLOAD_DUPLICATE_CONFIRMED =
    "sync.downloads.duplicate_confirmed"

class SyncManager(
    private val database: AppDatabase,
    val configStore: ServerConfigStore,
    /** fix256 小修 本机客户端版本号（判服务器是否支持本版）。 */
    private val clientVersionName: String = "",
) {
    private val _status = MutableStateFlow<String?>(null)
    /** 最近一次同步状态文案（Mine 页 syncLabel）。 */
    val status: StateFlow<String?> = _status

    // fix260 同步进行中状态：胶囊上方常驻进度条据此显示，
    // 滑到哪都看得见，同步完（成功/失败）自动消失；
    // 计数防并发两路同步先完一路误收起
    private var syncingCount = 0
    private val _syncing = MutableStateFlow(false)
    /** fix260 是否正在同步（UI 常驻进度条）。 */
    val isSyncing: StateFlow<Boolean> = _syncing

    val isConnected: Boolean get() = configStore.isConnected

    private val _serverVersionLabel = MutableStateFlow<String?>(null)
    /** fix181 服务器实际版本文案（NAS 卡显示，未更新明示先别测）。 */
    val serverVersionLabel: StateFlow<String?> = _serverVersionLabel

    private val _serverSupportLabel = MutableStateFlow<String?>(null)
    /** fix256 小修 是否支持本版客户端+最低支持版本号文案。 */
    val serverSupportLabel: StateFlow<String?> =
        _serverSupportLabel

    private val _serverAuthRequired =
        MutableStateFlow<Boolean?>(null)
    /** fix272 服务器鉴权模式（null 未知/旧版未声明）。 */
    val serverAuthRequired: StateFlow<Boolean?> =
        _serverAuthRequired

    private val _nasState =
        MutableStateFlow(NasConnectionState.UNCONFIGURED)
    /** NAS 三态（未配置灰/已连接绿/已断开红），UI 状态行据此渲染。 */
    val nasState: StateFlow<NasConnectionState> = _nasState

    private val _serverCounts =
        MutableStateFlow<ServerSyncCounts?>(null)
    /** fix245 服务器歌单/收藏/NAS曲库计数（null 未拉到）。 */
    val serverCounts: StateFlow<ServerSyncCounts?> = _serverCounts

    private val _matchQueue =
        MutableStateFlow<List<SyncMatchQueueItem>>(emptyList())
    /** fix266子项8 待人工确认匹配列表（NAS 卡查看/处理）。 */
    val matchQueue: StateFlow<List<SyncMatchQueueItem>> =
        _matchQueue

    /**
     * fix266子项8 拉待确认列表；fix266复核阻断5
     * 拉不到（旧服务端/断开）清旧列表不残留误报。
     */
    suspend fun refreshMatchQueue() {
        val client = client() ?: run {
            _matchQueue.value = emptyList(); return
        }
        _matchQueue.value = client.matchQueue() ?: emptyList()
    }

    /**
     * fix266子项8 保留为不同歌曲处理一条待确认：
     * 本地为准不合并删除，处理后刷新列表与计数。
     */
    suspend fun rejectMatchQueueItem(id: String): Boolean {
        val client = client() ?: return false
        val ok = client.rejectMatchQueueItem(id)
        if (ok) {
            _matchQueue.value =
                _matchQueue.value.filter { it.id != id }
            refreshServerCounts()
        }
        return ok
    }

    private val _repairReport =
        MutableStateFlow<SyncRepairReport?>(null)
    /** fix266子项8定版 不一致修复报告（逐条明细）。 */
    val repairReport: StateFlow<SyncRepairReport?> =
        _repairReport
    private var lastMergedDetails: List<SyncDiffItem> =
        emptyList()
    private var lastSkippedDetails: List<SyncDiffItem> =
        emptyList()

    /**
     * fix266子项8定版 生成修复报告：本地收藏/下载与
     * 服务器逐条比对，定位哪首缺失/重复/任务丢失，
     * 结合上次同步被跳过/模糊合并明细给原因与选项。
     * 只诊断不改数据，修复须用户确认。
     */
    suspend fun refreshRepairReport() {
        val client = client() ?: run {
            _repairReport.value = null; return
        }
        // fix266复核阻断5 拉不到明细（旧服务端无接口/
        // 断开）清旧报告，不拿残留报告弹修复确认
        val details = client.repairDetails() ?: run {
            _repairReport.value = null; return
        }
        val recordings = database.recordings().listAll()
            .associateBy { it.id }
        fun artistsOf(json: String): List<String> =
            runCatching {
                val arr = JSONArray(json)
                (0 until arr.length()).map { arr.optString(it) }
                    .filter { it.isNotBlank() }
            }.getOrDefault(emptyList())
        val sourcesByRecording = database.sources().listAll()
            .groupBy { it.recordingId }
        fun sourceLabelOf(recordingId: String): String =
            sourcesByRecording[recordingId].orEmpty()
                .map { src ->
                    when (src.kind) {
                        "local_file" -> "本地文件"
                        "nas_file" -> "NAS曲库"
                        "mv" -> "MV"
                        else -> src.pluginId
                            ?.takeIf { it.isNotBlank() }
                            ?: "在线音乐"
                    }
                }.distinct().joinToString("/")
        val localFavorites = database.favorites().listAll()
            .filter {
                it.userId == "local" &&
                    it.recordingId in recordings
            }.map { fav ->
                val rec = recordings.getValue(fav.recordingId)
                SyncDiffItem(
                    id = fav.recordingId, title = rec.title,
                    artists = artistsOf(rec.artistsJson),
                    reason = "服务器缺失此收藏",
                    repairAction = "按本地为准上行补齐",
                    sourceLabel = sourceLabelOf(fav.recordingId),
                    durationMs = rec.durationMs,
                    favoritedAt = fav.createdAt,
                )
            }
        val duplicateGroups = SyncRepairLogic
            .duplicateFavorites(localFavorites)
        val duplicateIds = duplicateGroups
            .flatMap { it.recordingIds }.toSet()
        val mergedIds = lastMergedDetails.map { it.id }.toSet()
        val skippedIds = lastSkippedDetails.map { it.id }.toSet()
        val favoriteMissing = SyncRepairLogic.missingOnServer(
            localFavorites,
            details.favorites.map { it.id }.toSet(),
        ).map { item ->
            when {
                item.id in duplicateIds -> item.copy(
                    reason = "本地有重复收藏，服务器只记一首",
                    repairAction =
                        "可保留两首分别记录，或去重只留一首")
                item.id in mergedIds -> item.copy(
                    reason = "上次同步被服务端模糊合并去重",
                    repairAction =
                        "保留两首分别记录，或去重只留一首")
                item.id in skippedIds -> item.copy(
                    reason = "上次同步被跳过（引用未知歌曲）",
                    repairAction = "补齐歌曲与收藏上行")
                else -> item.copy(
                    reason = "服务器缺失（重建/未上行）",
                    repairAction = "按本地为准上行补齐")
            }
        }
        val favoriteExtra = SyncRepairLogic.extraOnServer(
            details.favorites,
            localFavorites.map { it.id }.toSet(),
        ).map {
            it.copy(
                reason = "服务器多出此收藏",
                repairAction = "同步下行合并到本地，不删本地")
        }
        // fix267 修复报告纳入 sync: nas/mv 行（upload
        // 口径同上行），同 id 多行只报一条
        val localDownloads = database.downloadTasks().listAll()
            .mapNotNull { row ->
                DownloadSyncLogic.uploadRecordId(
                    row.id, row.target, row.status)
                    ?.let { recordId -> row to recordId }
            }
            .distinctBy { it.second }
        val serverDownloadIds =
            details.downloadRecords.map { it.id }.toSet()
        val serverTaskIds = details.downloadRecords
            .filter { it.hasTask }.map { it.id }.toSet()
        fun downloadItem(
            row: DownloadTaskRow, recordId: String,
            reason: String, action: String,
        ) = SyncDiffItem(
            id = recordId, title = row.title,
            artists = artistsOf(row.artistsJson),
            reason = reason, repairAction = action,
        )
        val downloadMissing = localDownloads
            .filter { (_, recordId) ->
                recordId !in serverDownloadIds
            }.map { (row, recordId) ->
                if (isNasMirror(row) ||
                    row.id.startsWith("sync:")) {
                    downloadItem(row, recordId,
                        "《${row.title}》服务器缺失此" +
                            "下载记录/任务" +
                            "（重建后任务表为空）",
                        if (row.url.isNotBlank())
                            "自动下载修复到服务器并上行记录"
                        else "记录上行补齐（无直链不能自动下载）")
                } else {
                    downloadItem(row, recordId,
                        "《${row.title}》服务器缺失此" +
                            "下载记录",
                        "记录上行补齐（本机文件不上传）")
                }
            }
        val duplicateConfirmed =
            loadIdSet(KEY_DOWNLOAD_DUPLICATE_CONFIRMED)
        val downloadTaskMissing = SyncRepairLogic
            .taskMissingExcludingDuplicateConfirmed(
                localDownloads
                    .filter { (row, recordId) ->
                        (isNasMirror(row) ||
                            row.id.startsWith("sync:")) &&
                            recordId in serverDownloadIds &&
                            recordId !in serverTaskIds
                    }.map { (row, recordId) ->
                        downloadItem(row, recordId,
                            "《${row.title}》服务器有记录" +
                                "但下载任务/文件缺失",
                            if (row.url.isNotBlank())
                                "自动下载修复到服务器"
                            else "无直链，不能自动下载，请重新下载")
                    },
                duplicateConfirmed,
            )
        // 服务器多出按已知口径比对（含 sync: 镜像行），
        // 下行合并后不再误报不一致
        val localKnownDownloadIds = database.downloadTasks()
            .listAll().filter { it.status != "deleted" }
            .mapNotNull {
                DownloadSyncLogic.knownRecordId(it.id, it.target)
            }.toSet()
        val downloadExtra = details.downloadRecords
            .filter { detail ->
                detail.id !in localKnownDownloadIds
            }.map { detail ->
                SyncDiffItem(
                    id = detail.id, title = detail.title,
                    artists = detail.artists,
                    reason = "服务器多出此下载记录",
                    repairAction = "同步下行合并记录，不删本地",
                )
            }
        _repairReport.value = SyncRepairReport(
            favoriteMissingOnServer = favoriteMissing,
            favoriteExtraOnServer = favoriteExtra,
            downloadMissingOnServer = downloadMissing,
            downloadTaskMissingOnServer = downloadTaskMissing,
            downloadExtraOnServer = downloadExtra,
            duplicateFavorites = duplicateGroups,
            mergedDetails = lastMergedDetails,
            skippedDetails = lastSkippedDetails,
            matchQueuePending = details.matchQueuePending,
        )
    }

    /**
     * fix266子项8定版 用户确认后修复：按本地为准
     * 补齐服务器——缺失 NAS 下载自动重新提交下载
     * 任务到服务器，收藏/下载记录全量上行；去重只
     * 处理用户勾选的重复收藏。不静默合并/改本地。
     */
    suspend fun repairSyncRecords(
        dedupeFavoriteIds: List<String> = emptyList(),
        // fix268 逐条移除（用户明示勾选才删）：
        // 本地收藏/下载记录删除，服务器多出走
        // 墓碑上行删除；默认空=全保留按本地修复
        removeLocalFavoriteIds: List<String> =
            emptyList(),
        removeLocalDownloadIds: List<String> =
            emptyList(),
        removeServerFavoriteIds: List<String> =
            emptyList(),
        removeServerDownloadIds: List<String> =
            emptyList(),
    ): String {
        if (client() == null) return "未连接 NAS 服务器"
        refreshRepairReport()
        val report = _repairReport.value
        // fix266复核阻断3 修复前预记缺失收藏 revive：
        // 服务器墓碑新于本地收藏时本批上行以新时刻
        // 越过 LWW，一次修复对齐不点第二次；勾选
        // 去重的 id 不预记（不复活已去重收藏）
        if (report != null) {
            val preRevive = SyncRepairLogic.reviveIdsForRepair(
                missingFavoriteIds = report
                    .favoriteMissingOnServer.map { it.id },
                dedupeIds = dedupeFavoriteIds +
                    removeLocalFavoriteIds,
                localFavoriteIds = database.favorites()
                    .listAll().map { it.recordingId }.toSet(),
            )
            if (preRevive.isNotEmpty()) {
                val revive = loadIdSet(KEY_FAVORITE_REVIVE)
                revive += preRevive
                saveIdSet(KEY_FAVORITE_REVIVE, revive)
            }
        }
        // fix268 用户勾选移除：本地收藏取消、
        // 本地下载记录删行（不删文件）、服务器
        // 多出记入 known 差集由 collectPush 生成
        // 墓碑上行删除（收藏墓碑 map/下载墓碑集）
        var removedLocal = 0
        removeLocalFavoriteIds.forEach { recordingId ->
            database.favorites()
                .remove("local", recordingId)
            removedLocal++
        }
        if (removeLocalDownloadIds.isNotEmpty()) {
            val removeSet =
                removeLocalDownloadIds.toSet()
            database.downloadTasks().listAll()
                .filter { row ->
                    DownloadSyncLogic.knownRecordId(
                        row.id, row.target) in removeSet
                }.forEach { row ->
                    database.downloadTasks()
                        .delete(row.id)
                    removedLocal++
                }
        }
        if (removeServerFavoriteIds.isNotEmpty()) {
            val known = loadIdSet(KEY_FAVORITE_KNOWN)
            known += removeServerFavoriteIds
            saveIdSet(KEY_FAVORITE_KNOWN, known)
        }
        if (removeServerDownloadIds.isNotEmpty()) {
            val known = loadIdSet(KEY_DOWNLOAD_KNOWN)
            known += removeServerDownloadIds
            saveIdSet(KEY_DOWNLOAD_KNOWN, known)
        }
        var deduped = 0
        dedupeFavoriteIds.forEach { recordingId ->
            database.favorites().remove("local", recordingId)
            deduped++
        }
        val taskMissingIds = (
            report?.downloadMissingOnServer.orEmpty() +
                report?.downloadTaskMissingOnServer.orEmpty()
            ).map { it.id }.toSet() -
            removeLocalDownloadIds.toSet()
        var resubmitted = 0
        var duplicateOnServer = 0
        val failedTitles = mutableListOf<String>()
        val rows = database.downloadTasks().listAll()
            .filter { row ->
                isNasMirror(row) && row.status != "deleted" &&
                    row.id.removePrefix("nas:") in taskMissingIds
            }
        for (row in rows) {
            if (row.url.isBlank()) {
                failedTitles += row.title
                continue
            }
            val headers = runCatching {
                val obj = JSONObject(row.headersJson ?: "{}")
                obj.keys().asSequence().associateWith {
                    obj.optString(it)
                }
            }.getOrDefault(emptyMap())
            val artists = runCatching {
                val arr = JSONArray(row.artistsJson)
                (0 until arr.length()).map { arr.optString(it) }
            }.getOrDefault(emptyList())
            val result = createNasDownload(
                url = row.url, headers = headers,
                title = row.title, artists = artists,
                album = row.album, coverUrl = row.coverUrl,
                target = row.target,
                recordingId = row.recordingId,
                requestedQuality = row.requestedQuality,
                actualQuality = row.actualQuality,
                sourceLabel = row.pluginId,
            )
            val value = result.getOrNull()
            when {
                value == null -> failedTitles += row.title
                value.startsWith("duplicate:") -> {
                    // fix266复核阻断1 库内已有同曲文件=
                    // 已修复，记确认集；记录上行后
                    // hasTask=false 不再报任务缺失死循环
                    duplicateOnServer++
                    val confirmed = loadIdSet(
                        KEY_DOWNLOAD_DUPLICATE_CONFIRMED)
                    confirmed += row.id.removePrefix("nas:")
                    saveIdSet(
                        KEY_DOWNLOAD_DUPLICATE_CONFIRMED,
                        confirmed)
                }
                else -> {
                    // 新任务镜像已落行，删旧镜像行；
                    // 下方同步以墓碑清服务器旧记录
                    database.downloadTasks().delete(row.id)
                    resubmitted++
                }
            }
        }
        var syncResult = syncNow()
        // fix266复核阻断3 兜底：旧报告缺失（旧服务端
        // 无明细）时 pull 才记的 revive 待发，再同步
        // 一轮同批对齐，不让用户点第二次修复
        if (syncResult is SyncResult.Success &&
            loadIdSet(KEY_FAVORITE_REVIVE).isNotEmpty()) {
            syncResult = syncNow()
        }
        refreshServerCounts()
        val after = _repairReport.value
        // fix268 仍不一致含未勾选去重的重复收藏组
        val remaining = after?.let {
            SyncRepairLogic.remainingInconsistent(it)
        } ?: -1
        val remainingDuplicates =
            after?.duplicateFavorites?.size ?: 0
        return buildString {
            append("修复完成：")
            if (resubmitted > 0) {
                append("自动下载修复 $resubmitted 条到服务器；")
            }
            if (duplicateOnServer > 0) {
                append("服务器已有 $duplicateOnServer 首不重复下载；")
            }
            if (deduped > 0) append("去重收藏 $deduped 首；")
            if (removedLocal > 0) {
                append("按勾选移除 $removedLocal 条；")
            }
            append("收藏/下载记录已按本地为准上行。")
            if (failedTitles.isNotEmpty()) {
                append("未能自动下载：" +
                    failedTitles.joinToString("、") +
                    "（直链失效/缺失，记录已上行）。")
            }
            when {
                syncResult !is SyncResult.Success ->
                    append("同步未成功，请检查连接后重试。")
                remaining == 0 ->
                    append("两端收藏/下载记录已一致。")
                remaining > 0 ->
                    append("仍有 $remaining 条不一致" +
                        if (remainingDuplicates > 0) {
                            "（含未勾选去重的重复收藏 " +
                                "$remainingDuplicates 组，" +
                                "勾选后修复才对齐）"
                        } else {
                            ""
                        } +
                        "，明细见同步设置不一致报告。")
            }
        }
    }

    /** fix245 拉服务器计数供 NAS 卡本机/服务器对比。 */
    suspend fun refreshServerCounts() {
        val config = configStore.current
        if (config == null) {
            _serverCounts.value = null
            return
        }
        ServerClient(config.serverUrl, config.token)
            .syncCounts()?.let { _serverCounts.value = it }
        refreshMatchQueue()
        refreshRepairReport()
    }

    // fix250 小修 自动重连：健康检查失败后台退避重试，
    // 服务器闲置唤醒/升级重启后自恢复绿灯，不等手动同步
    private val nasRetryScope =
        CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var nasRetryJob: Job? = null

    private fun scheduleNasReconnect() {
        if (nasRetryJob?.isActive == true) return
        nasRetryJob = nasRetryScope.launch {
            for (attempt in 0 until NAS_RECONNECT_MAX_ATTEMPTS) {
                delay(nasReconnectDelaySeconds(attempt) * 1000)
                val config = configStore.current ?: return@launch
                if (_nasState.value ==
                    NasConnectionState.CONNECTED) return@launch
                // 重试放宽读超时：闲置唤醒首包常超 5 秒
                val info = ServerClient(
                    config.serverUrl, config.token,
                ).healthInfo(readTimeoutMs = 10_000)
                if (info != null) {
                    _nasState.value = NasConnectionState.CONNECTED
                    _serverVersionLabel.value =
                        serverVersionLabel(info)
                    _serverSupportLabel.value =
                        serverSupportLabel(info)
                    _serverAuthRequired.value = info.authRequired
                    refreshServerCounts()
                    return@launch
                }
            }
        }
    }

    /**
     * 启动恢复配置后健康检查定三态：无配置=未配置；
     * 有配置且 /health 通=已连接，不通=已断开并后台
     * 退避自动重连（fix250 小修，升级后顶部误报断开）。
     */
    suspend fun refreshNasState() {
        val config = configStore.current
        if (config == null) {
            nasRetryJob?.cancel()
            _nasState.value = NasConnectionState.UNCONFIGURED
            _serverVersionLabel.value = null
            _serverSupportLabel.value = null
            _serverAuthRequired.value = null
            return
        }
        val info = ServerClient(config.serverUrl, config.token).healthInfo()
        _nasState.value = if (info != null) {
            NasConnectionState.CONNECTED
        } else {
            NasConnectionState.DISCONNECTED
        }
        _serverVersionLabel.value = info?.let { serverVersionLabel(it) }
        _serverSupportLabel.value =
            info?.let { serverSupportLabel(it) }
        _serverAuthRequired.value = info?.authRequired
        if (info != null) {
            nasRetryJob?.cancel()
            refreshServerCounts()
        } else {
            scheduleNasReconnect()
        }
    }

    /** 期望服务器版本与本版同号；低于/无字段明示还没更新先别测。 */
    private fun serverVersionLabel(info: ServerHealthInfo): String {
        val expected = "0.5.8"
        fun parts(v: String) = v.removePrefix("v").split(".")
            .map { it.toIntOrNull() ?: 0 }
        val actual = parts(info.version)
        val want = parts(expected)
        val outdated = info.version.isBlank() ||
            (0 until maxOf(actual.size, want.size)).any { i ->
                (actual.getOrElse(i) { 0 }) < (want.getOrElse(i) { 0 }) &&
                    (0 until i).all { j ->
                        actual.getOrElse(j) { 0 } == want.getOrElse(j) { 0 }
                    }
            }
        val shown = if (info.version.isBlank()) "旧版（未自报版本）"
            else "v${info.version}" +
                if (info.fix.isNotBlank()) "（${info.fix}）" else ""
        // fix256 小修 NAS 显示口径：服务器端版本号
        return if (outdated) {
            "服务器端版本号：$shown，还没更新到 v$expected，" +
                "识曲/删除等新功能先别测，等自动更新后再测"
        } else {
            "服务器端版本号：$shown"
        }
    }

    /** fix256 小修 是否支持本版本客户端+最低支持版本号。 */
    private fun serverSupportLabel(info: ServerHealthInfo): String {
        val min = info.minClientVersion.removePrefix("v")
        if (min.isBlank()) {
            return "旧版服务器未声明是否支持本版本客户端\n" +
                "（最低支持客户端版本号：未声明）"
        }
        fun parts(v: String) = v.removePrefix("v").split(".")
            .map { it.toIntOrNull() ?: 0 }
        val client = parts(clientVersionName)
        val want = parts(min)
        var supported = clientVersionName.isNotBlank()
        for (i in 0 until maxOf(client.size, want.size)) {
            val c = client.getOrElse(i) { 0 }
            val w = want.getOrElse(i) { 0 }
            if (c != w) { supported = c > w; break }
        }
        val clientShown = if (clientVersionName.isBlank())
            "本版本" else "本版本客户端 v$clientVersionName"
        return if (supported) {
            "支持本版本客户端：v$clientVersionName\n" +
                "（最低支持客户端版本号：v$min）"
        } else {
            "不支持本版本客户端：v$clientVersionName，请升级客户端\n" +
                "（最低支持客户端版本号：v$min）"
        }
    }

    fun client(): ServerClient? = configStore.current?.let {
        ServerClient(it.serverUrl, it.token)
    }

    /**
     * 连接服务端：health 预检 → login 拿 token → 保存配置
     * （密码不落盘）→ 立即同步一次。
     */
    suspend fun connect(url: String, username: String, password: String): SyncResult {
        val normalized = url.trim().trimEnd('/')
        val anonymous = ServerClient(normalized)
        if (!anonymous.health()) {
            _status.value = "连接失败：服务端不可达（在线与本地音乐可直接使用）"
            return SyncResult.Offline("GET /health 不通：$normalized")
        }
        val login = try {
            anonymous.login(username, password)
        } catch (e: ServerException) {
            _status.value = when (e.kind) {
                ServerErrorKind.UNREACHABLE -> "连接失败：服务端不可达（在线与本地音乐可直接使用）"
                ServerErrorKind.AUTH -> "连接失败：账号或密码不正确"
                ServerErrorKind.SERVER -> "连接失败：${e.message}"
            }
            return when (e.kind) {
                ServerErrorKind.UNREACHABLE -> SyncResult.Offline(e.message ?: "不可达")
                ServerErrorKind.AUTH -> SyncResult.AuthFailed(e.message ?: "认证失败")
                ServerErrorKind.SERVER -> SyncResult.Failed(e.message ?: "服务端错误")
            }
        }
        configStore.save(
            ServerConfig(serverUrl = normalized, username = login.username,
                token = login.token),
        )
        _status.value = "已连接，正在同步…"
        _nasState.value = NasConnectionState.CONNECTED
        refreshNasState()
        return syncNow()
    }

    /** 断开：清配置（含 token），本地数据与插件保留，回到未配置态。 */
    suspend fun disconnect() {
        nasRetryJob?.cancel()
        configStore.clear()
        _status.value = null
        _serverVersionLabel.value = null
        _serverSupportLabel.value = null
        _serverAuthRequired.value = null
        _serverCounts.value = null
        // fix266复核阻断5 断开清修复报告/待确认与
        // 上批明细，残留不跨连接误弹/误报
        _repairReport.value = null
        _matchQueue.value = emptyList()
        lastMergedDetails = emptyList()
        lastSkippedDetails = emptyList()
        _nasState.value = NasConnectionState.UNCONFIGURED
    }

    /**
     * 一次同步：collect 本地全量组 envelope 上行，响应下行合并回 Room。
     * 全量上行一期可接受（个人曲库量级）；增量以 cursor 为准由服务端
     * 裁剪下行，上行增量优化待本地 dirty 标记步。
     */
    suspend fun syncNow(): SyncResult {
        val config = configStore.current
            ?: return SyncResult.Offline("NAS服务器未配置")
        val client = ServerClient(config.serverUrl, config.token)
        syncingCount++
        _syncing.value = true
        return try {
            val push = collectPush(config.cursor)
            val pushed = countEnvelopes(push)
            val response = client.sync(push)
            val merge = mergePull(response)
            val syncedAt = Instant.now().toString()
            response.optString("cursor").takeIf { it.isNotBlank() }?.let { cursor ->
                configStore.updateSyncMark(cursor, syncedAt)
            }
            _nasState.value = NasConnectionState.CONNECTED
            // fix266子项8定版 存本批合并/跳过明细，
            // 修复报告据此说明哪首为何不一致
            lastMergedDetails = parseDiffDetails(
                response.optJSONArray("mergedDetails"),
                idKey = "clientId",
                reason = "被服务端模糊合并去重",
                action = "保留两首分别记录，或去重只留一首",
            )
            lastSkippedDetails = parseDiffDetails(
                response.optJSONArray("skippedDetails"),
                idKey = "id",
                reason = "上次同步被跳过",
                action = "修复时补齐上行",
            )
            // 同步后刷 NAS 曲库镜像（下载入库曲目进 NAS 页，fix45）
            // fix246 同步全部：NAS曲库清单只拉清单镜像，
            // 绝不下载服务器歌曲文件到本机
            refreshNasLibrary()
            // fix246 下载记录状态与服务器任务对齐（只记录）
            refreshNasDownloads()
            // fix245 同步后拉服务器计数核对对比
            refreshServerCounts()
            val breakdown = localBreakdown()
            // fix266子项8 待确认（队列真实数，可处理）
            // 与本批跳过引用拆分明示，不再混成一个数
            val queuePending =
                response.optInt("matchQueuePending", -1)
            val skippedDetail = skippedDetailText(response)
            _status.value = "上次同步 $syncedAt" +
                " · 歌单 ${breakdown.playlists} 个" +
                " · 收藏 ${breakdown.favorites} 首" +
                " · 本地清单 ${breakdown.localList} 首" +
                " · NAS曲库 ${breakdown.nasLibrary} 首" +
                " · 下载记录 ${breakdown.downloadRecords} 条" +
                if (queuePending > 0)
                    " · 待确认匹配 $queuePending 条" +
                        "（我的›NAS卡可查看处理）" else ""
            SyncResult.Success(
                pushed = pushed, pulled = merge.applied, skipped = merge.skipped,
                pendingMatches = merge.pendingMatches, syncedAt = syncedAt,
                breakdown = breakdown,
                matchQueuePending = queuePending,
                skippedDetail = skippedDetail,
            )
        } catch (e: ServerException) {
            when (e.kind) {
                ServerErrorKind.UNREACHABLE -> {
                    _nasState.value = NasConnectionState.DISCONNECTED
                    _status.value = "NAS服务器已断开（本地功能不受影响）"
                    SyncResult.Offline(e.message ?: "不可达")
                }
                ServerErrorKind.AUTH -> {
                    _nasState.value = NasConnectionState.DISCONNECTED
                    _status.value = "登录已失效，请重新连接服务端"
                    SyncResult.AuthFailed(e.message ?: "认证失败")
                }
                ServerErrorKind.SERVER -> {
                    _status.value = "同步失败：${e.message}"
                    SyncResult.Failed(e.message ?: "服务端错误")
                }
            }
        } catch (e: Exception) {
            _status.value = "同步失败：${e.message}"
            SyncResult.Failed(e.message ?: "未知错误")
        } finally {
            syncingCount = (syncingCount - 1).coerceAtLeast(0)
            if (syncingCount == 0) _syncing.value = false
        }
    }

    // fix43：NAS 下载跟踪。提交成功即在本地 download_tasks 落镜像行
    // （id="nas:<服务端任务id>"，target=nas/mv），「我的」下载列表与
    // 本地任务同表展示、角标同计数；轮询 GET /api/downloads 更新
    // 状态/进度/错误。只跟踪本机提交的任务，不镜像他人任务。
    private val nasDownloadScope =
        CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var nasPollJob: Job? = null

    private fun isNasMirror(row: DownloadTaskRow): Boolean =
        row.id.startsWith("nas:") && row.target in setOf("nas", "mv")

    private suspend fun activeNasMirrors(): List<DownloadTaskRow> =
        database.downloadTasks().listAll().filter {
            isNasMirror(it) &&
                it.status in setOf("pending", "downloading", "tagging")
        }

    /** 拉服务端任务列表合并进本地镜像行（无镜像行的服务端任务不入列）。 */
    /**
     * NAS 曲库镜像刷新（fix45）：拉 GET /api/library，把带
     * nas_file 来源的 Recording+Source 落本地表，NAS 页总数/
     * 列表、搜索 NAS 范围、playLocal 播放同源受益。
     * 此前只靠 sync 下行，服务端下载入库的曲目本地无镜像，
     * NAS 页误显 0 首。失败静默（保留旧镜像），返回是否成功。
     * 本地已有更新的 Recording 不被旧数据覆盖（LWW 同 mergePull）。
     */
    suspend fun refreshNasLibrary(): Boolean {
        val client = client() ?: return false
        val recordings = runCatching { client.listLibrary() }
            .getOrNull() ?: return false
        val now = Instant.now().toString()
        for (rec in recordings) {
            val id = rec.optString("id")
            if (id.isBlank()) continue
            val sourcesArr = rec.optJSONArray("sources") ?: continue
            val nasSources = (0 until sourcesArr.length())
                .mapNotNull { sourcesArr.optJSONObject(it) }
                .filter { it.optString("kind") == "nas_file" }
            if (nasSources.isEmpty()) continue
            val updatedAt = rec.optString("updatedAt", now)
            val local = database.recordings().byId(id)
            if (local == null || isNewer(updatedAt, local.updatedAt)) {
                database.recordings().upsert(
                    RecordingRow(
                        id = id,
                        title = rec.optString("title"),
                        artistsJson = rec.optJSONArray("artists")
                            ?.toString() ?: "[]",
                        album = rec.optStringOrNull("album"),
                        durationMs = rec.optLongOrNull("durationMs"),
                        isrc = rec.optStringOrNull("isrc"),
                        fingerprint = rec.optStringOrNull("fingerprint"),
                        coverUrl = rec.optStringOrNull("coverUrl"),
                        lyricId = rec.optStringOrNull("lyricId"),
                        createdAt = rec.optString("createdAt", updatedAt),
                        updatedAt = updatedAt,
                    ),
                )
            }
            for (src in nasSources) {
                val srcId = src.optString("id")
                val locator = src.optString("locator")
                if (srcId.isBlank() || locator.isBlank()) continue
                val clash = database.sources()
                    .byKindLocator("nas_file", locator)
                if (clash != null && clash.id != srcId) continue
                val localSrc = database.sources().byId(srcId)
                database.sources().upsert(
                    SourceRow(
                        id = srcId, recordingId = id, kind = "nas_file",
                        locator = locator,
                        format = src.optStringOrNull("format"),
                        sizeBytes = src.optLongOrNull("sizeBytes"),
                        availability = src.optString(
                            "availability", "available"),
                        rawJson = localSrc?.rawJson,
                        createdAt = localSrc?.createdAt ?: now,
                        updatedAt = now,
                    ),
                )
            }
        }
        _nasState.value = NasConnectionState.CONNECTED
        return true
    }

    /**
     * fix149 NAS下载去重预检：下载前查本地 NAS 镜像
     * （nas_file 来源），歌名+歌手归一化相同且时长差<=4s
     * 视为已存在，命中返回已有曲名，调用方不再取链下载。
     * 镜像未同步到时服务端 duplicate 仍兜底。
     */
    suspend fun nasDuplicateTitle(
        title: String, artists: List<String>, durationMs: Long?,
        sourceLabel: String? = null, pluginId: String? = null,
    ): String? = duplicateTitle(
        "nas_file", title, artists, durationMs, sourceLabel, pluginId)

    /** fix170 本地下载去重预检（与 NAS 同口径查 local_file）。 */
    suspend fun localDuplicateTitle(
        title: String, artists: List<String>, durationMs: Long?,
        sourceLabel: String? = null, pluginId: String? = null,
    ): String? = duplicateTitle(
        "local_file", title, artists, durationMs, sourceLabel, pluginId)

    /**
     * fix170 下载去重预检通用：标题+歌手归一化相同且时长差
     * <=4s（任一缺时长也判重，防入库未回填时长漏检）；
     * 另查进行中下载任务同名同歌手，防两份并发下载都过预检。
     */
    suspend fun duplicateTitle(
        kind: String, title: String, artists: List<String>,
        durationMs: Long?,
        sourceLabel: String? = null, pluginId: String? = null,
    ): String? {
        // fix176 来源维度：同歌不同子分类允许备选下载；
        // 同一子分类才判重。已有无来源标注不误拦已知来源，
        // 双方无标注保持旧判重。已有标注存 sources.plugin_id
        // （NAS 为子分类名，本地旧记录为插件 id，两者都认）。
        val incomingLabels = listOfNotNull(
            sourceLabel?.takeIf { it.isNotBlank() },
            pluginId?.takeIf { it.isNotBlank() },
        ).map { it.lowercase() }.toSet()
        fun sameSource(existingLabel: String?): Boolean {
            val label = existingLabel?.takeIf { it.isNotBlank() }
                ?.lowercase()
            return if (incomingLabels.isEmpty()) true
                else label != null && label in incomingLabels
        }
        fun norm(s: String) = s.lowercase()
            .replace(Regex("[\\s\\p{Punct}]+"), "")
        val escaped = title.replace("\\", "\\\\")
            .replace("%", "\\%").replace("_", "\\_")
        val rows = runCatching { database.recordings().search(escaped) }
            .getOrDefault(emptyList())
        for (row in rows) {
            if (norm(row.title) != norm(title)) continue
            val rowArtists = runCatching {
                val arr = JSONArray(row.artistsJson)
                (0 until arr.length()).map { arr.optString(it) }
            }.getOrDefault(emptyList())
            val artistOk = artists.isEmpty() || rowArtists.isEmpty() ||
                artists.any { a -> rowArtists.any { norm(it) == norm(a) } }
            val durationOk = durationMs == null || row.durationMs == null ||
                kotlin.math.abs(durationMs - row.durationMs) <= 4_000
            if (!artistOk || !durationOk) continue
            val hasKind = database.sources().ofRecording(row.id)
                .any { it.kind == kind &&
                    it.availability != "unavailable" &&
                    sameSource(it.pluginId) }
            if (hasKind) return row.title
        }
        // 进行中任务同曲：第一份还没入库镜像查不到，也算已存在
        val target = if (kind == "nas_file") "nas" else null
        val inFlight = database.downloadTasks().listAll().any { task ->
            task.status in setOf("pending", "downloading", "tagging") &&
                (target == null || task.target == target) &&
                (target != null || task.target !in setOf("nas", "mv")) &&
                norm(task.title) == norm(title) &&
                sameSource(task.pluginId) &&
                runCatching {
                    val arr = JSONArray(task.artistsJson)
                    (0 until arr.length()).map { arr.optString(it) }
                }.getOrDefault(emptyList()).let { taskArtists ->
                    artists.isEmpty() || taskArtists.isEmpty() ||
                        artists.any { a ->
                            taskArtists.any { norm(it) == norm(a) }
                        }
                }
        }
        return if (inFlight) title else null
    }

    /**
     * fix170 删除 NAS 曲库文件：服务端真删文件+墓碑来源，
     * 成功后清本地镜像（nas 来源行；无剩余来源删 Recording），
     * 失败抛错明示不假删。
     */
    suspend fun deleteNasTrack(recordingId: String) {
        val client = client()
            ?: throw IllegalStateException("未连接 NAS 服务器")
        // fix176 旧服务端无删除接口（no route）时通俗提示，
        // 不暴露接口路径；不假删，本地镜像不动。
        runCatching { client.deleteLibraryRecording(recordingId) }
            .getOrElse { e ->
                val msg = e.message.orEmpty()
                if (msg.contains("no route") ||
                    msg.contains("404")) {
                    throw IllegalStateException(
                        "服务器版本较旧，还不支持删除，" +
                            "请先更新服务器")
                }
                throw e
            }
        val sources = database.sources().ofRecording(recordingId)
        sources.filter { it.kind == "nas_file" || it.kind == "mv" }
            .forEach { database.sources().deleteById(it.id) }
        if (database.sources().ofRecording(recordingId).isEmpty()) {
            database.recordings().deleteById(recordingId)
        }
        refreshNasLibrary()
    }

    suspend fun refreshNasDownloads(): Boolean {
        val client = client() ?: return false
        val mirrors = database.downloadTasks().listAll()
            .filter { isNasMirror(it) && it.status != "deleted" }
            .associateBy { it.id.removePrefix("nas:") }
        if (mirrors.isEmpty()) return true
        val tasks = runCatching { client.listDownloadTasks() }
            .getOrNull() ?: return false
        for (task in tasks) {
            val row = mirrors[task.optString("id")] ?: continue
            val status = task.optString("status", row.status)
            val progress = task.optDouble("progress", row.progress.toDouble())
                .toFloat().coerceIn(0f, 1f)
            val error = if (task.isNull("error")) null
                else task.optString("error").takeIf { it.isNotBlank() }
            // fix88 服务端回读实际音质（旧服务端无此字段保留本地镜像）
            val serverQuality = task.optString("quality")
                .takeIf { it.isNotBlank() }?.uppercase()
            val actualQuality = serverQuality ?: row.actualQuality
            if (status != row.status || progress != row.progress ||
                error != row.error || actualQuality != row.actualQuality
            ) {
                database.downloadTasks().update(row.copy(
                    status = status, progress = progress, error = error,
                    actualQuality = actualQuality,
                    updatedAt = Instant.now().toString(),
                ))
                // 入库完成即刷 NAS 曲库镜像，NAS 页立刻有这首（fix45）
                if (status == "done" && row.status != "done") {
                    refreshNasLibrary()
                }
            }
        }
        ensureNasPolling()
        return true
    }

    /** 有进行中 NAS 任务时 3 秒轮询，全部结束自动停。 */
    private fun ensureNasPolling() {
        if (nasPollJob?.isActive == true) return
        nasPollJob = nasDownloadScope.launch {
            while (activeNasMirrors().isNotEmpty()) {
                delay(3_000)
                // 服务端不可达停轮询，进「我的」刷新时再重启
                if (!refreshNasDownloads()) break
            }
        }
    }

    /** NAS 失败任务重试（服务端 retry 接口），成功后恢复轮询。 */
    suspend fun retryNasDownload(row: DownloadTaskRow): Boolean {
        val client = client() ?: return false
        val ok = runCatching {
            client.retryDownloadTask(row.id.removePrefix("nas:"))
        }.isSuccess
        if (ok) {
            database.downloadTasks().update(row.copy(
                status = "pending", progress = 0f, error = null,
                updatedAt = Instant.now().toString(),
            ))
            ensureNasPolling()
        }
        return ok
    }

    /** 移除 NAS 下载本地记录（服务端无取消/删除接口，不删 NAS 文件）。 */
    suspend fun removeNasDownloadRecord(row: DownloadTaskRow) {
        // fix248 进「已删除」类保留记录，不删 NAS 文件
        database.downloadTasks().update(row.copy(
            status = "deleted",
            updatedAt = Instant.now().toString(),
        ))
    }

    /** NAS 下载任务提交（未连接返回 null，UI 侧 NAS 入口已置灰）。 */
    suspend fun createNasDownload(
        url: String,
        headers: Map<String, String>,
        title: String,
        artists: List<String>,
        album: String?,
        coverUrl: String?,
        target: String = "nas",
        recordingId: String? = null,
        songDurationMs: Long? = null,
        mvMeta: JSONObject? = null,
        lyricsLinesJson: String? = null,
        /** fix88 选定/实际音质档名（任务行明示，实际随服务端回读）。 */
        requestedQuality: String? = null,
        actualQuality: String? = null,
        sourceLabel: String? = null,
    ): Result<String> {
        val client = client()
            ?: return Result.failure(IllegalStateException("未连接服务端"))
        return runCatching {
            val task = client.createDownloadTask(
                url = url, headers = headers, title = title,
                artists = artists, album = album, coverUrl = coverUrl,
                target = target, recordingId = recordingId,
                songDurationMs = songDurationMs, mvMeta = mvMeta,
                lyricsLinesJson = lyricsLinesJson,
                quality = actualQuality?.lowercase(),
                sourceLabel = sourceLabel,
            )
            // fix48 服务端判重命中：不建任务不下载，回显已存在
            if (task.optBoolean("duplicate")) {
                val existingTitle = task.optJSONObject("existing")
                    ?.optString("title")?.ifBlank { null } ?: title
                return@runCatching "duplicate:$existingTitle"
            }
            val taskObj = task.optJSONObject("task") ?: task
            val serverId = taskObj.optString("id").ifBlank { null }
            if (serverId != null) {
                val now = Instant.now().toString()
                database.downloadTasks().upsert(DownloadTaskRow(
                    id = "nas:$serverId",
                    status = taskObj.optString("status", "pending"),
                    target = target,
                    title = title,
                    artistsJson = JSONArray(artists).toString(),
                    album = album, coverUrl = coverUrl,
                    url = url,
                    headersJson = JSONObject(headers).toString(),
                    progress = taskObj.optDouble("progress", 0.0)
                        .toFloat().coerceIn(0f, 1f),
                    recordingId = recordingId,
                    createdAt = now, updatedAt = now,
                    requestedQuality = requestedQuality,
                    actualQuality = actualQuality,
                    pluginId = sourceLabel,
                ))
                ensureNasPolling()
            }
            serverId ?: "已提交"
        }
    }

    /** NAS 库内歌词读/回存（fix50，PlayerViewModel 注入）。 */
    suspend fun nasLyrics(recordingId: String): String? =
        client()?.getLyrics(recordingId)

    suspend fun putNasLyrics(recordingId: String, linesJson: String): Boolean =
        client()?.putLyrics(recordingId, linesJson) ?: false

    private fun parseDiffDetails(
        arr: JSONArray?, idKey: String,
        reason: String, action: String,
    ): List<SyncDiffItem> {
        if (arr == null) return emptyList()
        return (0 until arr.length()).mapNotNull { i ->
            val obj = arr.optJSONObject(i)
                ?: return@mapNotNull null
            val artistsArr = obj.optJSONArray("artists")
            SyncDiffItem(
                id = obj.optString(idKey),
                title = obj.optString("title"),
                artists = if (artistsArr == null) emptyList()
                else (0 until artistsArr.length())
                    .map { artistsArr.optString(it) },
                reason = reason, repairAction = action,
            ).takeIf { it.id.isNotBlank() }
        }
    }

    /** fix266子项8 跳过引用明细文案（服务端拆分报数）。 */
    private fun skippedDetailText(response: JSONObject): String {
        val skipped = response.optJSONObject("syncSkipped")
            ?: return ""
        val labels = listOf(
            "favorites" to "收藏引用未知歌曲",
            "sources" to "来源引用未知歌曲",
            "playlistItems" to "歌单成员未知歌曲",
            "history" to "历史引用未知歌曲",
            "recordings" to "歌曲信封不合规",
            "downloads" to "下载记录不合规",
        )
        return labels.mapNotNull { (key, label) ->
            skipped.optInt(key, 0).takeIf { it > 0 }
                ?.let { "$label $it 条" }
        }.joinToString("、")
    }

    /** fix246 同步后本机五页签分项计数（与 NAS 对比表同口径）。 */
    private suspend fun localBreakdown(): SyncBreakdown {
        val sources = database.sources().listAll()
        return SyncBreakdown(
            playlists = database.playlists().listAll().size,
            favorites = database.favorites().listAll().size,
            localList = sources
                .filter { it.kind == "local_file" }
                .map { it.recordingId }.distinct().size,
            nasLibrary = sources
                .filter { it.kind == "nas_file" }
                .map { it.recordingId }.distinct().size,
            // fix267 本机下载数按记录 id 去重
            // （nas:/sync: 同 id 只数一条，与上行/
            // 服务器并集计数同套，不再 2 对 1）
            downloadRecords =
                database.downloadTasks().listAll()
                    .filter { it.status != "deleted" }
                    .mapNotNull {
                        DownloadSyncLogic.knownRecordId(
                            it.id, it.target)
                    }.distinct().size,
        )
    }

    // ---------- collect：本地行 -> envelope ----------

    // fix246 阻断小修：下载记录墓碑。known=上次同步后本机
    // 应有的记录 id（自有+sync: 远端 id），本次缺失即用户
    // 已清理/删除，记墓碑上报服务端删行且下行不再复活；
    // sync: 行是他机记录镜像，绝不再上报（防 sync:sync: 增殖）
    private suspend fun loadIdSet(key: String): MutableSet<String> {
        val raw = database.settings().get(key) ?: return mutableSetOf()
        return runCatching {
            val arr = JSONArray(raw)
            (0 until arr.length()).map { arr.optString(it) }
                .filter { it.isNotBlank() }.toMutableSet()
        }.getOrDefault(mutableSetOf())
    }

    private suspend fun saveIdSet(key: String, ids: Set<String>) {
        // 墓碑封顶保留最近 500 条，防设置行无限膨胀
        val capped = ids.toList().takeLast(500)
        database.settings().put(
            AppSettingRow(key, JSONArray(capped).toString()))
    }

    private suspend fun loadTombstoneMap(
        key: String,
    ): MutableMap<String, String> {
        val raw = database.settings().get(key)
            ?: return mutableMapOf()
        return runCatching {
            val obj = JSONObject(raw)
            obj.keys().asSequence()
                .filter { it.isNotBlank() }
                .associateWith { obj.optString(it) }
                .filterValues { it.isNotBlank() }
                .toMutableMap()
        }.getOrDefault(mutableMapOf())
    }

    private suspend fun saveTombstoneMap(
        key: String, map: Map<String, String>,
    ) {
        database.settings().put(
            AppSettingRow(key, JSONObject(map).toString()))
    }

    private suspend fun collectPush(cursor: String?): JSONObject {
        val recordings = database.recordings().listAll()
        val allSources = database.sources().listAll()
        val sources = allSources
            .filter { it.kind != "local_file" } // 本机路径不上行
        // fix246 本地清单同步：只上报清单标记（歌名在
        // recordings 里），不传本机路径、不传文件；
        // locator 用清单标记，拉取侧不据此建本地来源
        val localListSources = allSources
            .filter { it.kind == "local_file" }
            .distinctBy { it.recordingId }
        // fix266子项8 下载记录本地为准全量上行：含
        // NAS 镜像记录（去 nas: 前缀同服务器任务 id，
        // 服务器计数并集去重不双计；重建任务丢失后
        // 靠本机记录补齐）；不报直链/文件路径，服务
        // 端不据此建下载任务；他机 sync: 镜像不上行
        val allDownloadRows = database.downloadTasks().listAll()
        // 历史增殖残留 sync:sync: 行直接清掉，不上报不展示
        allDownloadRows.filter { it.id.startsWith("sync:sync:") }
            .forEach { database.downloadTasks().delete(it.id) }
        // fix267 sync: nas/mv 行同口径上行补齐；
        // 同 id（nas:/sync: 并存）只报一条防重复信封
        val downloadRecords = allDownloadRows.mapNotNull { row ->
            DownloadSyncLogic.uploadRecordId(
                row.id, row.target, row.status)
                ?.let { row to it }
        }.distinctBy { it.second }
        val presentRecordIds = allDownloadRows
            .filter { it.status != "deleted" }
            .mapNotNull {
                DownloadSyncLogic.knownRecordId(it.id, it.target)
            }.toSet()
        val tombstones = loadIdSet(KEY_DOWNLOAD_TOMBSTONES)
        val knownRecordIds = loadIdSet(KEY_DOWNLOAD_KNOWN)
        tombstones += knownRecordIds - presentRecordIds
        tombstones -= presentRecordIds
        saveIdSet(KEY_DOWNLOAD_TOMBSTONES, tombstones)
        val playlists = database.playlists().listAll()
        val items = database.playlists().listAllItems().groupBy { it.playlistId }
        // fix266子项8 收藏上行与对比表本机数同口径：
        // 只报 local 用户且歌曲仍在本地的收藏（对比
        // 表 JOIN 口径），全量上行补齐服务器
        val recordingIds = recordings.map { it.id }.toSet()
        val favorites = database.favorites().listAll()
            .filter {
                it.userId == "local" &&
                    it.recordingId in recordingIds
            }
        val reviveIds = loadIdSet(KEY_FAVORITE_REVIVE)
            .intersect(favorites.map { it.recordingId }.toSet())
        // 已随本批上行清标记；同步失败时下批全量下行
        // 墓碑会重新检出本地现存收藏再记待复活
        if (reviveIds.isNotEmpty()) {
            saveIdSet(KEY_FAVORITE_REVIVE, emptySet())
        }
        // fix253 收藏墓碑：known 差集=本机取消收藏，
        // 上行 deleted 信封（删除时刻 LWW），服务器
        // 应用后计数同步减少、下行不再复活
        val favoriteTombstones = FavoriteSyncLogic
            .updatedTombstones(
                known = loadIdSet(KEY_FAVORITE_KNOWN),
                present = favorites.map { it.recordingId }.toSet(),
                existing = loadTombstoneMap(KEY_FAVORITE_TOMBSTONES),
                nowIso = Instant.now().toString(),
            )
        saveTombstoneMap(KEY_FAVORITE_TOMBSTONES, favoriteTombstones)
        val history = database.playHistory().listAll()

        // fix259 本地合并墓碑：被合并掉的 recording 上行
        // deleted 信封，服务器本地清单数随之修正（本地实际
        // 文件为准，不被服务器旧记录反向改）
        val mergeTombstones = loadTombstoneMap(
            com.musicfusion.app.library.LocalLibraryImporter
                .KEY_MERGE_TOMBSTONES)
            .filterKeys { id -> recordings.none { it.id == id } }
        return JSONObject()
            .put("recordings", JSONArray(recordings.map {
                envelope(recordingJson(it), it.updatedAt)
            } + mergeTombstones.map { (id, at) ->
                envelope(
                    JSONObject().put("id", id)
                        .put("title", "")
                        .put("artists", JSONArray())
                        .put("createdAt", at)
                        .put("updatedAt", at),
                    at,
                ).put("deleted", true)
            }))
            .put("sources", JSONArray(
                sources.map {
                    envelope(sourceJson(it), it.updatedAt)
                } + mergeTombstones.map { (id, at) ->
                    envelope(
                        JSONObject()
                            .put("id", "local-list:$id")
                            .put("recordingId", id)
                            .put("kind", "local_file")
                            .put("locator", "local-list:$id")
                            .put("availability", "unknown")
                            .put("createdAt", at)
                            .put("updatedAt", at),
                        at,
                    ).put("deleted", true)
                } + localListSources.map { row ->
                    envelope(
                        JSONObject()
                            .put("id", "local-list:${row.recordingId}")
                            .put("recordingId", row.recordingId)
                            .put("kind", "local_file")
                            .put(
                                "locator",
                                "local-list:${row.recordingId}")
                            .put("availability", "unknown")
                            .put("createdAt", row.createdAt)
                            .put("updatedAt", row.updatedAt),
                        row.updatedAt,
                    )
                },
            ))
            .put("downloadRecords", JSONArray(
                downloadRecords.map { (row, recordId) ->
                    JSONObject()
                        .put("id", recordId)
                        .put("title", row.title)
                        .put("artists", runCatching {
                            JSONArray(row.artistsJson)
                        }.getOrDefault(JSONArray()))
                        .put("status", row.status)
                        .put("target", row.target)
                        .put("createdAt", row.createdAt)
                        .put("updatedAt", row.updatedAt)
                        .also { json ->
                            row.album?.let { json.put("album", it) }
                            row.coverUrl?.let {
                                json.put("coverUrl", it)
                            }
                            row.recordingId?.let {
                                json.put("recordingId", it)
                            }
                            row.requestedQuality?.let {
                                json.put("requestedQuality", it)
                            }
                            row.actualQuality?.let {
                                json.put("actualQuality", it)
                            }
                        }
                },
            ))
            .put(
                "downloadRecordTombstones",
                JSONArray(tombstones.toList()),
            )
            .put("playlists", JSONArray(playlists.map { row ->
                val entity = JSONObject()
                    .put("id", row.id).put("name", row.name)
                    .put("ownerId", row.ownerId)
                    .put("recordingIds", JSONArray(
                        items[row.id].orEmpty()
                            .sortedBy { it.position }.map { it.recordingId }))
                    .put("createdAt", row.createdAt).put("updatedAt", row.updatedAt)
                envelope(entity, row.updatedAt)
            }))
            .put("favorites", JSONArray(
                favorites.map {
                    // 待复活收藏以当前时刻上行，强制
                    // 服务器墓碑行向本地现存收藏对齐
                    val updatedAt = if (it.recordingId in reviveIds) {
                        Instant.now().toString()
                    } else {
                        it.createdAt
                    }
                    envelope(
                        JSONObject()
                            .put("recordingId", it.recordingId)
                            .put("createdAt", it.createdAt),
                        updatedAt,
                    )
                } + favoriteTombstones.map { (id, deletedAt) ->
                    envelope(
                        JSONObject().put("recordingId", id)
                            .put("createdAt", deletedAt),
                        deletedAt,
                    ).put("deleted", true)
                },
            ))
            .put("history", JSONArray(history.map {
                val entity = JSONObject()
                    .put("id", it.id).put("recordingId", it.recordingId)
                    .put("playedAt", it.playedAt)
                it.positionMs?.let { pos -> entity.put("positionMs", pos) }
                envelope(entity, it.playedAt)
            }))
            .also { if (cursor != null) it.put("cursor", cursor) }
    }

    private fun envelope(entity: JSONObject, updatedAt: String): JSONObject =
        JSONObject()
            .put("entity", entity)
            // version = updatedAt 毫秒（见类注释）
            .put("version", epochMs(updatedAt))
            .put("updatedAt", updatedAt)

    private fun recordingJson(row: RecordingRow): JSONObject {
        val artists = runCatching { JSONArray(row.artistsJson) }
            .getOrDefault(JSONArray())
        val json = JSONObject()
            .put("id", row.id).put("title", row.title).put("artists", artists)
            .put("createdAt", row.createdAt).put("updatedAt", row.updatedAt)
        row.album?.let { json.put("album", it) }
        row.durationMs?.let { json.put("durationMs", it) }
        row.isrc?.let { json.put("isrc", it) }
        row.fingerprint?.let { json.put("fingerprint", it) }
        row.coverUrl?.let { json.put("coverUrl", it) }
        row.lyricId?.let { json.put("lyricId", it) }
        return json
    }

    private fun sourceJson(row: SourceRow): JSONObject {
        val json = JSONObject()
            .put("id", row.id).put("recordingId", row.recordingId)
            .put("kind", row.kind).put("locator", row.locator)
            .put("availability", row.availability)
            .put("createdAt", row.createdAt).put("updatedAt", row.updatedAt)
        row.pluginId?.let { json.put("pluginId", it) }
        row.quality?.let { json.put("quality", it) }
        row.format?.let { json.put("format", it) }
        row.sizeBytes?.let { json.put("sizeBytes", it) }
        return json
    }

    private fun countEnvelopes(push: JSONObject): Int =
        listOf(
            "recordings", "sources", "playlists", "favorites",
            "history", "downloadRecords",
        ).sumOf { push.optJSONArray(it)?.length() ?: 0 }

    // ---------- merge：下行 envelope -> Room ----------

    private data class MergeStats(
        val applied: Int, val skipped: Int, val pendingMatches: Int,
    )

    private suspend fun mergePull(response: JSONObject): MergeStats {
        var applied = 0
        var skipped = 0
        // 顺序：recordings 先落，其余实体的引用才可校验
        forEachEnvelope(response, "recordings") { entity, updatedAt, deleted ->
            val id = entity.optString("id")
            if (id.isBlank()) { skipped++; return@forEachEnvelope }
            if (deleted) {
                // fix266子项8 本地为准：下行墓碑不删
                // 本地已收藏歌曲（FK 级联会连带删收藏）
                val favorited = database.favorites().listAll()
                    .any { it.recordingId == id }
                if (!favorited) {
                    database.recordings().deleteById(id)
                    applied++
                }
                return@forEachEnvelope
            }
            val local = database.recordings().byId(id)
            if (local != null && !isNewer(updatedAt, local.updatedAt)) {
                return@forEachEnvelope // LWW：本地更新，保留
            }
            database.recordings().upsert(
                RecordingRow(
                    id = id,
                    title = entity.optString("title"),
                    artistsJson = entity.optJSONArray("artists")?.toString() ?: "[]",
                    album = entity.optStringOrNull("album"),
                    durationMs = entity.optLongOrNull("durationMs"),
                    isrc = entity.optStringOrNull("isrc"),
                    fingerprint = entity.optStringOrNull("fingerprint"),
                    coverUrl = entity.optStringOrNull("coverUrl"),
                    lyricId = entity.optStringOrNull("lyricId"),
                    createdAt = entity.optString("createdAt", updatedAt),
                    updatedAt = updatedAt,
                ),
            )
            applied++
        }
        forEachEnvelope(response, "sources") { entity, updatedAt, deleted ->
            val id = entity.optString("id")
            if (id.isBlank()) { skipped++; return@forEachEnvelope }
            if (deleted) {
                database.sources().deleteById(id); applied++
                return@forEachEnvelope
            }
            // fix246 本地清单标记只作清单核对，不建本地来源
            // （文件不在本机，建了会成幽灵本地歌曲）
            if (entity.optString("kind") == "local_file") {
                return@forEachEnvelope
            }
            val recordingId = entity.optString("recordingId")
            if (database.recordings().byId(recordingId) == null) {
                skipped++; return@forEachEnvelope // 未知引用
            }
            val local = database.sources().byId(id)
            if (local != null && !isNewer(updatedAt, local.updatedAt)) {
                return@forEachEnvelope
            }
            // (kind, locator) 唯一索引：异 id 同定位视为已存在，跳过计数
            val kind = entity.optString("kind", "online")
            val locator = entity.optString("locator")
            val clash = database.sources().byKindLocator(kind, locator)
            if (clash != null && clash.id != id) { skipped++; return@forEachEnvelope }
            database.sources().upsert(
                SourceRow(
                    id = id, recordingId = recordingId, kind = kind,
                    locator = locator,
                    pluginId = entity.optStringOrNull("pluginId"),
                    quality = entity.optStringOrNull("quality"),
                    format = entity.optStringOrNull("format"),
                    sizeBytes = entity.optLongOrNull("sizeBytes"),
                    availability = entity.optString("availability", "unknown"),
                    rawJson = local?.rawJson, // 本地扩展列不被下行冲掉
                    createdAt = entity.optString("createdAt", updatedAt),
                    updatedAt = updatedAt,
                ),
            )
            applied++
        }
        forEachEnvelope(response, "playlists") { entity, updatedAt, deleted ->
            val id = entity.optString("id")
            if (id.isBlank()) { skipped++; return@forEachEnvelope }
            if (deleted) {
                database.playlists().deleteById(id); applied++
                return@forEachEnvelope
            }
            val local = database.playlists().byId(id)
            if (local == null || isNewer(updatedAt, local.updatedAt)) {
                database.playlists().upsert(
                    PlaylistRow(
                        id = id,
                        name = entity.optString("name"),
                        ownerId = entity.optString("ownerId", "local"),
                        createdAt = entity.optString("createdAt", updatedAt),
                        updatedAt = updatedAt,
                    ),
                )
            }
            // 成员并集：已有保留，远端新成员按序追加，未知 recording 跳过计数
            val existing = database.playlists().itemsOf(id)
            val known = existing.map { it.recordingId }.toMutableSet()
            var nextPosition = (existing.maxOfOrNull { it.position } ?: -1) + 1
            val remoteIds = entity.optJSONArray("recordingIds")
            if (remoteIds != null) {
                for (i in 0 until remoteIds.length()) {
                    val recordingId = remoteIds.optString(i)
                    if (recordingId.isBlank() || recordingId in known) continue
                    if (database.recordings().byId(recordingId) == null) {
                        skipped++; continue
                    }
                    database.playlists().upsertItem(
                        PlaylistItemRow(
                            playlistId = id, recordingId = recordingId,
                            position = nextPosition++, addedAt = updatedAt,
                        ),
                    )
                    known += recordingId
                }
            }
            applied++
        }
        // fix253 收藏全量下行合并 + 小修墓碑时间比较：
        // 删除前残留信封不复活，删除后重新收藏（远端更新
        // 时刻新于墓碑）允许复活并清墓碑；旧删除信封不
        // 删删除后重新收藏的本地行
        val favoriteTombstones =
            loadTombstoneMap(KEY_FAVORITE_TOMBSTONES)
        val localFavorites = database.favorites().listAll()
            .associateBy { it.recordingId }.toMutableMap()
        forEachEnvelope(response, "favorites") { entity, updatedAt, deleted ->
            val recordingId = entity.optString("recordingId")
            if (recordingId.isBlank()) { skipped++; return@forEachEnvelope }
            if (deleted) {
                val local = localFavorites[recordingId]
                if (FavoriteSyncLogic.remoteDeletionKeepsLocal(
                        local != null)) {
                    // fix266子项8 本地为准下行不删本地
                    // 收藏：保留并记待复活，下批上行
                    // 强制服务器对齐；清本地墓碑防自拦
                    if (FavoriteSyncLogic.isAfter(
                            updatedAt, local!!.createdAt)) {
                        val revive = loadIdSet(KEY_FAVORITE_REVIVE)
                        revive += recordingId
                        saveIdSet(KEY_FAVORITE_REVIVE, revive)
                    }
                    favoriteTombstones.remove(recordingId)
                    return@forEachEnvelope
                }
                val knownDeletedAt = favoriteTombstones[recordingId]
                if (knownDeletedAt == null ||
                    FavoriteSyncLogic.isAfter(updatedAt, knownDeletedAt)) {
                    favoriteTombstones[recordingId] = updatedAt
                }
                applied++
                return@forEachEnvelope
            }
            if (!FavoriteSyncLogic.shouldApplyRemote(
                    recordingId, favoriteTombstones, updatedAt)) {
                return@forEachEnvelope
            }
            if (database.recordings().byId(recordingId) == null) {
                skipped++; return@forEachEnvelope
            }
            // 复活/更新时刻取信封 updatedAt 与实体 createdAt
            // 较新者（服务器重新收藏只更新 updated_at，
            // created_at 仍是最初收藏时刻）
            val entityCreatedAt = entity.optString(
                "createdAt", Instant.now().toString())
            val effectiveCreatedAt =
                if (FavoriteSyncLogic.isAfter(updatedAt, entityCreatedAt)) {
                    updatedAt
                } else {
                    entityCreatedAt
                }
            val local = localFavorites[recordingId]
            if (local == null) {
                val row = FavoriteRow(
                    recordingId = recordingId,
                    createdAt = effectiveCreatedAt,
                )
                database.favorites().add(row)
                localFavorites[recordingId] = row
                applied++
            } else if (entityCreatedAt != local.createdAt &&
                FavoriteSyncLogic.isAfter(
                    effectiveCreatedAt, local.createdAt)) {
                // fix266子项8 待复活上行回显（createdAt
                // 与本地相同、updatedAt 为复活时刻）不
                // 刷本地收藏时刻，防收藏列表乱序
                // 远端重新收藏更新本地时刻，防旧删除信封
                // 之后再把复活的收藏删掉
                database.favorites().remove("local", recordingId)
                val row = local.copy(createdAt = effectiveCreatedAt)
                database.favorites().add(row)
                localFavorites[recordingId] = row
                applied++
            }
            // 已应用存活收藏即清墓碑（复活后不再拦）
            favoriteTombstones.remove(recordingId)
        }
        saveTombstoneMap(KEY_FAVORITE_TOMBSTONES, favoriteTombstones)
        forEachEnvelope(response, "history") { entity, updatedAt, deleted ->
            val id = entity.optString("id")
            if (id.isBlank()) { skipped++; return@forEachEnvelope }
            if (deleted) {
                database.playHistory().deleteById(id); applied++
                return@forEachEnvelope
            }
            val recordingId = entity.optString("recordingId")
            if (database.recordings().byId(recordingId) == null) {
                skipped++; return@forEachEnvelope
            }
            if (database.playHistory().byId(id) != null) return@forEachEnvelope
            database.playHistory().upsert(
                PlayHistoryRow(
                    id = id, recordingId = recordingId,
                    playedAt = entity.optString("playedAt", updatedAt),
                    positionMs = entity.optLongOrNull("positionMs"),
                ),
            )
            applied++
        }
        // fix246 下载记录下行：只作记录展示，绝不触发下载；
        // 本机已有同 id 记录（自己上报回显）跳过，他机记录
        // 以 sync: 前缀落行并明示文件未下载到本机
        val recordsArr = response.optJSONArray("downloadRecords")
        val recordTombstones = loadIdSet(KEY_DOWNLOAD_TOMBSTONES)
        val localDownloadIds = database.downloadTasks()
            .listAll().map { it.id }.toSet()
        if (recordsArr != null) {
            for (i in 0 until recordsArr.length()) {
                val entity = recordsArr.optJSONObject(i) ?: continue
                val remoteId = entity.optString("id")
                val title = entity.optString("title")
                // fix266复核 空标题下载记录照常落镜像行
                // （显示层兜底未命名），跳过会成修复死循环
                if (remoteId.isBlank()) continue
                // 墓碑/增殖残留不复活：已清理记录与 sync: 前缀
                // 远端 id 一律跳过
                if (remoteId in recordTombstones ||
                    remoteId.startsWith("sync:")) continue
                // fix266子项8 本机自有/NAS镜像回显不另
                // 落 sync: 行（本地计数不被撑大）
                if (DownloadSyncLogic.pullShouldSkip(
                        remoteId, localDownloadIds)) {
                    continue
                }
                val syncId = "sync:$remoteId"
                val existing = database.downloadTasks().byId(syncId)
                val updatedAt = entity.optString("updatedAt")
                if (existing != null &&
                    !isNewer(updatedAt, existing.updatedAt)) continue
                val remoteStatus = entity.optString("status", "done")
                database.downloadTasks().upsert(
                    DownloadTaskRow(
                        id = syncId,
                        status = if (remoteStatus == "done")
                            "done" else "failed",
                        target = entity.optString("target", "device"),
                        title = title,
                        artistsJson = entity.optJSONArray("artists")
                            ?.toString() ?: "[]",
                        album = entity.optStringOrNull("album"),
                        coverUrl = entity.optStringOrNull("coverUrl"),
                        url = "",
                        progress = if (remoteStatus == "done")
                            1f else 0f,
                        recordingId =
                            entity.optStringOrNull("recordingId"),
                        error = "仅同步记录，文件未下载到本机",
                        createdAt = entity.optString(
                            "createdAt", updatedAt),
                        updatedAt = updatedAt.ifBlank {
                            Instant.now().toString()
                        },
                        requestedQuality =
                            entity.optStringOrNull("requestedQuality"),
                        actualQuality =
                            entity.optStringOrNull("actualQuality"),
                    ),
                )
                applied++
            }
        }
        // 刷新已知记录快照：下次同步缺失即判清理生成墓碑
        val rowsAfter = database.downloadTasks().listAll()
        saveIdSet(
            KEY_DOWNLOAD_KNOWN,
            rowsAfter.filter { it.status != "deleted" }
                .mapNotNull {
                    DownloadSyncLogic.knownRecordId(
                        it.id, it.target)
                }.toSet(),
        )
        // fix253 刷新收藏已知快照：下次同步缺失即判
        // 本机取消收藏生成墓碑
        saveIdSet(
            KEY_FAVORITE_KNOWN,
            database.favorites().listAll()
                .map { it.recordingId }.toSet(),
        )
        return MergeStats(
            applied = applied, skipped = skipped,
            pendingMatches = response.optInt("pendingMatches", 0),
        )
    }

    private inline fun forEachEnvelope(
        response: JSONObject,
        key: String,
        block: (entity: JSONObject, updatedAt: String, deleted: Boolean) -> Unit,
    ) {
        val arr = response.optJSONArray(key) ?: return
        for (i in 0 until arr.length()) {
            val envelope = arr.optJSONObject(i) ?: continue
            val entity = envelope.optJSONObject("entity") ?: continue
            val updatedAt = envelope.optString("updatedAt")
                .ifBlank { entity.optString("updatedAt") }
            block(entity, updatedAt, envelope.optBoolean("deleted", false))
        }
    }

    private fun epochMs(iso: String): Long =
        runCatching { Instant.parse(iso).toEpochMilli() }.getOrDefault(0L)

    /** LWW 比较：能解析为 Instant 时按时间，否则按 ISO 字符串序。 */
    private fun isNewer(remote: String, local: String): Boolean {
        val r = runCatching { Instant.parse(remote) }.getOrNull()
        val l = runCatching { Instant.parse(local) }.getOrNull()
        return if (r != null && l != null) r.isAfter(l) else remote > local
    }
}

private fun JSONObject.optStringOrNull(key: String): String? =
    if (has(key) && !isNull(key)) optString(key).takeIf { it.isNotBlank() } else null

private fun JSONObject.optLongOrNull(key: String): Long? =
    if (has(key) && !isNull(key)) optLong(key) else null
