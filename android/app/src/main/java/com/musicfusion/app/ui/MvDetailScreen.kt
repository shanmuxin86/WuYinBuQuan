package com.musicfusion.app.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.border
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.musicfusion.app.R
import com.musicfusion.app.player.MvLyricCalibration
import com.musicfusion.app.player.MvPlayer
import com.musicfusion.app.ui.theme.CoverImage
import com.musicfusion.app.ui.theme.CoverSource
import com.musicfusion.app.ui.theme.LocalMusicFusionTokens
import com.musicfusion.app.ui.theme.dialogSurface
import com.musicfusion.app.ui.theme.themeGlowBackground

/**
 * fix94 MV 详情页（原型确认版）：三种状态分清——
 * 听歌详情（封面+歌词，动态背景只是此页开关）/ MV详情（本页）/
 * MV影院纯净全屏（只从本页全屏按钮进，退出回本页）。
 * 顶部 16:9 视频区固定不随滚，控制层叠加自动隐藏、点视频唤出；
 * 下方滚动：标题+作者+来源印戳、播放量/日期（插件给了才显示）、
 * 动作行上行画质/倍速/桌面歌词/歌词校准、下行收藏/下载/分享、简介展开收起、
 * 来源信息一行、「作者的更多MV」横滑、「相关推荐」点卡本页切换。
 * 取不到的区块整段隐藏不留空壳，不编数据。
 */

/** MV 详情页状态（PlayerViewModel 持有，AppNav/PlayerScreen 渲染）。 */
data class MvDetailUiState(
    val title: String = "",
    val artistText: String = "",
    /** 来源插件名（印戳/来源信息行），NAS/本地为对应来源名。 */
    val pluginName: String = "",
    val playCount: Long? = null,
    val publishDate: String? = null,
    val description: String? = null,
    val qualities: List<String> = emptyList(),
    /** fix250 小修 档位 -> 实际分辨率显示标注。 */
    val qualityLabels: Map<String, String> = emptyMap(),
    val currentQuality: String? = null,
    val format: String? = null,
    val coverUrl: String? = null,
    /** 当前倍速（1.0 为原速）。 */
    val speed: Float = 1f,
    /** 可下载 MV（有插件候选且未入库）才显示下载动作。 */
    val canDownload: Boolean = false,
    /** 有当前歌曲才显示收藏（收藏的是歌曲，无歌不假装收藏 MV）。 */
    val canFavorite: Boolean = false,
    val moreByArtist: List<MvCandidateUi> = emptyList(),
    val related: List<MvCandidateUi> = emptyList(),
    /** fix246 两段加载失败明示（与暂无分开，不留空白分段）。 */
    val moreError: String? = null,
    val relatedError: String? = null,
    /** fix246 有插件候选才拉两段；NAS/本地明示无推荐来源。 */
    val sectionsApplicable: Boolean = false,
    /** fix246 相关/更多加载中（骨架占位预留高度不跳版）。 */
    val loadingSections: Boolean = false,
    /** 画质切换取链中。 */
    val switchingQuality: Boolean = false,
    val message: String? = null,
    /** fix190 点击即进详情骨架：取链中加载态。 */
    val loading: Boolean = false,
    /** fix225 当前 MV 播放直链（分享复制链接用）。 */
    val shareUrl: String? = null,
    /** fix247 MV 队列位置（发现推荐/MV页搜索推荐入队序）。 */
    val queueIndex: Int = -1,
    val queueSize: Int = 0,
)

/** fix250 小修 画质显示实际分辨率（1080P 等），不用笼统高清。 */
internal fun MvDetailUiState.qualityLabelOf(raw: String): String =
    qualityLabels[raw]
        ?: com.musicfusion.app.plugin.mvQualityDisplayLabel(raw)

private fun formatMs(ms: Long): String {
    val totalSec = (ms.coerceAtLeast(0)) / 1000
    return "%d:%02d".format(totalSec / 60, totalSec % 60)
}

private fun formatPlayCount(count: Long): String = when {
    count >= 100_000_000 -> "%.1f亿次播放".format(count / 100_000_000.0)
    count >= 10_000 -> "%.1f万次播放".format(count / 10_000.0)
    else -> "${count}次播放"
}


/** fix251 MV 分享（歌名行右上图标，下行去重复分享）。 */
private fun shareMv(
    context: android.content.Context,
    state: PlayerUiState,
    detail: MvDetailUiState,
) {
    val text = listOf(
        detail.title.ifBlank { state.title },
        detail.artistText,
        detail.pluginName.takeIf { it.isNotBlank() }
            ?.let { "来源：$it" },
        detail.shareUrl?.takeIf { it.isNotBlank() }
            ?.let { "播放链接：$it" },
        "——来自五音不全",
    ).filter { !it.isNullOrBlank() }.joinToString("\n")
    val intent = android.content.Intent(
        android.content.Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(android.content.Intent.EXTRA_TEXT, text)
    }
    runCatching {
        context.startActivity(
            android.content.Intent.createChooser(intent, "分享 MV"))
    }
}

