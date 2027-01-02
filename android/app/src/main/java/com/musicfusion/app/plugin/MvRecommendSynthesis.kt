package com.musicfusion.app.plugin

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONObject

/**
 * fix270 MV 推荐合成兜底（发现页与 MV 底部页共用一份实现）。
 *
 * 背景（2026-12-29 审计 + 真机）：87 插件中声明 MV 的只有
 * 8 支 hebi 系（聚合/B站/酷狗/酷我/咪咕/网易云/汽水/QQ），
 * 只有 mvUrl 取链方法、无推荐列表、无 search(mv) 类型；
 * 只有带 getMvList/search(mv) 的完整版网易云能在 MV 页出卡，
 * 其余平台在推荐通道必然为空——不是取链全坏，是没接合成。
 * 合成口径：从插件自己的榜单/热门搜索歌曲里整批扫带 mvId
 * 的歌曲合成 MV 卡，只出有取链通道（hasMvUrl）+ mvId 的
 * 可播卡，不假卡。
 *
 * rawJson 保留原始歌曲对象全字段：旧发现页合成只拼
 * id/title/artist/artwork，聚合插件按源标识字段路由 MV
 * 取链，字段被丢致「条目无任何源的 MV 标识」失败（审计
 * 实测）。现原样保留全字段，仅把 id 对齐为 mvId（酷我
 * 实测通的候选形态）并补 mvId/platform。
 *
 * deep=false（发现页旧口径）：只扫首榜整批，结果与旧实现
 * 同卡集，仅 rawJson 更完整，发现页行为语义不变。
 * deep=true（MV 底部页）：多榜（前 3 榜）+ 首榜第二页 +
 * 热门词搜索整批扫，仍不足时对头部歌曲调 getMusicInfo
 * 补 mvId；每阶段失败不截断后续阶段，最终为空时 note
 * 分开明示卡在哪一阶段，不静默为空。B站 412 风控需登录
 * 态、咪咕搜索上游失败均不硬修，note 如实标注。
 */
data class MvSynthesisResult(
    val candidates: List<MvCandidate>,
    /** 合成为空时的阶段归因（不含插件名，调用方拼）；有卡为 null。 */
    val note: String? = null,
)

private fun PluginTrack.validMvId(): String? =
    mvId?.trim()?.takeIf { it.isNotBlank() && it != "0" }

/** 原始歌曲对象全字段保留合成候选，id 对齐 mvId。 */
private fun PluginTrack.toSyntheticMvCandidate(
    pluginName: String,
): MvCandidate? {
    val mvId = validMvId() ?: return null
    val raw = runCatching { JSONObject(rawJson) }
        .getOrDefault(JSONObject())
    // 原歌曲 id 另存，个别平台 mvUrl 可能按歌曲 id 路由
    if (platformSongId.isNotBlank() &&
        platformSongId != mvId) {
        raw.put("__songId", platformSongId)
    }
    raw.put("id", mvId)
    if (!raw.has("mvId") || raw.isNull("mvId")) raw.put("mvId", mvId)
    if (!raw.has("title") || raw.optString("title").isBlank()) {
        raw.put("title", title)
    }
    if (!raw.has("artist") || raw.optString("artist").isBlank()) {
        raw.put("artist", artists.joinToString(" / "))
    }
    if (!raw.has("artwork") || raw.optString("artwork").isBlank()) {
        coverUrl?.let { raw.put("artwork", it) }
    }
    raw.put("__fromMvId", true)
    return MvCandidate(
        platformMvId = mvId,
        title = title,
        artists = artists,
        durationMs = durationMs,
        coverUrl = coverUrl,
        rawJson = withPlatform(raw, pluginName).toString(),
    )
}

