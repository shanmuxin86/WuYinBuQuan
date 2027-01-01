package com.musicfusion.app.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DiscoverBatchTest {
    @Test fun windowBatchStepsByVisibleCards() {
        // fix261 步进2：每批换掉可见前两张，窗口6可横滑
        val list = (0 until 18).toList()
        assertEquals((0 until 6).toList(),
            windowBatch(list, 0).map { it.value })
        assertEquals((2 until 8).toList(),
            windowBatch(list, 1).map { it.value })
        assertEquals((4 until 10).toList(),
            windowBatch(list, 2).map { it.value })
        // 原索引保留供点卡映射
        assertEquals(windowBatch(list, 1).map { it.value },
            windowBatch(list, 1).map { it.index })
    }

    @Test fun firstTwoVisibleAlwaysChange() {
        // 池>2 时任意相邻批次首卡与第二张都不同
        for (size in 3..20) {
            val list = (0 until size).toList()
            for (batch in 0 until DiscoverBatchLogic.period(size)) {
                val cur = windowBatch(list, batch)
                    .take(2).map { it.value }
                val next = windowBatch(list, batch + 1)
                    .take(2).map { it.value }
                if (batch + 1 < DiscoverBatchLogic.period(size)) {
                    assertTrue(cur[0] != next[0])
                    assertTrue(cur[1] != next[1] || size == 3)
                }
            }
        }
    }

    @Test fun poolWithinStepShowsAllUnchanged() {
        assertEquals(listOf(0, 1),
            windowBatch(listOf(0, 1), 1).map { it.value })
        assertEquals(emptyList<Int>(),
            windowBatch(emptyList<Int>(), 3).map { it.value })
        // 池3步进2：偏移2环绕，首卡必变
        assertEquals(listOf(2, 0, 1),
            windowBatch(listOf(0, 1, 2), 1).map { it.value })
    }

    @Test fun changedCountCountsOnlyNewVisibleCards() {
        val list = (0 until 18).map { "card$it" }
        val before = DiscoverBatchLogic.frontIdentities(
            list, 0) { it }
        val after = DiscoverBatchLogic.frontIdentities(
            list, 1) { it }
        assertEquals(listOf("card0", "card1"), before)
        assertEquals(listOf("card2", "card3"), after)
        assertEquals(2, DiscoverBatchLogic.changedCount(
            before, after))
        // 池中重复卡：下一批身份与当前相同，换了 0 张
        val dup = List(12) { "same" }
        assertEquals(0, DiscoverBatchLogic.changedCount(
            DiscoverBatchLogic.frontIdentities(dup, 0) { it },
            DiscoverBatchLogic.frontIdentities(dup, 1) { it }))
        assertEquals("card2", DiscoverBatchLogic.firstIdentity(
            list, 1, 6) { it })
    }

    @Test fun poolsThreeToSixAllSectionCombosChange() {
        // fix261小修 B1：池 3–6 窗口 6 集合整池不变，
        // 旧计数恒 0 否决首卡必变、误报已是全部；
        // 改按可见前两张逐位计数后三段全组合每段必换
        for (pl in 3..6) for (mv in 3..6) for (ch in 3..6) {
            val pools = listOf(pl, mv, ch)
            val sections = pools.map { size ->
                (0 until size).map { "card$it" }
            }
            val maxPeriod = pools.maxOf {
                DiscoverBatchLogic.period(it)
            }
            for (batch in 0 until maxPeriod) {
                val changed = sections.map { list ->
                    DiscoverBatchLogic.changedCount(
                        DiscoverBatchLogic.frontIdentities(
                            list, batch) { it },
                        DiscoverBatchLogic.frontIdentities(
                            list, batch + 1) { it })
                }
                // 每段首卡必变、前两张逐位全变，不被计数否决
                assertEquals(listOf(2, 2, 2), changed)
                val msg = DiscoverBatchLogic.batchMessage(
                    pools, changed)
                assertEquals(
                    "已换一批：歌单换了2张 · MV换了2张" +
                        " · 榜单换了2张", msg)
                assertFalse(msg.contains("已是全部"))
            }
        }
    }

    @Test fun batchMessageMixedPoolsWording() {
        // fix261小修 混合池 [18,6,20]：池 6 的 MV 段
        // 同样报换了几张，不报已是全部
        assertEquals(
            "已换一批：歌单换了2张 · MV换了2张 · 榜单换了2张",
            DiscoverBatchLogic.batchMessage(
                listOf(18, 6, 20), listOf(2, 2, 2)))
        // 已是全部只对池≤2 的段
        assertEquals(
            "已换一批：歌单换了2张 · MV已是全部 · 榜单换了2张",
            DiscoverBatchLogic.batchMessage(
                listOf(18, 2, 20), listOf(2, 0, 2)))
        // 池>2 但身份重复没换出新卡：报无新卡不冒充见底
        assertEquals(
            "已换一批：歌单换了2张 · MV无新卡 · 榜单换了2张",
            DiscoverBatchLogic.batchMessage(
                listOf(18, 6, 20), listOf(2, 0, 2)))
        // 空段不报
        assertEquals(
            "已换一批：歌单换了2张 · 榜单已是全部",
            DiscoverBatchLogic.batchMessage(
                listOf(18, 0, 1), listOf(2, 0, 0)))
    }

    @Test fun refreshMessageExhaustedOnlyWhenAllPoolsSmall() {
        // 三段全池≤2 才报已是全部
        assertEquals(
            "已是全部 · 歌单2 MV1 榜单0",
            DiscoverBatchLogic.refreshMessage(
                listOf(2, 1, 0), listOf(0, 0, 0), "12:00:00"))
        // 池 3–6 重拉首卡未变：如实报首卡未变
        assertEquals(
            "已重新拉取 12:00:00 · 首卡未变" +
                "（歌单6 MV3 榜单20）",
            DiscoverBatchLogic.refreshMessage(
                listOf(6, 3, 20), listOf(0, 0, 0), "12:00:00"))
        // 有换卡走逐段报数+重拉时间
        assertEquals(
            "已换一批：歌单换了2张 · MV换了2张" +
                " · 榜单换了2张 · 已重新拉取 12:00:00",
            DiscoverBatchLogic.refreshMessage(
                listOf(18, 6, 20), listOf(2, 2, 2), "12:00:00"))
    }

    @Test fun poolExhaustedOnlyWhenAllPeriodsShown() {
        assertTrue(DiscoverBatchLogic.hasNextBatch(18, 0, 6))
        assertFalse(DiscoverBatchLogic.hasNextBatch(18, 8, 6))
        assertFalse(DiscoverBatchLogic.hasNextBatch(2, 0, 6))
        assertTrue(DiscoverBatchLogic.hasNextBatch(3, 0, 6))
        assertFalse(DiscoverBatchLogic.poolExhausted(
            playlistPool = 18, mvPool = 3, chartPool = 4,
            chartWindow = 4, batch = 0))
        assertTrue(DiscoverBatchLogic.poolExhausted(
            playlistPool = 2, mvPool = 2, chartPool = 2,
            chartWindow = 4, batch = 0))
    }

    @Test fun topicTemplatesSixWithCopyAndKind() {
        // fix262 六专题模板：标题/文案/取歌词齐全，
        // 热门歌手为歌手分组形态，其余歌曲列表
        val banners = DiscoverBannerLogic.DEFAULT_BANNERS
        assertEquals(
            listOf("每日推荐", "新歌速递", "热门歌曲",
                "热门歌手", "抖音热歌", "经典老歌"),
            banners.map { it.word })
        assertTrue(banners.all {
            it.copy.isNotBlank() &&
                it.searchKeyword.isNotBlank() &&
                it.id.isNotBlank()
        })
        assertEquals(
            DiscoverTopicKind.ARTISTS,
            banners.first { it.word == "热门歌手" }.kind)
        assertTrue(banners.filter { it.word != "热门歌手" }
            .all { it.kind == DiscoverTopicKind.SONGS })
        // NAS 自定义套同一模板：custom 标记+详情取歌词
        val custom = DiscoverBannerLogic.banners(
            listOf("专题·粤语金曲", "专题·粤语金曲"))
        assertEquals(1, custom.size)
        assertTrue(custom[0].custom)
        assertEquals("粤语金曲", custom[0].searchKeyword)
        // 无自定义回六模板
        assertEquals(banners, DiscoverBannerLogic.banners(
            emptyList()))
    }

    @Test fun topicBannerFirstCharCoverDefault() {
        // fix266追加：横幅封面默认专题标题首字，六专题
        // 每/新/热/热/抖/经，NAS 自定义同规则，空回落♪
        assertEquals(
            listOf("每", "新", "热", "热", "抖", "经"),
            DiscoverBannerLogic.DEFAULT_BANNERS.map {
                DiscoverBannerLogic.topicCoverFirstChar(it.word)
            })
        assertEquals("粤", DiscoverBannerLogic
            .topicCoverFirstChar(" 粤语金曲"))
        assertEquals("♪", DiscoverBannerLogic
            .topicCoverFirstChar("  "))
        // 横幅来源五选顺序（fix267 补上传图片）：
        // 首字默认/专题图/第一首歌/随机动态/上传图片；
        // 设置默认值=首字封面
        val src = com.musicfusion.app.settings
            .TopicBannerCoverSource.entries
        assertEquals(
            listOf("首字封面", "专题固定图",
                "第一首歌", "随机动态", "上传图片"),
            src.map { it.label })
        assertEquals(src[0], com.musicfusion.app.settings
            .DiscoverSourceSettings().topicBannerCoverSource)
        // 详情封面五选（fix267 补首字+上传图片）、
        // 默认自制固定图不变，与横幅来源独立设置
        assertEquals(5, com.musicfusion.app.settings
            .TopicDetailCoverMode.entries.size)
        assertEquals(
            listOf("专题固定图", "首字封面",
                "第一首歌", "随机动态", "上传图片"),
            com.musicfusion.app.settings
                .TopicDetailCoverMode.entries
                .map { it.label })
        assertEquals(
            com.musicfusion.app.settings
                .TopicDetailCoverMode.CUSTOM_ART,
            com.musicfusion.app.settings
                .DiscoverSourceSettings().topicDetailCoverMode)
        // 迁移：旧默认专题图/无存值切首字；手动选过
        // 第一首歌/随机动态保留；已迁移照存值可改回
        // 直接全限定调用迁移判定
        assertEquals(src[0], com.musicfusion.app.settings.resolveTopicBannerCoverSource("TOPIC_ART", false))
        assertEquals(src[0], com.musicfusion.app.settings.resolveTopicBannerCoverSource(null, false))
        assertEquals(src[2], com.musicfusion.app.settings.resolveTopicBannerCoverSource("FIRST_TRACK", false))
        assertEquals(src[3], com.musicfusion.app.settings.resolveTopicBannerCoverSource("RANDOM_TRACK", false))
        assertEquals(src[1], com.musicfusion.app.settings.resolveTopicBannerCoverSource("TOPIC_ART", true))
        assertEquals(src[0], com.musicfusion.app.settings.resolveTopicBannerCoverSource(null, true))
    }

    @Test fun chartStampPositionDefaultCenteredFirst() {
        // fix266 榜单卡印戳位置两选：与封面居中
        // （默认、排首个）/右上角，设置默认同状态
        val positions = com.musicfusion.app.settings
            .ChartStampPosition.entries
        assertEquals(
            listOf("与封面居中", "右上角"),
            positions.map { it.label })
        assertEquals(positions[0],
            com.musicfusion.app.settings
                .DiscoverSourceSettings().chartStampPosition)
    }

    @Test fun topicArtistsGroupedSingerThenHotSongs() {
        // 热门歌手：歌手→其热门歌相邻，出现多者在前
        val songs = listOf(
            "甲-1", "乙-1", "甲-2", "丙-1", "乙-2", "甲-3")
        val grouped = DiscoverBannerLogic.groupByArtist(
            songs) { it.substringBefore("-") }
        assertEquals(
            listOf("甲-1", "甲-2", "甲-3",
                "乙-1", "乙-2", "丙-1"),
            grouped)
    }

    @Test fun windowBatchCommonKeepsCommonPlatformSlots() {
        // fix265 换批常用保留：可见位平台固定常用序，
        // 只在平台内换内容，其他插件不顶替常用位
        val cards = listOf(
            "网易云1", "酷狗1", "QQ1", "汽水1",
            "网易云2", "酷狗2", "QQ2", "汽水2",
            "冷门1", "冷门2")
        val common = listOf("网易云", "酷狗", "QQ", "汽水")
        fun rank(c: String) =
            common.indexOfFirst { c.startsWith(it) }
        val batch0 = DiscoverBatchLogic.windowBatchCommon(
            cards, 0, commonRank = ::rank).map { it.value }
        assertEquals(cards.take(6), batch0)
        val batch1 = DiscoverBatchLogic.windowBatchCommon(
            cards, 1, commonRank = ::rank).map { it.value }
        // 平台位不变（网易/酷狗/QQ/汽水/网易/酷狗），
        // 内容换成各平台下一张，冷门不进可见位
        assertEquals(
            listOf("网易云2", "酷狗2", "QQ2", "汽水2",
                "网易云1", "酷狗1"),
            batch1)
        assertTrue(batch1.none { it.startsWith("冷门") })
        // 有效池只数常用；周期=各平台卡数最小公倍
        assertEquals(8, DiscoverBatchLogic
            .effectivePoolSize(cards, ::rank))
        assertEquals(2, DiscoverBatchLogic
            .batchPeriod(cards, ::rank))
        // 无常用信息回落整池轮换
        assertEquals(
            windowBatch(cards, 1).map { it.value },
            DiscoverBatchLogic.windowBatchCommon(
                cards, 1, commonRank = { -1 })
                .map { it.value })
        // 常用单卡见底：该位保持原卡不顶替，补位只
        // 在尾部
        val few = listOf("网易云1", "冷门1", "冷门2", "冷门3")
        assertEquals(
            listOf("网易云1", "冷门2", "冷门3", "冷门1"),
            DiscoverBatchLogic.windowBatchCommon(
                few, 1, window = 4, commonRank = ::rank)
                .map { it.value })
    }

    @Test fun windowIdentitiesCommonFrontSingleCardsStillBatch() {
        // fix265小修 A：前两平台各单卡保持原卡，后位
        // 平台多卡可轮换——全窗口判定应落批，只看
        // 前两张 changed=0 会永不落批转重拉
        val cards = listOf(
            "网易云1", "酷狗1", "QQ1", "汽水1",
            "QQ2", "汽水2")
        val common = listOf("网易云", "酷狗", "QQ", "汽水")
        fun rank(c: String) =
            common.indexOfFirst { c.startsWith(it) }
        val front0 = DiscoverBatchLogic
            .frontIdentitiesCommon(cards, 0, ::rank) { it }
        val front1 = DiscoverBatchLogic
            .frontIdentitiesCommon(cards, 1, ::rank) { it }
        assertEquals(listOf("网易云1", "酷狗1"), front0)
        assertEquals(front0, front1)
        assertEquals(0, DiscoverBatchLogic
            .changedCount(front0, front1))
        val win0 = DiscoverBatchLogic
            .windowIdentitiesCommon(cards, 0, 6, ::rank) { it }
        val win1 = DiscoverBatchLogic
            .windowIdentitiesCommon(cards, 1, 6, ::rank) { it }
        assertEquals(cards, win0)
        assertEquals(
            listOf("网易云1", "酷狗1", "QQ2", "汽水2",
                "QQ1", "汽水1"),
            win1)
        // 提示计数按全窗口：后四位全变报 4 张
        assertEquals(4, DiscoverBatchLogic
            .changedCount(win0, win1))
        // 榜单窗口参数（如 chartWindowOf=4）同口径
        assertEquals(2, DiscoverBatchLogic.changedCount(
            DiscoverBatchLogic.windowIdentitiesCommon(
                cards, 0, 4, ::rank) { it },
            DiscoverBatchLogic.windowIdentitiesCommon(
                cards, 1, 4, ::rank) { it }))
    }

    @Test fun pullTriggerStrictDoubleGate() {
        // fix265 轻滑短距不触发
        assertFalse(PullTriggerLogic.shouldTrigger(
            40f, 900L, 0f, false))
        // 拉满但按住时长不足（快速滑过）不触发
        assertFalse(PullTriggerLogic.shouldTrigger(
            80f, 200L, 0f, false))
        // 拉满+按住够但松手速度高（fling）不触发
        assertFalse(PullTriggerLogic.shouldTrigger(
            80f, 600L, 900f, false))
        // 双条件满+速度低才触发；刷新中不重复触发
        assertTrue(PullTriggerLogic.shouldTrigger(
            72f, 500L, 0f, false))
        assertFalse(PullTriggerLogic.shouldTrigger(
            80f, 600L, 0f, true))
        // fix266 滑溜取消：fling 惯性掺入/已收尾不触发，
        // 距离只许按住拖拽累计
        assertFalse(PullTriggerLogic.shouldTrigger(
            80f, 900L, 0f, false,
            dragOnlyAccumulated = false))
        assertTrue(PullTriggerLogic.shouldAccumulate(
            dragSource = true, pointerDown = true,
            gestureFinished = false))
        assertFalse(PullTriggerLogic.shouldAccumulate(
            dragSource = false, pointerDown = false,
            gestureFinished = false))
        assertFalse(PullTriggerLogic.shouldAccumulate(
            dragSource = true, pointerDown = true,
            gestureFinished = true))
        assertFalse(PullTriggerLogic.shouldAccumulate(
            dragSource = true, pointerDown = false,
            gestureFinished = false))
    }

    @Test fun topicCoverBackfillAndPlaceholderClean() {
        // fix263 同曲任一来源有封面即回填；同名不同
        // 歌手封面不一时不按歌名猜；真无封面保留空
        data class Row(
            val title: String, val artist: String,
            val cover: String?,
        )
        val rows = listOf(
            Row("晴天", "周杰伦", null),
            Row("晴天", "周杰伦", "cover-qingtian"),
            Row("同名歌", "甲", null),
            Row("同名歌", "乙", "cover-yi"),
            Row("同名歌", "丙", "cover-bing"),
            Row("无封面歌", "丁", null),
        )
        val filled = DiscoverBannerLogic.backfillCovers(
            rows,
            titleOf = { it.title },
            artistOf = { it.artist },
            coverOf = { it.cover },
            withCover = { row, cover ->
                row.copy(cover = cover)
            },
        )
        assertEquals("cover-qingtian", filled[0].cover)
        assertEquals(null, filled[2].cover)
        assertEquals(null, filled[5].cover)
        // 专题词占位判定（每日推荐第二行去占位）
        assertTrue(DiscoverBannerLogic.isTopicPlaceholder(
            "每日推荐", "每日推荐", "每日推荐"))
        assertFalse(DiscoverBannerLogic.isTopicPlaceholder(
            "周杰伦", "每日推荐", "每日推荐"))
        assertFalse(DiscoverBannerLogic.isTopicPlaceholder(
            null, "每日推荐", "每日推荐"))
    }

    @Test fun topicArtistGroupsTwoLevel() {
        // fix263 热门歌手一级列表：名+头像+首数，
        // 首数多者在前，头像取首曲封面
        data class Row(
            val artist: String, val cover: String?,
        )
        val groups = DiscoverBannerLogic.artistGroups(
            listOf(
                Row("周杰伦", null),
                Row("林俊杰", "cover-lin"),
                Row("周杰伦", "cover-zhou"),
                Row("周杰伦", "cover-zhou2"),
                Row("", "cover-x"),
            ),
            artistOf = { it.artist },
            coverOf = { it.cover },
        )
        assertEquals(2, groups.size)
        assertEquals("周杰伦", groups[0].name)
        assertEquals(3, groups[0].trackCount)
        assertEquals("cover-zhou", groups[0].coverUrl)
        assertEquals("林俊杰", groups[1].name)
        assertEquals(1, groups[1].trackCount)
    }

    @Test fun poolExhaustedUsesCommonEffectivePool() {
        // fix263审查B1 见底判定传常用有效池：全池
        // 很大但常用池≤步进时已见底（转重拉），
        // 不拿全池 size 误判未见底
        val cards = listOf("网易云1", "酷狗1") +
            (1..20).map { "冷门$it" }
        fun rank(c: String) = when {
            c.startsWith("网易云") -> 0
            c.startsWith("酷狗") -> 1
            else -> -1
        }
        val effective = DiscoverBatchLogic
            .effectivePoolSize(cards, ::rank)
        assertEquals(2, effective)
        assertTrue(DiscoverBatchLogic.poolExhausted(
            playlistPool = effective, mvPool = effective,
            chartPool = effective, chartWindow = 4,
            batch = 0))
        assertFalse(DiscoverBatchLogic.poolExhausted(
            playlistPool = cards.size, mvPool = cards.size,
            chartPool = cards.size, chartWindow = 4,
            batch = 0))
    }

    @Test fun topicMismatchFilterHotDouyinArtists() {
        // fix265 歌名包含专题词即剔（开头带任意后缀/
        // 中间包含都算）
        for (title in listOf(
            "#热门歌曲", "热门歌曲", "热门歌曲合集",
            "热门歌曲2025精选", "抖音热歌", "抖音热歌D版",
            "热门歌手", "热歌榜", "＃抖音热歌 串烧",
            "2025热门歌曲排行榜",
        )) {
            assertTrue(title, DiscoverBannerLogic
                .isTopicTitleMismatch(title, "hot"))
            assertTrue(title, DiscoverBannerLogic
                .isTopicTitleMismatch(title, "douyin"))
        }
        // 时长明确 0 剔（抖音 0:00 冒充条目），
        // null 未知不剔；热门歌手不按时长剔
        assertTrue(DiscoverBannerLogic
            .isTopicTitleMismatch("海屿你", "douyin", 0L))
        assertFalse(DiscoverBannerLogic
            .isTopicTitleMismatch("海屿你", "douyin", null))
        assertFalse(DiscoverBannerLogic
            .isTopicTitleMismatch("海屿你", "artists", 0L))
        // 普通歌名不误杀
        for (title in listOf("晴天", "热歌", "抖音里的歌")) {
            assertFalse(title, DiscoverBannerLogic
                .isTopicTitleMismatch(title, "hot"))
        }
        // fix266 每日/新歌/经典只剔以本专题词开头
        // 的冒充卡，真歌名中间含专题词不误杀，
        // 时长 0 不剔，歌手黑名单不生效
        assertTrue(DiscoverBannerLogic
            .isTopicTitleMismatch("每日推荐", "daily"))
        assertTrue(DiscoverBannerLogic
            .isTopicTitleMismatch(
                "每日推荐 (Daily Recommendation)",
                "daily"))
        assertTrue(DiscoverBannerLogic
            .isTopicTitleMismatch(
                "2025新歌速递精选", "new"))
        assertTrue(DiscoverBannerLogic
            .isTopicTitleMismatch(
                "#经典老歌合集", "classic"))
        for ((title, id) in listOf(
            "写给每日推荐的歌" to "daily",
            "热门歌曲" to "daily",
            "晴天" to "new",
            // fix266审查B1 每日/新歌/经典三词不进
            // 共享表：hot/douyin/artists 含此三词的
            // 真歌名保留，冻结口径不扩大
            "经典老歌里的你" to "hot",
            "每日推荐里的你" to "douyin",
            "新歌速递员" to "artists",
        )) {
            // 每日/新歌/经典时长 0 不剔一并断言；
            // hot/douyin 时长 0 本就剔（冻结），传
            // null 只验歌名口径
            val duration = if (id in setOf(
                    "daily", "new", "classic")) 0L
                else null
            assertFalse(title, DiscoverBannerLogic
                .isTopicTitleMismatch(title, id, duration))
        }
        // 歌手名同理：三词不进共享表不误清歌手名
        assertFalse(DiscoverBannerLogic
            .isTopicArtistMismatch("经典老歌合集", "hot"))
        for (id in listOf("daily", "new", "classic")) {
            assertFalse(DiscoverBannerLogic
                .isTopicArtistMismatch("DJ", id))
        }
        // 抖音已全部正确不误杀：真歌名保留
        assertFalse(DiscoverBannerLogic
            .isTopicTitleMismatch("海屿你", "douyin", 200_000L))
        // 热门歌手非歌手条目：DJ/人数式剔，真歌手保留
        for (artist in listOf(
            "DJ", "dj", "200万人", "100万", "3000人",
            "二百万人", "群星", "热门歌曲",
        )) {
            assertTrue(artist, DiscoverBannerLogic
                .isTopicArtistMismatch(artist, "artists"))
        }
        for (artist in listOf(
            "周杰伦", "DJ Snake", "2NE1", "5566",
            "五月天", "热门乐队",
        )) {
            assertFalse(artist, DiscoverBannerLogic
                .isTopicArtistMismatch(artist, "artists"))
        }
        // 黑名单只对热门歌手：热门/抖音不因 DJ 删歌
        assertFalse(DiscoverBannerLogic
            .isTopicArtistMismatch("DJ", "hot"))
        assertTrue(DiscoverBannerLogic
            .isTopicArtistMismatch("#抖音热歌", "douyin"))
    }

    @Test fun coverMatchTolerantArtistFormats() {
        // fix266 合作歌手合名/拆名、下划线/空格/
        // 大小写、全角标点容错同歌判定
        assertTrue(DiscoverBannerLogic.coverMatch(
            "海屿你", listOf("马也_Crabbit"),
            "海屿你", listOf("马也", "Crabbit")))
        assertTrue(DiscoverBannerLogic.coverMatch(
            "海屿你", listOf("马也 / crabbit"),
            "海屿你（Live）", listOf("马也")))
        assertTrue(DiscoverBannerLogic.coverMatch(
            "精卫", listOf("30年前，50年后"),
            "精卫", listOf("30年前", "50年后")))
        assertTrue(DiscoverBannerLogic.coverMatch(
            "晴天", listOf("周杰伦"),
            "晴天", listOf("周杰伦")))
        // 同名不同歌手/歌手为空不采纳
        assertFalse(DiscoverBannerLogic.coverMatch(
            "晴天", listOf("周杰伦"),
            "晴天", listOf("林俊杰")))
        assertFalse(DiscoverBannerLogic.coverMatch(
            "晴天", emptyList(),
            "晴天", listOf("周杰伦")))
        assertFalse(DiscoverBannerLogic.coverMatch(
            "晴天", listOf("周杰伦"),
            "雨天", listOf("周杰伦")))
        // 同列表回填容错：拆名来源封面补合名卡
        data class Row(
            val title: String, val artist: String,
            val cover: String?,
        )
        val filled = DiscoverBannerLogic.backfillCovers(
            listOf(
                Row("海屿你", "马也_Crabbit", null),
                Row("海屿你", "马也/Crabbit", "cover-hai"),
                Row("精卫", "30年前，50年后", null),
                Row("精卫", "30年前/50年后", "cover-jing"),
            ),
            titleOf = { it.title },
            artistOf = { it.artist },
            coverOf = { it.cover },
            withCover = { row, cover ->
                row.copy(cover = cover)
            },
        )
        assertEquals("cover-hai", filled[0].cover)
        assertEquals("cover-jing", filled[2].cover)
        // fix266审查B2 同名单封面不同歌手/空歌手
        // 不回填：删 byTitle 按歌名兜底，只认
        // coverMatch，不采纳他人封面
        val noGuess = DiscoverBannerLogic.backfillCovers(
            listOf(
                Row("晴天", "林俊杰", null),
                Row("晴天", "", null),
                Row("晴天", "周杰伦", "cover-zhou"),
            ),
            titleOf = { it.title },
            artistOf = { it.artist },
            coverOf = { it.cover },
            withCover = { row, cover ->
                row.copy(cover = cover)
            },
        )
        assertEquals(null, noGuess[0].cover)
        assertEquals(null, noGuess[1].cover)
        // fix266审查小修 feat./ft. 后带空格能拆名
        // （用 ≥2 字名：单字名部分重合按防误认口径
        // 不采纳，见下方单字整组全等断言）
        assertEquals(setOf("alice", "bob"),
            DiscoverBannerLogic.coverArtistTokens(
                listOf("Alice feat. Bob")))
        assertEquals(setOf("alice", "bob"),
            DiscoverBannerLogic.coverArtistTokens(
                listOf("Alice ft. Bob")))
        assertTrue(DiscoverBannerLogic.coverMatch(
            "歌", listOf("Alice feat. Bob"),
            "歌", listOf("Bob")))
        // 单字歌手整组全等可采纳（头像补图同口径），
        // 单字部分重合不采纳防误认
        assertTrue(DiscoverBannerLogic.coverArtistOverlap(
            setOf("朴"), setOf("朴")))
        assertFalse(DiscoverBannerLogic.coverArtistOverlap(
            setOf("朴", "树"), setOf("朴")))
        assertFalse(DiscoverBannerLogic.coverArtistOverlap(
            emptySet(), setOf("朴")))
    }

    // ===== fix267 六专题质量门+去重+歌手行 =====

    private fun topicTrack(
        title: String, artists: List<String>,
        locator: String, durationMs: Long? = 240_000L,
        album: String? = null,
    ) = com.musicfusion.app.data.MergedTrackUi(
        title = title, artists = artists, album = album,
        durationMs = durationMs,
        sources = listOf(
            com.musicfusion.app.data.SourceBadgeUi(
                kind = com.musicfusion.app.data
                    .BadgeKind.ONLINE,
                label = "网易云", locator = locator)))

    @Test fun marketingTopicTitlesFiltered() {
        val logic = DiscoverBannerLogic
        assertTrue(logic.isMarketingTopicTitle(
            "#抖音热门歌曲 晴天"))
        assertTrue(logic.isMarketingTopicTitle(
            "今日推荐：晴天"))
        assertTrue(logic.isMarketingTopicTitle(
            "抖音爆火神曲"))
        assertTrue(logic.isMarketingTopicTitle(
            "上热门了"))
        assertTrue(logic.isMarketingTopicTitle(
            "晴天 #热门歌曲推荐"))
        // 真歌不误杀：含推荐/新歌字样但非强营销短语
        assertFalse(logic.isMarketingTopicTitle("新歌"))
        assertFalse(logic.isMarketingTopicTitle(
            "推荐一首好歌"))
        assertFalse(logic.isMarketingTopicTitle("晴天"))
        assertFalse(logic.isMarketingTopicTitle(
            "Swing 新歌速递"))
    }

    @Test fun cleanTopicArtistNameStripsTails() {
        val logic = DiscoverBannerLogic
        assertEquals("周杰伦", logic.cleanTopicArtistName(
            "周杰伦 · 晴天", "晴天", null))
        assertEquals("周杰伦", logic.cleanTopicArtistName(
            "周杰伦 3:45", "晴天", null))
        assertEquals("周杰伦", logic.cleanTopicArtistName(
            "周杰伦·03:45", "晴天", null))
        assertEquals("周杰伦", logic.cleanTopicArtistName(
            "周杰伦 - 晴天", "晴天", null))
        assertEquals("周杰伦", logic.cleanTopicArtistName(
            "周杰伦 | 叶惠美", "晴天", "叶惠美"))
        // 《精卫》歌手含中文逗号不误杀
        assertEquals("30年前，50年后",
            logic.cleanTopicArtistName(
                "30年前，50年后", "精卫", null))
        // 合作歌手保留
        assertEquals("A / B", logic.cleanTopicArtistName(
            "A / B", "歌", null))
        // 尾巴与歌名/专辑无关的连字符名不剥
        assertEquals("Jean-Michel Jarre",
            logic.cleanTopicArtistName(
                "Jean-Michel Jarre", "Oxygene", null))
    }

    @Test fun dedupeTopicTracksMergesSources() {
        val merged = DiscoverBannerLogic
            .dedupeTopicTracks(listOf(
                topicTrack("晴天", listOf("周杰伦"), "wy:1"),
                topicTrack("晴天", listOf("周杰伦"), "qq:2",
                    durationMs = 243_000L),
                topicTrack("晴天", listOf("周杰伦"), "kg:3",
                    durationMs = null),
                topicTrack("阴天", listOf("莫文蔚"), "wy:4"),
            ))
        assertEquals(2, merged.size)
        assertEquals(3, merged[0].sources.size)
        assertEquals(listOf("wy:1", "qq:2", "kg:3"),
            merged[0].sources.map { it.locator })
        // 来源补实际曲目信息供换源同步
        assertEquals("晴天",
            merged[0].sources[1].trackTitle)
        assertEquals(listOf("周杰伦"),
            merged[0].sources[1].trackArtists)
    }

    @Test fun dedupeDoesNotMergeLiveCoverAccompaniment() {
        val logic = DiscoverBannerLogic
        // Live 版不与录音室版误并
        assertEquals(2, logic.dedupeTopicTracks(listOf(
            topicTrack("晴天", listOf("周杰伦"), "wy:1"),
            topicTrack("晴天 (Live)", listOf("周杰伦"),
                "qq:2"),
        )).size)
        // 伴奏版不与原唱误并
        assertEquals(2, logic.dedupeTopicTracks(listOf(
            topicTrack("晴天", listOf("周杰伦"), "wy:1"),
            topicTrack("晴天 (伴奏)", listOf("周杰伦"),
                "qq:2"),
        )).size)
        // 翻唱（不同歌手）不误并
        assertEquals(2, logic.dedupeTopicTracks(listOf(
            topicTrack("晴天", listOf("周杰伦"), "wy:1"),
            topicTrack("晴天", listOf("林俊杰"), "qq:2"),
        )).size)
        // 时长差超 10 秒不合并
        assertEquals(2, logic.dedupeTopicTracks(listOf(
            topicTrack("晴天", listOf("周杰伦"), "wy:1",
                durationMs = 240_000L),
            topicTrack("晴天", listOf("周杰伦"), "qq:2",
                durationMs = 265_000L),
        )).size)
        // 合作歌手拆名/合名可合并
        assertEquals(1, logic.dedupeTopicTracks(listOf(
            topicTrack("歌", listOf("Alice", "Bob"),
                "wy:1"),
            topicTrack("歌", listOf("Alice feat. Bob"),
                "qq:2"),
        )).size)
        // 单字歌手部分重合不误认
        assertEquals(2, logic.dedupeTopicTracks(listOf(
            topicTrack("歌", listOf("朴树"), "wy:1"),
            topicTrack("歌", listOf("朴"), "qq:2"),
        )).size)
    }

    @Test fun playlistStyleAndAccountArtistFiltered() {
        val logic = DiscoverBannerLogic
        // fix268 汽水歌单式标题
        assertTrue(logic.isPlaylistStyleTopicTitle(
            "抖音热歌500首"))
        assertTrue(logic.isPlaylistStyleTopicTitle(
            "经典老歌合集"))
        assertTrue(logic.isPlaylistStyleTopicTitle(
            "新歌榜最火新歌"))
        assertTrue(logic.isPlaylistStyleTopicTitle(
            "转推热门歌曲"))
        // 真歌不误杀
        assertFalse(logic.isPlaylistStyleTopicTitle("晴天"))
        assertFalse(logic.isPlaylistStyleTopicTitle("500"))
        assertFalse(logic.isPlaylistStyleTopicTitle(
            "榜上有名"))
        // 歌手账号名
        assertTrue(logic.isAccountStyleArtist("XX音乐"))
        assertTrue(logic.isAccountStyleArtist("热门官方"))
        assertTrue(logic.isAccountStyleArtist("夜听电台"))
        assertFalse(logic.isAccountStyleArtist("周杰伦"))
        assertFalse(logic.isAccountStyleArtist("五月天"))
        assertFalse(logic.isAccountStyleArtist("朴树"))
        // 综艺封面判定
        assertTrue(logic.isVarietyCover(
            "我是歌手2024", "晴天"))
        assertFalse(logic.isVarietyCover("叶惠美", "晴天"))
    }

    @Test fun qishuiOnlyDemotedAndLimited() {
        fun track(title: String, label: String) =
            com.musicfusion.app.data.MergedTrackUi(
                title = title, artists = listOf("歌手"),
                sources = listOf(
                    com.musicfusion.app.data
                        .SourceBadgeUi(
                            kind = com.musicfusion.app
                                .data.BadgeKind.ONLINE,
                            label = label,
                            locator = title)))
        val input = listOf(
            track("汽水1", "汽水音乐"),
            track("网易1", "网易云音乐"),
            track("汽水2", "汽水音乐"),
            track("酷狗1", "酷狗音乐"),
        ) + (3..15).map { track("汽水$it", "汽水音乐") }
        val out = DiscoverBannerLogic
            .demoteQishuiOnly(input, limit = 10)
        // 非汽水在前保序，汽水单源降权且限量 10
        assertEquals(
            listOf("网易1", "酷狗1"),
            out.take(2).map { it.title })
        assertEquals(12, out.size)
        assertEquals("汽水1", out[2].title)
    }

    @Test fun mvMergedCategoryChartLogic() {
        fun cand(
            key: String, title: String, artist: String,
            plugin: String, plays: Long? = null,
        ) = MvCandidateUi(
            key = key, pluginId = plugin, pluginName = plugin,
            title = title, artists = listOf(artist),
            playCount = plays)
        val merged = MvChannelLogic.mergeRecommended(
            listOf(
                cand("a", "晴天", "周杰伦", "网易云音乐"),
                cand("b", "晴天", "周杰伦", "QQ音乐"),
                cand("c", "阴天", "莫文蔚", "酷狗音乐"),
            ))
        assertEquals(2, merged.size)
        assertEquals(
            listOf("网易云音乐", "QQ音乐"),
            merged[0].platformNames)
        assertTrue(MvChannelLogic.inCategory(
            cand("x", "晴天 Live", "周杰伦", "网易云"),
            "现场"))
        assertTrue(MvChannelLogic.inCategory(
            cand("x", "晴天", "周杰伦", "网易云"),
            "华语"))
        assertFalse(MvChannelLogic.inCategory(
            cand("x", "晴天", "周杰伦", "网易云"),
            "欧美"))
        val chart = MvChannelLogic.chartTop(listOf(
            cand("a", "甲", "歌手", "网易云", 100),
            cand("b", "乙", "歌手", "QQ", 300),
            cand("c", "丙", "歌手", "酷狗", null),
        ))
        assertEquals(listOf("b", "a"),
            chart.map { it.key })
    }
}
