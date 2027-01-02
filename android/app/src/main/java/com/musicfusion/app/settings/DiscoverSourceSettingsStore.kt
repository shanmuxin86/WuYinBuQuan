package com.musicfusion.app.settings

import com.musicfusion.app.data.db.AppSettingDao
import com.musicfusion.app.data.db.AppSettingRow
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * 发现页搜索来源显示设置：四类来源（全部/本地文件/NAS曲库/
 * 在线插件）哪些显示在发现页，设置页勾选，默认全显示。
 * 「全部」聚合搜索自动绑定勾选的来源：取消勾选的来源
 * 不仅隐藏 chip，也不参与全部聚合。至少保留一项显示。
 */
/** fix261 NAS 专题 banner 锚点位置五选；fix262 默认改继续听上
 * （真机看榜单上太矮没层次，继续听上最好看），位置设置保留可改。 */
enum class DiscoverBannerAnchor(val label: String) {
    BEFORE_CONTINUE("继续听上"),
    BEFORE_PLAYLIST("推荐歌单上"),
    BEFORE_MV("MV推荐上"),
    BEFORE_CHART("榜单上"),
    BEFORE_RECENT("最近播放上"),
}

/**
 * fix262 发现页每段卡片宽度模式：方卡/横卡/全幅三选，
 * 各段独立设置、落盘保留。默认新递进（继续听横卡小卡→
 * 推荐歌单方卡→MV横卡→榜单两列方卡→专题全幅），旧尺寸
 * 均保留为选项可切回：MV 方卡=原一次显两个半的方卡宽，
 * 榜单方卡=两列（默认），继续听横卡=原 132x76 小卡。
 */
enum class DiscoverCardWidthMode(val label: String) {
    SQUARE("方卡"),
    WIDE("横卡"),
    FULL("全幅"),
}

/** fix264 专题详情封面三选：专题固定图（默认）/第一首歌
 * 封面固定/随机动态（fix265：每次打开从列表随机同步
 * 一首歌曲卡片封面，避开上次同张，停留不跳变）。 */
enum class TopicDetailCoverMode(val label: String) {
    CUSTOM_ART("专题固定图"),
    // fix267 详情补首字选项（横幅已有），默认口径不变
    FIRST_CHAR("首字封面"),
    FIRST_TRACK("第一首歌"),
    RANDOM_TRACK("随机动态"),
    // fix267 上传图片（系统选图存 app 本地，横幅/详情共用）
    UPLOADED("上传图片"),
}

/** fix264 专题横幅封面来源（fix265 补随机动态，
 * fix266 追加首字封面并设为默认）：首字封面（默认，
 * 专题标题首字，与歌曲卡首字占位同风格）/专题固定图
 * （自制图）/第一首歌封面（缓存首曲）/随机动态
 * （横幅轮到该专题时从缓存封面池随机同步列表一首
 * 歌封面，无池回落首曲/专题图）。与详情封面
 * TopicDetailCoverMode 是两个独立设置，互不影响，
 * 详情口径不变。 */
enum class TopicBannerCoverSource(val label: String) {
    FIRST_CHAR("首字封面"),
    TOPIC_ART("专题固定图"),
    FIRST_TRACK("第一首歌"),
    RANDOM_TRACK("随机动态"),
    // fix267 上传图片（与详情共用同一本地文件）
    UPLOADED("上传图片"),
}

/**
 * fix266 横幅封面默认迁移判定（纯逻辑单测）：未迁移时
 * 旧默认专题固定图/无存值切到首字封面默认；已手动选
 * 第一首歌/随机动态的是明确手动选择，保留不覆盖。
 * 已迁移后照存值（用户改回专题图也保留），无存值
 * 回落首字封面。
 */
fun resolveTopicBannerCoverSource(
    storedName: String?, migrated: Boolean,
): TopicBannerCoverSource {
    val stored = TopicBannerCoverSource.entries
        .firstOrNull { it.name == storedName }
    if (migrated) return stored
        ?: TopicBannerCoverSource.FIRST_CHAR
    return when (stored) {
        TopicBannerCoverSource.FIRST_TRACK,
        TopicBannerCoverSource.RANDOM_TRACK,
        TopicBannerCoverSource.UPLOADED -> stored
        else -> TopicBannerCoverSource.FIRST_CHAR
    }
}

/** fix264 专题横幅封面展示：标题前封面方块（默认）/
 * 横幅背景图整幅铺。 */
