package com.musicfusion.app.settings

import com.musicfusion.app.data.db.AppSettingDao
import com.musicfusion.app.data.db.AppSettingRow
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.net.URLDecoder

/**
 * fix118 下载目录自定义：默认公共 Download/五音不全（fix117），
 * 设置›下载存储›存储管理可经 SAF 选自定义文件夹
 * （OpenDocumentTree + 持久授权），新下载落自定义目录，
 * 存量文件不强制迁移；恢复默认清设置（不删已下载文件）。
 * tree Uri 与显示名存 app_settings 两键，无 DB 迁移。
 */
data class DownloadDirSettings(
    /** SAF tree Uri 字符串；null = 默认公共 Download/五音不全。 */
    val customTreeUri: String? = null,
    /** 显示名（选目录时解析落盘，重启直接展示）。 */
    val customLabel: String? = null,
) {
    val isCustom: Boolean get() = !customTreeUri.isNullOrBlank()
    val displayLabel: String
        get() = if (isCustom) customLabel?.takeIf { it.isNotBlank() }
            ?: "自定义目录" else DEFAULT_LABEL

    companion object {
        const val DEFAULT_LABEL = "Download/五音不全（默认）"
    }
}

object DownloadDirLogic {
    /**
     * tree Uri → 人读路径：取 documentId 段解码，
     * primary:Music/五音 → 内部存储/Music/五音；
     * 其他卷 id 原样保留卷名。解析不出返回 null（UI 用文件夹名兜底）。
     */
    fun labelOfTreeUri(treeUri: String?): String? {
        val raw = treeUri?.trim().orEmpty()
        if (raw.isEmpty()) return null
        val marker = "/tree/"
        val idx = raw.indexOf(marker)
        if (idx < 0) return null
        val docId = runCatching {
            URLDecoder.decode(
                raw.substring(idx + marker.length)
                    .substringBefore('/'), "UTF-8")
        }.getOrNull()?.takeIf { it.isNotBlank() } ?: return null
        val volume = docId.substringBefore(':', "")
        val path = docId.substringAfter(':', "")
        return when {
            volume.equals("primary", ignoreCase = true) ->
                if (path.isBlank()) "内部存储" else "内部存储/$path"
            volume.isNotBlank() ->
                if (path.isBlank()) volume else "$volume/$path"
            else -> docId
        }
    }
}

class DownloadDirSettingsStore(
    private val dao: AppSettingDao,
    private val scope: CoroutineScope,
) {
    private val _state = MutableStateFlow(DownloadDirSettings())
    val state: StateFlow<DownloadDirSettings> = _state.asStateFlow()

    @Volatile private var userChanged = false

    init {
        scope.launch {
            writeMutex.withLock {
                val uri = runCatching { dao.get(KEY_URI) }.getOrNull()
                val label = runCatching { dao.get(KEY_LABEL) }.getOrNull()
                finishLoad(
                    if (!uri.isNullOrBlank()) DownloadDirSettings(
                        customTreeUri = uri,
                        customLabel = label?.takeIf { it.isNotBlank() }
                            ?: DownloadDirLogic.labelOfTreeUri(uri),
                    ) else DownloadDirSettings())
            }
        }
    }
    // fix274 load/set 竞态统一修法：load 与落盘同 Mutex
    // 串行，load 前首点变换重放到落盘值上，第一次切换
    // 即落盘、相关页即时反映。
    private val writeMutex = Mutex()
    private var loaded = false
    private val pendingTransforms =
        mutableListOf<(DownloadDirSettings) -> DownloadDirSettings>()

    private fun applyUserChange(
        transform: (DownloadDirSettings) -> DownloadDirSettings,
    ) {
        synchronized(pendingTransforms) {
            userChanged = true
            if (!loaded) pendingTransforms += transform
            _state.value = transform(_state.value)
        }
    }

    private fun finishLoad(loadedValue: DownloadDirSettings) {
        synchronized(pendingTransforms) {
            _state.value = pendingTransforms
                .fold(loadedValue) { acc, f -> f(acc) }
            pendingTransforms.clear()
            loaded = true
        }
    }


    /** 选定自定义目录（SAF 持久授权由 UI 层先完成）。 */
    fun setCustom(treeUri: String, label: String?) {
        val resolved = label?.takeIf { it.isNotBlank() }
            ?: DownloadDirLogic.labelOfTreeUri(treeUri)
        applyUserChange { DownloadDirSettings(treeUri, resolved) }
        scope.launch {
            writeMutex.withLock {
            runCatching {
                dao.put(AppSettingRow(KEY_URI, treeUri))
                if (resolved != null) {
                    dao.put(AppSettingRow(KEY_LABEL, resolved))
                } else {
                    dao.deleteByKey(KEY_LABEL)
                }
            }
            }
        }
    }

    /** 恢复默认公共目录；已下载文件原地保留、不迁移不删除。 */
    fun clearCustom() {
        applyUserChange { DownloadDirSettings() }
        scope.launch {
            writeMutex.withLock {
                runCatching {
                    dao.deleteByKey(KEY_URI)
                    dao.deleteByKey(KEY_LABEL)
                }
            }
        }
    }

    companion object {
        const val KEY_URI = "download.custom_dir_uri"
        const val KEY_LABEL = "download.custom_dir_label"
    }
}
