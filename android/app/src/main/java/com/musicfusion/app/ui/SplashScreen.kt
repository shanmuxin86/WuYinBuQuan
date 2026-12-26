package com.musicfusion.app.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.sin

/**
 * fix155 开屏品牌动态页：冷启动先出品牌画面（应用名+口号+
 * 五音律动条），插件恢复与发现页三段（推荐歌单/MV推荐/榜单）
 * fix161：图标作淡背景水印，前景依次浮现「五音齐全」名称、
 * 功能简介与五类功能胶囊，给发现页插件加载留短暂缓冲；
 * 在后台继续加载，主界面在开屏后同步组装；就绪（或超时兜底）
 * 才揭开，进发现页时下拉与卡片已齐，不再灰屏、转圈、滑动卡顿
 * 中操作。原生窗口背景同色同图（res/drawable/splash_background），
 * Compose 首帧前也不露系统灰底。
 * fix159：图标只能用前景 PNG，@mipmap/ic_launcher 在 API26+ 是
 * adaptive-icon XML，bitmap/painterResource 加载会直接崩溃。
 */
@Composable
fun SplashScreen(status: String, modifier: Modifier = Modifier) {
    val transition = rememberInfiniteTransition(label = "splash")
    val phase by transition.animateFloat(
        initialValue = 0f, targetValue = (2 * Math.PI).toFloat(),
        animationSpec = infiniteRepeatable(
            tween(1400, easing = LinearEasing), RepeatMode.Restart,
        ),
        label = "splashPhase",
    )
    // fix161 入场动态：图标→名称→简介→功能胶囊依次浮现上移
    val enter = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        enter.animateTo(1f, tween(1_200, easing = FastOutSlowInEasing))
    }
    fun stage(from: Float): Float =
        ((enter.value - from) / (1f - from)).coerceIn(0f, 1f)
    Box(
        modifier = modifier.fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(Color(0xFF0B1220), Color(0xFF10233B),
                        Color(0xFF0B1220)),
                ),
            )
            // 开屏期间吞掉点按/滑动，不让用户在未就绪的主界面上操作
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
            ) {},
        contentAlignment = Alignment.Center,
    ) {
        // 图标作背景：大尺寸淡水印铺底，前景内容在其上浮现
        Image(
            painter = painterResource(
                com.musicfusion.app.R.drawable.ic_launcher_foreground),
            contentDescription = null,
            modifier = Modifier.size(420.dp)
                .graphicsLayer {
                    alpha = 0.10f + 0.06f * stage(0f)
                    val sc = 0.92f + 0.08f * stage(0f)
                    scaleX = sc; scaleY = sc
                },
        )
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            modifier = Modifier.padding(horizontal = 32.dp),
        ) {
            Image(
                painter = painterResource(
                    com.musicfusion.app.R.drawable.ic_launcher_foreground),
                contentDescription = "五音齐全",
                modifier = Modifier.size(132.dp)
                    .graphicsLayer {
                        alpha = stage(0f)
                        val sc = 0.86f + 0.14f * stage(0f)
                        scaleX = sc; scaleY = sc
                        translationY = 24f * (1f - stage(0f))
                    }
                    .clip(RoundedCornerShape(28.dp)),
            )
            Spacer(Modifier.height(16.dp))
            Text(
                "五音齐全", fontSize = 44.sp, fontWeight = FontWeight.Bold,
                color = Color.White, letterSpacing = 8.sp,
                modifier = Modifier.graphicsLayer {
                    alpha = stage(0.18f)
                    translationY = 28f * (1f - stage(0.18f))
                },
            )
            Spacer(Modifier.height(12.dp))
            Text(
                "听歌、看 MV、K歌、电台、演奏\n一款软件全都有",
                fontSize = 16.sp, lineHeight = 24.sp, color = Color(0xFF7FE3C3),
                textAlign = TextAlign.Center,
                modifier = Modifier.graphicsLayer {
                    alpha = stage(0.38f)
                    translationY = 24f * (1f - stage(0.38f))
                },
            )
            Spacer(Modifier.height(8.dp))
            Text(
                "在线插件 · 本地音乐 · NAS 曲库\n搜 · 听 · 看 · 演 · 唱 · 存",
                fontSize = 14.sp, color = Color(0xFFB8C6D9),
                textAlign = TextAlign.Center, lineHeight = 22.sp,
                modifier = Modifier.graphicsLayer {
                    alpha = stage(0.52f)
                    translationY = 20f * (1f - stage(0.52f))
                },
            )
            Spacer(Modifier.height(20.dp))
            // 五类功能胶囊依次浮现，与简介互相对照
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("听歌", "MV", "K歌", "电台", "演奏")
                    .forEachIndexed { i, label ->
                        val a = stage(0.58f + i * 0.07f)
                        Text(
                            label, fontSize = 13.sp,
                            color = Color(0xFFD9FFF2),
                            modifier = Modifier
                                .graphicsLayer {
                                    alpha = a
                                    translationY = 16f * (1f - a)
                                }
                                .clip(RoundedCornerShape(999.dp))
                                .background(Color(0x332FD6A3))
                                .padding(horizontal = 12.dp, vertical = 6.dp),
                        )
                    }
            }
            Spacer(Modifier.height(28.dp))
            // 五音律动条：宫商角徵羽五柱随相位起伏
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.height(56.dp),
            ) {
                val labels = listOf("宫", "商", "角", "徵", "羽")
                labels.forEachIndexed { i, label ->
                    val h = 18f + 30f *
                        ((sin(phase + i * 1.1f) + 1f) / 2f)
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Box(
                            modifier = Modifier.width(10.dp)
                                .height(h.dp)
                                .clip(RoundedCornerShape(5.dp))
                                .background(Color(0xFF2FD6A3)),
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(label, fontSize = 11.sp,
                            color = Color(0xFF8FA6BE))
                    }
                }
            }
            Spacer(Modifier.height(28.dp))
            Text(status, fontSize = 14.sp, color = Color(0xFFB8C6D9))
        }
    }
}