enum class TopicBannerCoverDisplay(val label: String) {
    THUMBNAIL("封面方块"),
    BACKGROUND("背景图"),
}

/** fix266 榜单卡印戳位置两选（设置›发现页›榜单）：
 * 与封面居中（默认首个，与方形封面垂直居中对齐、
 * 印戳右距与封面左距等距）/右上角（旧位置）。
 * 同版式搜索集合行卡同受此设置。 */
enum class ChartStampPosition(val label: String) {
    CENTERED_WITH_COVER("与封面居中"),
    TOP_END("右上角"),
}

/**
 * fix268 榜单卡排列两选（设置›发现页›榜单）：
 * 水平并排（默认，封面/榜名/印戳同行，印戳去
 * 「音乐」后缀、固定宽度槽位居中、右距调小）/
 * 上下垂直（榜名在上、印戳全称在榜名下方）。
 */
enum class ChartLayoutMode(val label: String) {
    HORIZONTAL("水平并排"),
    VERTICAL("上下垂直"),
}

/**
 * fix276 榜单展现方式两选（设置›发现页›榜单）：
 * 两行两列（默认，原榜单墙：默认 4 卡两行两列，
 * 点「更多」展开其余）/横滑（fix273 全池横滑）。
 * 与卡内排列（水平并排/上下垂直）是两个维度，
 * 互不冲突；未设置默认两行两列，已自定义保留。
 */
enum class ChartDisplayMode(val label: String) {
    GRID_2X2("两行两列"),
    HORIZONTAL_SCROLL("横滑"),
}

/**
 * fix268 多源合并卡印戳两选：合并显示（默认现
 * 方式，多来源拼一条印戳）/拆分逐行（各来源
 * 独立印戳倾斜平行逐行，名称最长在上、最短
 * 在下，各按平台官方色）。
 */
enum class MergedStampMode(val label: String) {
    MERGED("合并显示"),
    SPLIT("拆分逐行"),
}

/** fix264 平台下拉其余插件排序：名称（默认）/导入时间。 */
enum class PluginDropdownSortMode(val label: String) {
    NAME("名称"),
    IMPORT_TIME("导入时间"),
}

