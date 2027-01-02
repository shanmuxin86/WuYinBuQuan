package com.musicfusion.app.ui

import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * fix275 MV 歌词校准步进秒数输入（照听歌校准面板
 * 同款补齐，听歌/歌词全屏原面板冻结不动）：自定义
 * 步进秒数，输入合法
 * （0.1–上限秒）即回写步进毫秒，上/下按该步进调整；
 * 点 0.5s/1s/5s 三档由调用方同步回写文本，选中态
 * 以步进毫秒相等判定，三档与自定义互斥一致。
 * 文本独立保存中间态（空/「0.」/「2.」都保留）。
 * 宽度 80dp 与 fix271 听歌缩窄口径一致不撑宽面板。
 */
@Composable
internal fun LyricCalibrationStepInput(
    stepText: String,
    maxStepSec: Double,
    enabled: Boolean = true,
    onStepTextChange: (String) -> Unit,
    onStepMsChange: (Long) -> Unit,
) {
    OutlinedTextField(
        value = stepText,
        onValueChange = { raw ->
            if (raw.matches(Regex("""\d{0,2}(\.\d{0,3})?"""))) {
                onStepTextChange(raw)
                raw.toDoubleOrNull()
                    ?.takeIf { it in 0.1..maxStepSec }
                    ?.let {
                        onStepMsChange(
                            kotlin.math.round(it * 1000)
                                .toLong())
                    }
            }
        },
        enabled = enabled,
        singleLine = true,
        textStyle = TextStyle(fontSize = 13.sp),
        label = { Text("步进秒数", fontSize = 12.sp) },
        suffix = { Text("秒", fontSize = 12.sp) },
        keyboardOptions = KeyboardOptions(
            keyboardType = KeyboardType.Decimal),
        modifier = Modifier.width(80.dp),
    )
}

/** fix275 步进毫秒→输入框文本（整秒不带小数点）。 */
internal fun lyricStepTextOf(stepMs: Long): String =
    if (stepMs % 1000L == 0L) "${stepMs / 1000}"
    else "${stepMs / 1000.0}"
