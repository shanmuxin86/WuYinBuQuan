package com.musicfusion.app.settings

import com.musicfusion.app.data.db.AppSettingDao
import com.musicfusion.app.data.db.AppSettingRow
import com.musicfusion.app.player.VersionMatchLogic
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONArray
import org.json.JSONObject

/**
 * fix293 错版黑名单 + 已验证来源记账（落盘 app_settings）。
 *
 * 黑名单：验真拒绝/用户标记「这不是我要的版本」的
 * locator 带原因落盘，约 30 天过期；搜索/补源跳过，
 * 手动点卡仍可播（点播入口不查黑名单，队列自动
 * 找版才跳过）；设置里可查看清除。
 * 已验证来源：找对并真正起播的来源记为该歌已验证
 * 来源，下次同歌直达该来源优先。
 */
data class BlacklistEntry(
    val locator: String,
    val songKey: String,
    val title: String,
    val artistText: String,
    val label: String,
    val reason: String,
    val markedAtMs: Long,
)

data class VerifiedSource(
    val songKey: String,
    val locator: String,
    val label: String,
    val verifiedAtMs: Long,
)

class VersionMatchStore(
    private val dao: AppSettingDao,
    private val scope: CoroutineScope,
) {
    private val _blacklist =
        MutableStateFlow<List<BlacklistEntry>>(emptyList())
    val blacklist: StateFlow<List<BlacklistEntry>> =
        _blacklist.asStateFlow()

    private val _verified =
        MutableStateFlow<Map<String, VerifiedSource>>(emptyMap())
    val verified: StateFlow<Map<String, VerifiedSource>> =
        _verified.asStateFlow()

    private val writeMutex = Mutex()
    @Volatile private var loaded = false

    init {
        scope.launch { writeMutex.withLock { load() } }
    }

    private suspend fun load() {
        val now = System.currentTimeMillis()
        val entries = parseBlacklist(dao.get(KEY_BLACKLIST))
            .filter {
                VersionMatchLogic.blacklistActive(
                    it.markedAtMs, now)
            }
        // load 前已有乐观标记时合并，不被旧落盘冲掉
        _blacklist.update { current ->
            (current + entries).distinctBy { it.locator }
        }
        val verified = parseVerified(dao.get(KEY_VERIFIED))
        _verified.update { current -> verified + current }
        loaded = true
        persistBlacklist()
    }

    /** locator 是否在有效黑名单内。 */
    fun isBlacklisted(locator: String): Boolean {
        val now = System.currentTimeMillis()
        return _blacklist.value.any {
            it.locator == locator &&
                VersionMatchLogic.blacklistActive(
                    it.markedAtMs, now)
        }
    }

    /** 标记错版（同 locator 覆盖旧原因/时间）。 */
    fun markBlacklisted(entry: BlacklistEntry) {
        _blacklist.update { current ->
            listOf(entry) + current.filter {
                it.locator != entry.locator
            }
        }
        persistBlacklist()
    }

    /** 设置里清除单条/全部黑名单。 */
    fun clearBlacklisted(locator: String) {
        _blacklist.update { current ->
            current.filter { it.locator != locator }
        }
        persistBlacklist()
    }

    fun clearAllBlacklisted() {
        _blacklist.value = emptyList()
        persistBlacklist()
    }

    /** 该歌已验证来源 locator（无则 null）。 */
    fun verifiedLocator(songKey: String): String? =
        _verified.value[songKey]?.locator

    /** 起播成功记账：该歌已验证来源下次直达。 */
    fun recordVerified(source: VerifiedSource) {
        if (_verified.value[source.songKey]?.locator ==
            source.locator) return
        _verified.update { it + (source.songKey to source) }
        persistVerified()
    }

    private fun persistBlacklist() {
        scope.launch {
            writeMutex.withLock {
                if (!loaded) return@withLock
                // 锁内现读最新值，防 load 前乐观标记的
                // 旧快照覆盖 load 合并后的全集
                runCatching {
                    dao.put(AppSettingRow(
                        KEY_BLACKLIST,
                        encodeBlacklist(_blacklist.value)))
                }
            }
        }
    }

    private fun persistVerified() {
        scope.launch {
            writeMutex.withLock {
                if (!loaded) return@withLock
                runCatching {
                    dao.put(AppSettingRow(
                        KEY_VERIFIED,
                        encodeVerified(_verified.value)))
                }
            }
        }
    }

    companion object {
        const val KEY_BLACKLIST = "version_match.blacklist"
        const val KEY_VERIFIED = "version_match.verified"

        fun encodeBlacklist(
            entries: List<BlacklistEntry>,
        ): String {
            val arr = JSONArray()
            entries.forEach { e ->
                arr.put(JSONObject()
                    .put("locator", e.locator)
                    .put("songKey", e.songKey)
                    .put("title", e.title)
                    .put("artistText", e.artistText)
                    .put("label", e.label)
                    .put("reason", e.reason)
                    .put("markedAtMs", e.markedAtMs))
            }
            return arr.toString()
        }

        fun parseBlacklist(raw: String?): List<BlacklistEntry> {
            if (raw.isNullOrBlank()) return emptyList()
            return runCatching {
                val arr = JSONArray(raw)
                (0 until arr.length()).mapNotNull { i ->
                    val o = arr.optJSONObject(i)
                        ?: return@mapNotNull null
                    val locator = o.optString("locator")
                    if (locator.isBlank()) return@mapNotNull null
                    BlacklistEntry(
                        locator = locator,
                        songKey = o.optString("songKey"),
                        title = o.optString("title"),
                        artistText = o.optString("artistText"),
                        label = o.optString("label"),
                        reason = o.optString("reason"),
                        markedAtMs = o.optLong("markedAtMs"),
                    )
                }
            }.getOrDefault(emptyList())
        }

        fun encodeVerified(
            map: Map<String, VerifiedSource>,
        ): String {
            val arr = JSONArray()
            map.values.forEach { v ->
                arr.put(JSONObject()
                    .put("songKey", v.songKey)
                    .put("locator", v.locator)
                    .put("label", v.label)
                    .put("verifiedAtMs", v.verifiedAtMs))
            }
            return arr.toString()
        }

        fun parseVerified(
            raw: String?,
        ): Map<String, VerifiedSource> {
            if (raw.isNullOrBlank()) return emptyMap()
            return runCatching {
                val arr = JSONArray(raw)
                (0 until arr.length()).mapNotNull { i ->
                    val o = arr.optJSONObject(i)
                        ?: return@mapNotNull null
                    val songKey = o.optString("songKey")
                    val locator = o.optString("locator")
                    if (songKey.isBlank() || locator.isBlank()) {
                        return@mapNotNull null
                    }
                    VerifiedSource(
                        songKey, locator,
                        o.optString("label"),
                        o.optLong("verifiedAtMs"),
                    )
                }.associateBy { it.songKey }
            }.getOrDefault(emptyMap())
        }
    }
}