data class DiscoverSourceSettings(
    val showAll: Boolean = true,
    val showLocal: Boolean = true,
    val showNas: Boolean = true,
    val showOnline: Boolean = true,
    /** 本地/NAS/在线显示顺序（全部固定首位不参与调序）。 */
    val order: List<String> = listOf("LOCAL", "NAS", "ONLINE"),
    /** 发现页 MV推荐横滑预览开关（设置›界面与导航›发现页）。 */
    val mvPreviewEnabled: Boolean = true,
    /** fix145 发现页常用优先排序：开=全部加载完统一刷新常用在前；
     * 关=按插件加载成功先后快速出结果。默认开。 */
    val commonFirstEnabled: Boolean = true,
    /** fix106 常用插件（搜索第一梯队，勾选+拖放序，存插件名）。 */
    val favoritePlugins: List<String> = emptyList(),
    /** fix106 是否已自定义常用（false=默认主流平台网易云第一）。 */
    val favoritesCustomized: Boolean = false,
    /** fix107 榜单常用平台（榜单墙默认 6 个，勾选+拖放序）。 */
    val chartFavoritePlugins: List<String> = emptyList(),
    /** fix107 是否已自定义榜单常用（false=默认六平台）。 */
    val chartFavoritesCustomized: Boolean = false,
    /** fix245 四板块常用优先模式：false=跟随全局（默认），
     * true=本板块自定义名单。榜单自定义名单沿用
     * chartFavoritePlugins，其余三板块各一份。 */
    val searchSectionCustom: Boolean = false,
    val searchSectionPlugins: List<String> = emptyList(),
    val playlistSectionCustom: Boolean = false,
    val playlistSectionPlugins: List<String> = emptyList(),
    val mvSectionCustom: Boolean = false,
    val mvSectionPlugins: List<String> = emptyList(),
    val chartSectionCustom: Boolean = false,
    /** fix262 专题 banner 位置锚点，默认继续听上。 */
    val bannerAnchor: DiscoverBannerAnchor =
        DiscoverBannerAnchor.BEFORE_CONTINUE,
    /** fix262 每段卡片宽度模式（默认新递进，旧尺寸可切回）。 */
    val cardWidthContinue: DiscoverCardWidthMode =
        DiscoverCardWidthMode.WIDE,
    val cardWidthPlaylist: DiscoverCardWidthMode =
        DiscoverCardWidthMode.SQUARE,
    val cardWidthMv: DiscoverCardWidthMode =
        DiscoverCardWidthMode.WIDE,
    val cardWidthChart: DiscoverCardWidthMode =
        DiscoverCardWidthMode.SQUARE,
    val cardWidthBanner: DiscoverCardWidthMode =
        DiscoverCardWidthMode.FULL,
    /** fix264 专题封面自定义（详情默认专题固定图、
     * 横幅展示默认封面方块；fix266 横幅封面来源
     * 默认改首字封面，详情口径不变）。 */
    val topicDetailCoverMode: TopicDetailCoverMode =
        TopicDetailCoverMode.CUSTOM_ART,
    val topicBannerCoverSource: TopicBannerCoverSource =
        TopicBannerCoverSource.FIRST_CHAR,
    val topicBannerCoverDisplay: TopicBannerCoverDisplay =
        TopicBannerCoverDisplay.THUMBNAIL,
    /** fix266 榜单卡印戳位置，默认与封面居中。 */
    val chartStampPosition: ChartStampPosition =
        ChartStampPosition.CENTERED_WITH_COVER,
    /** fix268 榜单排列，默认水平并排（方形封面块
     * 与印戳左右并排）；fix278 上下垂直长胶囊
     * 组合卡只作可自定义选项，已自定义保留。 */
    val chartLayoutMode: ChartLayoutMode =
        ChartLayoutMode.HORIZONTAL,
    /** fix276 榜单展现方式，默认两行两列。 */
    val chartDisplayMode: ChartDisplayMode =
        ChartDisplayMode.GRID_2X2,
    /** fix278 横滑「更多」行开关；fix280 改为
     * 两行两列与横滑两种展现都可开关，默认开
     * （显示「更多在线音乐平台榜单」胶囊行，
     * 与水平并排+两行两列同为默认组合）。落盘
     * 键不变：已自定义开/关保留，未设置默认开。 */
    val chartScrollShowMore: Boolean = true,
    /** fix268 合并卡印戳，默认合并显示。 */
    val mergedStampMode: MergedStampMode =
        MergedStampMode.MERGED,
    /** fix267 专题上传封面本地文件路径（空=未上传）。 */
    val topicUploadedCoverPath: String = "",
    /** fix264 平台下拉排序：其余插件按名称（默认）/
     * 导入时间；常用默认不参与重排固定排前。 */
    val pluginDropdownSortMode: PluginDropdownSortMode =
        PluginDropdownSortMode.NAME,
    val pluginDropdownCommonParticipates: Boolean = false,
) {
    val anyVisible: Boolean
        get() = showAll || showLocal || showNas || showOnline
}

/**
 * fix274 load 未完成时用户首点增量合并（纯逻辑单测）：
 * pending 是用户基于 base（load 前默认态）改出的快照，
 * 只把与 base 不同的字段盖到 loaded 上，其余保留落盘
 * 值——首点横幅位置不丢、也不把其它设置冲回默认。
 */
