package com.musicfusion.app.player

/**
 * fix149 NAS/本地文件音质自动识别：无损格式按格式标，
 * 有损按实际码率标（入库档名/码率优先，缺失用文件大小÷时长估算）。
 * 纯逻辑，单测 FileQualityTest。识别不出返回 null 不编。
 */
object FileQuality {
    private val lossless = setOf("flac", "wav", "ape", "alac", "aiff", "dsf", "dff")

    fun label(
        format: String?, quality: String?,
        sizeBytes: Long?, durationMs: Long?,
    ): String? {
        val fmt = format?.trim()?.lowercase()
            ?.substringAfterLast('/')?.substringAfterLast('.')
            ?.takeIf { it.isNotBlank() }
        val q = quality?.trim()?.lowercase()
        // 下载入库实际档名（无损档优先于码率估算）
        when (q) {
            "super", "flac24bit", "hires" -> return "超清 FLAC 24bit"
            "high", "flac" -> return "高品质 FLAC"
        }
        if (fmt in lossless) return when (fmt) {
            "flac" -> "高品质 FLAC"
            "wav" -> "无损 WAV"
            "ape" -> "无损 APE"
            "alac" -> "无损 ALAC"
            else -> "无损 ${fmt!!.uppercase()}"
        }
        val kbps = q?.let { parseKbps(it) }
            ?: estimateKbps(sizeBytes, durationMs)
            ?: when (q) {
                "standard" -> 320
                "low" -> 128
                else -> null
            }
            ?: return fmt?.uppercase()?.let { "$it 音质" }
        return tierLabel(kbps)
    }

    fun tierLabel(kbps: Int): String = when {
        kbps >= 700 -> "高品质 ${kbps}k"
        kbps >= 256 -> "标准 ${kbps}k"
        kbps >= 160 -> "高清 ${kbps}k"
        else -> "流畅 ${kbps}k"
    }

    private fun parseKbps(q: String): Int? =
        Regex("""(\d{2,4})\s*k""").find(q)?.groupValues?.get(1)
            ?.toIntOrNull()?.takeIf { it in 32..2000 }

    private fun estimateKbps(sizeBytes: Long?, durationMs: Long?): Int? {
        if (sizeBytes == null || durationMs == null) return null
        if (sizeBytes <= 0 || durationMs <= 0) return null
        val kbps = (sizeBytes * 8.0 / durationMs).toInt()
        return kbps.takeIf { it in 32..2000 }
    }
}
