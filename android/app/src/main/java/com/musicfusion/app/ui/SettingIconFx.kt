package com.musicfusion.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.musicfusion.app.settings.CoverFx
import com.musicfusion.app.settings.CoverStyle
import com.musicfusion.app.settings.SettingIconFx
import com.musicfusion.app.settings.resolveSettingIconFx
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * fix258 设置图标特效共用口径：详情页右上角图标与
 * 播放页外观/详情面板预览同一套动画。开关关=固定不动；
 * 开启时选一：旋转（9 秒一圈，同黑胶）/呼吸光晕/
 * 脉冲缩放/摇摆/同步封面特效（fix293 按映射表与
 * 封面特效同形态：音响振动/水波粼粼/频谱条/双环
 * 粒子摇摆/粒子律动扩散/海浪翻滚逐项同名同形，
 * 无对应形态明示静止不冒充）。暂停冻结。
 */
@Composable
fun SettingIconFxBox(
    enabled: Boolean,
    fx: SettingIconFx,
    playing: Boolean,
    glowColor: Color,
    coverStyle: CoverStyle = CoverStyle.SQUARE,
    coverFx: CoverFx = CoverFx.NONE,
    size: Dp = 34.dp,
    content: @Composable () -> Unit,
) {
    // 同步封面特效先按映射表解析为具体特效再动
    val resolvedFx = resolveSettingIconFx(fx, coverStyle, coverFx)
    var phaseMs by remember { mutableStateOf(0f) }
    LaunchedEffect(enabled, playing, resolvedFx) {
        if (!enabled) {
            phaseMs = 0f
            return@LaunchedEffect
        }
        if (!playing) return@LaunchedEffect
        var lastFrame = -1L
        while (true) {
            withFrameMillis { frame ->
                if (lastFrame >= 0) {
                    phaseMs += (frame - lastFrame).toFloat()
                }
                lastFrame = frame
            }
        }
    }
    val t = phaseMs / 1000f
    val wave = sin(t * 2f * PI.toFloat() / 2.4f)
    val rotation = if (!enabled) 0f else when (resolvedFx) {
        SettingIconFx.ROTATE -> (phaseMs * 360f / 9000f) % 360f
        SettingIconFx.SWAY -> 14f * wave
        // 双环粒子摇摆：图标如旋钮/钟摆左右摆转
        SettingIconFx.PARTICLES_SWAY -> 16f * wave
        SettingIconFx.WAVE -> 8f * wave
        else -> 0f
    }
    val scale = if (!enabled) 1f else when (resolvedFx) {
        SettingIconFx.PULSE -> 1f + 0.13f * wave
        SettingIconFx.SPEAKER -> 1f + 0.13f * wave
        SettingIconFx.GLOW -> 1f + 0.05f * wave
        else -> 1f
    }
    Box(
        modifier = Modifier.size(size),
        contentAlignment = Alignment.Center,
    ) {
        if (enabled && resolvedFx == SettingIconFx.GLOW) {
            Canvas(Modifier.fillMaxSize()) {
                val r = this.size.minDimension / 2f
                drawCircle(
                    color = glowColor.copy(
                        alpha = 0.16f + 0.14f * (wave * 0.5f + 0.5f)),
                    radius = r * (0.92f + 0.08f * wave),
                )
            }
        }
        if (enabled) {
            // fix293 同步同形态覆盖层：与封面特效同形
            Canvas(Modifier.fillMaxSize()) {
                val r = this.size.minDimension / 2f
                when (resolvedFx) {
                    SettingIconFx.SPEAKER -> {
                        // 音响振动：同心振动环扩散
                        for (i in 0 until 2) {
                            val frac = ((t / 1.2f) + i * 0.5f) % 1f
                            drawCircle(
                                glowColor.copy(
                                    alpha = (1f - frac) * 0.55f),
                                radius = r * (0.55f + frac * 0.45f),
                                style = Stroke(width = 2f),
                            )
                        }
                    }
                    SettingIconFx.RIPPLE -> {
                        // 水波粼粼：水纹环层层外扩
                        for (i in 0 until 3) {
                            val frac = ((t / 1.8f) +
                                i / 3f) % 1f
                            drawCircle(
                                glowColor.copy(
                                    alpha = (1f - frac) * 0.6f),
                                radius = r * (0.35f + frac * 0.65f),
                                style = Stroke(width = 1.8f),
                            )
                        }
                    }
                    SettingIconFx.SPECTRUM -> {
                        // 频谱条：环绕竖条随相位起伏
                        for (i in 0 until 12) {
                            val angle = i / 12f * 2f *
                                PI.toFloat()
                            val h = 0.18f + 0.22f *
                                (sin(t * 6f + i * 1.7f) * 0.5f +
                                    0.5f)
                            val inner = r * 0.72f
                            drawLine(
                                glowColor.copy(alpha = 0.85f),
                                Offset(
                                    center.x + cos(angle) * inner,
                                    center.y + sin(angle) * inner),
                                Offset(
                                    center.x + cos(angle) *
                                        inner * (1f + h),
                                    center.y + sin(angle) *
                                        inner * (1f + h)),
                                strokeWidth = 2.4f,
                            )
                        }
                    }
                    SettingIconFx.PARTICLES_SWAY -> {
                        // 双环粒子摇摆：两圈粒子一顺一逆
                        // 摆转（图标本体同步摇摆见 rotation）
                        for (ring in 0 until 2) {
                            val ringR = r *
                                (if (ring == 0) 0.98f else 0.78f)
                            val dir = if (ring == 0) 1f else -1f
                            val swing = dir * 0.5f * wave
                            for (i in 0 until 10) {
                                val angle = i / 10f * 2f *
                                    PI.toFloat() + swing
                                drawCircle(
                                    glowColor.copy(alpha = 0.9f),
                                    radius = 2.2f,
                                    center = Offset(
                                        center.x +
                                            cos(angle) * ringR,
                                        center.y +
                                            sin(angle) * ringR),
                                )
                            }
                        }
                    }
                    SettingIconFx.PARTICLES_OUTWARD -> {
                        // 粒子律动扩散：波次圆点往外扩散
                        for (waveIdx in 0 until 3) {
                            val frac = ((t / 2.4f) +
                                waveIdx / 3f) % 1f
                            val alpha = when {
                                frac < 0.15f -> frac / 0.15f
                                frac > 0.7f ->
                                    (1f - frac) / 0.3f
                                else -> 1f
                            }.coerceIn(0f, 1f)
                            for (i in 0 until 8) {
                                val seed = ((waveIdx * 17L +
                                    i * 2654435761L) % 1000) /
                                    1000f
                                val angle = seed * 2f *
                                    PI.toFloat()
                                val radius = r *
                                    (0.45f + frac * 0.55f)
                                drawCircle(
                                    glowColor.copy(
                                        alpha = alpha * 0.95f),
                                    radius = 2.6f - frac * 1.2f,
                                    center = Offset(
                                        center.x +
                                            cos(angle) * radius,
                                        center.y +
                                            sin(angle) * radius),
                                )
                            }
                        }
                    }
                    SettingIconFx.WAVE -> {
                        // 海浪翻滚：下缘波浪线翻滚
                        val path = Path()
                        for (i in 0..24) {
                            val x = this.size.width * i / 24f
                            val y = this.size.height * 0.82f +
                                sin(i / 24f * 2f * PI.toFloat() *
                                    2f + t * 4f) * r * 0.10f
                            if (i == 0) path.moveTo(x, y)
                            else path.lineTo(x, y)
                        }
                        drawPath(
                            path,
                            glowColor.copy(alpha = 0.85f),
                            style = Stroke(width = 2.4f),
                        )
                    }
                    else -> Unit
                }
            }
        }
        Box(
            modifier = Modifier.fillMaxSize()
                .graphicsLayer {
                    rotationZ = rotation
                    scaleX = scale
                    scaleY = scale
                },
            contentAlignment = Alignment.Center,
        ) { content() }
    }
}