@Composable
fun MvDetailScreen(
    state: PlayerUiState,
    detail: MvDetailUiState,
    mvPlayer: MvPlayer,
    onCollapse: () -> Unit,
    onPlayModeSelected: (PlayMode) -> Unit,
    onTogglePlay: () -> Unit,
    onSeek: (Long) -> Unit,
    onEnterTheatre: () -> Unit,
    onSelectQuality: (String) -> Unit,
    onSelectSpeed: (Float) -> Unit = {},
    onDownloadMv: (local: Boolean) -> Unit,
    onToggleFavorite: () -> Unit,
    onPlayCandidate: (MvCandidateUi) -> Unit,
    /** fix239 MV 歌词校准：点按即保存，延后为负、提前为正。 */
    onMvLyricOffsetAdjust: (Long) -> Unit = {},
    onMvLyricOffsetReset: () -> Unit = {},
    /** fix247 桌面歌词开关（与播放胶囊 LRC 同状态源）。 */
    desktopLyricOn: Boolean = false,
    onToggleDesktopLyric: () -> Unit = {},
    /** fix267 歌词校准图标样式（与听歌入口同受控）。 */
    lyricCalibrationIcon:
        com.musicfusion.app.settings
            .LyricCalibrationIconStyle =
        com.musicfusion.app.settings
            .LyricCalibrationIconStyle.B,
    onLyricCalibrationIconChange:
        (com.musicfusion.app.settings
            .LyricCalibrationIconStyle) -> Unit = {},
    /** fix247 MV 队列上一支/下一支（进度控制行播放键两侧）。 */
    onPlayPreviousMv: () -> Unit = {},
    onPlayNextMv: () -> Unit = {},
    /** fix249 睡眠定时（±10 秒同行左端，与听歌同状态源）。 */
    sleepTimerRemainingMinutes: Int? = null,
    sleepTimerSetMinutes: Int? = null,
    onSleepTimer: (Int?) -> Unit = {},
    /** fix249 MV 桌面歌词未匹配手动搜索/上传匹配。 */
    onOpenLyricSearch: () -> Unit = {},
    onUploadLyric: (String, String) -> Unit = { _, _ -> },
    /** fix277 总设置图标移顶栏右上角（听歌同款特效）。 */
    customizeOpen: Boolean = false,
    onToggleCustomize: () -> Unit = {},
    settingIconFxEnabled: Boolean = true,
    settingIconFx: com.musicfusion.app.settings.SettingIconFx =
        com.musicfusion.app.settings.SettingIconFx.ROTATE,
    settingIconSyncCoverImage: Boolean = false,
    coverStyle: com.musicfusion.app.settings.CoverStyle =
        com.musicfusion.app.settings.CoverStyle.SQUARE,
    coverFx: com.musicfusion.app.settings.CoverFx =
        com.musicfusion.app.settings.CoverFx.NONE,
) {
    val tokens = LocalMusicFusionTokens.current
    var authorPageOpen by remember { mutableStateOf(false) }
    // fix280 画中画精简小窗口：只留视频区，中间
    // 恢复详情图标（系统浮层 RemoteAction 同功能，
    // 小窗口触摸由系统接管、点按浮层中间图标恢复）
    if (MvPipState.inPip) {
        val pipContext = LocalContext.current
        Box(
            modifier = Modifier.fillMaxSize()
                .background(Color.Black),
            contentAlignment = Alignment.Center,
        ) {
            MvVideoSurface(mvPlayer, Modifier.fillMaxSize())
            ControlIconTipButton(
                iconRes = R.drawable.ic_pip_restore,
                description = "恢复详情",
                onClick = { restoreFromMvPip(pipContext) },
                tint = Color.White,
                buttonSize = 48.dp, iconSize = 28.dp,
                backgroundColor = Color.Black.copy(alpha = 0.45f),
            )
        }
        return
    }
    // fix156 父层 Scaffold 已消费状态栏内边距，statusBarsPadding()
    // 拿到 0，顶栏钻到状态栏下只露下沿被视频遮住（真机图2）；
    // 改读原始 WindowInsets 高度硬预留，不受消费影响。
    val statusBarTop = with(LocalDensity.current) {
        WindowInsets.statusBars.getTop(this).toDp()
    }
    Column(
        modifier = Modifier.fillMaxSize().themeGlowBackground(tokens),
    ) {
        // 顶栏与听歌详情共用模式切换（听歌|MV|K歌），MV 为当前态
        // fix147 顶栏独占状态栏下方 56dp 安全区并实底，视频区在其后
        // 顺序布局，不得上移遮住返回/听歌/MV/K歌，也不得叠状态栏。
        Box(
            modifier = Modifier.fillMaxWidth()
                .background(tokens.background)
                .padding(top = statusBarTop)
                .height(56.dp)
                .padding(horizontal = tokens.screenPadding),
        ) {
            // fix277 设置图标移右上角，听歌详情同款特效
            // （PlayerSettingIconButton 一份实现）；点开
            // MV 总设置独立面板，内含图标特效自定义。
            PlayerTopBar(
                tokens, state, onCollapse, onPlayModeSelected,
                onToggleCustomize = onToggleCustomize,
                showCustomize = true,
                customizeOpen = customizeOpen,
                applyStatusBarsPadding = false,
                settingIconFxEnabled = settingIconFxEnabled,
                settingIconFx = settingIconFx,
                coverStyle = coverStyle,
                coverFx = coverFx,
                settingIconSyncCoverImage =
                    settingIconSyncCoverImage,
            )
        }
        if (authorPageOpen) {
            // 作者页占位（无现成作者页）：作者名 + 该作者更多 MV，可返回
            Column(
                modifier = Modifier.fillMaxSize()
                    .padding(tokens.screenPadding)
                    .verticalScroll(rememberScrollState()),
            ) {
                TextButton(onClick = { authorPageOpen = false }) {
                    Text("返回 MV 详情", fontSize = tokens.bodySize,
                        color = tokens.primary)
                }
                Text(
                    detail.artistText.ifBlank { "作者" },
                    fontSize = tokens.playerTitleSize,
                    fontWeight = FontWeight.Bold,
                    color = tokens.onBackground,
                )
                Spacer(Modifier.height(tokens.sectionSpacing))
                if (detail.moreByArtist.isEmpty()) {
                    Text(
                        "暂未取到该作者的更多 MV",
                        fontSize = tokens.bodySize,
                        color = tokens.onSurfaceMuted,
                    )
                } else {
                    detail.moreByArtist.forEach { candidate ->
                        MvRelatedRow(candidate) {
                            authorPageOpen = false
                            onPlayCandidate(candidate)
                        }
                    }
                }
            }
            return@Column
        }
        MvDetailVideoArea(
            state = state, mvPlayer = mvPlayer,
            onTogglePlay = onTogglePlay, onSeek = onSeek,
            onEnterTheatre = onEnterTheatre,
            queueIndex = detail.queueIndex,
            queueSize = detail.queueSize,
            onPlayPreviousMv = onPlayPreviousMv,
            onPlayNextMv = onPlayNextMv,
        )
        if (detail.loading) {
            Text(
                "正在取播放地址…",
                fontSize = tokens.bodySize,
                color = tokens.primary,
                modifier = Modifier.padding(
                    horizontal = tokens.screenPadding,
                    vertical = tokens.itemSpacing),
            )
        }
        Column(
            // fix156 标题/歌手/印戳区与下方内容同背景（主题底），
            // 不再透出视频黑底成黑屏带
            modifier = Modifier.weight(1f).fillMaxWidth()
                .background(tokens.background)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = tokens.screenPadding),
        ) {
            Spacer(Modifier.height(tokens.itemSpacing))
            // fix280 标题占满整行（邀请+分享移播放量后），
            // 长标题每行显示更多字，截断口径不变
            Text(
                detail.title.ifBlank { state.title },
                fontSize = tokens.sectionTitleSize,
                fontWeight = FontWeight.Bold,
                color = tokens.onBackground,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.fillMaxWidth(),
            )
            // fix280 歌手+播放量两行高度内，邀请一起看
            // 与分享图标排在播放量统计数字后面（两图标
            // 与两行文字垂直居中对齐，等高）
            val metaLine = listOfNotNull(
                detail.playCount?.let { formatPlayCount(it) },
                detail.publishDate?.takeIf { it.isNotBlank() },
            ).joinToString(" · ")
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    if (detail.artistText.isNotBlank()) {
                        Text(
                            detail.artistText,
                            fontSize = tokens.bodySize,
                            color = tokens.primary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier
                                .clickable { authorPageOpen = true }
                                .padding(vertical = 4.dp),
                        )
                    }
                    if (metaLine.isNotBlank()) {
                        Text(
                            metaLine,
                            fontSize = tokens.captionSize,
                            color = tokens.onSurfaceMuted,
                        )
                    }
                }
                InviteTogetherButton(
                    watch = true, tint = tokens.onSurface,
                    buttonSize = 48.dp)
                val shareContext = LocalContext.current
                ControlIconTipButton(
                    iconRes = R.drawable.ic_share,
                    description = "分享",
                    onClick = { shareMv(shareContext, state, detail) },
                    tint = tokens.onSurface,
                    buttonSize = 48.dp,
                )
            }
            MvDetailActionRow(
                state = state, detail = detail,
                onSelectQuality = onSelectQuality,
                onDownloadMv = onDownloadMv,
                onToggleFavorite = onToggleFavorite,
                onMvLyricOffsetAdjust = onMvLyricOffsetAdjust,
                onMvLyricOffsetReset = onMvLyricOffsetReset,
                desktopLyricOn = desktopLyricOn,
                onToggleDesktopLyric = onToggleDesktopLyric,
                lyricCalibrationIcon = lyricCalibrationIcon,
                sleepTimerRemainingMinutes =
                    sleepTimerRemainingMinutes,
                sleepTimerSetMinutes = sleepTimerSetMinutes,
                onSleepTimer = onSleepTimer,
                speed = detail.speed,
                onSelectSpeed = onSelectSpeed,
            )
            // fix249 MV 桌面歌词未匹配才显手动匹配入口，
            // 匹配成功（有歌词行）整行不显示
            if (state.lyricLines.isEmpty() &&
                state.lyricStatus != LyricStatus.LOADING) {
                MvManualLyricRow(
                    onOpenLyricSearch = onOpenLyricSearch,
                    onUploadLyric = onUploadLyric,
                )
            }
            detail.message?.let { message ->
                Text(
                    message,
                    fontSize = tokens.captionSize,
                    color = tokens.onSurfaceMuted,
                )
            }
            detail.description?.takeIf { it.isNotBlank() }?.let { desc ->
                var expanded by remember(desc) { mutableStateOf(false) }
                Spacer(Modifier.height(tokens.itemSpacing))
                Column(
                    modifier = Modifier.fillMaxWidth()
                        .clip(RoundedCornerShape(tokens.cardRadius))
                        .background(tokens.card)
                        .clickable { expanded = !expanded }
                        .padding(tokens.cardPadding),
                ) {
                    Text(
                        "简介",
                        fontSize = tokens.bodySize,
                        fontWeight = FontWeight.Bold,
                        color = tokens.onSurface,
                    )
                    Text(
                        desc,
                        fontSize = tokens.bodySize,
                        color = tokens.onSurfaceMuted,
                        maxLines = if (expanded) Int.MAX_VALUE else 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        if (expanded) "收起" else "展开",
                        fontSize = tokens.captionSize,
                        color = tokens.primary,
                    )
                }
            }
            // fix251 来源名称换印戳显示 + 详细画质/格式
            val sourceTail = listOfNotNull(
                detail.currentQuality?.takeIf { it.isNotBlank() }
                    ?.let { detail.qualityLabelOf(it) },
                detail.format?.takeIf { it.isNotBlank() },
            ).joinToString(" · ")
            if (detail.pluginName.isNotBlank() ||
                sourceTail.isNotBlank()) {
                Spacer(Modifier.height(tokens.itemSpacing))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "来源 ",
                        fontSize = tokens.captionSize,
                        color = tokens.onSurfaceMuted,
                    )
                    if (detail.pluginName.isNotBlank()) {
                        SourceStampCard(detail.pluginName)
                    }
                    if (sourceTail.isNotBlank()) {
                        Text(
                            " · $sourceTail",
                            fontSize = tokens.captionSize,
                            color = tokens.onSurfaceMuted,
                        )
                    }
                }
            }
            // fix246 两段常驻：骨架占位/内容/失败或暂无明示，
            // 不留空白分段；无插件候选明示无推荐来源
            if (!detail.sectionsApplicable) {
                Spacer(Modifier.height(tokens.sectionSpacing))
                Text(
                    "作者的更多 MV / 同歌名相关推荐：当前 MV " +
                        "来自 NAS/本地，无插件推荐来源",
                    fontSize = tokens.captionSize,
                    color = tokens.onSurfaceMuted,
                )
            } else {
                Spacer(Modifier.height(tokens.sectionSpacing))
                Text(
                    "作者的更多 MV",
                    fontSize = tokens.sectionTitleSize,
                    fontWeight = FontWeight.Bold,
                    color = tokens.onBackground,
                )
                Spacer(Modifier.height(tokens.itemSpacing))
                when {
                    detail.moreByArtist.isNotEmpty() -> LazyRow(
                        horizontalArrangement =
                            Arrangement.spacedBy(tokens.chipSpacing),
                    ) {
                        items(detail.moreByArtist,
                            key = { it.key }) { candidate ->
                            MvMoreCard(candidate) {
                                onPlayCandidate(candidate)
                            }
                        }
                    }
                    detail.loadingSections ->
                        MvMoreSkeleton()
                    else -> Text(
                        detail.moreError
                            ?: "暂未取到该作者的更多 MV",
                        fontSize = tokens.bodySize,
                        color = tokens.onSurfaceMuted,
                        modifier = Modifier.heightIn(min = 48.dp),
                    )
                }
                Spacer(Modifier.height(tokens.sectionSpacing))
                Text(
                    "同歌名相关推荐",
                    fontSize = tokens.sectionTitleSize,
                    fontWeight = FontWeight.Bold,
                    color = tokens.onBackground,
                )
                Spacer(Modifier.height(tokens.itemSpacing))
                when {
                    detail.related.isNotEmpty() ->
                        detail.related.forEach { candidate ->
                            MvRelatedRow(candidate) {
                                onPlayCandidate(candidate)
                            }
                        }
                    detail.loadingSections ->
                        MvRelatedSkeleton()
                    else -> Text(
                        detail.relatedError
                            ?: "暂未取到同歌名相关推荐",
                        fontSize = tokens.bodySize,
                        color = tokens.onSurfaceMuted,
                        modifier = Modifier.heightIn(min = 48.dp),
                    )
                }
            }
            Spacer(Modifier.height(tokens.sectionSpacing))
        }
    }
}

