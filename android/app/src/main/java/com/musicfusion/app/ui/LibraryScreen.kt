package com.musicfusion.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Switch
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.FilterChip
import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.musicfusion.app.R
import com.musicfusion.app.data.db.DownloadTaskRow
import com.musicfusion.app.data.db.PlaylistRow
import com.musicfusion.app.data.db.RecordingRow
import com.musicfusion.app.sync.NasConnectionState
import com.musicfusion.app.data.MergedTrackUi
import com.musicfusion.app.sync.JellyfinBrowseState
import com.musicfusion.app.sync.JellyfinCategory
import com.musicfusion.app.sync.JellyfinConfig
import com.musicfusion.app.sync.JellyfinItem
import com.musicfusion.app.ui.theme.LocalMusicFusionTokens
import kotlinx.coroutines.launch

/**
 * 我的页（原「曲库」，fix36 按原型）：顶部选项卡
 * 歌单/收藏/本地/NAS/下载五项固定一行（fix44，带数量角标，
 * 下载=进行中任务数完成清零，NAS 未连接角标 0），
 * 可左右滑、每页独立滚动与空态；NAS 三态提示卡移页面最下面
 * （每页内容末尾），选项卡紧跟标题（搜索栏 fix37 统一页眉时加入）。
 * 数据由 AppContainer 的 Room Flow 提供，AppNav 收集后传入。
 */
data class LibraryUiState(
    val nasState: NasConnectionState = NasConnectionState.UNCONFIGURED,
    val serverLabel: String? = null,
    val localTracks: List<RecordingRow> = emptyList(),
    /** NAS 曲库（nas_file 来源，与搜索 NAS曲库范围同源，fix44）。 */
    val nasTracks: List<RecordingRow> = emptyList(),
    val playlists: List<PlaylistRow> = emptyList(),
    /** 歌单曲目数（playlistId → 首数，PlaylistDao.observeCounts）。 */
    val playlistCounts: Map<String, Int> = emptyMap(),
    val favorites: List<RecordingRow> = emptyList(),
    /** fix170 收藏每首来源印戳（recordingId -> 具体插件子分类/本地/NAS）。 */
    val favoriteSourceLabels: Map<String, String> = emptyMap(),
    /** fix176 本地/NAS 每首来源子分类标注（疑似重复按来源区分）。 */
    val trackSourceLabels: Map<String, String> = emptyMap(),
    val downloads: List<DownloadTaskRow> = emptyList(),
    /** fix76 Jellyfin/Navidrome 只读浏览（null 未连接）。 */
    val jellyfinConfig: JellyfinConfig? = null,
    val jellyfinBrowse: JellyfinBrowseState = JellyfinBrowseState(),
    /** 操作反馈（新建/删除歌单、取消收藏、下载重试/移除、扫描结果）。 */
    val message: String? = null,
    /** fix243 NAS 同步统计：上次同步时间（null 未同步）。 */
    val lastSyncAt: String? = null,
    /** fix245 服务器计数（null 未拉到，不造假）。 */
    val serverCounts:
        com.musicfusion.app.sync.ServerSyncCounts? = null,
    /** fix266子项8 待确认匹配列表（NAS 卡查看/处理）。 */
    val matchQueueItems:
        List<com.musicfusion.app.sync.SyncMatchQueueItem> =
        emptyList(),
    /** fix266子项8定版 不一致修复报告（逐条明细）。 */
    val repairReport:
        com.musicfusion.app.sync.SyncRepairReport? = null,
)

/** 我的页选项卡（顺序与原型一致，继续听卡直达对应项）。 */
enum class LibraryTab(val label: String) {
    PLAYLISTS("歌单"), FAVORITES("收藏"), LOCAL("本地"), NAS("NAS"), DOWNLOADS("下载"),
}