suspend fun synthesizeMvCandidates(
    plugin: LoadedPlugin,
    deep: Boolean,
    limit: Int = 12,
): MvSynthesisResult {
    if (!plugin.manifest.hasMvUrl) {
        return MvSynthesisResult(
            emptyList(), "无 MV 取链方法（mvUrl），无法合成")
    }
    val name = plugin.manifest.name
    // 整批收集歌曲（按歌曲 id+歌名去重），不只看首曲
    val tracks = linkedMapOf<String, PluginTrack>()
    fun keyOf(t: PluginTrack): String =
        t.platformSongId + "|" + t.title + "|" +
            t.artists.firstOrNull().orEmpty()
    fun addAll(list: List<PluginTrack>) {
        list.forEach { t ->
            if (t.title.isNotBlank()) {
                val key = keyOf(t)
                val existing = tracks[key]
                // fix270审查B2 首现版本无 mvId 时，后续阶段
                // 带 mvId 的同歌版本替换之，不被去重挡掉
                if (existing == null ||
                    (existing.validMvId() == null &&
                        t.validMvId() != null)) {
                    tracks[key] = t
                }
            }
        }
    }
    // fix284 合成推荐同样过滤虚拟演奏类（预留演奏页素材）
    fun candidates(): List<MvCandidate> =
        MvVirtualPerformanceFilter.filterMvCandidates(
            tracks.values
                .mapNotNull { it.toSyntheticMvCandidate(name) })
        .distinctBy { it.platformMvId }
        .take(limit)

    // fix270审查B1 内部截止：深扫 75s、旧口径 25s，阶段
    // 预算取剩余时间，到时返回已收集的部分候选，不让外层
    // 超时把慢插件已找到的卡整批丢掉
    val deadlineMs = System.currentTimeMillis() +
        if (deep) 75_000 else 25_000
    suspend fun <T> stage(block: suspend () -> T): T? {
        val remaining = deadlineMs - System.currentTimeMillis()
        if (remaining <= 0) return null
        return withTimeoutOrNull(minOf(25_000L, remaining)) {
            try {
                block()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                null
            }
        }
    }

    if (!deep) {
        // 发现页旧口径：首榜整批扫（旧实现同卡集）
        stage { plugin.chartTracks() }?.let { addAll(it) }
        val found = candidates()
        return MvSynthesisResult(
            found,
            if (found.isEmpty()) "首榜歌曲无 MV 标识" else null)
    }

    // MV 底部页深扫：多榜 -> 首榜第二页 -> 热门词 -> getMusicInfo
    var anyStageAnswered = false
    val charts = stage { plugin.charts() }.orEmpty()
    if (charts.isNotEmpty()) anyStageAnswered = true
    for ((index, chart) in charts.take(3).withIndex()) {
        if (candidates().size >= limit) break
        val page1 = stage { plugin.chartTracks(chart, 1) }
        if (page1 != null) {
            anyStageAnswered = true
            addAll(page1.items)
            if (index == 0 && !page1.isEnd &&
                candidates().size < limit) {
                stage { plugin.chartTracks(chart, 2) }
                    ?.let { addAll(it.items) }
            }
        }
    }
    if (tracks.isEmpty()) {
        // 无榜单通道/榜单全空：回落首榜歌曲通道
        stage { plugin.chartTracks() }?.let {
            anyStageAnswered = true
            addAll(it)
        }
    }
    if (candidates().size < 4) {
        for (keyword in listOf("热门歌曲", "抖音热歌")) {
            if (candidates().size >= limit) break
            val page = stage { plugin.search(keyword, 1) }
            if (page != null) {
                anyStageAnswered = true
                addAll(page.tracks)
            }
        }
    }
    if (candidates().size < 4) {
        // 头部歌曲 getMusicInfo 补 mvId（8 支 hebi 均有此方法）
        val heads = tracks.values
            .filter { it.validMvId() == null }
            .take(6)
        for (head in heads) {
            if (candidates().size >= limit) break
            val enriched = stage { plugin.musicInfo(head) }
            if (enriched != null) {
                anyStageAnswered = true
                if (enriched.validMvId() != null) {
                    tracks[keyOf(head)] = enriched
                }
            }
        }
    }

    val found = candidates()
    if (found.isNotEmpty()) return MvSynthesisResult(found)
    val base = when {
        tracks.isEmpty() && !anyStageAnswered ->
            "榜单/搜索均未返回（插件上游或网络失败）"
        tracks.isEmpty() ->
            "榜单/搜索返回为空，无歌曲可合成"
        else ->
            "扫描 ${tracks.size} 首歌曲均无 MV 标识" +
                "（头部歌曲 getMusicInfo 亦未补到）"
    }
    val extra = when {
        name.contains("bilibili", ignoreCase = true) ||
            name.contains("B站") ||
            name.contains("哔哩哔哩") ->
            "；平台风控（412）需登录态，未硬修"
        name.contains("咪咕") ->
            "；插件搜索上游失败已知，排后"
        else -> ""
    }
    return MvSynthesisResult(emptyList(), base + extra)
}