/** 顶部 16:9 视频区：固定不随滚，控制层自动隐藏、点视频唤出。 */
@Composable
private fun MvDetailVideoArea(
    state: PlayerUiState,
    mvPlayer: MvPlayer,
    onTogglePlay: () -> Unit,
    onSeek: (Long) -> Unit,
    onEnterTheatre: () -> Unit,
    queueIndex: Int = -1,
    queueSize: Int = 0,
    onPlayPreviousMv: () -> Unit = {},
    onPlayNextMv: () -> Unit = {},
    // fix253 睡眠/倍速已移总设置行，内容区不再收参数
) {
    var controlsVisible by remember { mutableStateOf(true) }
    // fix251 小修 任意控制操作重置自动隐藏计时，
    // 提示 3 秒+淡出不被控制层提前收走。
    var controlsInteractionSeq by remember { mutableStateOf(0) }
    val resetControlsAutoHide: () -> Unit = {
        controlsVisible = true
        controlsInteractionSeq++
    }
    LaunchedEffect(
        controlsVisible, state.isPlaying,
        controlsInteractionSeq,
    ) {
        if (controlsVisible && state.isPlaying) {
            kotlinx.coroutines.delay(
                CONTROLS_AUTO_HIDE_MS +
                    if (controlsInteractionSeq > 0) 200L else 0L)
            controlsVisible = false
        }
    }
    Box(
        modifier = Modifier.fillMaxWidth().aspectRatio(16f / 9f)
            .clipToBounds()
            .background(Color.Black)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
            ) {
                if (controlsVisible) controlsVisible = false
                else resetControlsAutoHide()
            },
    ) {
        MvVideoSurface(mvPlayer, Modifier.fillMaxSize())
        // fix251 小修 播放层文字/图标统一白色，上下渐变
        // 遮罩保亮画面对比；遮罩随控制层一起显隐。
        AnimatedVisibility(
            visible = controlsVisible || !state.isPlaying,
            enter = fadeIn(), exit = fadeOut(),
            modifier = Modifier.fillMaxSize(),
        ) {
            Box(
                modifier = Modifier.fillMaxSize().background(
                    Brush.verticalGradient(
                        0f to Color.Black.copy(alpha = 0.55f),
                        0.35f to Color.Transparent,
                        0.65f to Color.Transparent,
                        1f to Color.Black.copy(alpha = 0.65f),
                    ),
                ),
            )
        }
        // fix249 点画面控制层居中后退/前进 10 秒；
        // fix250 小修 睡眠定时/全屏同行两端（左/右），
        // ±10 秒居中，底行只留上下支/播放/进度条更长
        AnimatedVisibility(
            visible = controlsVisible || !state.isPlaying,
            enter = fadeIn(), exit = fadeOut(),
            modifier = Modifier.align(Alignment.Center),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth()
                    .padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                // fix254 内容区只留 ±10 秒居中，两端等宽占位保居中
                // 全屏图标在内容区右上角
                Spacer(Modifier.size(44.dp))
                Spacer(Modifier.weight(1f))
                MvSeek10Button(
                    forward = false,
                    onInteraction = resetControlsAutoHide,
                ) {
                    onSeek((state.positionMs - 10_000L).coerceAtLeast(0L))
                }
                Spacer(Modifier.size(48.dp))
                MvSeek10Button(
                    forward = true,
                    onInteraction = resetControlsAutoHide,
                ) {
                    onSeek(
                        if (state.durationMs > 0)
                            (state.positionMs + 10_000L)
                                .coerceAtMost(state.durationMs)
                        else state.positionMs + 10_000L)
                }
                Spacer(Modifier.weight(1f))
                Spacer(Modifier.size(44.dp))
            }
        }
        // fix254 全屏图标移播放内容区右上角
        AnimatedVisibility(
            visible = controlsVisible || !state.isPlaying,
            enter = fadeIn(), exit = fadeOut(),
            modifier = Modifier.align(Alignment.TopEnd)
                .padding(4.dp),
        ) {
            ControlIconTipButton(
                iconRes = R.drawable.ic_player_fullscreen,
                description = "全屏",
                onClick = onEnterTheatre,
                tint = Color.White,
                onInteraction = resetControlsAutoHide,
            )
        }
        AnimatedVisibility(
            visible = controlsVisible || !state.isPlaying,
            enter = fadeIn(), exit = fadeOut(),
            modifier = Modifier.align(Alignment.BottomCenter),
        ) {
            // fix249 控制行缩窄拉长进度条：上下支/播放
            // 紧凑图标（36dp 触控不挤）、进度条占满剩余；
            // 睡眠/全屏已移 ±10 秒同行两端（fix250 小修）
            Row(
                modifier = Modifier.fillMaxWidth()
                    .background(Color.Black.copy(alpha = 0.45f))
                    .padding(horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                // fix251 小修 底行控制全图标+3秒提示+重置隐藏
                ControlIconTipButton(
                    iconRes = R.drawable.ic_player_prev,
                    description = "上一支",
                    onClick = onPlayPreviousMv,
                    enabled = queueIndex > 0,
                    tint = Color.White,
                    buttonSize = 36.dp,
                    iconSize = 20.dp,
                    onInteraction = resetControlsAutoHide,
                )
                ControlIconTipButton(
                    iconRes = if (state.isPlaying)
                        R.drawable.ic_player_pause
                    else R.drawable.ic_player_play,
                    description = if (state.isPlaying) "暂停" else "播放",
                    onClick = onTogglePlay,
                    tint = Color.White,
                    buttonSize = 36.dp,
                    iconSize = 22.dp,
                    onInteraction = resetControlsAutoHide,
                )
                ControlIconTipButton(
                    iconRes = R.drawable.ic_player_next,
                    description = "下一支",
                    onClick = onPlayNextMv,
                    enabled = queueIndex >= 0 &&
                        queueIndex < queueSize - 1,
                    tint = Color.White,
                    buttonSize = 36.dp,
                    iconSize = 20.dp,
                    onInteraction = resetControlsAutoHide,
                )
                Text(
                    formatMs(state.positionMs),
                    color = Color.White,
                    fontSize = LocalMusicFusionTokens.current.captionSize,
                )
                Slider(
                    value = if (state.durationMs > 0)
                        (state.positionMs.toFloat() / state.durationMs)
                            .coerceIn(0f, 1f) else 0f,
                    onValueChange = { fraction ->
                        resetControlsAutoHide()
                        if (state.durationMs > 0)
                            onSeek((fraction * state.durationMs).toLong())
                    },
                    onValueChangeFinished = resetControlsAutoHide,
                    modifier = Modifier.weight(1f),
                    colors = SliderDefaults.colors(
                        thumbColor = Color.White,
                        activeTrackColor = Color.White,
                        inactiveTrackColor =
                            Color.White.copy(alpha = 0.35f),
                    ),
                )
                Text(
                    formatMs(state.durationMs),
                    color = Color.White,
                    fontSize = LocalMusicFusionTokens.current.captionSize,
                )
            }
        }
    }
}