/** fix155 开屏就绪判定（纯逻辑，单测/verify 同口径）。 */
object SplashGate {
    const val MIN_MS = 1_600L
    const val MAX_MS = 10_000L

    fun ready(
        elapsedMs: Long,
        pluginsLoading: Boolean,
        playlistsLoading: Boolean,
        chartsLoading: Boolean,
        mvsLoading: Boolean,
    ): Boolean {
        if (elapsedMs < MIN_MS) return false
        if (elapsedMs >= MAX_MS) return true
        return !pluginsLoading && !playlistsLoading &&
            !chartsLoading && !mvsLoading
    }

    fun status(
        pluginsLoading: Boolean,
        playlistsLoading: Boolean,
        chartsLoading: Boolean,
        mvsLoading: Boolean,
        chartLoaded: Int,
        chartTotal: Int,
    ): String = when {
        pluginsLoading -> "正在加载插件…"
        playlistsLoading || chartsLoading || mvsLoading ->
            if (chartTotal > 0)
                "正在准备推荐歌单、MV推荐和榜单…" +
                    "（已加载 $chartLoaded/$chartTotal 个插件）"
            else "正在准备推荐歌单、MV推荐和榜单…"
        else -> "准备就绪"
    }
}


/**
 * fix155 开屏门控覆盖层：自收集发现页状态+计时，计时重组只
 * 发生在覆盖层自身，不拖主界面（开屏后组装）反复重组卡顿。
 */
@Composable
fun SplashOverlay(
    stateFlow: kotlinx.coroutines.flow.StateFlow<DiscoverUiState>,
    onDone: () -> Unit,
) {
    val st by stateFlow.collectAsState()
    var elapsedMs by remember { mutableStateOf(0L) }
    LaunchedEffect(Unit) {
        val start = System.currentTimeMillis()
        while (true) {
            elapsedMs = System.currentTimeMillis() - start
            kotlinx.coroutines.delay(100)
        }
    }
    if (SplashGate.ready(
            elapsedMs, st.pluginsLoading, st.playlistsLoading,
            st.chartsLoading, st.mvsLoading,
        )
    ) {
        SideEffect { onDone() }
    } else {
        SplashScreen(
            status = SplashGate.status(
                st.pluginsLoading, st.playlistsLoading,
                st.chartsLoading, st.mvsLoading,
                st.chartLoadedPluginCount, st.chartTotalPluginCount,
            ),
        )
    }
}