fun mergeDiscoverSettingsDelta(
    loaded: DiscoverSourceSettings,
    base: DiscoverSourceSettings,
    pending: DiscoverSourceSettings,
): DiscoverSourceSettings {
    fun <T> pick(p: T, b: T, l: T): T = if (p != b) p else l
    return DiscoverSourceSettings(
        showAll = pick(pending.showAll, base.showAll, loaded.showAll),
        showLocal = pick(pending.showLocal, base.showLocal, loaded.showLocal),
        showNas = pick(pending.showNas, base.showNas, loaded.showNas),
        showOnline = pick(pending.showOnline, base.showOnline, loaded.showOnline),
        order = pick(pending.order, base.order, loaded.order),
        mvPreviewEnabled = pick(pending.mvPreviewEnabled,
            base.mvPreviewEnabled, loaded.mvPreviewEnabled),
        commonFirstEnabled = pick(pending.commonFirstEnabled,
            base.commonFirstEnabled, loaded.commonFirstEnabled),
        favoritePlugins = pick(pending.favoritePlugins,
            base.favoritePlugins, loaded.favoritePlugins),
        favoritesCustomized = pick(pending.favoritesCustomized,
            base.favoritesCustomized, loaded.favoritesCustomized),
        chartFavoritePlugins = pick(pending.chartFavoritePlugins,
            base.chartFavoritePlugins, loaded.chartFavoritePlugins),
        chartFavoritesCustomized = pick(
            pending.chartFavoritesCustomized,
            base.chartFavoritesCustomized,
            loaded.chartFavoritesCustomized),
        searchSectionCustom = pick(pending.searchSectionCustom,
            base.searchSectionCustom, loaded.searchSectionCustom),
        searchSectionPlugins = pick(pending.searchSectionPlugins,
            base.searchSectionPlugins, loaded.searchSectionPlugins),
        playlistSectionCustom = pick(pending.playlistSectionCustom,
            base.playlistSectionCustom, loaded.playlistSectionCustom),
        playlistSectionPlugins = pick(pending.playlistSectionPlugins,
            base.playlistSectionPlugins, loaded.playlistSectionPlugins),
        mvSectionCustom = pick(pending.mvSectionCustom,
            base.mvSectionCustom, loaded.mvSectionCustom),
        mvSectionPlugins = pick(pending.mvSectionPlugins,
            base.mvSectionPlugins, loaded.mvSectionPlugins),
        chartSectionCustom = pick(pending.chartSectionCustom,
            base.chartSectionCustom, loaded.chartSectionCustom),
        bannerAnchor = pick(pending.bannerAnchor,
            base.bannerAnchor, loaded.bannerAnchor),
        cardWidthContinue = pick(pending.cardWidthContinue,
            base.cardWidthContinue, loaded.cardWidthContinue),
        cardWidthPlaylist = pick(pending.cardWidthPlaylist,
            base.cardWidthPlaylist, loaded.cardWidthPlaylist),
        cardWidthMv = pick(pending.cardWidthMv,
            base.cardWidthMv, loaded.cardWidthMv),
        cardWidthChart = pick(pending.cardWidthChart,
            base.cardWidthChart, loaded.cardWidthChart),
        cardWidthBanner = pick(pending.cardWidthBanner,
            base.cardWidthBanner, loaded.cardWidthBanner),
        topicDetailCoverMode = pick(pending.topicDetailCoverMode,
            base.topicDetailCoverMode, loaded.topicDetailCoverMode),
        topicBannerCoverSource = pick(pending.topicBannerCoverSource,
            base.topicBannerCoverSource, loaded.topicBannerCoverSource),
        topicBannerCoverDisplay = pick(pending.topicBannerCoverDisplay,
            base.topicBannerCoverDisplay, loaded.topicBannerCoverDisplay),
        chartStampPosition = pick(pending.chartStampPosition,
            base.chartStampPosition, loaded.chartStampPosition),
        chartLayoutMode = pick(pending.chartLayoutMode,
            base.chartLayoutMode, loaded.chartLayoutMode),
        chartDisplayMode = pick(pending.chartDisplayMode,
            base.chartDisplayMode, loaded.chartDisplayMode),
        chartScrollShowMore = pick(pending.chartScrollShowMore,
            base.chartScrollShowMore, loaded.chartScrollShowMore),
        mergedStampMode = pick(pending.mergedStampMode,
            base.mergedStampMode, loaded.mergedStampMode),
        topicUploadedCoverPath = pick(pending.topicUploadedCoverPath,
            base.topicUploadedCoverPath, loaded.topicUploadedCoverPath),
        pluginDropdownSortMode = pick(pending.pluginDropdownSortMode,
            base.pluginDropdownSortMode, loaded.pluginDropdownSortMode),
        pluginDropdownCommonParticipates = pick(
            pending.pluginDropdownCommonParticipates,
            base.pluginDropdownCommonParticipates,
            loaded.pluginDropdownCommonParticipates),
    )
}