/**
 * fix254 小修 MV 倍速下拉直选（用户追加做成下拉选项，
 * 旧点按循环连点多次）：精简文字胶囊「1x ▾」，下拉
 * 档位同听歌，当前档标注；详情/全屏共用。
 */
@Composable
internal fun MvSpeedButton(
    speed: Float,
    onSelectSpeed: (Float) -> Unit,
    onInteraction: () -> Unit = {},
    // fix253 详情总设置行用主题色，全屏内容区白字黑底
    tint: Color = Color.White,
    backgroundColor: Color = Color.Black.copy(alpha = 0.35f),
    /** 全屏菜单打开期间暂停控制层自动隐藏。 */
    onMenuOpenChange: (Boolean) -> Unit = {},
) {
    val label = playbackSpeedLabel(speed)
    var menuOpen by remember { mutableStateOf(false) }
    Box {
        ControlIconTipButton(
            description = "倍速",
            tipText = "倍速 $label",
            onClick = {
                menuOpen = true
                onMenuOpenChange(true)
            },
            tint = tint,
            buttonSize = 52.dp,
            onInteraction = onInteraction,
            backgroundColor = backgroundColor,
        ) {
            Text(
                "$label ▾",
                color = tint,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                softWrap = false,
            )
        }
        DropdownMenu(
            expanded = menuOpen,
            onDismissRequest = {
                menuOpen = false
                onMenuOpenChange(false)
            },
        ) {
            PLAYBACK_SPEEDS.forEach { option ->
                DropdownMenuItem(
                    text = {
                        Text(
                            playbackSpeedLabel(option) +
                                if (option == speed) "（当前）"
                                else "",
                        )
                    },
                    onClick = {
                        menuOpen = false
                        onMenuOpenChange(false)
                        if (option != speed)
                            onSelectSpeed(option)
                    },
                )
            }
        }
    }
}