@Composable
fun LibraryScreen(
    state: LibraryUiState,
    /** NAS 状态/提示卡点按：跳设置账号登录配置位置并高亮。 */
    onNasStatusClick: () -> Unit,
    /** fix153 标题前返回设置图标。 */
    onBackToSettings: () -> Unit = {},
    onPlayLocal: (RecordingRow) -> Unit,
    onOpenPlaylist: (PlaylistRow) -> Unit,
    onRetryDownload: (DownloadTaskRow) -> Unit,
    onRemoveDownload: (DownloadTaskRow) -> Unit,
    /** fix290 更多下拉删除文件：真删本地/NAS文件（确认后）。 */
    onDeleteDownloadFile: (DownloadTaskRow) -> Unit = {},
    onScanLocal: () -> Unit = {},
    /** fix213 进本地选项卡自动扫描默认下载目录刷新列表。 */
    onLocalTabShown: () -> Unit = {},
    onCreatePlaylist: (String) -> Unit = {},
    onDeletePlaylist: (PlaylistRow) -> Unit = {},
    /** fix192 歌单卡编辑改名。 */
    onRenamePlaylist: (PlaylistRow, String) -> Unit = { _, _ -> },
    /** fix120 收藏行直接下载（在线来源取链存本机/NAS）。 */
    onDownloadTrack: (RecordingRow) -> Unit = {},
    onAddFavoriteToPlaylist: (RecordingRow) -> Unit = {},
    onEnqueueRecording: (RecordingRow) -> Unit = {},
    onFavoriteRecording: (RecordingRow) -> Unit = {},
    /** fix163 收藏/本地/NAS 更多下拉 MV/K歌/演奏。 */
    /** fix170 更多下拉删除自有文件（本地/NAS，二次确认后回调）。 */
    onDeleteLocalTrack: (RecordingRow) -> Unit = {},
    onDeleteNasTrack: (RecordingRow) -> Unit = {},
    onPlayMvRecording: (RecordingRow) -> Unit = {},
    onKaraokeRecording: (RecordingRow) -> Unit = {},
    onPerformRecording: (RecordingRow) -> Unit = {},
    /** NAS 选项卡显示时回调（fix45 拉服务端曲库刷新镜像）。 */
    onNasTabShown: () -> Unit = {},
    onJellyfinCategory: (JellyfinCategory) -> Unit = {},
    onJellyfinOpen: (JellyfinItem) -> Unit = {},
    onJellyfinCloseCollection: () -> Unit = {},
    onPlayJellyfin: (List<MergedTrackUi>, Int) -> Unit = { _, _ -> },
    /** fix243 歌单多选批量删除 / 收藏多选批量取消。 */
    onDeletePlaylists: (List<PlaylistRow>) -> Unit = {},
    onBatchUnfavorite: (List<RecordingRow>) -> Unit = {},
    /** fix243 本地进入自动扫描开关（默认关，手动扫描为主）。 */
    autoScanEnabled: Boolean = false,
    onAutoScanChange: (Boolean) -> Unit = {},
    /** fix243 NAS 立即同步（标题行同步图标/同步卡）。 */
    onSyncNow: () -> Unit = {},
    /** fix266子项8 待确认保留为不同歌曲（单条/全部）。 */
    onRejectMatchQueueItem: (String) -> Unit = {},
    onRejectMatchQueueItems: (List<String>) -> Unit =
        { ids -> ids.forEach(onRejectMatchQueueItem) },
    onRejectAllMatchQueue: () -> Unit = {},
    /**
     * fix266子项8定版 确认修复（参数=勾选去重的
     * 收藏 id）；fix268 逐条保留/移除：remove*
     * 为用户明示移除的条目（默认全保留按本地
     * 修复），不勾选移除绝不静默改本地/服务器。
     */
    onRepairSyncRecords: (
        dedupeIds: List<String>,
        removeLocalFavoriteIds: List<String>,
        removeLocalDownloadIds: List<String>,
        removeServerFavoriteIds: List<String>,
        removeServerDownloadIds: List<String>,
    ) -> Unit = { _, _, _, _, _ -> },
    /** fix243 下载全部暂停/继续/清理已完成记录。 */
    onPauseAllDownloads: () -> Unit = {},
    onResumeAllDownloads: () -> Unit = {},
    onClearCompletedDownloads: () -> Unit = {},
    /** fix248 单任务暂停/彻底删除已删除任务。 */
    onPauseDownload: (DownloadTaskRow) -> Unit = {},
    onPurgeDownload: (DownloadTaskRow) -> Unit = {},
    /** 继续听卡直达选项卡请求（nonce 变化时切到该页）。 */
    tabRequest: LibraryTab? = null,
    tabRequestNonce: Int = 0,
    /** fix271 合并卡印戳全局设置（默认合并显示）。 */
    mergedStampMode: com.musicfusion.app.settings
        .MergedStampMode =
        com.musicfusion.app.settings.MergedStampMode
            .MERGED,
) {
    // fix267 独立同步设置界面开关（标题行右上角图标）
    var syncSettingsOpen by remember { mutableStateOf(false) }
    // fix267复核 B3 修复弹窗触发+本体上提到顶层常驻：
    // 不随同步设置界面开关组合，自动弹「是否修复
    // 记录」在我的页任意页签都生效；口径同 fix266
    // （CONNECTED 门、同一差异签名只自动弹一次、
    // 已暂缓签名进程内持久化），同步界面内「修复
    // 记录」入口经 onRepairClick 仍可再开
    var showRepairDialog by remember { mutableStateOf(false) }
    var dismissedSignature by remember {
        mutableStateOf(
            SyncRepairDismissStore.dismissedSignature)
    }
    val repairReport = state.repairReport
    LaunchedEffect(
        repairReport?.signature, state.nasState) {
        if (state.nasState != NasConnectionState.CONNECTED) {
            showRepairDialog = false
        } else if (repairReport?.inconsistent == true &&
            repairReport.signature != dismissedSignature) {
            showRepairDialog = true
        }
    }
    var showCreatePlaylist by remember { mutableStateOf(false) }
    var pendingDeletePlaylist by remember { mutableStateOf<PlaylistRow?>(null) }
    var pendingRenamePlaylist by remember { mutableStateOf<PlaylistRow?>(null) }
    var pendingDeleteDownload by remember { mutableStateOf<DownloadTaskRow?>(null) }
    // fix243 多选模式（歌单/收藏各自独立，退出清空勾选）
    var playlistMultiSelect by remember { mutableStateOf(false) }
    var selectedPlaylistIds by remember {
        mutableStateOf<Set<String>>(emptySet())
    }
    var pendingBatchDeletePlaylists by remember {
        mutableStateOf(false)
    }
    var favoriteMultiSelect by remember { mutableStateOf(false) }
    var selectedFavoriteIds by remember {
        mutableStateOf<Set<String>>(emptySet())
    }
    var pendingBatchUnfavorite by remember { mutableStateOf(false) }
    var pendingClearCompleted by remember { mutableStateOf(false) }
    // fix170 待删自有文件（曲目 + 位置说明，二次确认）
    var pendingDeleteTrack by remember {
        mutableStateOf<Pair<RecordingRow, String>?>(null)
    }
    val tokens = LocalMusicFusionTokens.current
    val pagerState = rememberPagerState(pageCount = { LibraryTab.entries.size })
    val scope = rememberCoroutineScope()
    LaunchedEffect(tabRequestNonce) {
        tabRequest?.let { pagerState.animateScrollToPage(it.ordinal) }
    }
    // 进 NAS 选项卡拉服务端曲库（fix45，本地镜像为空不显 0）
    LaunchedEffect(pagerState.currentPage) {
        if (LibraryTab.entries[pagerState.currentPage] == LibraryTab.NAS) {
            onNasTabShown()
        }
        // fix213 进本地页自动扫描下载目录，列表自动刷新
        if (LibraryTab.entries[pagerState.currentPage] == LibraryTab.LOCAL) {
            onLocalTabShown()
        }
    }
    val activeDownloads = state.downloads.count {
        it.status in setOf("pending", "downloading", "tagging")
    }
    val badges = listOf(
        state.playlists.size, state.favorites.size,
        state.localTracks.size,
        // NAS 未配置/断开角标 0（fix44 原型），已连接显曲库总数
        if (state.nasState == NasConnectionState.CONNECTED)
            state.nasTracks.size else 0,
        activeDownloads,
    )
    // 页眉搜曲库（fix37，fix44 纳入 NAS）：歌单/收藏/本地/NAS/下载同时过滤，
    // 角标保持总量；命中数在搜索框下明示
    var libraryQuery by remember { mutableStateOf("") }
    val query = libraryQuery.trim()
    fun matches(vararg fields: String?): Boolean =
        query.isEmpty() || fields.any {
            it?.contains(query, ignoreCase = true) == true
        }
    val visiblePlaylists = state.playlists.filter { matches(it.name) }
    val visibleFavorites = state.favorites.filter {
        matches(it.title, it.artistsJson, it.album)
    }
    val visibleLocal = state.localTracks.filter {
        matches(it.title, it.artistsJson, it.album)
    }
    val visibleNas = state.nasTracks.filter {
        matches(it.title, it.artistsJson, it.album)
    }
    val visibleDownloads = state.downloads.filter { matches(it.title) }
    // fix170 已存重复检测标识：归一标题+歌手相同（时长差<=4s
    // 或缺时长）多于一首标疑似重复，不自动删用户文件
    fun duplicateIds(rows: List<RecordingRow>): Set<String> {
        fun norm(v: String) = v.lowercase()
            .replace(Regex("[\\s\\p{Punct}]+"), "")
        // fix176 不同来源子分类是备选资源不标疑似重复；
        // 同来源/双方无标注才同组
        val groups = rows.groupBy { norm(it.title) + "|" +
            norm(it.artistsJson) + "|" +
            norm(state.trackSourceLabels[it.id].orEmpty()) }
        return groups.values.filter { group ->
            group.size > 1 && group.any { a -> group.any { b ->
                a.id != b.id && (a.durationMs == null ||
                    b.durationMs == null ||
                    kotlin.math.abs(a.durationMs - b.durationMs) <= 4_000)
            } }
        }.flatten().map { it.id }.toSet()
    }
    val localDuplicateIds = duplicateIds(state.localTracks)
    val nasDuplicateIds = duplicateIds(state.nasTracks)
    // fix267复核 B3 弹窗本体顶层常驻（不在
    // syncSettingsOpen/NasHintCard 内组合）
    if (showRepairDialog && repairReport != null &&
        state.nasState == NasConnectionState.CONNECTED) {
        SyncRepairDialog(
            report = repairReport,
            onDismiss = {
                dismissedSignature =
                    repairReport.signature
                SyncRepairDismissStore
                    .dismissedSignature =
                    repairReport.signature
                showRepairDialog = false
            },
            onConfirm = { choice ->
                dismissedSignature =
                    repairReport.signature
                SyncRepairDismissStore
                    .dismissedSignature =
                    repairReport.signature
                showRepairDialog = false
                onRepairSyncRecords(
                    choice.dedupeIds,
                    choice.removeLocalFavoriteIds,
                    choice.removeLocalDownloadIds,
                    choice.removeServerFavoriteIds,
                    choice.removeServerDownloadIds)
            },
        )
    }
    Column(
        modifier = Modifier.fillMaxSize().padding(start = tokens.screenPadding, top = tokens.screenPadding, end = tokens.screenPadding),
        verticalArrangement = Arrangement.spacedBy(tokens.itemSpacing),
    ) {
        // fix260 页眉固定不滚，搜索栏/页签与内容整页滚
        PageHeader(
            nasState = state.nasState,
            onNasStatusClick = onNasStatusClick,
            title = "我的音乐我做主",
            leading = {
                IconButton(
                    onClick = onBackToSettings,
                    modifier = Modifier.size(48.dp),
                ) {
                    Icon(
                        painter = androidx.compose.ui.res
                            .painterResource(R.drawable.ic_player_back),
                        contentDescription = "返回",
                        tint = tokens.primary,
                        modifier = Modifier.size(24.dp),
                    )
                }
            },
            includeSearch = false,
            // fix267 右上角标题同行同步图标按钮：
            // 开独立同步设置界面（对比表/待确认/
            // 修复入口收进此界面）
            trailing = {
                IconButton(
                    onClick = {
                        syncSettingsOpen =
                            !syncSettingsOpen
                    },
                    modifier = Modifier.size(48.dp),
                ) {
                    Icon(
                        painter = androidx.compose.ui.res
                            .painterResource(
                                R.drawable
                                    .ic_library_sync),
                        contentDescription = "同步设置",
                        tint = if (syncSettingsOpen)
                            tokens.primary
                        else tokens.onSurfaceMuted,
                        modifier = Modifier.size(24.dp),
                    )
                }
            },
        )
        if (syncSettingsOpen) {
            // fix267 独立同步设置界面：各页签本机/
            // 服务器同步结果（对比表）+待确认+修复
            // 记录+立即同步+配置关联跳转，全收此界面；
            // 原各页签底部 NAS 卡不再重复出现
            Column(
                modifier = Modifier.weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement =
                    Arrangement.spacedBy(
                        tokens.itemSpacing),
            ) {
                // fix268 同步设置标题左侧返回去掉：
                // 点页眉同步图标返回（同图标开关）
                Row(
                    verticalAlignment =
                        Alignment.CenterVertically,
                ) {
                    Text(
                        "同步设置",
                        fontSize = tokens.sectionTitleSize,
                        fontWeight = FontWeight.Bold,
                        color = tokens.onBackground,
                    )
                }
                NasHintCard(
                    state = state,
                    onNasStatusClick = onNasStatusClick,
                    onSyncNow = onSyncNow,
                    onRejectMatchQueueItem =
                        onRejectMatchQueueItem,
                    onRejectMatchQueueItems =
                        onRejectMatchQueueItems,
                    onRejectAllMatchQueue =
                        onRejectAllMatchQueue,
                    onRepairClick = {
                        showRepairDialog = true
                    },
                )
                Text(
                    "账号登录与服务器配置在「设置 › " +
                        "账号登录」；下载目录与下载设置" +
                        "在「设置 › 下载存储」。",
                    fontSize = tokens.captionSize,
                    color = tokens.onSurfaceMuted,
                )
                TextButton(onClick = onNasStatusClick) {
                    Text("去账号登录配置 NAS 服务器 ›")
                }
            }
        } else HorizontalPager(
            state = pagerState,
            modifier = Modifier.weight(1f).fillMaxWidth(),
        ) { page ->
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = tokens.screenPadding),
                verticalArrangement =
                    Arrangement.spacedBy(tokens.sectionSpacing),
            ) {
                item(key = "library-search") {
                    Column {
                PageSearchBar(
                    searchPlaceholder = "搜索歌单、收藏、本地、NAS",
                    searchValue = libraryQuery,
                    onSearchValueChange = { libraryQuery = it },
                    searchActionLabel = "搜曲库",
                )
                if (query.isNotEmpty()) {
                    Text(
                        "共 ${visiblePlaylists.size + visibleFavorites.size +
                            visibleLocal.size + visibleNas.size +
                            visibleDownloads.size} 条" +
                            "（歌单 ${visiblePlaylists.size} · 收藏 " +
                            "${visibleFavorites.size} · 本地歌曲 " +
                            "${visibleLocal.size} · NAS ${visibleNas.size} · " +
                            "下载 ${visibleDownloads.size}）",
                        fontSize = tokens.captionSize, color = tokens.onSurfaceMuted,
                    )
                }
                TransientNotice(state.message)
                // fix271 五页签改圆角胶囊（与 MV 页共用
                // RoundedCapsuleTabs）；统计数仍放名称
                // 下方一行两行排，下载进行中计数高亮
                // 口径不变（只数进行中、完成清零）
                RoundedCapsuleTabs(
                    labels = LibraryTab.entries.map { it.label },
                    selectedIndex = pagerState.currentPage,
                    onSelect = { index ->
                        scope.launch {
                            pagerState.animateScrollToPage(index)
                        }
                    },
                    subLabels = badges.map { "$it" },
                    subLabelHighlighted =
                        LibraryTab.entries.mapIndexed {
                                index, tab ->
                            tab == LibraryTab.DOWNLOADS &&
                                badges[index] > 0
                        },
                )
                    }
                }
                when (LibraryTab.entries[page]) {
                    LibraryTab.PLAYLISTS -> {
                        item {
                            // fix243 标题行图标化：新建+多选删除
                            // 图标与「我的歌单」同一行
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement =
                                    Arrangement.SpaceBetween,
                                verticalAlignment =
                                    Alignment.CenterVertically,
                            ) {
                                SectionTitle("我的歌单")
                                Row {
                                    IconButton(onClick = {
                                        showCreatePlaylist = true
                                    }) {
                                        Icon(
                                            painter = androidx.compose
                                                .ui.res.painterResource(
                                                    R.drawable
                                                        .ic_library_add),
                                            contentDescription = "新建歌单",
                                            tint = tokens.primary,
                                            modifier = Modifier.size(24.dp),
                                        )
                                    }
                                    IconButton(onClick = {
                                        playlistMultiSelect =
                                            !playlistMultiSelect
                                        if (!playlistMultiSelect)
                                            selectedPlaylistIds =
                                                emptySet()
                                    }) {
                                        Icon(
                                            painter = androidx.compose
                                                .ui.res.painterResource(
                                                    R.drawable
                                                        .ic_library_multiselect),
                                            contentDescription =
                                                "多选删除歌单",
                                            tint = if (
                                                playlistMultiSelect)
                                                tokens.primary
                                            else tokens.onSurfaceMuted,
                                            modifier = Modifier.size(24.dp),
                                        )
                                    }
                                }
                            }
                            if (playlistMultiSelect) {
                                Row(
                                    verticalAlignment =
                                        Alignment.CenterVertically,
                                ) {
                                    Text(
                                        "已选 ${selectedPlaylistIds.size} 个歌单",
                                        fontSize = tokens.captionSize,
                                        color = tokens.onSurfaceMuted,
                                        modifier = Modifier.weight(1f),
                                    )
                                    TextButton(
                                        enabled =
                                            selectedPlaylistIds
                                                .isNotEmpty(),
                                        onClick = {
                                            pendingBatchDeletePlaylists =
                                                true
                                        },
                                    ) { Text("删除所选") }
                                    TextButton(onClick = {
                                        playlistMultiSelect = false
                                        selectedPlaylistIds = emptySet()
                                    }) { Text("取消") }
                                }
                            }
                        }
                        if (visiblePlaylists.isEmpty()) {
                            item {
                                EmptyHint(
                                    "暂无歌单：点「新建歌单」创建后，" +
                                        "可从本地曲库添加曲目",
                                )
                            }
                        }
                        items(visiblePlaylists, key = { it.id }) { playlist ->
                            PlaylistCard(
                                playlist = playlist,
                                count = state.playlistCounts[playlist.id] ?: 0,
                                onOpen = { onOpenPlaylist(playlist) },
                                onDelete = {
                                    pendingDeletePlaylist = playlist
                                },
                                onRename = {
                                    pendingRenamePlaylist = playlist
                                },
                                selectionMode = playlistMultiSelect,
                                selected = playlist.id in
                                    selectedPlaylistIds,
                                onToggleSelect = {
                                    selectedPlaylistIds =
                                        if (playlist.id in
                                            selectedPlaylistIds)
                                            selectedPlaylistIds -
                                                playlist.id
                                        else selectedPlaylistIds +
                                            playlist.id
                                },
                            )
                        }
                    }
                    LibraryTab.FAVORITES -> {
                        item {
                            // fix243 收藏标题行多选批量取消
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement =
                                    Arrangement.SpaceBetween,
                                verticalAlignment =
                                    Alignment.CenterVertically,
                            ) {
                                SectionTitle("我的收藏")
                                IconButton(onClick = {
                                    favoriteMultiSelect =
                                        !favoriteMultiSelect
                                    if (!favoriteMultiSelect)
                                        selectedFavoriteIds = emptySet()
                                }) {
                                    Icon(
                                        painter = androidx.compose.ui.res
                                            .painterResource(
                                                R.drawable
                                                    .ic_library_multiselect),
                                        contentDescription =
                                            "多选取消收藏",
                                        tint = if (favoriteMultiSelect)
                                            tokens.primary
                                        else tokens.onSurfaceMuted,
                                        modifier = Modifier.size(24.dp),
                                    )
                                }
                            }
                            if (favoriteMultiSelect) {
                                Row(
                                    verticalAlignment =
                                        Alignment.CenterVertically,
                                ) {
                                    Text(
                                        "已选 ${selectedFavoriteIds.size} 首",
                                        fontSize = tokens.captionSize,
                                        color = tokens.onSurfaceMuted,
                                        modifier = Modifier.weight(1f),
                                    )
                                    TextButton(
                                        enabled =
                                            selectedFavoriteIds
                                                .isNotEmpty(),
                                        onClick = {
                                            pendingBatchUnfavorite = true
                                        },
                                    ) { Text("取消收藏所选") }
                                    TextButton(onClick = {
                                        favoriteMultiSelect = false
                                        selectedFavoriteIds = emptySet()
                                    }) { Text("取消") }
                                }
                            }
                        }
                        if (visibleFavorites.isEmpty()) {
                            item {
                                EmptyHint("暂无收藏：在播放页点收藏后会出现在这里")
                            }
                        }
                        items(visibleFavorites, key = { "fav-" + it.id }) { track ->
                            // fix170 收藏卡无「取消收藏」文字：
                            // 实心爱心=已收藏，再点取消；补来源印戳
                            TrackRow(
                                track,
                                mergedStampMode = mergedStampMode,
                                stampLabel = state.favoriteSourceLabels[track.id]
                                    ?: "在线音乐",
                                isFavorite = true,
                                onPlay = { onPlayLocal(track) },
                                downloadLabel = "下载",
                                onDownload = { onDownloadTrack(track) },
                                addToPlaylistLabel = "加歌单",
                                onAddToPlaylist = {
                                    onAddFavoriteToPlaylist(track)
                                },
                                onEnqueue = { onEnqueueRecording(track) },
                                onFavorite = { onFavoriteRecording(track) },
                                onPlayMv = { onPlayMvRecording(track) },
                                onKaraoke = { onKaraokeRecording(track) },
                                onPerform = { onPerformRecording(track) },
                                selectionMode = favoriteMultiSelect,
                                selected = track.id in
                                    selectedFavoriteIds,
                                onToggleSelect = {
                                    selectedFavoriteIds =
                                        if (track.id in
                                            selectedFavoriteIds)
                                            selectedFavoriteIds - track.id
                                        else selectedFavoriteIds +
                                            track.id
                                },
                            )
                        }
                    }
                    LibraryTab.LOCAL -> {
                        // 选项卡两字「本地」，页内标题保留全称（fix43）
                        item {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement =
                                    Arrangement.SpaceBetween,
                                verticalAlignment =
                                    Alignment.CenterVertically,
                            ) {
                                SectionTitle("本地歌曲")
                                TextButton(onClick = onScanLocal) {
                                    Text("扫描本地音乐")
                                }
                            }
                            // fix243 进入自动扫描开关默认关：
                            // 首次向导自动扫，后续手动为主，
                            // 防本地文件过多每次进入自动加载
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment =
                                    Alignment.CenterVertically,
                            ) {
                                Column(
                                    modifier = Modifier.weight(1f),
                                ) {
                                    Text(
                                        "进入本地页自动扫描",
                                        fontSize = tokens.bodySize,
                                        color = tokens.onSurface,
                                    )
                                    Text(
                                        "关：只手动扫描（首次向导" +
                                            "仍自动扫一次）",
                                        fontSize = tokens.captionSize,
                                        color = tokens.onSurfaceMuted,
                                    )
                                }
                                Switch(
                                    checked = autoScanEnabled,
                                    onCheckedChange = onAutoScanChange,
                                )
                            }
                        }
                        if (visibleLocal.isEmpty()) {
                            item {
                                EmptyHint(
                                    "暂无本地歌曲：在发现页搜索后下载到本机，" +
                                        "或点上方「扫描本地音乐」导入",
                                )
                            }
                        }
                        items(visibleLocal, key = { "local-" + it.id }) { track ->
                            TrackRow(
                                track, stampLabel = "本地音乐",
                                mergedStampMode = mergedStampMode,
                                isFavorite = state.favorites.any {
                                    it.id == track.id
                                },
                                addToPlaylistLabel = "加歌单",
                                onAddToPlaylist = {
                                    onAddFavoriteToPlaylist(track)
                                },
                                downloadLabel = "下载",
                                onDownload = { onDownloadTrack(track) },
                                onEnqueue = { onEnqueueRecording(track) },
                                onFavorite = { onFavoriteRecording(track) },
                                onPlayMv = { onPlayMvRecording(track) },
                                onKaraoke = { onKaraokeRecording(track) },
                                onPerform = { onPerformRecording(track) },
                                duplicate = track.id in localDuplicateIds,
                                onDelete = {
                                    pendingDeleteTrack = track to "本地文件"
                                },
                            ) { onPlayLocal(track) }
                        }
                    }
                    LibraryTab.NAS -> {
                        // fix76 Jellyfin/Navidrome 四类只读浏览
                        if (state.jellyfinConfig != null) {
                            item {
                                JellyfinNasSection(
                                    mergedStampMode =
                                        mergedStampMode,
                                    config = state.jellyfinConfig,
                                    browse = state.jellyfinBrowse,
                                    onCategory = onJellyfinCategory,
                                    onOpen = onJellyfinOpen,
                                    onCloseCollection =
                                        onJellyfinCloseCollection,
                                    onPlay = onPlayJellyfin,
                                )
                            }
                        }
                        if (state.nasState != NasConnectionState.CONNECTED &&
                            state.jellyfinConfig == null) {
                            item {
                                EmptyHint(
                                    if (state.nasState ==
                                        NasConnectionState.DISCONNECTED)
                                        "NAS 服务器已断开：检查配置后重新连接，" +
                                            "曲库歌曲会显示在这里"
                                    else
                                        "还没配置 NAS 服务器：配置后 NAS 曲库" +
                                            "歌曲会显示在这里",
                                )
                            }
                            item {
                                TextButton(onClick = onNasStatusClick) {
                                    Text("配置NAS服务器")
                                }
                            }
                        } else if (state.nasTracks.isNotEmpty() ||
                            state.jellyfinConfig == null) {
                            item {
                                // fix243 NAS 标题行同步图标
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement =
                                        Arrangement.SpaceBetween,
                                    verticalAlignment =
                                        Alignment.CenterVertically,
                                ) {
                                    SectionTitle(
                                        "NAS曲库 · 共 " +
                                            "${state.nasTracks.size} 首",
                                    )
                                    IconButton(onClick = onSyncNow) {
                                        Icon(
                                            painter = androidx.compose
                                                .ui.res.painterResource(
                                                    R.drawable
                                                        .ic_library_sync),
                                            contentDescription =
                                                "立即同步全部",
                                            tint = tokens.primary,
                                            modifier = Modifier.size(24.dp),
                                        )
                                    }
                                }
                            }
                            if (visibleNas.isEmpty()) {
                                item {
                                    EmptyHint(
                                        if (query.isEmpty())
                                            "NAS 曲库暂无歌曲：在发现页下载到" +
                                                "NAS 入库后会出现在这里"
                                        else "NAS 曲库无匹配歌曲",
                                    )
                                }
                            }
                            items(visibleNas, key = { "nas-" + it.id }) { track ->
                                TrackRow(
                                    track,
                                    mergedStampMode =
                                        mergedStampMode,
                                    // fix170 NAS 印戳与最近播放同口径
                                    stampLabel = "NAS曲库",
                                    isFavorite = state.favorites.any {
                                        it.id == track.id
                                    },
                                    addToPlaylistLabel = "加歌单",
                                    onAddToPlaylist = {
                                        onAddFavoriteToPlaylist(track)
                                    },
                                    downloadLabel = "下载",
                                    onDownload = {
                                        onDownloadTrack(track)
                                    },
                                    onEnqueue = {
                                        onEnqueueRecording(track)
                                    },
                                    onFavorite = {
                                        onFavoriteRecording(track)
                                    },
                                    onPlayMv = {
                                        onPlayMvRecording(track)
                                    },
                                    onKaraoke = {
                                        onKaraokeRecording(track)
                                    },
                                    onPerform = {
                                        onPerformRecording(track)
                                    },
                                    duplicate = track.id in nasDuplicateIds,
                                    onDelete = {
                                        pendingDeleteTrack =
                                            track to "NAS 服务器文件"
                                    },
                                ) { onPlayLocal(track) }
                            }
                        }
                    }
                    LibraryTab.DOWNLOADS -> {
                        item {
                            // fix243 下载管理：全部暂停/继续/
                            // 清理已完成记录（文件保留）
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement =
                                    Arrangement.SpaceBetween,
                                verticalAlignment =
                                    Alignment.CenterVertically,
                            ) {
                                SectionTitle("我的下载")
                            }
                            Row {
                                TextButton(
                                    onClick = onPauseAllDownloads,
                                ) { Text("全部暂停") }
                                TextButton(
                                    onClick = onResumeAllDownloads,
                                ) { Text("全部继续") }
                                TextButton(onClick = {
                                    pendingClearCompleted = true
                                }) { Text("清理已完成") }
                            }
                            // fix254 移除/删除区别明示
                            Text(
                                "移除记录：只移记录、文件保留，" +
                                    "进已删除类可恢复；删除文件：" +
                                    "删本地/NAS文件，记录进已删除类" +
                                    "可重新下载",
                                fontSize = tokens.captionSize,
                                color = tokens.onSurfaceMuted,
                            )
                        }
                        if (visibleDownloads.isEmpty()) {
                            item {
                                EmptyHint(
                                    "暂无下载任务：在发现页歌曲行点下载，" +
                                        "任务会出现在这里",
                                )
                            }
                        }
                        // fix248 下载三类：进行中/已完成/已删除
                        val downloadGroups = listOf(
                            "进行中" to visibleDownloads.filter {
                                it.status in setOf(
                                    "pending", "downloading",
                                    "tagging", "paused", "failed")
                            },
                            "已完成" to visibleDownloads.filter {
                                it.status == "done"
                            },
                            "已删除任务" to visibleDownloads.filter {
                                it.status == "deleted"
                            },
                        )
                        downloadGroups.forEach { (groupLabel, group) ->
                            item(key = "dl-group-$groupLabel") {
                                SectionTitle(
                                    "$groupLabel（${group.size}）")
                            }
                            if (group.isEmpty()) {
                                item(key = "dl-empty-$groupLabel") {
                                    EmptyHint("暂无$groupLabel")
                                }
                            }
                            items(group, key = { it.id }) { task ->
                                DownloadCard(
                                    task = task,
                                    onRetry = { onRetryDownload(task) },
                                    onPause = {
                                        onPauseDownload(task)
                                    },
                                    onPurge = {
                                        onPurgeDownload(task)
                                    },
                                    onOpenCompleted = {
                                        // 已完成点跳本地/NAS
                                        // 列表并播放对应曲目
                                        val toNas = task.target in
                                            setOf("nas", "mv")
                                        val pool = if (toNas)
                                            state.nasTracks
                                        else state.localTracks
                                        val track = pool.firstOrNull {
                                            it.id == task.recordingId
                                        } ?: pool.firstOrNull {
                                            it.title == task.title
                                        }
                                        scope.launch {
                                            pagerState
                                                .animateScrollToPage(
                                                    if (toNas)
                                                        LibraryTab.NAS
                                                            .ordinal
                                                    else LibraryTab.LOCAL
                                                        .ordinal)
                                        }
                                        track?.let { onPlayLocal(it) }
                                    },
                                    onDeleteMenu = {
                                        // fix290 更多下拉=删除文件
                                        // 真删本地/NAS文件（确认）；
                                        // 已删除=彻底删除记录
                                        if (task.status == "deleted")
                                            onPurgeDownload(task)
                                        else if (task.status == "done")
                                            pendingDeleteDownload = task
                                        else onRemoveDownload(task)
                                    },
                                    onRemove = {
                                        // fix290 卡片上=移除记录
                                        // 只移记录、文件保留
                                        onRemoveDownload(task)
                                    },
                                )
                            }
                        }
                    }
                }
                // fix267 NAS 同步卡移入独立同步设置
                // 界面（标题行右上角同步图标），各页签
                // 底部不再重复出现
            }
        }
    }

    if (showCreatePlaylist) {
        var name by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showCreatePlaylist = false },
            title = { Text("新建歌单") },
            text = {
                OutlinedTextField(
                    name, { name = it }, label = { Text("歌单名") },
                    singleLine = true,
                )
            },
            confirmButton = {
                TextButton(
                    enabled = name.isNotBlank(),
                    onClick = {
                        onCreatePlaylist(name.trim())
                        showCreatePlaylist = false
                    },
                ) { Text("创建") }
            },
            dismissButton = {
                TextButton(onClick = { showCreatePlaylist = false }) {
                    Text("取消")
                }
            },
        )
    }
    if (pendingBatchDeletePlaylists) {
        AlertDialog(
            onDismissRequest = {
                pendingBatchDeletePlaylists = false
            },
            title = { Text("删除所选歌单") },
            text = {
                Text("确定删除所选 ${selectedPlaylistIds.size} 个歌单？" +
                    "歌单内曲目的本地文件与曲库记录不受影响。")
            },
            confirmButton = {
                TextButton(onClick = {
                    onDeletePlaylists(state.playlists.filter {
                        it.id in selectedPlaylistIds
                    })
                    pendingBatchDeletePlaylists = false
                    playlistMultiSelect = false
                    selectedPlaylistIds = emptySet()
                }) { Text("删除") }
            },
            dismissButton = {
                TextButton(onClick = {
                    pendingBatchDeletePlaylists = false
                }) { Text("取消") }
            },
        )
    }
    if (pendingBatchUnfavorite) {
        AlertDialog(
            onDismissRequest = { pendingBatchUnfavorite = false },
            title = { Text("取消收藏所选") },
            text = {
                Text("确定取消收藏所选 ${selectedFavoriteIds.size} 首？" +
                    "歌曲文件与歌单不受影响。")
            },
            confirmButton = {
                TextButton(onClick = {
                    onBatchUnfavorite(state.favorites.filter {
                        it.id in selectedFavoriteIds
                    })
                    pendingBatchUnfavorite = false
                    favoriteMultiSelect = false
                    selectedFavoriteIds = emptySet()
                }) { Text("取消收藏") }
            },
            dismissButton = {
                TextButton(onClick = {
                    pendingBatchUnfavorite = false
                }) { Text("取消") }
            },
        )
    }
    if (pendingClearCompleted) {
        AlertDialog(
            onDismissRequest = { pendingClearCompleted = false },
            title = { Text("清理已完成下载记录") },
            text = {
                Text("只清理已完成任务记录，下载文件保留在" +
                    "本地/NAS 曲库，不删除文件。")
            },
            confirmButton = {
                TextButton(onClick = {
                    onClearCompletedDownloads()
                    pendingClearCompleted = false
                }) { Text("清理") }
            },
            dismissButton = {
                TextButton(onClick = {
                    pendingClearCompleted = false
                }) { Text("取消") }
            },
        )
    }
    pendingDeleteTrack?.let { (track, where) ->
        AlertDialog(
            onDismissRequest = { pendingDeleteTrack = null },
            title = { Text("删除$where") },
            text = {
                Text("确定删除「${track.title}」的$where？文件将真删、" +
                    "移出曲库，不可恢复。收藏/歌单中的这首也会一并移除。")
            },
            confirmButton = {
                TextButton(onClick = {
                    if (where == "本地文件") onDeleteLocalTrack(track)
                    else onDeleteNasTrack(track)
                    pendingDeleteTrack = null
                }) { Text("删除") }
            },
            dismissButton = {
                TextButton(onClick = { pendingDeleteTrack = null }) {
                    Text("取消")
                }
            },
        )
    }
    pendingRenamePlaylist?.let { playlist ->
        var name by remember(playlist.id) {
            mutableStateOf(playlist.name)
        }
        AlertDialog(
            onDismissRequest = { pendingRenamePlaylist = null },
            title = { Text("编辑歌单名称") },
            text = {
                OutlinedTextField(
                    name, { name = it }, label = { Text("歌单名") },
                    singleLine = true,
                )
            },
            confirmButton = {
                TextButton(
                    enabled = name.isNotBlank() &&
                        name.trim() != playlist.name,
                    onClick = {
                        onRenamePlaylist(playlist, name.trim())
                        pendingRenamePlaylist = null
                    },
                ) { Text("保存") }
            },
            dismissButton = {
                TextButton(
                    onClick = { pendingRenamePlaylist = null },
                ) { Text("取消") }
            },
        )
    }
    pendingDeletePlaylist?.let { playlist ->
        AlertDialog(
            onDismissRequest = { pendingDeletePlaylist = null },
            title = { Text("删除歌单") },
            text = {
                Text("确定删除歌单「${playlist.name}」？歌单内曲目的本地文件与曲库记录不受影响。")
            },
            confirmButton = {
                TextButton(onClick = {
                    onDeletePlaylist(playlist)
                    pendingDeletePlaylist = null
                }) { Text("删除") }
            },
            dismissButton = {
                TextButton(onClick = { pendingDeletePlaylist = null }) {
                    Text("取消")
                }
            },
        )
    }
    pendingDeleteDownload?.let { task ->
        AlertDialog(
            onDismissRequest = { pendingDeleteDownload = null },
            title = { Text("删除文件") },
            text = {
                Text(
                    if (task.target in setOf("nas", "mv"))
                        "确定删除「${task.title}」的 NAS 文件？" +
                            "文件将真删、不可恢复，记录进已删除类" +
                            "可重新下载；只想保留文件请用卡片上的" +
                            "「移除记录」。"
                    else
                        "确定删除「${task.title}」的本机文件？" +
                            "文件将真删、不可恢复，歌单/收藏中的" +
                            "引用保留，记录进已删除类可重新下载；" +
                            "只想保留文件请用卡片上的「移除记录」。")
            },
            confirmButton = {
                TextButton(onClick = {
                    onDeleteDownloadFile(task)
                    pendingDeleteDownload = null
                }) { Text("删除") }
            },
            dismissButton = {
                TextButton(onClick = { pendingDeleteDownload = null }) {
                    Text("取消")
                }
            },
        )
    }
}

