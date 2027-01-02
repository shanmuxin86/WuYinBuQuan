package com.musicfusion.app.plugin

/**
 * fix287 MV 长标题歌名提取（用户 2027-01-02 要求）。
 *
 * 综艺长标题如「《快乐大本营》20200418期精彩回顾：
 * 朱正廷《旁观者》舞台首秀！」拿整串搜同歌名搜不到，
 * 提取《旁观者》再搜。规则：多个《》优先取与歌手相邻
 * 的，其次最后一个非节目名；提取失败回退原标题核心。
 */
object MvTitleSongExtractor {

    private val programMarks = listOf(
        "快乐大本营", "天天向上", "歌手", "蒙面唱将",
        "我是歌手", "中国好声音", "好声音", "跨界歌王",
        "声入人心", "乐队的夏天", "乘风破浪", "披荆斩棘",
        "青春有你", "创造营", "偶像练习生", "明日之子",
        "天赐的声音", "我们的歌", "时光音乐会", "声生不息",
        "你好星期六", "王牌对王牌", "奔跑吧", "极限挑战",
    )

    private val suffixMarks = listOf(
        "舞台首秀", "首秀舞台", "精彩回顾", "纯享版",
        "完整版", "高清版", "现场版", "live版",
    )

    fun extract(title: String, artist: String): String {
        val brackets = Regex("《([^》]{1,40})》")
            .findAll(title).toList()
        if (brackets.isNotEmpty()) {
            // 与歌手相邻：歌手名紧贴在《》前（间隔≤2字）
            if (artist.isNotBlank()) {
                brackets.firstOrNull { m ->
                    val before = title.substring(0, m.range.first)
                    before.trimEnd().endsWith(artist) ||
                        before.takeLast(artist.length + 2)
                            .contains(artist)
                }?.let { return clean(it.groupValues[1]) }
            }
            // 最后一个非节目名；节目名后常跟期数/回顾
            brackets.lastOrNull { m ->
                val name = m.groupValues[1].trim()
                val after = title.substring(
                    minOf(m.range.last + 1, title.length))
                programMarks.none { name.contains(it) } &&
                    !Regex("^\\s*\\d{6,8}期").containsMatchIn(after)
            }?.let { return clean(it.groupValues[1]) }
            // 全是节目名时取最后一个，不整段放弃
            return clean(brackets.last().groupValues[1])
        }
        // 无《》：去括号与舞台后缀，回退原标题核心
        var core = title.substringBefore("(")
            .substringBefore("（").trim()
        suffixMarks.forEach { core = core.removeSuffix(it).trim() }
        core = core.trim(' ', '!', '！', ':', '：', '-', '—')
        return core.ifBlank { title.trim() }
    }

    private fun clean(name: String): String {
        var s = name.trim()
        suffixMarks.forEach { s = s.removeSuffix(it).trim() }
        return s.ifBlank { name.trim() }
    }
}
