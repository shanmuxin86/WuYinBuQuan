package com.musicfusion.app.settings

import com.musicfusion.app.data.db.AppSettingDao
import com.musicfusion.app.data.db.AppSettingRow
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * 底部菜单入口开关（启用开关，非模块化安装）：我的/MV/K歌/演奏/
 * 电台入口可在「设置」页开关，满足极限精简需求；设置固定最后
 * 不可关。fix124 口径：新装默认「我的」不显示（设置›底部菜单
 * 可开启恢复，设置顶部「我的曲库」快捷入口仍可达曲库）；
 * 存量用户不强改——已有任一导航/向导落盘记录且从未手动开关
 * 过「我的」时保持显示。只控制导航入口可见性，不卸载功能。
 */
data class NavSettings(
    val discoverEnabled: Boolean = true,
    /** fix124 新装默认不显示「我的」，设置可开启（存量见 load）。 */
    val libraryEnabled: Boolean = false,
    val mvEnabled: Boolean = true,
    val karaokeEnabled: Boolean = true,
    val performanceEnabled: Boolean = true,
    val radioEnabled: Boolean = true,
    /** 底部菜单顺序（设置固定最后不在内）。 */
    val tabOrder: List<String> = DEFAULT_ORDER,
) {
    companion object {
        val DEFAULT_ORDER = listOf(
            "discover", "mv", "karaoke", "performance",
            "radio", "library",
        )
    }
}

/**
 * 入口开关持久化：app_settings nav.*_enabled 存
 * "true"/"false"；除「我的」外缺键默认启用。「我的」缺键时
 * 按存量判定：已有导航顺序/任一入口开关/向导完成记录的
 * 存量用户保持显示（不强改），全新安装默认不显示。
 * 仿 PlaybackSettingsStore 模式：启动异步恢复（恢复前全启用
 * 渲染），修改先乐观更新 StateFlow 再落盘，AppNav 收集后
 * 即时隐藏/恢复底部入口（TV 左栏同口径）。
 */
class NavSettingsStore(
    private val dao: AppSettingDao,
    private val scope: CoroutineScope,
) {
    private val _state = MutableStateFlow(NavSettings())
    val state: StateFlow<NavSettings> = _state.asStateFlow()

    /** 用户已手动修改则启动恢复不再覆盖（防 load 慢于首次修改）。 */
    @Volatile private var userChanged = false

    init {
        scope.launch { load() }
    }

    suspend fun load() {
        // 落盘值只有 "false" 视为关闭，其余（缺键/脏值）默认启用
        val order = dao.get(KEY_ORDER)?.split(",")
            ?.filter { it in NavSettings.DEFAULT_ORDER }?.distinct()
            ?.let { it + NavSettings.DEFAULT_ORDER.filterNot { k -> k in it } }
            ?: NavSettings.DEFAULT_ORDER
        // fix124「我的」默认：手动开关过以落盘为准；缺键时
        // 存量（已有导航/向导记录）保持显示，新装默认不显示
        val libraryRaw = dao.get(KEY_LIBRARY)
        val isExistingUser = dao.get(KEY_ORDER) != null ||
            dao.get(KEY_DISCOVER) != null ||
            dao.get(KEY_MV) != null ||
            dao.get(KEY_KARAOKE) != null ||
            dao.get(KEY_RADIO) != null ||
            dao.get(KEY_WIZARD_DONE) != null
        val loaded = NavSettings(
            discoverEnabled = dao.get(KEY_DISCOVER) != "false",
            libraryEnabled = when (libraryRaw) {
                "true" -> true
                "false" -> false
                else -> isExistingUser
            },
            mvEnabled = dao.get(KEY_MV) != "false",
            karaokeEnabled = dao.get(KEY_KARAOKE) != "false",
            performanceEnabled = dao.get(KEY_PERFORMANCE) != "false",
            radioEnabled = dao.get(KEY_RADIO) != "false",
            tabOrder = order,
        )
        if (!userChanged) _state.value = loaded
    }

    fun setDiscoverEnabled(enabled: Boolean) =
        update(KEY_DISCOVER, enabled) { it.copy(discoverEnabled = enabled) }

    fun setTabOrder(order: List<String>) {
        val clean = order.filter { it in NavSettings.DEFAULT_ORDER }
            .distinct()
            .let { it + NavSettings.DEFAULT_ORDER.filterNot { k -> k in it } }
        userChanged = true
        _state.update { it.copy(tabOrder = clean) }
        scope.launch {
            runCatching {
                dao.put(AppSettingRow(KEY_ORDER, clean.joinToString(",")))
            }
        }
    }

    fun setLibraryEnabled(enabled: Boolean) =
        update(KEY_LIBRARY, enabled) { it.copy(libraryEnabled = enabled) }

    fun setMvEnabled(enabled: Boolean) =
        update(KEY_MV, enabled) { it.copy(mvEnabled = enabled) }

    fun setKaraokeEnabled(enabled: Boolean) =
        update(KEY_KARAOKE, enabled) { it.copy(karaokeEnabled = enabled) }

    fun setPerformanceEnabled(enabled: Boolean) =
        update(KEY_PERFORMANCE, enabled) {
            it.copy(performanceEnabled = enabled)
        }

    fun setRadioEnabled(enabled: Boolean) =
        update(KEY_RADIO, enabled) { it.copy(radioEnabled = enabled) }

    private fun update(
        key: String,
        enabled: Boolean,
        transform: (NavSettings) -> NavSettings,
    ) {
        userChanged = true
        _state.update(transform)
        scope.launch {
            runCatching { dao.put(AppSettingRow(key, enabled.toString())) }
        }
    }

    companion object {
        const val KEY_DISCOVER = "nav.discover_enabled"
        const val KEY_ORDER = "nav.tab_order"
        const val KEY_LIBRARY = "nav.library_enabled"
        const val KEY_MV = "nav.mv_enabled"
        const val KEY_KARAOKE = "nav.karaoke_enabled"
        const val KEY_PERFORMANCE = "nav.performance_enabled"
        const val KEY_RADIO = "nav.radio_enabled"
        /** 向导完成键（OnboardingWizard.WIZARD_DONE_KEY 同值，
         *  此处只读判存量，避免 settings 反向依赖 ui）。 */
        const val KEY_WIZARD_DONE = "wizard.done"
    }
}
