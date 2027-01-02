package com.musicfusion.app.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** fix101 印戳官方主色映射与标题避让预留。 */
class SourceStampColorsTest {
    @Test fun officialBrandColors() {
        assertEquals(SourceStampColors.NETEASE_RED,
            SourceStampColors.argbFor("网易云音乐"))
        assertEquals(SourceStampColors.QQ_YELLOW,
            SourceStampColors.argbFor("QQ音乐"))
        assertEquals(SourceStampColors.QISHUI_GREEN,
            SourceStampColors.argbFor("汽水音乐"))
        assertEquals(SourceStampColors.YINYUETAI_LIME,
            SourceStampColors.argbFor("音悦台"))
        assertEquals(SourceStampColors.KUGOU_BLUE,
            SourceStampColors.argbFor("酷狗音乐"))
        assertEquals(SourceStampColors.KUWO_ORANGE,
            SourceStampColors.argbFor("酷我音乐"))
        assertEquals(SourceStampColors.MIGU_PINK,
            SourceStampColors.argbFor("咪咕音乐"))
        assertEquals(SourceStampColors.BILIBILI_PURPLE,
            SourceStampColors.argbFor("B站"))
    }

    @Test fun miguAndBilibiliDistinct() {
        assertNotEquals(SourceStampColors.argbFor("咪咕音乐"),
            SourceStampColors.argbFor("哔哩哔哩"))
    }

    @Test fun localNasOnlineAndMultiSource() {
        assertEquals(SourceStampColors.LOCAL_TEAL,
            SourceStampColors.argbFor("本地音乐"))
        assertEquals(SourceStampColors.NAS_INDIGO,
            SourceStampColors.argbFor("NAS曲库"))
        assertEquals(SourceStampColors.NAS_INDIGO,
            SourceStampColors.argbFor("五音不全服务器"))
        assertEquals(SourceStampColors.ONLINE_GREY,
            SourceStampColors.argbFor("在线音乐"))
        // 多来源拼接取首个定色
        assertEquals(SourceStampColors.NETEASE_RED,
            SourceStampColors.argbFor("网易云音乐·QQ音乐"))
    }

    @Test fun unknownPluginStableColor() {
        val a = SourceStampColors.argbFor("某插件")
        assertEquals(a, SourceStampColors.argbFor("某插件"))
        assertNotEquals(SourceStampColors.ONLINE_GREY, a)
    }

    @Test fun strongContrastOnColor() {
        // fix130 平台色实底+黑/白字，对比度保底 4.5
        for (label in listOf("网易云音乐", "QQ音乐", "汽水音乐",
            "音悦台", "酷狗音乐", "酷我音乐", "咪咕音乐", "B站",
            "本地音乐", "NAS曲库", "在线音乐", "全部", "某插件")) {
            assertTrue(label, SourceStampColors.contrastRatio(
                SourceStampColors.argbFor(label),
                SourceStampColors.onArgbFor(label)) >= 4.5)
        }
        assertEquals(SourceStampColors.ON_LIGHT,
            SourceStampColors.onArgbFor("QQ音乐"))
        assertEquals(SourceStampColors.ON_DARK,
            SourceStampColors.onArgbFor("NAS曲库"))
    }

    @Test fun reserveScalesAndCaps() {
        assertEquals(0, SourceStampColors.reserveDp(""))
        assertTrue(SourceStampColors.reserveDp("网易云音乐") >
            SourceStampColors.reserveDp("QQ音乐"))
        assertEquals(132,
            SourceStampColors.reserveDp("网易云音乐·QQ音乐·酷狗音乐"))
    }

    @Test fun longNameStampNotClipped() {
        // fix109 长名截断+缩字；fix114 上内缩固定8dp
        // （-10°左端下沉由行高吸收，大内缩反而裁底）
        assertEquals(12, SourceStampColors
            .displayLabel("拾光·酷我音乐（夏·立夏）").length)
        assertEquals(10, SourceStampColors
            .fontSp("拾光·酷我音乐（夏·立夏）"))
        assertEquals(12, SourceStampColors.fontSp("网易云音乐"))
        assertEquals(8, SourceStampColors
            .topInsetDp("拾光·酷我音乐（夏·立夏）"))
        assertEquals(8, SourceStampColors.topInsetDp("B站"))
    }

    @Test fun splitLabelsLongestFirstAndChartShort() {
        // fix268 拆分逐行最长上最短下
        assertEquals(
            listOf("网易云音乐", "QQ音乐", "酷狗音乐"),
            SourceStampColors.splitLabels(
                "QQ音乐·网易云音乐·酷狗音乐"))
        assertEquals(
            SourceStampColors.reserveDp("网易云音乐"),
            SourceStampColors.reserveDpSplit(
                "QQ音乐·网易云音乐"))
        // 榜单水平并排去「音乐」后缀
        assertEquals("网易云",
            SourceStampColors.chartShortLabel("网易云音乐"))
        assertEquals("QQ",
            SourceStampColors.chartShortLabel("QQ音乐"))
        assertEquals("酷狗",
            SourceStampColors.chartShortLabel("酷狗音乐"))
        assertEquals("汽水",
            SourceStampColors.chartShortLabel("汽水音乐"))
        assertEquals("B站",
            SourceStampColors.chartShortLabel("B站"))
    }

    @Test fun sortStampLabelsKeepsSubcategory() {
        // fix279 按来源标签列表排，含「·」子分类不拆碎
        assertEquals(
            listOf("酷狗音乐·拾光", "网易云音乐", "qq"),
            SourceStampColors.sortStampLabels(
                listOf("qq", "酷狗音乐·拾光", "网易云音乐",
                    "酷狗音乐·拾光", " ")))
        assertEquals(
            SourceStampColors.reserveDp("酷狗音乐·拾光"),
            SourceStampColors.reserveDpSplitLabels(
                listOf("qq", "酷狗音乐·拾光")))
        assertEquals(emptyList<String>(),
            SourceStampColors.sortStampLabels(emptyList()))
    }
}