/**
 * fix266复核 修复确认已暂缓签名进程内持久化：
 * 离开「我的」页重进同一差异不再自动弹（旧口径
 * remember 随页面销毁重弹）；进程重启后同一差异
 * 再提醒一次，NAS 卡「修复记录」随时可再开。
 */
private object SyncRepairDismissStore {
    var dismissedSignature: String? = null
}

/**
 * NAS 三态提示卡（页面最下面）：fix243 改同步统计——
 * 本机歌单/收藏与服务器曲库数量对比+同步状态，
 * 不再放扫描本地音乐（扫描只在本地页签）。
 */
@Composable
private fun NasHintCard(
    state: LibraryUiState,
    onNasStatusClick: () -> Unit,
    onSyncNow: () -> Unit,
    onRejectMatchQueueItem: (String) -> Unit = {},
    /** fix268 待确认勾选批量保留为不同歌曲。 */
    onRejectMatchQueueItems: (List<String>) -> Unit =
        { ids -> ids.forEach(onRejectMatchQueueItem) },
    onRejectAllMatchQueue: () -> Unit = {},
    // fix267复核 B3 修复弹窗在 LibraryScreen 顶层
    // 常驻，本卡只留对比表/待确认/「修复记录」入口
    onRepairClick: () -> Unit = {},
) {
    val tokens = LocalMusicFusionTokens.current
    val repairReport = state.repairReport
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(tokens.cardRadius),
        colors = CardDefaults.cardColors(
            containerColor = tokens.songCardBackground, contentColor = tokens.onSurface,
        ),
            border = androidx.compose.foundation.BorderStroke(1.dp, tokens.songCardBorderColor)) {
        Column(
            modifier = Modifier.padding(tokens.cardPadding),
            verticalArrangement = Arrangement.spacedBy(tokens.chipSpacing),
        ) {
            NasStatusRow(state.nasState, onNasStatusClick)
            Text(
                when (state.nasState) {
                    NasConnectionState.CONNECTED ->
                        "NAS 曲库与歌单收藏跨端同步中" +
                            (state.serverLabel?.let { "：$it" } ?: "")
                    NasConnectionState.DISCONNECTED ->
                        "已配置 NAS 服务器但当前连不上，在线音乐与本地音乐可直接使用；" +
                            "点状态行检查配置"
                    NasConnectionState.UNCONFIGURED ->
                        "还没配置 NAS 服务器，在线音乐与本地音乐可直接使用；" +
                            "配置后可管理 NAS 曲库"
                },
                fontSize = tokens.bodySize, color = tokens.onSurfaceMuted,
            )
            if (state.nasState == NasConnectionState.CONNECTED) {
                // fix246 NAS 对比表格：列=歌单/收藏/本地/
                // NAS曲库/下载任务，行=本机/服务器端/
                // 是否一致/原因；不一致原因明示（纯逻辑
                // NasCompareLogic，服务器数拉不到不造假）
                val columns = com.musicfusion.app.sync
                    .NasCompareLogic.columns(
                        playlistLocal = state.playlists.size,
                        favoriteLocal = state.favorites.size,
                        localFileLocal = state.localTracks.size,
                        nasMirrorLocal = state.nasTracks.size,
                        // fix267 本机下载数按记录 id 去重
                        downloadLocal = state.downloads
                            .filter { it.status != "deleted" }
                            .mapNotNull {
                                com.musicfusion.app.sync
                                    .DownloadSyncLogic
                                    .knownRecordId(
                                        it.id, it.target)
                            }.distinct().size,
                        server = state.serverCounts,
                    )
                NasCompareTable(columns)
                Text(
                    state.lastSyncAt?.let { "上次同步 $it" }
                        ?: "尚未同步",
                    fontSize = tokens.captionSize,
                    color = tokens.onSurfaceMuted,
                )
                Text(
                    "同步只同步清单与记录，绝不下载服务器" +
                        "歌曲文件到本机",
                    fontSize = tokens.captionSize,
                    color = tokens.onSurfaceMuted,
                )
                // fix266子项8 待确认匹配可查看/处理：
                // 疑似同曲低置信条目逐条明示，保留为
                // 不同歌曲不合并删除本地数据（本地为准）
                if (state.matchQueueItems.isNotEmpty()) {
                    // fix268 待确认勾选：勾选后批量
                    // 保留为不同歌曲，未勾选不处理
                    var checkedMatchIds by remember(
                        state.matchQueueItems.map { it.id }) {
                        mutableStateOf<Set<String>>(
                            emptySet())
                    }
                    Text(
                        "待确认匹配 ${state.matchQueueItems.size} 条" +
                            "（疑似同曲，本地数据为准，" +
                            "保留不删歌；勾选后批量处理）",
                        fontSize = tokens.bodySize,
                        fontWeight = FontWeight.Medium,
                    )
                    state.matchQueueItems.take(10).forEach { item ->
                        Row(
                            verticalAlignment = androidx.compose
                                .ui.Alignment.CenterVertically,
                        ) {
                            Checkbox(
                                checked = item.id in
                                    checkedMatchIds,
                                onCheckedChange = { checked ->
                                    checkedMatchIds =
                                        if (checked) {
                                            checkedMatchIds +
                                                item.id
                                        } else {
                                            checkedMatchIds -
                                                item.id
                                        }
                                },
                            )
                            Text(
                                item.title +
                                    item.artists.takeIf {
                                        it.isNotEmpty()
                                    }?.joinToString(
                                        "/", prefix = "（",
                                        postfix = "）").orEmpty() +
                                    " 疑似同曲：" + item.targetTitle +
                                    item.targetArtists.takeIf {
                                        it.isNotEmpty()
                                    }?.joinToString(
                                        "/", prefix = "（",
                                        postfix = "）").orEmpty(),
                                fontSize = tokens.captionSize,
                                modifier = Modifier.weight(1f),
                            )
                            TextButton(onClick = {
                                onRejectMatchQueueItem(item.id)
                            }) { Text("保留不同歌曲") }
                        }
                    }
                    if (state.matchQueueItems.size > 10) {
                        Text(
                            "仅显示前 10 条，处理后继续显示其余",
                            fontSize = tokens.captionSize,
                            color = tokens.onSurfaceMuted,
                        )
                    }
                    Row {
                        TextButton(
                            onClick = {
                                onRejectMatchQueueItems(
                                    checkedMatchIds.toList())
                                checkedMatchIds = emptySet()
                            },
                            enabled =
                                checkedMatchIds.isNotEmpty(),
                        ) {
                            Text(
                                "保留勾选为不同歌曲" +
                                    if (checkedMatchIds
                                            .isNotEmpty())
                                        "（${checkedMatchIds.size}）"
                                    else "")
                        }
                        TextButton(
                            onClick = onRejectAllMatchQueue) {
                            Text("全部保留为不同歌曲")
                        }
                    }
                }
                // fix268 查看结果显示不一致内容报告：
                // 汇总逐类计数常驻，点开逐条报告弹窗
                // （含逐条保留/移除勾选）
                if (repairReport != null) {
                    val report = repairReport
                    Text(
                        if (report.inconsistent) {
                            "不一致报告：收藏服务器缺失 " +
                                "${report.favoriteMissingOnServer.size}" +
                                " · 收藏服务器多出 " +
                                "${report.favoriteExtraOnServer.size}" +
                                " · 下载服务器缺失 " +
                                "${report.downloadMissingOnServer.size + report.downloadTaskMissingOnServer.size}" +
                                " · 下载服务器多出 " +
                                "${report.downloadExtraOnServer.size}" +
                                " · 重复收藏 " +
                                "${report.duplicateFavorites.size} 组" +
                                " · 待确认 " +
                                "${report.matchQueuePending} 条"
                        } else {
                            "不一致报告：收藏/下载记录两端一致"
                        },
                        fontSize = tokens.captionSize,
                        color = if (report.inconsistent)
                            androidx.compose.ui.graphics
                                .Color(0xFFD64545)
                        else tokens.onSurfaceMuted,
                    )
                    if (report.inconsistent) {
                        TextButton(onClick = onRepairClick) {
                            Text("查看不一致报告 / 修复记录")
                        }
                    }
                }
            }
            Row {
                if (state.nasState != NasConnectionState.CONNECTED) {
                    TextButton(onClick = onNasStatusClick) {
                        Text("配置NAS服务器")
                    }
                } else {
                    TextButton(onClick = onSyncNow) {
                        Text("立即同步全部")
                    }
                }
            }
        }
    }
}

