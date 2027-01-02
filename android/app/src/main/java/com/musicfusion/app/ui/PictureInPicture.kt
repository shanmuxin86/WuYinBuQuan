package com.musicfusion.app.ui

import android.app.Activity
import android.app.PendingIntent
import android.app.PictureInPictureParams
import android.app.RemoteAction
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.drawable.Icon
import android.util.Rational
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.musicfusion.app.MainActivity
import com.musicfusion.app.R

/**
 * fix280 MV 系统画中画（精简小窗口）：状态由
 * MainActivity.onPictureInPictureModeChanged 回写，
 * MV 详情据此只留视频区+中间恢复图标。
 */
object MvPipState {
    var inPip by mutableStateOf(false)
}

fun Context.findActivity(): Activity? {
    var ctx: Context? = this
    while (ctx is ContextWrapper) {
        if (ctx is Activity) return ctx
        ctx = ctx.baseContext
    }
    return null
}

/** 设备是否支持系统画中画（TV/低端机可能无此特性）。 */
fun mvPipSupported(context: Context): Boolean =
    context.packageManager.hasSystemFeature(
        PackageManager.FEATURE_PICTURE_IN_PICTURE)

/**
 * 进入画中画小窗口：16:9，系统浮层带「恢复详情」
 * RemoteAction（小窗口点按出浮层，中间图标点按
 * 回 MV 播放详情页）。返回 false=系统拒绝（常见
 * 画中画权限被关），调用方明示不假装成功。
 */
fun enterMvPip(activity: Activity): Boolean {
    if (!mvPipSupported(activity)) return false
    return runCatching {
        val restoreIntent = Intent(activity, MainActivity::class.java)
            .addFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_CLEAR_TOP or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP)
        val restorePending = PendingIntent.getActivity(
            activity, 2801, restoreIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or
                PendingIntent.FLAG_IMMUTABLE)
        val restoreAction = RemoteAction(
            Icon.createWithResource(activity, R.drawable.ic_pip_restore),
            "恢复详情", "恢复 MV 播放详情页", restorePending)
        val params = PictureInPictureParams.Builder()
            .setAspectRatio(Rational(16, 9))
            .setActions(listOf(restoreAction))
            .build()
        activity.enterPictureInPictureMode(params)
    }.getOrDefault(false)
}

/** 小窗口中间恢复图标点按：拉起主界面回详情页。 */
fun restoreFromMvPip(context: Context) {
    runCatching {
        context.startActivity(
            Intent(context, MainActivity::class.java).addFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_CLEAR_TOP or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP))
    }
}