/** fix249 MV ±10 秒按钮；fix251 小修 图标+3秒提示。 */
@Composable
internal fun MvSeek10Button(
    forward: Boolean,
    onInteraction: () -> Unit = {},
    onClick: () -> Unit,
) {
    ControlIconTipButton(
        iconRes = if (forward) R.drawable.ic_seek_forward_10
            else R.drawable.ic_seek_back_10,
        description = if (forward) "前进10秒" else "后退10秒",
        onClick = onClick,
        tint = Color.White,
        buttonSize = 52.dp,
        iconSize = 30.dp,
        onInteraction = onInteraction,
        backgroundColor = Color.Black.copy(alpha = 0.35f),
        centerOverlayText = "10",
    )
}

/** fix249 MV 睡眠定时按钮；fix251 小修 图标+3秒提示。 */
@Composable
internal fun MvSleepTimerButton(
    remainingMinutes: Int?,
    setMinutes: Int?,
    onSleepTimer: (Int?) -> Unit,
    tint: Color,
    onInteraction: () -> Unit = {},
    onMenuOpenChange: (Boolean) -> Unit = {},
) {
    var open by remember { mutableStateOf(false) }
    Box {
        ControlIconTipButton(
            iconRes = R.drawable.ic_sleep_alarm,
            description = "睡眠定时",
            tipText = remainingMinutes?.let {
                "睡眠定时 ${it}分"
            } ?: "睡眠定时",
            onClick = {
                open = true
                onMenuOpenChange(true)
            },
            tint = tint,
            buttonSize = 44.dp,
            iconSize = 20.dp,
            onInteraction = onInteraction,
            badgeText = remainingMinutes?.let { "${it}分" },
        )
        DropdownMenu(
            expanded = open,
            onDismissRequest = {
                open = false
                onMenuOpenChange(false)
                onInteraction()
            },
        ) {
            listOf(15, 30, 45, 60, 90).forEach { minutes ->
                DropdownMenuItem(
                    text = {
                        Text(
                            (if (setMinutes == minutes) "✓ " else "") +
                                "$minutes 分")
                    },
                    onClick = {
                        open = false
                        onMenuOpenChange(false)
                        onInteraction()
                        onSleepTimer(minutes)
                    },
                )
            }
            DropdownMenuItem(
                text = {
                    Text(
                        (if (remainingMinutes == null) "✓ " else "") +
                            "取消")
                },
                onClick = {
                    open = false
                    onMenuOpenChange(false)
                    onInteraction()
                    onSleepTimer(null)
                },
            )
        }
    }
}

/**
 * fix254 MV 详情动作区两行：上行画质/倍速/睡眠/邀请
 * （fix277 总设置移顶栏右上角，原位换邀请一起看），
 * 下行收藏爱心/桌面歌词/歌词校准/下载。
 * 动作行按钮一次出齐，单画质/不可下载/不可收藏置灰不后补。
 */
