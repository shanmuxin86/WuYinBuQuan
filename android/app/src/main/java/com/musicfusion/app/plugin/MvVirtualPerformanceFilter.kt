package com.musicfusion.app.plugin

/**
 * fix284 虚拟演奏类视频过滤（用户 2027-01-02 定版）。
 *
 * 背景：MV 详情「同歌名相关推荐」按歌名搜回钢琴卷帘式
 * 虚拟演奏/MIDI 演示视频（如《雨爱》首条），不是官方 MV，
 * 放 MV 推荐里不合适。
 *
 * 口径：虚拟演奏/钢琴卷帘/piano roll/Synthesia/扒谱演示等
 * 强特征直接过滤；MIDI/演奏演示/纯音乐演奏等弱特征过滤，
 * 但标题带官方 MV/Official/Live/现场/演唱会标记时豁免弱
 * 特征，不误杀官方 MV 与 Live。只看标题与简介，不看封面。
 *
 * 预留用途：这类资源不删通道，演奏底部页（v0.8）做扒谱/
 * 跟练素材时复用本判定反向筛选（isVirtualPerformance 为
 * true 即演奏素材候选），届时接演奏页搜索/推荐，勿删。
 */
object MvVirtualPerformanceFilter {

    /** 强特征：命中即虚拟演奏，官方/Live 标记不豁免。 */
    private val strongMarks = listOf(
        "虚拟演奏", "钢琴卷帘", "piano roll", "pianoroll",
        "synthesia", "扒谱演示", "扒谱视频", "midi演示",
        "midi 演示", "虚拟钢琴", "黑乐谱",
    )

    /** 弱特征：命中过滤，但官方/Live 标记豁免。 */
    private val weakMarks = listOf(
        "midi", "演奏演示", "纯音乐演奏", "扒谱",
        "钢琴演奏版", "纯钢琴版",
    )

    /** 官方/Live 标记：只豁免弱特征。 */
    private val officialMarks = listOf(
        "官方mv", "官方 mv", "official mv", "official video",
        "live", "现场版", "演唱会", "音乐现场",
    )

    fun isVirtualPerformance(
        title: String,
        description: String? = null,
    ): Boolean {
        val text = (title + " " + description.orEmpty())
            .lowercase()
        if (strongMarks.any { text.contains(it) }) return true
        if (officialMarks.any { text.contains(it) }) {
            return false
        }
        return weakMarks.any { text.contains(it) }
    }

    /** MV 推荐通道过滤：去掉虚拟演奏类，保留其余顺序。 */
    fun filterMvCandidates(
        list: List<MvCandidate>,
    ): List<MvCandidate> = list.filterNot {
        isVirtualPerformance(it.title, it.description)
    }

    /**
     * fix285 同歌名相关推荐强过滤。真机证据：《雨爱》首条
     * 卷帘条目标题/简介无任何关键词，歌手字段为空或上传者，
     * 关键词口径必然漏。无可判别信号时只保留同歌手条目
     * （歌手字段含当前歌手或标题含当前歌手）与官方/Live
     * 标记条目；无歌手、异歌手、无标记的同名条目一律不入
     * 相关推荐（官方 MV 必带歌手或官方标记，不误杀）。
     * 当前歌手为空时退回关键词过滤，不整段清空。
     */
    fun filterRelatedMvCandidates(
        list: List<MvCandidate>,
        artist: String,
    ): List<MvCandidate> {
        val base = filterMvCandidates(list)
        val who = artist.trim()
        if (who.isBlank()) return base
        return base.filter { c ->
            val text = (c.title + " " +
                c.description.orEmpty()).lowercase()
            c.artists.any {
                it.contains(who) || who.contains(it.trim())
            } || c.title.contains(who) ||
                officialMarks.any { text.contains(it) }
        }
    }
}
