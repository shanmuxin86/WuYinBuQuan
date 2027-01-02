package com.musicfusion.app.player

/**
 * fix243 换源歌手严格校验（纯逻辑 JVM 单测覆盖）。
 *
 * 真机证据（2026-12-29）：推荐歌单第十二首网易云取链失败
 * 自动换源，播出男歌手版本而非姚晓棠女声、歌词全对不上。
 * 旧补源口径歌名相等+任一歌手重合即命中，同名翻唱/合唱
 * 混入时误放行。新口径：原曲每位歌手都必须在候选歌手
 * 列表中（候选可多出 featuring），且双方时长已知时差
 * 不超过 [MAX_DURATION_DIFF_MS]；原歌手为空才退时长判定，
 * 时长也缺失则拒绝（宁可跳下一首不播错歌）。
 */
object ArtistMatchLogic {
    const val MAX_DURATION_DIFF_MS = 10_000L

    fun normalize(value: String): String = value.lowercase()
        .replace(Regex("[\\s\\p{Punct}]+"), "")

    /** 拆分复合歌手串（A/B、A、B、A&B、A feat. B）。 */
    fun splitArtists(artists: List<String>): List<String> =
        artists.flatMap {
            it.split(Regex("[/、&]|feat\\.?|ft\\.?",
                RegexOption.IGNORE_CASE))
        }.map { normalize(it) }.filter { it.isNotEmpty() }

    fun strictMatch(
        originalArtists: List<String>,
        candidateArtists: List<String>,
        originalDurationMs: Long? = null,
        candidateDurationMs: Long? = null,
    ): Boolean {
        val durationOk = if (originalDurationMs != null &&
            candidateDurationMs != null &&
            originalDurationMs > 0 && candidateDurationMs > 0
        ) kotlin.math.abs(
            originalDurationMs - candidateDurationMs,
        ) <= MAX_DURATION_DIFF_MS else null
        val original = splitArtists(originalArtists)
        if (original.isEmpty()) return durationOk == true
        val candidate = splitArtists(candidateArtists).toSet()
        if (candidate.isEmpty()) return false
        if (!original.all { it in candidate }) return false
        return durationOk != false
    }

    /**
     * fix254 错歌校验：主源插件返回错链时元数据正确、
     * 歌手校验查不到，实际媒体时长与原曲差过大即判
     * 错歌/错版本拒绝换源。时长未知不误杀。
     */
    // fix288 实际媒体时长容差放宽：真机张国荣《当爱已成
    // 往事》列表时长5:02、可播专辑版4:38差24秒，旧10秒
    // 容差把同歌手可播版误判错歌拒绝换源、全失败跳歌；
    // MF等一会儿能播。不同专辑版前奏/尾奏差几十秒常见，
    // 歌手严格校验仍把关错歌手，试听短片段另有判定。
    const val MAX_MEDIA_DURATION_DIFF_MS = 35_000L

    fun isWrongTrackDuration(
        originalDurationMs: Long?,
        mediaDurationMs: Long,
    ): Boolean {
        val original = originalDurationMs ?: return false
        if (original <= 0 || mediaDurationMs <= 0) return false
        return kotlin.math.abs(original - mediaDurationMs) >
            MAX_MEDIA_DURATION_DIFF_MS
    }

    /**
     * fix255 伴奏错歌：换源候选是伴奏版（只有伴奏无
     * 人声）时标题/歌手/时长都对得上，旧校验全放行。
     * 候选标题或专辑带伴奏标记、原曲不带时判伴奏版
     * 拒绝；原曲本身带标记（用户就点伴奏版）不误杀。
     */
    private val accompanimentMarkers = listOf(
        "伴奏", "纯音乐", "消音", "去人声", "无人声",
        "instrumental", "karaoke", "offvocal",
        "backingtrack", "伴唱带",
    )

    fun isAccompanimentOnly(
        originalTitle: String,
        originalAlbum: String? = null,
        candidateTitle: String? = null,
        candidateAlbum: String? = null,
    ): Boolean {
        fun marked(vararg values: String?): Boolean {
            val joined = normalize(values.filterNotNull()
                .joinToString(" "))
            return accompanimentMarkers.any { it in joined }
        }
        if (marked(originalTitle, originalAlbum)) return false
        return marked(candidateTitle, candidateAlbum)
    }

    /** fix254 补源候选标题须与原曲一致（候选无标题不误杀）。
     * fix283 版本标注不误杀：于是（翻唱）/于是（Live）
     * 与于是同核心标题放行，歌手仍走 strictMatch 把关。 */
    fun titleMatches(
        originalTitle: String,
        candidateTitle: String?,
    ): Boolean {
        fun core(value: String): String {
            // 全角括号等中文标点 normalize 的 \p{Punct}
            // 不覆盖，先剥掉否则于是（翻唱）后缀对不上
            var t = normalize(value.replace(
                Regex("[，。、；：？！·・…—「」『』" +
                    "（）【】《》〈〉“”‘’]"), ""))
            val suffix = Regex(
                "(翻唱版?|live版?|现场版?|remix|伴奏版?)$")
            while (suffix.containsMatchIn(t)) {
                t = suffix.replace(t, "")
            }
            return t
        }
        val candidate = core(candidateTitle ?: "")
        if (candidate.isEmpty()) return true
        return candidate == core(originalTitle)
    }

    /**
     * fix283 注册身份错配判定：队列显示的原曲与取链将用
     * 的已注册 PluginTrack 不是同一首（同名不同歌手、
     * locator 碰撞后写覆盖、插件歌单条目 id 与元数据
     * 错配）时判错配拒绝该来源。真机证据：推荐歌单
     * 《于是》显示郑润泽、实际播出邓紫棋——主源 badge
     * 无歌手字段、strictMatch 只查换源候选，主源注册
     * 对象错配无人拦。双方歌手都已知才比歌手（合唱
     * 多出 featuring 放行），标题核心不一致直接错配。
     */
    fun identityMismatch(
        originalTitle: String,
        originalArtists: List<String>,
        registeredTitle: String?,
        registeredArtists: List<String>,
    ): Boolean {
        if (!titleMatches(originalTitle, registeredTitle)) {
            return true
        }
        if (splitArtists(originalArtists).isEmpty() ||
            splitArtists(registeredArtists).isEmpty()
        ) return false
        return !strictMatch(originalArtists, registeredArtists)
    }
}