@Composable
private fun MvDetailActionRow(
    state: PlayerUiState,
    detail: MvDetailUiState,
    onSelectQuality: (String) -> Unit,
    onDownloadMv: (local: Boolean) -> Unit,
    onToggleFavorite: () -> Unit,
    onMvLyricOffsetAdjust: (Long) -> Unit = {},
    onMvLyricOffsetReset: () -> Unit = {},
    desktopLyricOn: Boolean = false,
    onToggleDesktopLyric: () -> Unit = {},
    lyricCalibrationIcon:
        com.musicfusion.app.settings
            .LyricCalibrationIconStyle =
        com.musicfusion.app.settings
            .LyricCalibrationIconStyle.B,
    onLyricCalibrationIconChange:
        (com.musicfusion.app.settings
            .LyricCalibrationIconStyle) -> Unit = {},
    // fix253 睡眠/倍速移总设置行
    sleepTimerRemainingMinutes: Int? = null,
    sleepTimerSetMinutes: Int? = null,
    onSleepTimer: (Int?) -> Unit = {},
    speed: Float = 1f,
    onSelectSpeed: (Float) -> Unit = {},
) {
    val tokens = LocalMusicFusionTokens.current
    var qualityMenuOpen by remember { mutableStateOf(false) }
    var downloadMenuOpen by remember { mutableStateOf(false) }
    var calibrationOpen by remember { mutableStateOf(false) }
    Column(modifier = Modifier.fillMaxWidth()) {
    // 上行：画质/倍速/睡眠/画中画（fix280）
    // fix255 两行同四等分格，按钮居中上下同列对齐
    Row(
        modifier = Modifier.fillMaxWidth()
            .padding(top = tokens.itemSpacing),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // fix246 画质首帧即在；fix255 胶囊始终可点开全列
        Box(
            modifier = Modifier.weight(1f),
            contentAlignment = Alignment.Center,
        ) {
            TextButton(
                onClick = { qualityMenuOpen = true },
                enabled = !detail.switchingQuality,
            ) {
                // fix251 胶囊简化描述，下拉具体分辨率
                Text(
                    if (detail.switchingQuality) "切换中"
                    else (detail.currentQuality
                        ?: detail.qualities.firstOrNull())
                        ?.let {
                            com.musicfusion.app.plugin
                                .mvQualityShortLabel(it) + " ▾"
                        } ?: "画质",
                    fontSize = tokens.bodySize,
                    color = tokens.onSurface,
                )
            }
            DropdownMenu(
                expanded = qualityMenuOpen,
                onDismissRequest = { qualityMenuOpen = false },
            ) {
                // fix255 画质全列：当前明亮标注，可用可点，
                // 不提供灰色不可选（单档不再点了没反应）
                com.musicfusion.app.plugin.mvQualityOptions(
                    detail.qualities, detail.currentQuality,
                ) { detail.qualityLabelOf(it) }
                    .forEach { option ->
                    DropdownMenuItem(
                        text = {
                            Text(
                                option.label +
                                    if (option.current) "（当前）"
                                    else "",
                                color = when {
                                    option.current -> tokens.primary
                                    option.available ->
                                        tokens.onSurface
                                    else -> tokens.onSurfaceMuted
                                },
                                fontWeight = if (option.current)
                                    FontWeight.Bold
                                else FontWeight.Normal,
                            )
                        },
                        enabled = option.available &&
                            !option.current,
                        onClick = {
                            qualityMenuOpen = false
                            option.raw?.let(onSelectQuality)
                        },
                    )
                }
            }
        }
        // fix254 倍速与总设置互换：倍速放总设置原位置
        Box(
            modifier = Modifier.weight(1f),
            contentAlignment = Alignment.Center,
        ) {
        MvSpeedButton(
            speed = speed,
            onSelectSpeed = onSelectSpeed,
            tint = tokens.onSurface,
            backgroundColor = Color.Transparent,
        )
        }
        // fix253 睡眠移设置行（画质/倍速/睡眠/总设置）
        Box(
            modifier = Modifier.weight(1f),
            contentAlignment = Alignment.Center,
        ) {
        MvSleepTimerButton(
            remainingMinutes = sleepTimerRemainingMinutes,
            setMinutes = sleepTimerSetMinutes,
            onSleepTimer = onSleepTimer,
            tint = tokens.onSurface,
        )
        }
        // fix280 原邀请位换画中画小窗口按钮（邀请+
        // 分享已移播放量后）；不支持/权限被关明示
        Box(
            modifier = Modifier.weight(1f),
            contentAlignment = Alignment.Center,
        ) {
        val pipContext = LocalContext.current
        var pipFailed by remember { mutableStateOf(false) }
        val pipSupported = remember(pipContext) {
            mvPipSupported(pipContext)
        }
        ControlIconTipButton(
            iconRes = R.drawable.ic_pip_enter,
            description = "画中画",
            tipText = when {
                !pipSupported -> "此设备不支持画中画"
                pipFailed -> "画中画未开启，请在系统设置允许"
                else -> "画中画小窗口"
            },
            onClick = {
                val activity = pipContext.findActivity()
                pipFailed = activity == null ||
                    !enterMvPip(activity)
            },
            tint = tokens.onSurface,
            buttonSize = 48.dp,
        )
        }
    }
    // 下行图标：收藏爱心/桌面歌词/歌词校准/下载
    Row(
        modifier = Modifier.fillMaxWidth()
            .padding(bottom = tokens.itemSpacing),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier.weight(1f),
            contentAlignment = Alignment.Center,
        ) {
        ControlIconTipButton(
            iconRes = if (state.favorite)
                R.drawable.ic_player_favorite_filled
            else R.drawable.ic_player_favorite,
            description = "收藏",
            tipText = if (state.favorite) "已取消收藏" else "已收藏",
            onClick = onToggleFavorite,
            enabled = detail.canFavorite,
            tint = tokens.onSurface,
        )
        }
        // fix253 桌面歌词/歌词校准移爱心后
        // fix247 桌面歌词开关：同播放胶囊 LRC 图标口径
        // （开主色无删除线；关灰色加水平删除线），同状态源
        // fix251 小修 桌面歌词图标+3秒提示（开/关状态文案）
        Box(
            modifier = Modifier.weight(1f),
            contentAlignment = Alignment.Center,
        ) {
        ControlIconTipButton(
            description = "桌面歌词",
            tipText = if (desktopLyricOn) "桌面歌词已关闭"
                else "桌面歌词已开启",
            onClick = onToggleDesktopLyric,
            tint = tokens.onSurface,
        ) {
            Box(contentAlignment = Alignment.Center) {
                Text(
                    "LRC",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.5.sp,
                    color = tokens.onSurface,
                )
                if (!desktopLyricOn) {
                    Box(
                        Modifier.width(30.dp)
                            .height(1.5.dp)
                            .align(Alignment.Center)
                            .background(tokens.onSurface),
                    )
                }
            }
        }
        }
        // fix239 歌词校准入口；fix251 图标+3秒提示
        Box(
            modifier = Modifier.weight(1f),
            contentAlignment = Alignment.Center,
        ) {
        ControlIconTipButton(
            description = "歌词校准",
            onClick = { calibrationOpen = !calibrationOpen },
            tint = tokens.onSurface,
        ) {
            // fix267 歌词校准图标四选项（默认 B，
            // 与听歌全屏入口同受控；桌面歌词 LRC
            // 开关相邻不并入）
            LyricCalibrationIcon(
                style = lyricCalibrationIcon,
                tint = tokens.onSurface,
                size = 24.dp,
                badgeTextColor = tokens.background,
            )
        }
        }
        // fix247 下载 MV 改下载图标，下拉选去向口径不变
        Box(
            modifier = Modifier.weight(1f),
            contentAlignment = Alignment.Center,
        ) {
            ControlIconTipButton(
                iconRes = R.drawable.ic_player_download,
                description = "下载 MV",
                onClick = { downloadMenuOpen = true },
                enabled = detail.canDownload,
                tint = tokens.onSurface,
            )
            DropdownMenu(
                expanded = downloadMenuOpen,
                onDismissRequest = { downloadMenuOpen = false },
            ) {
                DropdownMenuItem(
                    text = { Text("下载到本地（离线）") },
                    onClick = {
                        downloadMenuOpen = false
                        onDownloadMv(true)
                    },
                )
                DropdownMenuItem(
                    text = { Text("下载到 NAS 服务器") },
                    onClick = {
                        downloadMenuOpen = false
                        onDownloadMv(false)
                    },
                )
            }
        }
    }
    if (calibrationOpen) {
        MvLyricCalibrationPanel(
            offsetMs = state.lyricOffsetMs,
            onAdjust = onMvLyricOffsetAdjust,
            onReset = onMvLyricOffsetReset,
            onClose = { calibrationOpen = false },
        )
    }
    }
}

