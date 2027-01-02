package com.musicfusion.app.plugin

import org.junit.Assert.assertEquals
import org.junit.Test

/** fix286 作者更多 MV 跨插件合成单测。 */
class AuthorMvSynthesisTest {

    private fun c(
        title: String, artists: List<String> = emptyList(),
    ) = MvCandidate(
        platformMvId = title, title = title, artists = artists)

    @Test
    fun acceptAuthorRelatedOnly() {
        val out = AuthorMvSynthesis.accept(
            listOf(
                c("雅俗共赏", listOf("许嵩")),
                c("幻听 - 许嵩"),
                c("无关歌曲", listOf("别人")),
                c("天龙八部之宿敌", listOf("许嵩")),
                c("素颜 虚拟演奏", listOf("许嵩")),
            ), "许嵩", "天龙八部之宿敌")
        assertEquals(
            listOf("雅俗共赏", "幻听 - 许嵩"),
            out.map { it.title })
    }

    @Test
    fun dedupKeySameSongAcrossPlugins() {
        assertEquals(
            AuthorMvSynthesis.dedupKey(
                c("雅俗共赏", listOf("许嵩")), "许嵩"),
            AuthorMvSynthesis.dedupKey(
                c("雅俗共赏 (官方MV)", listOf("许嵩")), "许嵩"))
    }
}