class DiscoverSourceSettingsStore(
    private val dao: AppSettingDao,
    private val scope: CoroutineScope,
) {
    private val _state = MutableStateFlow(DiscoverSourceSettings())
    val state: StateFlow<DiscoverSourceSettings> = _state.asStateFlow()

    @Volatile private var userChanged = false

    // fix272 落盘串行化：快速连点不同设置项时旧协程
    // 整表快照可能后完成覆盖新值（内存不受影响、重启
    // 才暴露）；Mutex 保证按 set 调用顺序落盘。
    // fix274 load 与 set 同锁串行：旧口径 load 的迁移写
    // （横幅锚点/封面来源）在锁外，首点切换的落盘可被
    // 迁移写后完成冲回旧值（第一次切换没保存、第二次
    // 才行）；load 持锁跑完、set 落盘排队在其后，首点
    // 即落盘。load 前首点的增量在 load 末尾合并
    // （mergeDiscoverSettingsDelta），不冲其它落盘设置。
    private val writeMutex = Mutex()
    private val stateLock = Any()
    private var loaded = false
    private var pendingBase: DiscoverSourceSettings? = null
    private var pendingSnapshot: DiscoverSourceSettings? = null

    init {
        scope.launch { writeMutex.withLock { load() } }
    }

    private fun cardWidthOf(
        stored: String?, fallback: DiscoverCardWidthMode,
    ): DiscoverCardWidthMode = DiscoverCardWidthMode.entries
        .firstOrNull { it.name == stored } ?: fallback

    suspend fun load() {
        // fix266 横幅封面默认迁移标记（见
        // resolveTopicBannerCoverSource）
        val bannerCoverMigrated =
            dao.get(KEY_TOPIC_BANNER_FIRST_CHAR_FIX266) == "true"
        val loaded = DiscoverSourceSettings(
            showAll = dao.get(KEY_ALL) != "false",
            showLocal = dao.get(KEY_LOCAL) != "false",
            showNas = dao.get(KEY_NAS) != "false",
            showOnline = dao.get(KEY_ONLINE) != "false",
            mvPreviewEnabled = dao.get(KEY_MV_PREVIEW) != "false",
            commonFirstEnabled = dao.get(KEY_COMMON_FIRST) != "false",
            favoritePlugins = dao.get(KEY_FAVORITES)
                ?.split("\u0001")?.filter { it.isNotBlank() }
                ?.distinct() ?: emptyList(),
            favoritesCustomized = dao.get(KEY_FAVORITES_CUSTOM) == "true",
            chartFavoritePlugins = dao.get(KEY_CHART_FAVORITES)
                ?.split("\u0001")?.filter { it.isNotBlank() }
                ?.distinct() ?: emptyList(),
            chartFavoritesCustomized =
                dao.get(KEY_CHART_FAVORITES_CUSTOM) == "true",
            searchSectionCustom =
                dao.get(KEY_SEARCH_SECTION_CUSTOM) == "true",
            searchSectionPlugins = dao.get(KEY_SEARCH_SECTION)
                ?.split("\u0001")?.filter { it.isNotBlank() }
                ?.distinct() ?: emptyList(),
            playlistSectionCustom =
                dao.get(KEY_PLAYLIST_SECTION_CUSTOM) == "true",
            playlistSectionPlugins = dao.get(KEY_PLAYLIST_SECTION)
                ?.split("\u0001")?.filter { it.isNotBlank() }
                ?.distinct() ?: emptyList(),
            mvSectionCustom =
                dao.get(KEY_MV_SECTION_CUSTOM) == "true",
            mvSectionPlugins = dao.get(KEY_MV_SECTION)
                ?.split("\u0001")?.filter { it.isNotBlank() }
                ?.distinct() ?: emptyList(),
            // fix245 榜单已自定义过的用户迁移为自定义模式，
            // 未自定义默认跟随全局
            chartSectionCustom =
                dao.get(KEY_CHART_SECTION_CUSTOM)?.let { it == "true" }
                    ?: (dao.get(KEY_CHART_FAVORITES_CUSTOM) == "true"),
            // fix262 一次性迁移：旧默认榜单上已被整表落盘，
            // 只改默认值真机看不到新默认；无迁移标记时强制
            // 继续听上并落标记，之后用户改的位置照常保留
            bannerAnchor = if (dao.get(KEY_BANNER_ANCHOR_FIX262)
                    == "true")
                DiscoverBannerAnchor.entries.firstOrNull {
                    it.name == dao.get(KEY_BANNER_ANCHOR)
                } ?: DiscoverBannerAnchor.BEFORE_CONTINUE
            else DiscoverBannerAnchor.BEFORE_CONTINUE,
            cardWidthContinue = cardWidthOf(
                dao.get(KEY_CARD_WIDTH_CONTINUE),
                DiscoverCardWidthMode.WIDE),
            cardWidthPlaylist = cardWidthOf(
                dao.get(KEY_CARD_WIDTH_PLAYLIST),
                DiscoverCardWidthMode.SQUARE),
            cardWidthMv = cardWidthOf(
                dao.get(KEY_CARD_WIDTH_MV),
                DiscoverCardWidthMode.WIDE),
            cardWidthChart = cardWidthOf(
                dao.get(KEY_CARD_WIDTH_CHART),
                DiscoverCardWidthMode.SQUARE),
            cardWidthBanner = cardWidthOf(
                dao.get(KEY_CARD_WIDTH_BANNER),
                DiscoverCardWidthMode.FULL),
            topicDetailCoverMode = TopicDetailCoverMode.entries
                .firstOrNull {
                    it.name == dao.get(KEY_TOPIC_DETAIL_COVER)
                } ?: TopicDetailCoverMode.CUSTOM_ART,
            topicBannerCoverSource =
                resolveTopicBannerCoverSource(
                    dao.get(KEY_TOPIC_BANNER_SOURCE),
                    bannerCoverMigrated),
            topicBannerCoverDisplay =
                TopicBannerCoverDisplay.entries.firstOrNull {
                    it.name == dao.get(KEY_TOPIC_BANNER_DISPLAY)
                } ?: TopicBannerCoverDisplay.THUMBNAIL,
            chartStampPosition = ChartStampPosition.entries
                .firstOrNull {
                    it.name == dao.get(KEY_CHART_STAMP_POSITION)
                } ?: ChartStampPosition.CENTERED_WITH_COVER,
            chartLayoutMode = ChartLayoutMode.entries
                .firstOrNull {
                    it.name == dao.get(KEY_CHART_LAYOUT_MODE)
                } ?: ChartLayoutMode.HORIZONTAL,
            chartDisplayMode = ChartDisplayMode.entries
                .firstOrNull {
                    it.name == dao.get(KEY_CHART_DISPLAY_MODE)
                } ?: ChartDisplayMode.GRID_2X2,
            // fix280 未设置（无落盘值）默认开；
            // 已明确关过（"false"）保留不覆盖
            chartScrollShowMore =
                dao.get(KEY_CHART_SCROLL_SHOW_MORE) != "false",
            mergedStampMode = MergedStampMode.entries
                .firstOrNull {
                    it.name == dao.get(KEY_MERGED_STAMP_MODE)
                } ?: MergedStampMode.MERGED,
            pluginDropdownSortMode = PluginDropdownSortMode.entries
                .firstOrNull {
                    it.name == dao.get(KEY_PLUGIN_DROPDOWN_SORT)
                } ?: PluginDropdownSortMode.NAME,
            pluginDropdownCommonParticipates =
                dao.get(KEY_PLUGIN_DROPDOWN_COMMON) == "true",
            topicUploadedCoverPath =
                dao.get(KEY_TOPIC_UPLOADED_COVER).orEmpty(),
            order = dao.get(KEY_ORDER)?.split(",")
                ?.filter { it in setOf("LOCAL", "NAS", "ONLINE") }
                ?.distinct()
                ?.let { it + listOf("LOCAL", "NAS", "ONLINE").filter { k -> k !in it } }
                ?: listOf("LOCAL", "NAS", "ONLINE"),
        )
        // fix232 榜单卡片常用与全局常用独立设置（下拉列全部
        // 有效子分类、卡片默认 4 个可勾选增删无上限），
        // 不再互相覆盖同步；各自保存各自生效。
        if (dao.get(KEY_BANNER_ANCHOR_FIX262) != "true") {
            runCatching {
                dao.put(AppSettingRow(KEY_BANNER_ANCHOR,
                    DiscoverBannerAnchor.BEFORE_CONTINUE.name))
                dao.put(AppSettingRow(
                    KEY_BANNER_ANCHOR_FIX262, "true"))
            }
        }
        // fix266 一次性迁移落盘：迁移结果（首字默认或
        // 保留的手动选择）+标记，之后用户改的来源照常保留
        if (!bannerCoverMigrated) {
            runCatching {
                dao.put(AppSettingRow(KEY_TOPIC_BANNER_SOURCE,
                    loaded.topicBannerCoverSource.name))
                dao.put(AppSettingRow(
                    KEY_TOPIC_BANNER_FIRST_CHAR_FIX266, "true"))
            }
        }
        val unified = loaded
        synchronized(stateLock) {
            val base = pendingBase
            val pending = pendingSnapshot
            _state.value = when {
                base != null && pending != null ->
                    mergeDiscoverSettingsDelta(unified, base, pending)
                !userChanged ->
                    if (unified.anyVisible) unified
                    else DiscoverSourceSettings()
                else -> _state.value
            }
            pendingBase = null
            pendingSnapshot = null
            // this. 防与 load() 局部 val loaded 遮蔽
            this.loaded = true
        }
    }

    fun set(settings: DiscoverSourceSettings) {
        // 至少保留一项：全关时恢复默认全显示，避免发现页无来源可选
        val safe = if (settings.anyVisible) settings
            else DiscoverSourceSettings()
        synchronized(stateLock) {
            userChanged = true
            if (!loaded) {
                if (pendingBase == null) {
                    pendingBase = _state.value
                }
                pendingSnapshot = safe
            }
            _state.value = safe
        }
        // fix211 全部键同一协程顺序落盘：旧口径每键各起协程，
        // 快速勾选/取消时旧写可能后完成覆盖新值，取消勾选
        // 重进设置又恢复（失效插件常用取消不掉）
        scope.launch {
            writeMutex.withLock {
            // fix274 锁内取最新状态落盘：load 合并/后续
            // set 已更新状态时，旧快照不覆盖新值
            val safe = _state.value
            runCatching {
                dao.put(AppSettingRow(KEY_ALL, safe.showAll.toString()))
                dao.put(AppSettingRow(KEY_LOCAL, safe.showLocal.toString()))
                dao.put(AppSettingRow(KEY_NAS, safe.showNas.toString()))
                dao.put(AppSettingRow(KEY_ONLINE, safe.showOnline.toString()))
                dao.put(AppSettingRow(
                    KEY_MV_PREVIEW, safe.mvPreviewEnabled.toString()))
                dao.put(AppSettingRow(
                    KEY_COMMON_FIRST, safe.commonFirstEnabled.toString()))
                dao.put(AppSettingRow(KEY_FAVORITES_CUSTOM,
                    safe.favoritesCustomized.toString()))
                dao.put(AppSettingRow(KEY_CHART_FAVORITES_CUSTOM,
                    safe.chartFavoritesCustomized.toString()))
                dao.put(AppSettingRow(KEY_CHART_FAVORITES,
                    safe.chartFavoritePlugins.joinToString("\u0001")))
                dao.put(AppSettingRow(KEY_FAVORITES,
                    safe.favoritePlugins.joinToString("\u0001")))
                dao.put(AppSettingRow(KEY_SEARCH_SECTION_CUSTOM,
                    safe.searchSectionCustom.toString()))
                dao.put(AppSettingRow(KEY_SEARCH_SECTION,
                    safe.searchSectionPlugins.joinToString("\u0001")))
                dao.put(AppSettingRow(KEY_PLAYLIST_SECTION_CUSTOM,
                    safe.playlistSectionCustom.toString()))
                dao.put(AppSettingRow(KEY_PLAYLIST_SECTION,
                    safe.playlistSectionPlugins.joinToString("\u0001")))
                dao.put(AppSettingRow(KEY_MV_SECTION_CUSTOM,
                    safe.mvSectionCustom.toString()))
                dao.put(AppSettingRow(KEY_MV_SECTION,
                    safe.mvSectionPlugins.joinToString("\u0001")))
                dao.put(AppSettingRow(KEY_CHART_SECTION_CUSTOM,
                    safe.chartSectionCustom.toString()))
                dao.put(AppSettingRow(
                    KEY_BANNER_ANCHOR, safe.bannerAnchor.name))
                dao.put(AppSettingRow(
                    KEY_BANNER_ANCHOR_FIX262, "true"))
                dao.put(AppSettingRow(KEY_CARD_WIDTH_CONTINUE,
                    safe.cardWidthContinue.name))
                dao.put(AppSettingRow(KEY_CARD_WIDTH_PLAYLIST,
                    safe.cardWidthPlaylist.name))
                dao.put(AppSettingRow(KEY_CARD_WIDTH_MV,
                    safe.cardWidthMv.name))
                dao.put(AppSettingRow(KEY_CARD_WIDTH_CHART,
                    safe.cardWidthChart.name))
                dao.put(AppSettingRow(KEY_CARD_WIDTH_BANNER,
                    safe.cardWidthBanner.name))
                dao.put(AppSettingRow(KEY_TOPIC_DETAIL_COVER,
                    safe.topicDetailCoverMode.name))
                dao.put(AppSettingRow(KEY_TOPIC_BANNER_SOURCE,
                    safe.topicBannerCoverSource.name))
                dao.put(AppSettingRow(
                    KEY_TOPIC_BANNER_FIRST_CHAR_FIX266, "true"))
                dao.put(AppSettingRow(KEY_TOPIC_BANNER_DISPLAY,
                    safe.topicBannerCoverDisplay.name))
                dao.put(AppSettingRow(KEY_CHART_STAMP_POSITION,
                    safe.chartStampPosition.name))
                dao.put(AppSettingRow(
                    KEY_CHART_LAYOUT_MODE,
                    safe.chartLayoutMode.name))
                dao.put(AppSettingRow(
                    KEY_CHART_DISPLAY_MODE,
                    safe.chartDisplayMode.name))
                dao.put(AppSettingRow(
                    KEY_CHART_SCROLL_SHOW_MORE,
                    safe.chartScrollShowMore.toString()))
                dao.put(AppSettingRow(
                    KEY_MERGED_STAMP_MODE,
                    safe.mergedStampMode.name))
                dao.put(AppSettingRow(KEY_PLUGIN_DROPDOWN_SORT,
                    safe.pluginDropdownSortMode.name))
                dao.put(AppSettingRow(KEY_PLUGIN_DROPDOWN_COMMON,
                    safe.pluginDropdownCommonParticipates.toString()))
                dao.put(AppSettingRow(KEY_TOPIC_UPLOADED_COVER,
                    safe.topicUploadedCoverPath))
                dao.put(AppSettingRow(KEY_ORDER, safe.order.joinToString(",")))
            }
            }
        }
    }

    companion object {
        const val KEY_ALL = "discover.show_all"
        const val KEY_LOCAL = "discover.show_local"
        const val KEY_NAS = "discover.show_nas"
        const val KEY_ONLINE = "discover.show_online"
        const val KEY_ORDER = "discover.source_order"
        const val KEY_MV_PREVIEW = "discover.mv_preview"
        const val KEY_COMMON_FIRST = "discover.common_first"
        const val KEY_FAVORITES = "discover.favorite_plugins"
        const val KEY_FAVORITES_CUSTOM = "discover.favorites_customized"
        const val KEY_CHART_FAVORITES = "discover.chart_favorite_plugins"
        const val KEY_CHART_FAVORITES_CUSTOM =
            "discover.chart_favorites_customized"
        const val KEY_SEARCH_SECTION_CUSTOM =
            "discover.section_search_custom"
        const val KEY_SEARCH_SECTION = "discover.section_search_plugins"
        const val KEY_PLAYLIST_SECTION_CUSTOM =
            "discover.section_playlist_custom"
        const val KEY_PLAYLIST_SECTION =
            "discover.section_playlist_plugins"
        const val KEY_MV_SECTION_CUSTOM = "discover.section_mv_custom"
        const val KEY_MV_SECTION = "discover.section_mv_plugins"
        const val KEY_CHART_SECTION_CUSTOM =
            "discover.section_chart_custom"
        const val KEY_BANNER_ANCHOR = "discover.banner_anchor"
        const val KEY_BANNER_ANCHOR_FIX262 =
            "discover.banner_anchor_fix262"
        const val KEY_CARD_WIDTH_CONTINUE =
            "discover.card_width_continue"
        const val KEY_CARD_WIDTH_PLAYLIST =
            "discover.card_width_playlist"
        const val KEY_CARD_WIDTH_MV = "discover.card_width_mv"
        const val KEY_CARD_WIDTH_CHART =
            "discover.card_width_chart"
        const val KEY_CARD_WIDTH_BANNER =
            "discover.card_width_banner"
        const val KEY_TOPIC_DETAIL_COVER =
            "discover.topic_detail_cover"
        const val KEY_TOPIC_BANNER_SOURCE =
            "discover.topic_banner_source"
        const val KEY_TOPIC_BANNER_FIRST_CHAR_FIX266 =
            "discover.topic_banner_first_char_fix266"
        const val KEY_TOPIC_BANNER_DISPLAY =
            "discover.topic_banner_display"
        const val KEY_CHART_STAMP_POSITION =
            "discover.chart_stamp_position"
        const val KEY_CHART_LAYOUT_MODE =
            "discover.chart_layout_mode"
        const val KEY_CHART_DISPLAY_MODE =
            "discover.chart_display_mode"
        const val KEY_CHART_SCROLL_SHOW_MORE =
            "discover.chart_scroll_show_more"
        const val KEY_MERGED_STAMP_MODE =
            "discover.merged_stamp_mode"
        const val KEY_PLUGIN_DROPDOWN_SORT =
            "discover.plugin_dropdown_sort"
        const val KEY_PLUGIN_DROPDOWN_COMMON =
            "discover.plugin_dropdown_common_participates"
        const val KEY_TOPIC_UPLOADED_COVER =
            "discover.topic_uploaded_cover_path"
    }
}
