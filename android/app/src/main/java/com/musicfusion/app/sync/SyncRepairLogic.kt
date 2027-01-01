package com.musicfusion.app.sync

/** fix266子项8定版 修复明细条目（哪首/为何/怎么修）。 */
data class SyncDiffItem(
    val id: String,
    val title: String,
    val artists: List<String> = emptyList(),
    val reason: String,
    val repairAction: String,
    /** fix266复核阻断4 重复收藏区分信息（来源/时长/收藏时刻）。 */
    val sourceLabel: String = "",
    val durationMs: Long? = null,
    val favoritedAt: String = "",
)

/** 本地重复收藏组（同歌名+歌手多条，用户决定去重）。 */
data class DuplicateFavoriteGroup(
    val title: String,
    val artists: List<String>,
    val recordingIds: List<String>,
    /** 成员明细与 recordingIds 同序；fix272 逐首由用户勾选保留/移除，系统不预定。 */
    val members: List<SyncDiffItem> = emptyList(),
)

/**
 * fix266子项8定版 不一致修复报告：逐条定位收藏/
 * 下载哪首缺失、重复、被跳过或模糊合并；修复只在
 * 用户确认后执行，不静默合并/不静默改本地。
 */
data class SyncRepairReport(
    val favoriteMissingOnServer: List<SyncDiffItem> =
        emptyList(),
    val favoriteExtraOnServer: List<SyncDiffItem> =
        emptyList(),
    val downloadMissingOnServer: List<SyncDiffItem> =
        emptyList(),
    val downloadTaskMissingOnServer: List<SyncDiffItem> =
        emptyList(),
    val downloadExtraOnServer: List<SyncDiffItem> =
        emptyList(),
    val duplicateFavorites: List<DuplicateFavoriteGroup> =
        emptyList(),
    val mergedDetails: List<SyncDiffItem> = emptyList(),
    val skippedDetails: List<SyncDiffItem> = emptyList(),
    val matchQueuePending: Int = 0,
) {
    val inconsistent: Boolean
        get() = favoriteMissingOnServer.isNotEmpty() ||
            favoriteExtraOnServer.isNotEmpty() ||
            downloadMissingOnServer.isNotEmpty() ||
            downloadTaskMissingOnServer.isNotEmpty() ||
            downloadExtraOnServer.isNotEmpty() ||
            // fix268 重复收藏也算不一致（旧口径不计，
            // 没勾选去重只修下载后仍不一致却报一致）
            duplicateFavorites.isNotEmpty()

    /** 差异签名：同一差异只自动弹一次确认。 */
    val signature: String
        get() = listOf(
            favoriteMissingOnServer.map { it.id },
            favoriteExtraOnServer.map { it.id },
            downloadMissingOnServer.map { it.id },
            downloadTaskMissingOnServer.map { it.id },
            downloadExtraOnServer.map { it.id },
            duplicateFavorites.map {
                it.recordingIds.joinToString(",")
            },
        ).flatten().joinToString("|")
}

object SyncRepairLogic {

    fun normalizeKey(title: String, artists: List<String>):
        String {
        fun norm(value: String) = value.lowercase()
            .replace(Regex("[\\s\\p{Punct}·・]+"), "")
        return norm(title) + "|" +
            artists.map { norm(it) }.filter { it.isNotEmpty() }
                .sorted().joinToString(",")
    }

    /**
     * 本地收藏同歌名+歌手多条=重复组（逐组明示）。
     * fix266复核阻断4：空标题（归一后为空）不分组——
     * 空标题+空/同歌手的不同歌会被误并一组，勾选
     * 去重误删；无歌名无从确认同曲，不进去重组。
     */
    fun duplicateFavorites(
        favorites: List<SyncDiffItem>,
    ): List<DuplicateFavoriteGroup> =
        favorites.filter {
            normalizeKey(it.title, emptyList())
                .substringBefore("|").isNotEmpty()
        }.groupBy {
            normalizeKey(it.title, it.artists)
        }.values.filter { it.size > 1 }
            .map { group ->
                DuplicateFavoriteGroup(
                    title = group.first().title,
                    artists = group.first().artists,
                    recordingIds = group.map { it.id },
                    members = group,
                )
            }

    /**
     * fix266复核阻断1：重提下载命中服务端 duplicate
     * （NAS 库已有同曲文件、任务表无此任务）视为已
     * 修复——记录上行后 hasRecord=true/hasTask=false
     * 是对齐终态，不再计 taskMissing，否则每次修复
     * 都重复报同一条死循环。
     */
    fun taskMissingExcludingDuplicateConfirmed(
        taskMissing: List<SyncDiffItem>,
        duplicateConfirmedIds: Set<String>,
    ): List<SyncDiffItem> =
        taskMissing.filter { it.id !in duplicateConfirmedIds }

    /**
     * fix266复核阻断3：修复前预记缺失收藏 revive，
     * 本批上行即以新时刻越过服务器墓碑 LWW，一次
     * 修复对齐（旧口径 syncNow 旧 createdAt 被挡、
     * pull 才记 revive，须点第二次）。用户勾选去重
     * 的 id 与本地已不存在的 id 不预记（不复活本机
     * 已取消/已去重收藏）。
     */
    fun reviveIdsForRepair(
        missingFavoriteIds: List<String>,
        dedupeIds: Collection<String>,
        localFavoriteIds: Set<String>,
    ): Set<String> =
        missingFavoriteIds.filter {
            it in localFavoriteIds && it !in dedupeIds
        }.toSet()

    /**
     * fix268 修复后仍不一致条数：五类差异+重复
     * 收藏组（未勾选去重的组仍不一致，须明示
     * 不能报已一致）。
     */
    fun remainingInconsistent(
        report: SyncRepairReport,
    ): Int = report.favoriteMissingOnServer.size +
        report.favoriteExtraOnServer.size +
        report.downloadMissingOnServer.size +
        report.downloadTaskMissingOnServer.size +
        report.downloadExtraOnServer.size +
        report.duplicateFavorites.size

    /** 重复收藏成员区分文案：来源/时长/收藏时刻。 */
    fun memberDetailText(item: SyncDiffItem): String {
        val duration = item.durationMs?.takeIf { it > 0 }
            ?.let {
                val totalSec = it / 1000
                "%d:%02d".format(totalSec / 60, totalSec % 60)
            } ?: "时长未知"
        val favorited = item.favoritedAt
            .replace("T", " ").take(16)
            .ifBlank { "收藏时刻未知" }
        val source = item.sourceLabel.ifBlank { "来源未知" }
        return "来源 $source · 时长 $duration · 收藏于 $favorited"
    }

    fun missingOnServer(
        local: List<SyncDiffItem>, serverIds: Set<String>,
    ): List<SyncDiffItem> =
        local.filter { it.id !in serverIds }

    fun extraOnServer(
        server: List<SyncDiffItem>, localIds: Set<String>,
    ): List<SyncDiffItem> =
        server.filter { it.id !in localIds }
}