/**
 * fix266子项8定版 「是否修复记录」确认弹窗：逐条
 * 明示哪首下载/收藏不一致、为何（服务器缺失/重复/
 * 被跳过/模糊合并）与修复方式；重复收藏可勾选
 * 去重，不勾选保留两首。确定后按本地为准修复。
 */
/** fix268 不一致逐条选择结果（默认全保留）。 */
private data class SyncRepairChoice(
    val dedupeIds: List<String>,
    val removeLocalFavoriteIds: List<String>,
    val removeLocalDownloadIds: List<String>,
    val removeServerFavoriteIds: List<String>,
    val removeServerDownloadIds: List<String>,
)

@Composable
private fun SyncRepairDialog(
    report: com.musicfusion.app.sync.SyncRepairReport,
    onDismiss: () -> Unit,
    onConfirm: (SyncRepairChoice) -> Unit,
) {
    val tokens = LocalMusicFusionTokens.current
    // fix268 逐条移除勾选集（key=类别:id），
    // 未勾选=保留（按本地为准修复/合并）
    var removeKeys by remember(report.signature) {
        mutableStateOf<Set<String>>(emptySet())
    }
    @Composable
    fun KeepRemoveRow(
        category: String,
        item: com.musicfusion.app.sync.SyncDiffItem,
        text: String,
        removeLabel: String,
    ) {
        val key = category + ":" + item.id
        val remove = key in removeKeys
        Row(
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Checkbox(
                checked = remove,
                onCheckedChange = { checked ->
                    removeKeys = if (checked) {
                        removeKeys + key
                    } else {
                        removeKeys - key
                    }
                },
            )
            Text(
                text + if (remove) {
                    "；已勾选：$removeLabel"
                } else {
                    "；保留（按本地为准修复）"
                },
                fontSize = tokens.captionSize,
                modifier = Modifier.weight(1f),
            )
        }
    }
    fun label(item: com.musicfusion.app.sync.SyncDiffItem) =
        "《" + item.title.ifBlank { "未命名歌曲" } + "》" +
            item.artists.takeIf { it.isNotEmpty() }
                ?.joinToString("/", prefix = "（", postfix = "）")
                .orEmpty()
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("是否修复记录") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(
                    rememberScrollState()),
                verticalArrangement =
                    Arrangement.spacedBy(tokens.chipSpacing),
            ) {
                Text(
                    "本地与服务器记录不一致。默认逐条保留" +
                        "并按本地为准修复到一致；勾选" +
                        "「移除」才删除对应条目，不会" +
                        "静默合并或改本地：",
                    fontSize = tokens.bodySize,
                )
                (report.downloadMissingOnServer +
                    report.downloadTaskMissingOnServer)
                    .forEach { item ->
                        KeepRemoveRow(
                            category = "localDownload",
                            item = item,
                            text = "下载：" + label(item) +
                                "——" + item.reason +
                                "；修复：" +
                                item.repairAction,
                            removeLabel =
                                "移除本地下载记录",
                        )
                    }
                report.favoriteMissingOnServer.forEach { item ->
                    KeepRemoveRow(
                        category = "localFavorite",
                        item = item,
                        text = "收藏：" + label(item) +
                            "——" + item.reason +
                            "；修复：" + item.repairAction,
                        removeLabel = "移除本地收藏",
                    )
                }
                report.favoriteExtraOnServer
                    .forEach { item ->
                        KeepRemoveRow(
                            category = "serverFavorite",
                            item = item,
                            text = "服务器多出收藏：" +
                                label(item) + "——" +
                                item.repairAction,
                            removeLabel =
                                "移除服务器收藏记录",
                        )
                    }
                report.downloadExtraOnServer
                    .forEach { item ->
                        KeepRemoveRow(
                            category = "serverDownload",
                            item = item,
                            text = "服务器多出下载：" +
                                label(item) + "——" +
                                item.repairAction,
                            removeLabel =
                                "移除服务器下载记录",
                        )
                    }
                // fix272 重复收藏逐首由用户勾选保留/移除，
                // 系统不再预定保留首条（旧 drop(1)）；
                // 默认全保留、不勾不删，整组全勾=全删明示
                report.duplicateFavorites.forEach { group ->
                    Text(
                        "《" + group.title + "》本地重复收藏 " +
                            group.recordingIds.size +
                            " 首：逐首勾选要移除的，" +
                            "未勾选的保留；整组全部勾选" +
                            "将全部删除",
                        fontSize = tokens.captionSize,
                    )
                    group.members.forEach { member ->
                        val key = "duplicate:" + member.id
                        val remove = key in removeKeys
                        Row(
                            verticalAlignment =
                                Alignment.CenterVertically,
                        ) {
                            Checkbox(
                                checked = remove,
                                onCheckedChange = { checked ->
                                    removeKeys = if (checked) {
                                        removeKeys + key
                                    } else {
                                        removeKeys - key
                                    }
                                },
                            )
                            Text(
                                "《" + member.title + "》" +
                                    member.artists.takeIf {
                                        it.isNotEmpty()
                                    }?.joinToString(
                                        "/", prefix = "（",
                                        postfix = "）").orEmpty() +
                                    " " + com.musicfusion.app.sync
                                        .SyncRepairLogic
                                        .memberDetailText(member) +
                                    if (remove) {
                                        "；已勾选：移除此首"
                                    } else {
                                        "；保留"
                                    },
                                fontSize = tokens.captionSize,
                                color = tokens.onSurfaceMuted,
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }
                if (report.skippedDetails.isNotEmpty()) {
                    Text(
                        "上次同步被跳过 " +
                            report.skippedDetails.size +
                            " 条，修复时补齐上行。",
                        fontSize = tokens.captionSize,
                        color = tokens.onSurfaceMuted,
                    )
                }
                if (report.matchQueuePending > 0) {
                    Text(
                        "待确认匹配 " +
                            report.matchQueuePending +
                            " 条在下方列表单独处理。",
                        fontSize = tokens.captionSize,
                        color = tokens.onSurfaceMuted,
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                // fix272 dedupeIds=用户勾选移除的成员集合
                val dedupeIds = removeKeys
                    .filter { it.startsWith("duplicate:") }
                    .map { it.removePrefix("duplicate:") }
                fun removed(category: String) =
                    removeKeys.filter {
                        it.startsWith(category + ":")
                    }.map { it.removePrefix(category + ":") }
                onConfirm(
                    SyncRepairChoice(
                        dedupeIds = dedupeIds,
                        removeLocalFavoriteIds =
                            removed("localFavorite"),
                        removeLocalDownloadIds =
                            removed("localDownload"),
                        removeServerFavoriteIds =
                            removed("serverFavorite"),
                        removeServerDownloadIds =
                            removed("serverDownload"),
                    ))
            }) { Text("确定修复") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("暂不修复")
            }
        },
    )
}

/**
 * fix246 NAS 对比表格：首列行名，之后五列页签；窄屏横滑，
 * 原因列宽固定换行，不挤压数字列。
 */
@Composable
private fun NasCompareTable(
    columns: List<com.musicfusion.app.sync.NasCompareColumn>,
) {
    val tokens = LocalMusicFusionTokens.current
    val rowLabels = listOf("本机", "服务器端", "是否一致", "原因")
    // fix248 表格适配屏宽等分列，不横滑、左列不被裁
    // fix257 单元格边框
    // fix259 网格对齐：列宽按内容分配（标签列与长名列较宽），
    // 同行 IntrinsicSize.Max 等高、单元格 fillMaxHeight，
    // 无间距边框连成整齐网格；原因行可更高，不必等高等宽
    val colWeights = listOf(1.15f, 1f, 1f, 1f, 1.25f, 1.25f)
    val borderColor = tokens.onBackground.copy(alpha = 0.38f)
    @Composable
    fun RowScope.Cell(
        text: String,
        weight: Float,
        bold: Boolean = false,
        color: androidx.compose.ui.graphics.Color = tokens.onSurface,
    ) {
        Text(
            text,
            fontSize = tokens.captionSize,
            fontWeight = if (bold) FontWeight.Bold
                else FontWeight.Normal,
            color = color,
            modifier = Modifier.weight(weight).fillMaxHeight()
                .border(0.5.dp, borderColor)
                .padding(horizontal = 4.dp, vertical = 4.dp),
        )
    }
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth()
                .height(IntrinsicSize.Max),
        ) {
            Cell("", colWeights[0])
            columns.forEachIndexed { i, column ->
                Cell(column.label, colWeights[i + 1], bold = true)
            }
        }
        rowLabels.forEachIndexed { rowIndex, rowLabel ->
            Row(
                modifier = Modifier.fillMaxWidth()
                    .height(IntrinsicSize.Max),
            ) {
                Cell(rowLabel, colWeights[0],
                    color = tokens.onSurfaceMuted)
                columns.forEachIndexed { i, column ->
                    val cell = when (rowIndex) {
                        0 -> column.localText
                        1 -> column.serverText
                        2 -> column.consistentText
                        else -> column.reason
                    }
                    Cell(
                        cell, colWeights[i + 1],
                        bold = rowIndex == 2,
                        color = when {
                            rowIndex == 2 &&
                                column.consistentText == "一致" ->
                                tokens.primary
                            rowIndex == 2 &&
                                column.consistentText == "不一致" ->
                                androidx.compose.ui.graphics
                                    .Color(0xFFD64545)
                            else -> tokens.onSurface
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun PlaylistCard(
    playlist: PlaylistRow,
    count: Int,
    onOpen: () -> Unit,
    onDelete: () -> Unit,
    onRename: () -> Unit = {},
    /** fix243 多选模式勾选框。 */
    selectionMode: Boolean = false,
    selected: Boolean = false,
    onToggleSelect: () -> Unit = {},
) {
    val tokens = LocalMusicFusionTokens.current
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(tokens.cardRadius),
        colors = CardDefaults.cardColors(
            containerColor = tokens.songCardBackground, contentColor = tokens.onSurface,
        ),
            border = androidx.compose.foundation.BorderStroke(1.dp, tokens.songCardBorderColor)) {
        Column(modifier = Modifier.padding(tokens.cardPadding)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (selectionMode) {
                        Checkbox(
                            checked = selected,
                            onCheckedChange = { onToggleSelect() },
                        )
                    }
                    TextButton(
                        onClick = if (selectionMode) onToggleSelect
                        else onOpen,
                    ) {
                        Text(playlist.name,
                            fontSize = tokens.itemTitleSize)
                    }
                }
                Row {
                    // fix192 编辑改名与删除并列可见
                    TextButton(onClick = onRename) { Text("编辑") }
                    TextButton(onClick = onDelete) { Text("删除") }
                }
            }
            Text(
                "$count 首", fontSize = tokens.captionSize,
                color = tokens.onSurfaceMuted,
            )
        }
    }
}

@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun DownloadCard(
    task: DownloadTaskRow,
    onRetry: () -> Unit,
    onRemove: () -> Unit,
    onPause: () -> Unit = {},
    onPurge: () -> Unit = {},
    onOpenCompleted: () -> Unit = {},
    /** fix170 下载卡更多下拉删除（与行内按钮同口径确认）。 */
    onDeleteMenu: () -> Unit = {},
) {
    val tokens = LocalMusicFusionTokens.current
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(tokens.cardRadius),
        colors = CardDefaults.cardColors(
            containerColor = tokens.songCardBackground, contentColor = tokens.onSurface,
        ),
            border = androidx.compose.foundation.BorderStroke(1.dp, tokens.songCardBorderColor)) {
        Column(
            modifier = Modifier.padding(tokens.cardPadding),
            verticalArrangement = Arrangement.spacedBy(tokens.chipSpacing),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement =
                    Arrangement.spacedBy(tokens.chipSpacing),
            ) {
                Text(
                    task.title, fontSize = tokens.itemTitleSize,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier.weight(1f),
                )
                // 目标标记（fix43）：NAS 服务器 / 本机，MV 单独标；
                // fix130 与印戳同强对比实底（平台色底+黑/白字）
                val targetLabel =
                    if (task.target in setOf("nas", "mv")) "NAS" else "本机"
                Text(
                    when (task.target) {
                        "nas" -> "NAS"
                        "mv" -> "MV · NAS"
                        "device_mv" -> "MV · 本机"
                        else -> "本机"
                    },
                    fontSize = tokens.captionSize,
                    fontWeight = FontWeight.Bold,
                    color = androidx.compose.ui.graphics.Color(
                        SourceStampColors.onArgbFor(targetLabel)),
                    modifier = Modifier
                        .background(
                            androidx.compose.ui.graphics.Color(
                                SourceStampColors.argbFor(targetLabel)),
                            RoundedCornerShape(tokens.cardRadius / 2),
                        )
                        .padding(horizontal = 6.dp, vertical = 2.dp),
                )
            }
            Text(
                downloadStatusText(task), fontSize = tokens.captionSize,
                color = tokens.onSurfaceMuted,
            )
            // fix88 实际音质行：降档明示选定档，MV 显示清晰度，
            // 旧任务无音质列不显示
            downloadQualityText(task)?.let { qualityText ->
                Text(
                    qualityText, fontSize = tokens.captionSize,
                    color = tokens.onSurfaceMuted,
                )
            }
            if (task.status == "downloading" || task.status == "tagging") {
                if (task.progress > 0f) {
                    LinearProgressIndicator(
                        progress = { task.progress.coerceIn(0f, 1f) },
                        color = tokens.primary,
                        trackColor = tokens.outline,
                        modifier = Modifier.fillMaxWidth(),
                    )
                } else {
                    // 无进度数据不造假百分比：不定进度条表进行中
                    LinearProgressIndicator(
                        color = tokens.primary,
                        trackColor = tokens.outline,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
            // fix255 动作行可换行：长文案不再把更多图标
            // 挤出屏幕，已下载行更多始终可见
            androidx.compose.foundation.layout.FlowRow {
                if (task.status in setOf(
                        "pending", "downloading", "tagging") &&
                    task.target !in setOf("nas", "mv"))
                    TextButton(onClick = onPause) { Text("暂停") }
                if (task.status == "paused")
                    TextButton(onClick = onRetry) { Text("继续") }
                if (task.status == "done")
                    TextButton(onClick = onOpenCompleted) {
                        Text(
                            if (task.target in setOf("nas", "mv"))
                                "去 NAS 列表播放"
                            else "去本地列表播放")
                    }
                if (task.status == "deleted") {
                    if (task.url.isNotBlank() &&
                        task.target !in setOf("nas", "mv"))
                        TextButton(onClick = onRetry) {
                            Text("重新下载")
                        }
                    TextButton(onClick = onPurge) {
                        Text("彻底删除")
                    }
                }
                if (task.status == "failed")
                    TextButton(onClick = onRetry) { Text("重试") }
                // fix290 卡片上=移除记录（只移记录、文件
                // 保留）；进行中=取消下载
                if (task.status != "deleted")
                TextButton(onClick = onRemove) {
                    Text(when {
                        task.status in setOf(
                            "pending", "downloading", "tagging") &&
                            task.target !in setOf("nas", "mv") ->
                            "取消下载"
                        else -> "移除记录"
                    })
                }
                            // fix290 更多下拉=删除文件（真删
                            // 本地/NAS文件，确认后）；已删除=
                            // 彻底删除记录；未完成=移除记录
                            TrackMoreMenu(
                                onDelete = onDeleteMenu,
                                deleteLabel = when {
                                    task.status == "deleted" ->
                                        "彻底删除"
                                    task.status == "done" ->
                                        "删除文件"
                                    else -> "移除记录"
                                })
            }
        }
    }
}

@Composable
private fun EmptyHint(text: String) {
    val tokens = LocalMusicFusionTokens.current
    Text(text, fontSize = tokens.bodySize, color = tokens.onSurfaceMuted)
}

@Composable
private fun SectionTitle(text: String) {
    val tokens = LocalMusicFusionTokens.current
    Text(
        text, fontSize = tokens.sectionTitleSize,
        fontWeight = FontWeight.SemiBold, color = tokens.onBackground,
    )
}

@Composable
private fun TrackRow(
    track: RecordingRow,
    stampLabel: String = "",
    /** fix271 合并卡印戳全局设置透传。 */
    mergedStampMode: com.musicfusion.app.settings
        .MergedStampMode =
        com.musicfusion.app.settings.MergedStampMode
            .MERGED,
    /** fix170 爱心实心=已收藏、空心=未收藏，点按切换。 */
    isFavorite: Boolean = false,
    downloadLabel: String? = null,
    onDownload: (() -> Unit)? = null,
    addToPlaylistLabel: String? = null,
    onAddToPlaylist: (() -> Unit)? = null,
    onEnqueue: (() -> Unit)? = null,
    onFavorite: (() -> Unit)? = null,
    onPlayMv: (() -> Unit)? = null,
    onKaraoke: (() -> Unit)? = null,
    onPerform: (() -> Unit)? = null,
    /** fix170 疑似重复标识（不自动删，更多里手动删除兜底）。 */
    duplicate: Boolean = false,
    /** fix170 更多下拉删除（仅自有文件卡传入）。 */
    onDelete: (() -> Unit)? = null,
    /** fix243 多选模式勾选框（收藏批量取消）。 */
    selectionMode: Boolean = false,
    selected: Boolean = false,
    onToggleSelect: () -> Unit = {},
    onPlay: () -> Unit,
) {
    val tokens = LocalMusicFusionTokens.current
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(tokens.cardRadius),
        colors = CardDefaults.cardColors(
            containerColor = tokens.songCardBackground, contentColor = tokens.onSurface,
        ),
            border = androidx.compose.foundation.BorderStroke(1.dp, tokens.songCardBorderColor)) {
        Box(Modifier.fillMaxWidth()) {
            // 歌曲列表行印戳水印（fix37）：-12° 最底层不遮内容
            SourceStampRowWatermark(
                stampLabel,
                splitMerged = mergedStampMode ==
                    com.musicfusion.app.settings
                        .MergedStampMode.SPLIT)
        Column(modifier = Modifier.padding(tokens.cardPadding)) {
            Row(
                modifier = Modifier.fillMaxWidth()
                    // fix101 标题/动作按钮避让右上角印戳
                    // （fix271 拆分模式按最长一条避让）
                    .padding(end = if (mergedStampMode ==
                        com.musicfusion.app.settings
                            .MergedStampMode.SPLIT)
                        sourceStampReserveSplit(stampLabel)
                    else sourceStampReserve(stampLabel)),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                if (selectionMode) {
                    Checkbox(
                        checked = selected,
                        onCheckedChange = { onToggleSelect() },
                    )
                }
                TextButton(
                    onClick = if (selectionMode) onToggleSelect
                    else onPlay,
                    modifier = Modifier.weight(1f, fill = false),
                ) {
                    Text(
                        track.title, fontSize = tokens.itemTitleSize,
                        maxLines = 1,
                    )
                }
            }
            track.album?.let {
                Text(
                    it, fontSize = tokens.captionSize,
                    color = tokens.onSurfaceMuted,
                )
            }
            if (duplicate) {
                Text(
                    "疑似重复 · 可在更多里删除一份",
                    fontSize = tokens.captionSize,
                    color = androidx.compose.ui.graphics.Color(0xFFFFB74D),
                )
            }
            // fix152 四图标直达卡片，不藏菜单/不用文字按钮
            Row(verticalAlignment = Alignment.CenterVertically) {
                TrackCardIconActions(
                    onEnqueue = onEnqueue,
                    onAddToPlaylist = if (addToPlaylistLabel != null)
                        onAddToPlaylist else null,
                    onFavorite = onFavorite,
                    isFavorite = isFavorite,
                    onDownload = if (downloadLabel != null)
                        onDownload else null,
                )
                // fix163 我的音乐我做主各列表补竖三点更多下拉
                if (onPlayMv != null && onKaraoke != null &&
                    onPerform != null) {
                    TrackMoreMenu(
                        onPlayMv = onPlayMv,
                        onKaraoke = onKaraoke,
                        onPerform = onPerform,
                        onDelete = onDelete,
                    )
                }
            }
        }
        }
    }
}

/** fix88 任务行音质文案（音频四档/MV 清晰度，旧任务为空不显示）。 */
private fun downloadQualityText(task: DownloadTaskRow): String? {
    val actual = task.actualQuality?.takeIf { it.isNotBlank() }
        ?: return null
    val actualTier = com.musicfusion.app.settings.QualityLogic
        .parseTier(actual)
    return if (actualTier != null)
        com.musicfusion.app.settings.QualityLogic.taskQualityText(
            com.musicfusion.app.settings.QualityLogic
                .parseTier(task.requestedQuality),
            actualTier)
    else "音质 $actual"
}

private fun downloadStatusText(task: DownloadTaskRow): String = when (task.status) {
    "pending" -> if (task.target in setOf("nas", "mv"))
        "NAS 等待下载" else "等待下载"
    "paused" -> "已暂停（全部继续后重新下载）"
    "downloading" -> if (task.progress > 0f)
        "下载中 ${(task.progress.coerceIn(0f, 1f) * 100).toInt()}%"
        else "下载中…"
    "tagging" -> "写入标签…"
    "done" -> when (task.target) {
        "mv" -> "MV 已入库 NAS"
        "device_mv" -> "MV 已下载到本机（离线）"
        "nas" -> "已入库 NAS"
        else -> "已下载到本机"
    }
    "failed" -> "失败：${task.error ?: "未知错误"}"
    "deleted" -> task.error?.takeIf { it.isNotBlank() }
        ?.let { "已删除：$it（可重新下载或彻底删除）" }
        ?: "已删除任务（记录保留，可重新下载或彻底删除）"
    else -> task.status
}

/** fix76 Jellyfin/Navidrome 只读浏览：专辑/歌手/歌曲/歌单四类。 */
@Composable
private fun JellyfinNasSection(
    mergedStampMode: com.musicfusion.app.settings
        .MergedStampMode =
        com.musicfusion.app.settings.MergedStampMode
            .MERGED,
    config: JellyfinConfig,
    browse: JellyfinBrowseState,
    onCategory: (JellyfinCategory) -> Unit,
    onOpen: (JellyfinItem) -> Unit,
    onCloseCollection: () -> Unit,
    onPlay: (List<MergedTrackUi>, Int) -> Unit,
) {
    val tokens = LocalMusicFusionTokens.current
    Column(verticalArrangement = Arrangement.spacedBy(tokens.itemSpacing)) {
        SectionTitle("${config.displayName}曲库（只读）")
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            JellyfinCategory.entries.forEach { cat ->
                FilterChip(
                    selected = browse.category == cat &&
                        browse.collectionTitle == null,
                    onClick = { onCategory(cat) },
                    label = { Text(cat.label) },
                )
            }
        }
        if (browse.loading) {
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
        }
        browse.message?.let { EmptyHint(it) }
        val collection = browse.collectionTitle
        if (collection != null) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = onCloseCollection) { Text("‹ 返回") }
                Text(
                    collection, fontWeight = FontWeight.SemiBold,
                    color = tokens.onBackground,
                )
            }
            browse.songs.forEachIndexed { index, song ->
                JellyfinSongRow(song, config.displayName,
                    mergedStampMode) {
                    onPlay(browse.songs, index)
                }
            }
        } else if (browse.category == JellyfinCategory.SONGS) {
            // 歌曲类点开进歌曲层点播（完整流地址在管理器组装）
            browse.items.forEach { item ->
                JellyfinItemRow(item, config.displayName,
                    mergedStampMode) { onOpen(item) }
            }
            if (browse.items.isEmpty() && !browse.loading &&
                browse.message == null
            ) EmptyHint("点「歌曲」加载服务器歌曲")
        } else {
            browse.items.forEach { item ->
                JellyfinItemRow(item, config.displayName,
                    mergedStampMode) { onOpen(item) }
            }
        }
        Text(
            "只读：存 NAS / 删除 / 改标签 / 改歌单不可用",
            fontSize = tokens.captionSize, color = tokens.onSurfaceMuted,
        )
    }
}

