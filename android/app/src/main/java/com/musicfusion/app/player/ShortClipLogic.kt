package com.musicfusion.app.player

/** fix150 试听/权限提示短片段判定：媒体时长远短于歌曲时长。 */
object ShortClipLogic {
    fun isPromptClip(trackDurationMs: Long?, mediaDurationMs: Long): Boolean {
        val track = trackDurationMs ?: return false
        if (track < 90_000L || mediaDurationMs <= 0L) return false
        return mediaDurationMs < track / 2 && track - mediaDurationMs > 45_000L
    }
}
