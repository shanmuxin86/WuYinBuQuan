package com.musicfusion.app.ui

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.unit.dp
import com.musicfusion.app.R

/**
 * fix267 邀请一起听/一起看占位面板：纯图标入口在听歌
 * 详情与 MV 详情分享按钮旁，点按 3 秒提示（ControlIconTip
 * 现有机制）；实时同步走服务器房间、后续单独排包，
 * 未接通前明示占位，不假装可加入、不做直连。
 */
@Composable
internal fun InviteTogetherButton(
    watch: Boolean,
    tint: androidx.compose.ui.graphics.Color,
    // fix268 与同行分享按钮等高（听歌 48dp/MV 44dp）
    buttonSize: androidx.compose.ui.unit.Dp = 48.dp,
) {
    var open by androidx.compose.runtime.remember {
        androidx.compose.runtime.mutableStateOf(false)
    }
    val label = if (watch) "邀请一起看" else "邀请一起听"
    ControlIconTipButton(
        iconRes = R.drawable.ic_invite_together,
        description = label,
        onClick = { open = true },
        tint = tint,
        buttonSize = buttonSize,
        iconSize = 24.dp,
    )
    if (open) {
        AlertDialog(
            onDismissRequest = { open = false },
            title = { Text(label) },
            text = {
                Text(
                    "实时同步未接通，服务器房间后续开通。" +
                        "开通后可邀请朋友进同一房间" +
                        (if (watch) "同步看这支 MV。"
                        else "同步听这首歌。"),
                )
            },
            confirmButton = {
                TextButton(onClick = { open = false }) {
                    Text("知道了")
                }
            },
        )
    }
}

