package com.musicfusion.app.settings

import com.musicfusion.app.data.db.AppSettingDao
import com.musicfusion.app.data.db.AppSettingRow
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** fix172 识曲服务设置：自动/指定平台 + 实验通道开关。 */
data class RecognitionSettings(
    /** auto / shazam / acoustid */
    val provider: String = "auto",
    /** Shazam 实验通道（免费非官方）默认开。 */
    val experimentalEnabled: Boolean = true,
)

class RecognitionSettingsStore(
    private val dao: AppSettingDao,
    private val scope: CoroutineScope,
) {
    private val _state = MutableStateFlow(RecognitionSettings())
    val state: StateFlow<RecognitionSettings> = _state.asStateFlow()

    @Volatile private var userChanged = false

    init { scope.launch { writeMutex.withLock { load() } } }
    // fix274 load/set 竞态统一修法：load 与落盘同 Mutex
    // 串行（落盘排队在 load 后、迁移写不冲首点）；load
    // 前的首点变换记录下来，load 末尾重放到落盘值上，
    // 改的字段即时生效、其余字段不回默认。
    private val writeMutex = Mutex()
    private var loaded = false
    private val pendingTransforms =
        mutableListOf<(RecognitionSettings) -> RecognitionSettings>()

    private fun applyUserChange(
        transform: (RecognitionSettings) -> RecognitionSettings,
    ) {
        synchronized(pendingTransforms) {
            userChanged = true
            if (!loaded) pendingTransforms += transform
            _state.update(transform)
        }
    }

    private fun finishLoad(loadedValue: RecognitionSettings) {
        synchronized(pendingTransforms) {
            _state.value = pendingTransforms
                .fold(loadedValue) { acc, f -> f(acc) }
            pendingTransforms.clear()
            loaded = true
        }
    }


    suspend fun load() {
        val loaded = RecognitionSettings(
            provider = dao.get(KEY_PROVIDER)
                ?.takeIf { it in setOf("auto", "shazam", "acoustid") }
                ?: "auto",
            experimentalEnabled = dao.get(KEY_EXPERIMENTAL) != "false",
        )
        finishLoad(loaded)
    }

    fun setProvider(provider: String) {
        applyUserChange { it.copy(provider = provider) }
        persist(KEY_PROVIDER, provider)
    }

    fun setExperimentalEnabled(enabled: Boolean) {
        applyUserChange { it.copy(experimentalEnabled = enabled) }
        persist(KEY_EXPERIMENTAL, enabled.toString())
    }

    private fun persist(key: String, value: String) {
        scope.launch {
            writeMutex.withLock {
                runCatching { dao.put(AppSettingRow(key, value)) }
            }
        }
    }

    companion object {
        const val KEY_PROVIDER = "recognition.provider"
        const val KEY_EXPERIMENTAL = "recognition.experimental"
    }
}