/**
 * fix239 MV 歌词校准面板；fix267 与听歌歌词校准
 * 同布局同命名（左竖排 0.5s/1s/5s 窄胶囊、右竖排
 * 上箭头/重置/下箭头、偏移两行、去「与歌声同步」）；
 * fix275 补步进秒数输入框（照听歌同款，自定义
 * 0.1–60 秒，上/下按该步进调整，三档与自定义互斥
 * 选中），面板宽与听歌缩窄后一致 132dp 不撑宽，
 * 去保存提示文字；听歌/歌词全屏面板冻结不动。
 * 保存口径不变——MV 点按即保存按这支 MV。
 * 范围 ±60 秒不变。
 */
@Composable
private fun MvLyricCalibrationPanel(
    offsetMs: Long,
    onAdjust: (Long) -> Unit,
    onReset: () -> Unit,
    onClose: () -> Unit,
) {
    val tokens = LocalMusicFusionTokens.current
    var stepMs by androidx.compose.runtime.saveable
        .rememberSaveable {
            androidx.compose.runtime.mutableLongStateOf(
                1_000L)
        }
    // fix275 步进输入文本独立保存中间态，点三档同步回写
    var stepText by androidx.compose.runtime.saveable
        .rememberSaveable {
            androidx.compose.runtime.mutableStateOf(
                lyricStepTextOf(stepMs))
        }
    val offsetSec = offsetMs / 1000.0
    val offsetLine1 = when {
        offsetMs > 0 ->
            "歌词前进 ${"%.1f".format(offsetSec)} 秒"
        offsetMs < 0 ->
            "歌词后退 ${"%.1f".format(-offsetSec)} 秒"
        else -> "偏移 0.0 秒"
    }
    val offsetLine2 = when {
        offsetMs > 0 -> "（提前显示）"
        offsetMs < 0 -> "（延后显示）"
        else -> ""
    }
    Box(
        modifier = Modifier.fillMaxWidth()
            .padding(bottom = tokens.itemSpacing),
        contentAlignment = Alignment.Center,
    ) {
    Column(
        modifier = Modifier.width(132.dp)
            .clip(RoundedCornerShape(16.dp))
            // 实底不透明：部分主题 card 半透明，
            // 面板走 dialogSurface
            .background(tokens.dialogSurface)
            .border(
                1.dp, tokens.outline.copy(alpha = 0.5f),
                RoundedCornerShape(16.dp))
            .padding(horizontal = 8.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            "歌词校准", fontSize = tokens.bodySize,
            fontWeight = FontWeight.SemiBold,
            color = tokens.onBackground,
            maxLines = 1, softWrap = false,
        )
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            listOf(offsetLine1, offsetLine2)
                .filter { it.isNotEmpty() }
                .forEach { line ->
                    Text(
                        line,
                        fontSize = tokens.captionSize,
                        maxLines = 1, softWrap = false,
                        color = tokens.onSurfaceMuted,
                    )
                }
        }
        Text(
            "歌词比声音快点延后，比声音慢点提前",
            fontSize = tokens.captionSize,
            color = tokens.onSurfaceMuted,
            maxLines = 2,
        )
        Row(
            modifier = Modifier.width(100.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(
                modifier = Modifier.width(48.dp),
                verticalArrangement =
                    Arrangement.spacedBy(8.dp),
            ) {
                listOf(500L to "0.5s", 1_000L to "1s",
                    5_000L to "5s").forEach { (ms, label) ->
                    val selected = stepMs == ms
                    Box(
                        modifier = Modifier.fillMaxWidth()
                            .height(40.dp)
                            .clip(RoundedCornerShape(20.dp))
                            .background(
                                if (selected) tokens.primary
                                else tokens.card)
                            .border(
                                1.dp,
                                if (selected) tokens.primary
                                else tokens.outline,
                                RoundedCornerShape(20.dp))
                            .clickable {
                                stepMs = ms
                                stepText = lyricStepTextOf(ms)
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            label, maxLines = 1,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (selected)
                                tokens.background
                            else tokens.onSurface,
                        )
                    }
                }
            }
            Column(
                horizontalAlignment =
                    Alignment.CenterHorizontally,
                verticalArrangement =
                    Arrangement.spacedBy(4.dp),
            ) {
                ControlIconTipButton(
                    iconRes = R.drawable.ic_lyric_up,
                    description = "歌词后退",
                    tipText = "歌词后退（延后显示）",
                    onClick = { onAdjust(-stepMs) },
                    tint = tokens.onSurface,
                    buttonSize = 44.dp, iconSize = 26.dp,
                )
                ControlIconTipButton(
                    iconRes = R.drawable.ic_lyric_reset,
                    description = "重置为 0",
                    onClick = onReset,
                    tint = tokens.onSurfaceMuted,
                    buttonSize = 44.dp, iconSize = 26.dp,
                )
                ControlIconTipButton(
                    iconRes = R.drawable.ic_lyric_down,
                    description = "歌词前进",
                    tipText = "歌词前进（提前显示）",
                    onClick = { onAdjust(stepMs) },
                    tint = tokens.onSurface,
                    buttonSize = 44.dp, iconSize = 26.dp,
                )
            }
        }
        // fix275 步进秒数输入（共用组件，80dp）：
        // 自定义后上/下按该步进调整
        LyricCalibrationStepInput(
            stepText = stepText,
            maxStepSec = 60.0,
            onStepTextChange = { stepText = it },
            onStepMsChange = { stepMs = it },
        )
        // fix269 校准图标四选项不在校准面板，移总设置
        // 独立设置界面（MV 播放控制）按顺序摆放
        // fix275 去「按这支 MV 保存 · 点按即保存」提示
        // 文字（与听歌去「按这首歌保存」同口径，
        // 保存口径不变，√保存×关闭保留）
        // fix269 底 √保存 ×关闭（与听歌侧同口径；
        // MV 点按即保存，√ 确认保存并关闭）
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ControlIconTipButton(
                iconRes = R.drawable.ic_lyric_save,
                description = "保存生效",
                tipText = "保存生效",
                onClick = onClose,
                tint = tokens.primary,
            )
            ControlIconTipButton(
                iconRes = R.drawable.ic_close,
                description = "关闭歌词校准面板",
                onClick = onClose,
                tint = tokens.onSurfaceMuted,
            )
        }
    }
    }
}

/**
 * fix249 MV 桌面歌词未匹配手动匹配行：搜索歌词跨插件候选
 * 点选绑定当前 MV，或上传本地 .lrc/.txt（上限 1MB）绑定；
 * 匹配成功后调用方整行隐藏。
 */
