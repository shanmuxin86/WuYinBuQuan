package com.musicfusion.app

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.res.Configuration
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.remember
import coil.Coil
import coil.ImageLoader
import coil.disk.DiskCache
import coil.memory.MemoryCache
import com.musicfusion.app.ui.AppNav
import java.io.File

/**
 * 入口 Activity（骨架，未编译验证）。
 * 独立模式优先：不连服务端，装插件即可播放；服务端为可选增强。
 * 主题由 AppNav 内 MusicFusionTheme 按 ThemeStore 设置包裹，
 * 此处不再套裸 MaterialTheme。
 */
class MainActivity : ComponentActivity() {
    // fix282 画中画中间恢复图标广播：把本任务拉回
    // 前台退出小窗口回 MV 详情（直接拉起同 Activity
    // 真机不可靠，曾要点多次才恢复）
    private val pipRestoreReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            startActivity(
                Intent(context, MainActivity::class.java).addFlags(
                    Intent.FLAG_ACTIVITY_REORDER_TO_FRONT or
                        Intent.FLAG_ACTIVITY_SINGLE_TOP))
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        val pipFilter = IntentFilter(
            com.musicfusion.app.ui.ACTION_PIP_RESTORE)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            registerReceiver(pipRestoreReceiver, pipFilter,
                Context.RECEIVER_NOT_EXPORTED)
        } else {
            @Suppress("UnspecifiedRegisterReceiverFlag")
            registerReceiver(pipRestoreReceiver, pipFilter)
        }
        super.onCreate(savedInstanceState)
        // 封面磁盘缓存（fix45）：显式配置 Coil 全局 loader，
        // 二次打开封面秒出、不重复下载；忽略源站 no-cache 头
        Coil.setImageLoader(
            ImageLoader.Builder(applicationContext)
                .memoryCache {
                    MemoryCache.Builder(applicationContext)
                        .maxSizePercent(0.25).build()
                }
                .diskCache {
                    DiskCache.Builder()
                        .directory(File(cacheDir, "cover_cache"))
                        .maxSizeBytes(256L * 1024 * 1024)
                        .build()
                }
                .respectCacheHeaders(false)
                .build(),
        )
        // 全屏沉浸：内容延伸到状态栏/导航栏后，底部菜单背景贴到
        // 屏幕最底边（消除系统导航区白边），安全区由 Compose insets 处理
        // fix280 画中画状态回写（MV 详情精简小窗口）
        com.musicfusion.app.ui.MvPipState.inPip =
            isInPictureInPictureMode
        enableEdgeToEdge()
        setContent {
            val container = remember { AppContainer(applicationContext) }
            AppNav(container)
        }
    }

    override fun onDestroy() {
        runCatching { unregisterReceiver(pipRestoreReceiver) }
        super.onDestroy()
    }

    // fix280 系统画中画进出回写状态，MV 详情据此
    // 只留视频区+恢复图标 / 恢复完整详情页
    override fun onPictureInPictureModeChanged(
        isInPictureInPictureMode: Boolean,
        newConfig: Configuration,
    ) {
        super.onPictureInPictureModeChanged(
            isInPictureInPictureMode, newConfig)
        com.musicfusion.app.ui.MvPipState.inPip =
            isInPictureInPictureMode
    }
}
