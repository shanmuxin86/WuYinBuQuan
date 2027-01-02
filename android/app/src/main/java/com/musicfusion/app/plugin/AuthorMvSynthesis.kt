package com.musicfusion.app.plugin

/**
 * fix286 作者的更多 MV 跨插件合成（用户 2027-01-02 定版）。
 *
 * 背景：同一首歌不同来源「作者的更多 MV」结果不一样——
 * 网易云源能按作者查 MV，agg 源查不了为空，用户点同歌名
 * 推荐切到网易云源才发现。当前源为空时自动用其他 MV
 * 插件按作者搜 MV 合并去重，卡带来源印戳（pluginName）。
 *
 * 口径：只收作者相关条目（歌手字段含作者或标题含作者），
 * 虚拟演奏过滤，排除当前 MV 本身（同歌名核心词），
 * 跨插件同歌去重（歌名归一+作者）。
 */
object AuthorMvSynthesis {

    private fun coreTitle(title: String): String =
        title.substringBefore("(").substringBefore("（")
            .trim().lowercase()
            .replace(Regex("[\\s\\-—_·・:：/\\\\|]+"), "")

    /** 跨插件去重键：歌名核心归一 + 作者。 */
    fun dedupKey(candidate: MvCandidate, artist: String): String =
        coreTitle(candidate.title) + "|" + artist.trim().lowercase()

    /**
     * 单插件结果入选：虚拟演奏过滤 + 作者相关 +
     * 排除当前 MV（同歌名核心词即当前这支）。
     */
    fun accept(
        list: List<MvCandidate>,
        artist: String,
        currentTitle: String,
    ): List<MvCandidate> {
        val who = artist.trim()
        if (who.isBlank()) return emptyList()
        val currentCore = coreTitle(currentTitle)
        return MvVirtualPerformanceFilter
            .filterMvCandidates(list)
            .filter { c ->
                coreTitle(c.title) != currentCore &&
                    (c.artists.any {
                        it.contains(who) ||
                            who.contains(it.trim())
                    } || c.title.contains(who))
            }
    }
}