@Composable
private fun MvManualLyricRow(
    onOpenLyricSearch: () -> Unit,
    onUploadLyric: (String, String) -> Unit,
) {
    val tokens = LocalMusicFusionTokens.current
    val context = LocalContext.current
    val uploadLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        val name = runCatching {
            context.contentResolver.query(
                uri, arrayOf(OpenableColumns.DISPLAY_NAME),
                null, null, null,
            )?.use { cursor ->
                if (cursor.moveToFirst()) cursor.getString(0) else null
            }
        }.getOrNull() ?: "本地歌词"
        val text = runCatching {
            context.contentResolver.openInputStream(uri)?.use { input ->
                val bytes = input.readBytes()
                if (bytes.size > 1024 * 1024) "" else
                    String(bytes, Charsets.UTF_8)
            } ?: ""
        }.getOrDefault("")
        onUploadLyric(name, text)
    }
    Row(
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(tokens.card, RoundedCornerShape(12.dp))
            .border(1.dp, tokens.outline, RoundedCornerShape(12.dp))
            .padding(horizontal = 14.dp, vertical = 9.dp),
    ) {
        Text(
            "桌面歌词未匹配？",
            fontSize = tokens.captionSize,
            color = tokens.onSurfaceMuted, maxLines = 1)
        Text(
            "搜索歌词",
            fontSize = tokens.captionSize, color = tokens.primary,
            maxLines = 1,
            modifier = Modifier.clickable { onOpenLyricSearch() })
        Text(
            "上传本地歌词",
            fontSize = tokens.captionSize, color = tokens.primary,
            maxLines = 1,
            modifier = Modifier.clickable {
                uploadLauncher.launch(arrayOf("*/*"))
            })
    }
    Spacer(Modifier.height(tokens.itemSpacing))
}

/** 作者更多 MV 横滑卡：封面 + 标题 + 时长，点卡本页切换。 */
@Composable
private fun MvMoreCard(candidate: MvCandidateUi, onClick: () -> Unit) {
    val tokens = LocalMusicFusionTokens.current
    Column(
        modifier = Modifier.width(148.dp)
            .background(tokens.songCardBackground,
                RoundedCornerShape(12.dp))
            .border(1.dp, tokens.songCardBorderColor,
                RoundedCornerShape(12.dp))
            .clickable { onClick() }.padding(6.dp),
    ) {
        Box {
            CoverImage(
                source = CoverSource(candidate.coverUrl),
                title = candidate.title,
                size = 148.dp,
                modifier = Modifier.aspectRatio(16f / 9f),
                corner = tokens.cardRadius,
            )
            if (candidate.durationText.isNotBlank()) {
                Text(
                    candidate.durationText,
                    fontSize = tokens.captionSize,
                    color = Color.White,
                    modifier = Modifier.align(Alignment.BottomEnd)
                        .background(Color.Black.copy(alpha = 0.55f))
                        .padding(horizontal = 4.dp, vertical = 1.dp),
                )
            }
        }
        Text(
            candidate.title,
            fontSize = tokens.bodySize,
            color = tokens.onSurface,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** 相关推荐行：封面 + 标题/作者/播放量 + 来源印戳，点行本页切换。 */
@Composable
private fun MvRelatedRow(candidate: MvCandidateUi, onClick: () -> Unit) {
    val tokens = LocalMusicFusionTokens.current
    Row(
        modifier = Modifier.fillMaxWidth()
            .background(tokens.songCardBackground,
                RoundedCornerShape(12.dp))
            .border(1.dp, tokens.songCardBorderColor,
                RoundedCornerShape(12.dp))
            .clickable { onClick() }
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CoverImage(
            source = CoverSource(candidate.coverUrl),
            title = candidate.title,
            size = 96.dp,
            modifier = Modifier.aspectRatio(16f / 9f),
            corner = tokens.cardRadius,
        )
        Spacer(Modifier.width(tokens.chipSpacing))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                candidate.title,
                fontSize = tokens.bodySize,
                color = tokens.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            val sub = listOfNotNull(
                candidate.artistText.takeIf { it.isNotBlank() },
                candidate.playCount?.let { formatPlayCount(it) },
                candidate.durationText.takeIf { it.isNotBlank() },
            ).joinToString(" · ")
            if (sub.isNotBlank()) {
                Text(
                    sub,
                    fontSize = tokens.captionSize,
                    color = tokens.onSurfaceMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        SourceStampCard(candidate.pluginName)
    }
}

/** fix246 作者更多 MV 骨架：占位卡预留横滑区高度，加载完不跳版。 */
@Composable
private fun MvMoreSkeleton() {
    val tokens = LocalMusicFusionTokens.current
    Row(
        horizontalArrangement =
            Arrangement.spacedBy(tokens.chipSpacing),
    ) {
        repeat(3) {
            Column(modifier = Modifier.width(148.dp)) {
                Box(
                    Modifier.fillMaxWidth().aspectRatio(16f / 9f)
                        .clip(RoundedCornerShape(tokens.cardRadius))
                        .background(
                            tokens.onSurfaceMuted.copy(alpha = 0.18f)),
                )
                Spacer(Modifier.height(6.dp))
                Box(
                    Modifier.fillMaxWidth(0.8f).height(14.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(
                            tokens.onSurfaceMuted.copy(alpha = 0.18f)),
                )
            }
        }
    }
    Text(
        "正在加载作者的更多 MV…",
        fontSize = tokens.captionSize,
        color = tokens.onSurfaceMuted,
    )
}

/** fix246 同歌名相关推荐骨架：占位行预留高度。 */
@Composable
private fun MvRelatedSkeleton() {
    val tokens = LocalMusicFusionTokens.current
    Column(
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        repeat(3) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier.width(96.dp).aspectRatio(16f / 9f)
                        .clip(RoundedCornerShape(tokens.cardRadius))
                        .background(
                            tokens.onSurfaceMuted.copy(alpha = 0.18f)),
                )
                Spacer(Modifier.width(tokens.chipSpacing))
                Column(modifier = Modifier.weight(1f)) {
                    Box(
                        Modifier.fillMaxWidth(0.7f).height(14.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .background(tokens.onSurfaceMuted
                                .copy(alpha = 0.18f)),
                    )
                    Spacer(Modifier.height(6.dp))
                    Box(
                        Modifier.fillMaxWidth(0.45f).height(12.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .background(tokens.onSurfaceMuted
                                .copy(alpha = 0.14f)),
                    )
                }
            }
        }
    }
    Text(
        "正在加载同歌名相关推荐…",
        fontSize = tokens.captionSize,
        color = tokens.onSurfaceMuted,
    )
}
