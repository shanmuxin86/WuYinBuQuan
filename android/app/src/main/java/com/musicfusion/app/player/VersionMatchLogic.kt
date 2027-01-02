package com.musicfusion.app.player

/**
 * fix293 找版纯逻辑（JVM 单测覆盖）：候选打分排序、
 * 元数据/媒体验真、搜索歌手排序、等待策略、黑名单过期。
 *
 * 背景（用户定版）：主源失败/被拒后不排除整个插件、
 * 不只试每插件第一条；常用插件同歌名同歌手候选全拿
 * （每插件上限 5 条），按时长最接近原曲优先排序，
 * DJ/混音/remix/串烧/伴奏沉底并在验真时拒绝，
 * 媒体时长差原曲 >10 秒或 <45 秒试听拒绝，
 * 拒一个试下一个。验收硬线：《当爱已成往事》张国荣
 * 独唱约 5:02（302 秒）播出或明示找不到；4:38
 * （278 秒）原唱合唱、0:13 试听、酷我 DJ 版任一
 * 播出算没过。
 */
object VersionMatchLogic {

    /** 每插件候选上限（同歌名同歌手全拿，封顶防刷屏）。 */
    const val MAX_CANDIDATES_PER_PLUGIN = 5

    /** 媒体/元数据时长与原曲容差（秒级错版信号）。 */
    const val MAX_DURATION_DIFF_MS = 10_000L

    /** 短于此的媒体判试听/权限提示片段（原曲本身短不误杀）。 */
    const val TRIAL_CLIP_MAX_MS = 45_000L

    /** 整轮找版预算封顶（主源失败后起算）。 */
    const val FIND_VERSION_BUDGET_MS = 30_000L

    /** 错版黑名单有效期（约 30 天，过期自动失效）。 */
    const val BLACKLIST_TTL_MS = 30L * 24 * 60 * 60 * 1000

    /** 歌单/榜单打开预验前两首，第一首卡住短宽限后跳过。 */
    const val PREVERIFY_COUNT = 2
    const val FIRST_TRACK_GRACE_MS = 3_000L

    enum class RejectReason(val label: String) {
        TRIAL_CLIP("试听片段"),
        DURATION_DIFF("时长与原曲不一致"),
        BAD_VERSION("DJ/混音/串烧/伴奏版"),
        WRONG_ARTIST("歌手不一致"),
        WRONG_TITLE("歌名不一致"),
        BLACKLISTED("已标记错版"),
        USER_MARKED("用户标记不是要的版本"),
    }

    /** 候选打分输入（与插件/来源解耦，纯逻辑可测）。 */
    data class Candidate(
        val locator: String,
        val title: String?,
        val artists: List<String>,
        val album: String?,
        val durationMs: Long?,
        /** 常用插件序（越小越优先），同分 tiebreak。 */
        val pluginOrder: Int = 0,
        /** 插件内原始序，同分 tiebreak。 */
        val indexInPlugin: Int = 0,
    )

    private val badVersionMarkers = listOf(
        "dj", "混音", "remix", "串烧", "伴奏", "纯音乐",
        "消音", "去人声", "无人声", "instrumental",
        "karaoke", "offvocal", "backingtrack", "伴唱带",
        "电音版", "慢摇", "dj版", "remix版",
    )

    private fun normalize(value: String?): String =
        ArtistMatchLogic.normalize(value.orEmpty())

    /**
     * DJ/混音/remix/串烧/伴奏版判定：候选标题/专辑带
     * 标记、原曲不带时判坏版本；原曲本身带标记
     * （用户就点 DJ 版）不误杀。
     */
    fun isBadVersion(
        originalTitle: String,
        originalAlbum: String?,
        candidateTitle: String?,
        candidateAlbum: String?,
    ): Boolean {
        val original = normalize(originalTitle) +
            normalize(originalAlbum)
        if (badVersionMarkers.any { normalize(it) in original }) {
            return false
        }
        val candidate = normalize(candidateTitle) +
            normalize(candidateAlbum)
        return badVersionMarkers.any {
            normalize(it) in candidate
        }
    }

    /**
     * 候选元数据验真（取链前并行可查）：坏版本、
     * 试听时长（元数据 <45 秒且原曲明显更长）、
     * 时长差原曲 >10 秒依次拒绝；时长未知不误杀
     * （媒体时长起播前复核兜底）。返回 null=通过。
     */
    fun verifyMetadata(
        originalTitle: String,
        originalAlbum: String?,
        originalDurationMs: Long?,
        candidate: Candidate,
    ): RejectReason? {
        if (isBadVersion(originalTitle, originalAlbum,
                candidate.title, candidate.album)) {
            return RejectReason.BAD_VERSION
        }
        val cand = candidate.durationMs
        val orig = originalDurationMs
        if (cand != null && cand > 0) {
            if (cand < TRIAL_CLIP_MAX_MS &&
                (orig == null || orig >= 90_000L)) {
                return RejectReason.TRIAL_CLIP
            }
            if (orig != null && orig > 0 &&
                kotlin.math.abs(orig - cand) >
                    MAX_DURATION_DIFF_MS) {
                return RejectReason.DURATION_DIFF
            }
        }
        return null
    }

    /**
     * 媒体时长验真（起播前）：<45 秒试听拒绝
     * （原曲本身 <90 秒不误杀短歌）、差原曲 >10 秒
     * 错版拒绝。媒体时长未知（<=0）不误杀。
     * 注意按原曲时长比，不按候选自身时长比——
     * 278 秒错版元数据自洽也拦（fix289 旧口径放行）。
     */
    fun verifyMediaDuration(
        originalDurationMs: Long?,
        mediaDurationMs: Long,
    ): RejectReason? {
        if (mediaDurationMs <= 0) return null
        val orig = originalDurationMs
        if (mediaDurationMs < TRIAL_CLIP_MAX_MS &&
            (orig == null || orig >= 90_000L)) {
            return RejectReason.TRIAL_CLIP
        }
        if (orig != null && orig > 0 &&
            kotlin.math.abs(orig - mediaDurationMs) >
                MAX_DURATION_DIFF_MS) {
            return RejectReason.DURATION_DIFF
        }
        return null
    }

