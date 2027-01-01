package com.musicfusion.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.musicfusion.app.settings.LyricCalibrationIconStyle

/**
 * fix267 歌词校准图标（设计稿
 * ~/workspace/lyric-calibration-icon-design/index.html
 * SVG 路径 1:1 移植，24 视口、线宽 1.8、圆头圆角）：
 * 纯箭头=现有 ic_lyric_adjust 路径；A 双向箭头半透明
 * 覆 LRC；B LRC 居中上下小箭头（默认）；C 箭头+LRC
 * 角标。听歌全屏与 MV 详情两处入口同受控。
 */
@Composable
internal fun LyricCalibrationIcon(
    style: LyricCalibrationIconStyle,
    tint: Color,
    size: Dp = 24.dp,
    /** C 角标内文字色（角标底=tint，字取背景色）。 */
    badgeTextColor: Color = Color.White,
) {
    Box(
        modifier = Modifier.size(size),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.size(size)) {
            val s = this.size.minDimension / 24f
            fun p(x: Float, y: Float) = Offset(x * s, y * s)
            fun line(
                x1: Float, y1: Float, x2: Float, y2: Float,
                alpha: Float = 1f,
            ) {
                drawLine(
                    tint.copy(alpha = alpha),
                    p(x1, y1), p(x2, y2),
                    strokeWidth = 1.8f * s,
                    cap = StrokeCap.Round,
                )
            }
            when (style) {
                LyricCalibrationIconStyle.ARROWS -> {
                    // M8,20V6M4.5,9.5L8,6l3.5,3.5
                    // M16,4v14M12.5,14.5L16,18l3.5,-3.5
                    line(8f, 20f, 8f, 6f)
                    line(4.5f, 9.5f, 8f, 6f)
                    line(8f, 6f, 11.5f, 9.5f)
                    line(16f, 4f, 16f, 18f)
                    line(12.5f, 14.5f, 16f, 18f)
                    line(16f, 18f, 19.5f, 14.5f)
                }
                LyricCalibrationIconStyle.A -> {
                    // M7.6 20.5V4.2M4.9 6.9L7.6 4.2l2.7 2.7
                    // M16.4 3.5v16.3M13.7 17.1l2.7 2.7
                    // 2.7-2.7，opacity .58 覆 LRC
                    line(7.6f, 20.5f, 7.6f, 4.2f, 0.58f)
                    line(4.9f, 6.9f, 7.6f, 4.2f, 0.58f)
                    line(7.6f, 4.2f, 10.3f, 6.9f, 0.58f)
                    line(16.4f, 3.5f, 16.4f, 19.8f, 0.58f)
                    line(13.7f, 17.1f, 16.4f, 19.8f, 0.58f)
                    line(16.4f, 19.8f, 19.1f, 17.1f, 0.58f)
                }
                LyricCalibrationIconStyle.B -> {
                    // M12 6.2V2.6M9.7 4.5L12 2.6l2.3 1.9
                    // M12 17.8v3.6M9.7 19.5l2.3 1.9
                    // 2.3-1.9，LRC 居中不压字
                    line(12f, 6.2f, 12f, 2.6f)
                    line(9.7f, 4.5f, 12f, 2.6f)
                    line(12f, 2.6f, 14.3f, 4.5f)
                    line(12f, 17.8f, 12f, 21.4f)
                    line(9.7f, 19.5f, 12f, 21.4f)
                    line(12f, 21.4f, 14.3f, 19.5f)
                }
                LyricCalibrationIconStyle.C -> {
                    // M7 18.5V5M4.2 7.8L7 5l2.8 2.8
                    // M13.5 3.5v13.5M10.7 14.2l2.8 2.8
                    // 2.8-2.8 + 右下 LRC 胶囊角标
                    line(7f, 18.5f, 7f, 5f)
                    line(4.2f, 7.8f, 7f, 5f)
                    line(7f, 5f, 9.8f, 7.8f)
                    line(13.5f, 3.5f, 13.5f, 17f)
                    line(10.7f, 14.2f, 13.5f, 17f)
                    line(13.5f, 17f, 16.3f, 14.2f)
                    drawRoundRect(
                        color = tint,
                        topLeft = p(12.2f, 15.6f),
                        size = androidx.compose.ui.geometry
                            .Size(10.6f * s, 6.4f * s),
                        cornerRadius =
                            androidx.compose.ui.geometry
                                .CornerRadius(3.2f * s, 3.2f * s),
                    )
                }
            }
        }
        when (style) {
            LyricCalibrationIconStyle.A -> Text(
                "LRC",
                fontSize = (size.value * 7.6f / 24f).sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.4.sp,
                color = tint,
                maxLines = 1,
                modifier = Modifier.offset(
                    y = size * (15.2f / 24f - 0.5f) -
                        size * 0.16f),
            )
            LyricCalibrationIconStyle.B -> Text(
                "LRC",
                fontSize = (size.value * 7.8f / 24f).sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.4.sp,
                color = tint,
                maxLines = 1,
                modifier = Modifier.offset(
                    y = size * (15.4f / 24f - 0.5f) -
                        size * 0.16f),
            )
            LyricCalibrationIconStyle.C -> Text(
                "LRC",
                fontSize = (size.value * 4.6f / 24f).sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.2.sp,
                color = badgeTextColor,
                maxLines = 1,
                modifier = Modifier.offset(
                    x = size * (17.5f / 24f - 0.5f),
                    y = size * (18.8f / 24f - 0.5f)),
            )
            LyricCalibrationIconStyle.ARROWS -> Unit
        }
    }
}

/**
 * fix268 歌词校准图标选项：只放听歌/MV 详情点总设置
 * 出现的独立设置界面（不在校准面板内），不归播放胶囊、设置主界面
 * 不重复添加；两处入口同受控、默认 B 不变。
 * 面板宽 148dp，四选项 2x2 图标格（图标+小字），
 * 选中描边主色。
 */
@Composable
internal fun LyricCalibrationIconPicker(
    selected: LyricCalibrationIconStyle,
    onChange: (LyricCalibrationIconStyle) -> Unit,
) {
    val tokens = com.musicfusion.app.ui.theme
        .LocalMusicFusionTokens.current
    Text(
        "校准图标",
        fontSize = tokens.captionSize,
        color = tokens.onSurfaceMuted,
        maxLines = 1, softWrap = false,
    )
    LyricCalibrationIconStyle.entries.chunked(2)
        .forEach { rowStyles ->
            Row(
                horizontalArrangement =
                    Arrangement.spacedBy(8.dp),
            ) {
                rowStyles.forEach { style ->
                    val isSelected = style == selected
                    Column(
                        horizontalAlignment =
                            Alignment.CenterHorizontally,
                        modifier = Modifier.size(width = 52.dp,
                            height = 48.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(
                                if (isSelected)
                                    tokens.primary.copy(
                                        alpha = 0.16f)
                                else tokens.card)
                            .border(
                                1.dp,
                                if (isSelected) tokens.primary
                                else tokens.outline,
                                RoundedCornerShape(12.dp))
                            .clickable { onChange(style) },
                        verticalArrangement =
                            Arrangement.Center,
                    ) {
                        LyricCalibrationIcon(
                            style = style,
                            tint = tokens.onSurface,
                            size = 24.dp,
                        )
                        Text(
                            // 窄格只显短名（纯箭头/A/B/C）
                            style.label
                                .substringBefore(' '),
                            fontSize = 10.sp,
                            color = tokens.onSurfaceMuted,
                            maxLines = 1, softWrap = false,
                        )
                    }
                }
            }
        }
}