@Composable
private fun JellyfinItemRow(
    item: JellyfinItem,
    stampLabel: String,
    mergedStampMode: com.musicfusion.app.settings
        .MergedStampMode =
        com.musicfusion.app.settings.MergedStampMode
            .MERGED,
    onClick: () -> Unit,
) {
    val tokens = LocalMusicFusionTokens.current
    Card(
        modifier = Modifier.fillMaxWidth().clickable { onClick() },
        shape = RoundedCornerShape(tokens.cardRadius),
        colors = CardDefaults.cardColors(
            containerColor = tokens.songCardBackground, contentColor = tokens.onSurface,
        ),
            border = androidx.compose.foundation.BorderStroke(1.dp, tokens.songCardBorderColor)) {
        Box(Modifier.fillMaxWidth()) {
            SourceStampRowWatermark(
                stampLabel,
                splitMerged = mergedStampMode ==
                    com.musicfusion.app.settings
                        .MergedStampMode.SPLIT)
            Column(modifier = Modifier.padding(tokens.cardPadding)) {
                Text(
                    item.name, fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    modifier = Modifier.padding(
                        end = if (mergedStampMode ==
                            com.musicfusion.app.settings
                                .MergedStampMode.SPLIT)
                            sourceStampReserveSplit(stampLabel)
                        else sourceStampReserve(stampLabel)),
                )
                val sub = listOfNotNull(
                    item.artists.joinToString(" / ")
                        .takeIf { it.isNotBlank() },
                    item.album,
                    item.childCount?.let { "$it 首" },
                ).joinToString(" · ")
                if (sub.isNotBlank()) {
                    Text(
                        sub, fontSize = tokens.captionSize,
                        color = tokens.onSurfaceMuted,
                    )
                }
            }
        }
    }
}