    /**
     * 候选打分（越小越优先）：坏版本沉底；时长差
     * 原曲越小越前（302 秒正版在 278 秒错版之前）；
     * 完整时长（差 <=10 秒且 >=45 秒）加分档；
     * 专辑与原曲一致加分；时长未知排已知之后；
     * 常用插件序/插件内序 tiebreak 保稳定。
     */
    fun score(
        originalTitle: String,
        originalAlbum: String?,
        originalDurationMs: Long?,
        candidate: Candidate,
    ): Long {
        var s = 0L
        if (isBadVersion(originalTitle, originalAlbum,
                candidate.title, candidate.album)) {
            s += 1_000_000_000L
        }
        val cand = candidate.durationMs
        val orig = originalDurationMs
        when {
            cand != null && cand > 0 && orig != null && orig > 0 -> {
                val diff = kotlin.math.abs(orig - cand)
                // 完整时长档：差<=10秒且非试听，整档靠前
                if (diff > MAX_DURATION_DIFF_MS ||
                    cand < TRIAL_CLIP_MAX_MS) {
                    s += 100_000_000L
                }
                s += diff
            }
            cand != null && cand > 0 -> {
                // 原曲时长未知：完整时长优先、试听沉底
                if (cand < TRIAL_CLIP_MAX_MS) {
                    s += 100_000_000L
                }
                s += 50_000_000L
            }
            else -> s += 200_000_000L
        }
        // 专辑完整加分：与原曲专辑一致减分（不越时长档）
        val album = normalize(candidate.album)
        if (album.isNotEmpty() &&
            album == normalize(originalAlbum)) {
            s -= 5_000L
        }
        s += candidate.pluginOrder * 100L +
            candidate.indexInPlugin
        return s
    }

    /** 候选池排序（打分升序，稳定）。 */
    fun rank(
        originalTitle: String,
        originalAlbum: String?,
        originalDurationMs: Long?,
        candidates: List<Candidate>,
    ): List<Candidate> = candidates.sortedBy {
        score(originalTitle, originalAlbum,
            originalDurationMs, it)
    }

    /**
     * 搜索带歌手名排序键：查询含某歌手名时同歌手
     * 置顶（0）、异歌手降序（1）不删除；查询不带
     * 任何候选歌手名时全 0 保持原序。
     */
    fun searchArtistRank(
        query: String,
        artists: List<String>,
    ): Int {
        val q = normalize(query)
        if (q.isEmpty()) return 0
        val names = ArtistMatchLogic.splitArtists(artists)
        return if (names.any { it.isNotEmpty() && it in q }) 0
        else 1
    }

    /** 查询是否带任一候选歌手名（决定是否启用歌手排序）。 */
    fun queryNamesArtist(
        query: String,
        allArtists: List<List<String>>,
    ): Boolean {
        val q = normalize(query)
        if (q.isEmpty()) return false
        return allArtists.any { artists ->
            ArtistMatchLogic.splitArtists(artists)
                .any { it.isNotEmpty() && it in q }
        }
    }

    /** 等待策略（设置›播放›找版设置）。 */
    enum class WaitStrategy(val label: String) {
        AUTO_SKIP("自动跳过"),
        ASK("等太久问我"),
        KEEP_FINDING("一直找到为止"),
    }

    enum class WaitAction { KEEP_WAITING, PROMPT, AUTO_SKIP }

    /**
     * 找版等待决策（纯逻辑）：只管手动点播前台找版
     * 阶段；歌单连播/后台/锁屏绝不弹窗（PROMPT 只在
     * manual && foreground && ASK && 超上限时）；
     * AUTO_SKIP 超上限自动跳过明示；KEEP_FINDING
     * 一直找不打扰。连播（非手动）一律继续等本轮
     * 预算内结果，失败由全失败跳歌口径处理。
     */
    fun waitAction(
        strategy: WaitStrategy,
        manual: Boolean,
        foreground: Boolean,
        elapsedMs: Long,
        limitMs: Long,
    ): WaitAction {
        if (!manual || elapsedMs < limitMs) {
            return WaitAction.KEEP_WAITING
        }
        return when (strategy) {
            WaitStrategy.KEEP_FINDING ->
                WaitAction.KEEP_WAITING
            WaitStrategy.ASK ->
                if (foreground) WaitAction.PROMPT
                else WaitAction.KEEP_WAITING
            WaitStrategy.AUTO_SKIP -> WaitAction.AUTO_SKIP
        }
    }

    /** 黑名单条目是否仍有效（约 30 天过期）。 */
    fun blacklistActive(
        markedAtMs: Long,
        nowMs: Long,
    ): Boolean = nowMs - markedAtMs < BLACKLIST_TTL_MS

    /** 已验证来源/黑名单共用歌曲键（歌名+歌手归一）。 */
    fun songKey(title: String, artists: List<String>): String =
        normalize(title) + "|" +
            ArtistMatchLogic.splitArtists(artists)
                .sorted().joinToString(",")

    /**
     * 熔断计数去重键：同曲同插件多候选失败只计一次
     * （候选池一插件 5 条全失败不连计 5 次误熔断）。
     */
    fun breakerCountKey(
        songKey: String,
        pluginId: String,
    ): String = "$songKey|$pluginId"
}
