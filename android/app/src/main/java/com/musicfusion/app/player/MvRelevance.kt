package com.musicfusion.app.player

/**
 * fix98 MV 候选相关性打分（纯逻辑，JVM 单测覆盖）。
 *
 * 真机反馈：播放详情切 MV 的候选列表不相关——歌名匹配歌手
 * 不匹配、或歌手匹配歌名不匹配，混排冒充本曲 MV。口径：
 * 歌名+歌手双匹配置顶标「本曲MV」；仅歌名标「同名不同歌手」；
 * 仅歌手标「同歌手其他MV」；都不匹配标「相关结果」排最后。
 * 归一化：大小写/空格/标点、括号后缀（(Live版)【官方MV】等）、
 * 常见后缀词（Live版/Official MV/官方版/MV）剥离后比较。
 */
enum class MvMatchKind(val label: String, val score: Int) {
    EXACT("本曲MV", 100),
    TITLE_ONLY("同名不同歌手", 60),
    ARTIST_ONLY("同歌手其他MV", 40),
    NONE("相关结果", 0),
}

/** 标题/歌手归一化：小写、去括号段、去后缀词、只留字母数字汉字。 */
internal fun normalizeMvText(raw: String): String {
    var s = raw.lowercase()
    // 括号段整体剥离：(Live版)（官方MV）【MV】[Official]
    s = s.replace(Regex("[\\(（【\\[][^)）】\\]]*[\\)）】\\]]"), " ")
    // 常见后缀词（剥离后仍可能残留分隔符，下一步统一清掉）
    for (suffix in listOf(
        "official music video", "official mv", "official video",
        "music video", "live版", "现场版", "官方版", "完整版",
        "高清版", "mv版", "live", "mv",
    )) {
        s = s.replace(suffix, " ")
    }
    return s.filter { it.isLetterOrDigit() }
}

/** 歌手归一化集合：多歌手逐个归一，空项丢弃。 */
internal fun normalizeMvArtists(artists: List<String>): Set<String> =
    artists.map { normalizeMvText(it) }.filter { it.isNotEmpty() }.toSet()

/**
 * 候选与当前曲的匹配分类。歌手为空（插件未给）时不判歌手匹配，
 * 只按歌名分级，避免无歌手信息冒充双匹配。
 */
fun classifyMvMatch(
    trackTitle: String,
    trackArtists: List<String>,
    candidateTitle: String,
    candidateArtists: List<String>,
): MvMatchKind {
    val normTrack = normalizeMvText(trackTitle)
    val normCand = normalizeMvText(candidateTitle)
    // fix128 标题包含匹配：候选标题常带歌手/节目名
    // （如「周深造物音乐缘计划」），归一后包含歌名即算
    // 歌名命中，不再只认完全相等
    val titleMatch = normTrack.isNotEmpty() &&
        (normTrack == normCand || normCand.contains(normTrack))
    val trackArtistSet = normalizeMvArtists(trackArtists)
    val candidateArtistSet = normalizeMvArtists(candidateArtists)
    // 歌手也可能只出现在候选标题里（插件未给 artists）
    val artistMatch = trackArtistSet.isNotEmpty() &&
        (candidateArtistSet.isNotEmpty() &&
            trackArtistSet.intersect(candidateArtistSet)
                .isNotEmpty() ||
            trackArtistSet.any { it.isNotEmpty() &&
                normCand.contains(it) })
    return when {
        titleMatch && artistMatch -> MvMatchKind.EXACT
        titleMatch -> MvMatchKind.TITLE_ONLY
        artistMatch -> MvMatchKind.ARTIST_ONLY
        else -> MvMatchKind.NONE
    }
}

/**
 * fix128 MV 搜索词回退链（真机《造物 (Live)》周深无候选）：
 * 原词 -> 剥 Live/括号后缀歌名+歌手 -> 剥后缀歌名 -> 歌手。
 * 平台 MV 库多按录音室版歌名建档，带 (Live) 搜不到；
 * 逐个试到有结果为止，宿主侧执行。
 */
fun mvSearchKeywords(
    keyword: String, title: String, artists: List<String>,
): List<String> {
    val stripped = title
        .replace(Regex("[\\(（【\\[][^)）】\\]]*[\\)）】\\]]"), " ")
        .replace(Regex("(?i)\\blive\\b"), " ")
        .replace(Regex("\\s+"), " ").trim()
    val artist = artists.joinToString(" ").trim()
    return listOf(
        keyword.trim(),
        listOf(stripped, artist).filter { it.isNotBlank() }
            .joinToString(" "),
        stripped,
        artist,
    ).filter { it.isNotBlank() }.distinct()
}