@Composable
private fun JellyfinSongRow(
    song: MergedTrackUi,
    stampLabel: String,
    mergedStampMode: com.musicfusion.app.settings
        .MergedStampMode =
        com.musicfusion.app.settings.MergedStampMode
            .MERGED,
    onPlay: () -> Unit,
) {
    val tokens = LocalMusicFusionTokens.current
    Card(
        modifier = Modifier.fillMaxWidth().clickable { onPlay() },
        shape = RoundedCornerShape(tokens.cardRadius),
        colors = CardDefaults.cardColors(
            containerColor = tokens.songCardBackground, contentColor = tokens.onSurface,
        ),
            border = androidx.compose.foundation.BorderStroke(1.dp, tokens.songCardBorderColor)) {
        Box(Modifier.fillMaxWidth()) {
            SourceStampRowWatermark(
                stampLabel,
                splitMerged = mergedStampMode ==
                    com.musicfusion.app.settings
                        .MergedStampMode.SPLIT)
            Column(modifier = Modifier.padding(tokens.cardPadding)) {
                Text(
                    song.title, fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    modifier = Modifier.padding(
                        end = if (mergedStampMode ==
                            com.musicfusion.app.settings
                                .MergedStampMode.SPLIT)
                            sourceStampReserveSplit(stampLabel)
                        else sourceStampReserve(stampLabel)),
                )
                val sub = listOfNotNull(
                    song.artistText.takeIf { it.isNotBlank() },
                    song.album,
                    song.durationText.takeIf { it.isNotBlank() },
                ).joinToString(" · ")
                if (sub.isNotBlank()) {
                    Text(
                        sub, fontSize = tokens.captionSize,
                        color = tokens.onSurfaceMuted,
                    )
                }
            }
        }
    }
}
