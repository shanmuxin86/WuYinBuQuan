package com.musicfusion.app.settings

import com.musicfusion.app.data.db.AppSettingDao
import com.musicfusion.app.data.db.AppSettingRow
import com.musicfusion.app.player.DataSaverMode
import com.musicfusion.app.player.PrebufferMode
import com.musicfusion.app.player.TranscodeTier
import com.musicfusion.app.player.VersionMatchLogic
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * 播放设置（静态代码，未编译验证）：省流模式 + 手动码率档位。
 * 语义与 player/TranscodeTier.choose 对齐：
 * - dataSaver：OFF 不限流 / AUTO 蜂窝限 128kbps / ON 全网络限 96kbps
 *   （手动码率非空时覆盖省流与网络上限，见 choose 的 manual 分支）；
 * - manualBitrateKbps：null = 自动（按网络+省流选档），非空为
 *   LADDER 档位之一（320/256/192/128/96/64/32），仅影响 NAS
 *   转码选源；本地文件直放、在线插件取链不受此设置影响。
 * 睡眠定时是会话级状态（PlayerViewModel），不落盘，不在此处。
 */
data class PlaybackSettings(
    val dataSaver: DataSaverMode = DataSaverMode.AUTO,
    val manualBitrateKbps: Int? = null,
    /** fix201 切歌预缓冲（默认仅 Wi-Fi/有线，蜂窝不耗流量）。 */
    val prebufferMode: PrebufferMode = PrebufferMode.WIFI,
    /** fix293 找版等待策略（默认自动跳过，不打扰连播）。 */
    val findVersionWaitStrategy:
        VersionMatchLogic.WaitStrategy =
            VersionMatchLogic.WaitStrategy.AUTO_SKIP,
    /** fix293 找版等待上限秒（5/8/15，默认 8）。 */
    val findVersionWaitLimitSec: Int = 8,
    /** fix293 歌单/榜单打开预验前两首（默认开，
     *  沿用预缓冲 Wi-Fi 口径放行）。 */
    val preverifyFirstTracks: Boolean = true,
)

/**
 * 播放设置持久化：app_settings 两键（playback.data_saver 存枚举
 * name、playback.manual_bitrate_kbps 存档位数字，自动即删键）。
 * 仿 ui/theme/ThemeStore 模式：启动异步恢复（恢复前先以默认
 * AUTO/自动渲染，避免阻塞首帧），修改先乐观更新 StateFlow 再
 * 落盘，PlaybackQueue 经 lambda 现读 state.value，下首 NAS
 * 曲目起即生效（不打断当前播放）。与 ThemeStore/ServerConfigStore
 * 同表不同键，互不干扰。
 */
class PlaybackSettingsStore(
    private val dao: AppSettingDao,
    private val scope: CoroutineScope,
) {
    private val _state = MutableStateFlow(PlaybackSettings())
    val state: StateFlow<PlaybackSettings> = _state.asStateFlow()

    /** 用户已手动修改则启动恢复不再覆盖（防 load 慢于首次修改）。 */
    @Volatile private var userChanged = false

    init {
        scope.launch { writeMutex.withLock { load() } }
    }
    // fix274 load/set 竞态统一修法：load 与落盘同 Mutex
    // 串行（落盘排队在 load 后、迁移写不冲首点）；load
    // 前的首点变换记录下来，load 末尾重放到落盘值上，
    // 改的字段即时生效、其余字段不回默认。
    private val writeMutex = Mutex()
    private var loaded = false
    private val pendingTransforms =
        mutableListOf<(PlaybackSettings) -> PlaybackSettings>()

    private fun applyUserChange(
        transform: (PlaybackSettings) -> PlaybackSettings,
    ) {
        synchronized(pendingTransforms) {
            userChanged = true
            if (!loaded) pendingTransforms += transform
            _state.update(transform)
        }
    }

    private fun finishLoad(loadedValue: PlaybackSettings) {
        synchronized(pendingTransforms) {
            _state.value = pendingTransforms
                .fold(loadedValue) { acc, f -> f(acc) }
            pendingTransforms.clear()
            loaded = true
        }
    }


    suspend fun load() {
        val dataSaver = dao.get(KEY_DATA_SAVER)
            ?.let { name -> DataSaverMode.entries.firstOrNull { it.name == name } }
            ?: DataSaverMode.AUTO
        // 落盘值不在档位表内（旧版本/手工改库）时吸附到最近档位，
        // 与 TranscodeTier.choose 内的 snapToLadder 行为一致。
        val manualBitrateKbps = dao.get(KEY_MANUAL_BITRATE_KBPS)
            ?.toIntOrNull()
            ?.let { TranscodeTier.snapToLadder(it) }
        val prebufferMode = dao.get(KEY_PREBUFFER_MODE)
            ?.let { name -> PrebufferMode.entries.firstOrNull { it.name == name } }
            ?: PrebufferMode.WIFI
        val waitStrategy = dao.get(KEY_WAIT_STRATEGY)
            ?.let { name ->
                VersionMatchLogic.WaitStrategy.entries
                    .firstOrNull { it.name == name }
            } ?: VersionMatchLogic.WaitStrategy.AUTO_SKIP
        val waitLimit = dao.get(KEY_WAIT_LIMIT_SEC)
            ?.toIntOrNull()
            ?.takeIf { it in WAIT_LIMIT_TIERS } ?: 8
        val preverify = dao.get(KEY_PREVERIFY) != "false"
        finishLoad(PlaybackSettings(
            dataSaver, manualBitrateKbps, prebufferMode,
            waitStrategy, waitLimit, preverify))
    }

    fun setDataSaver(mode: DataSaverMode) {
        applyUserChange { it.copy(dataSaver = mode) }
        persist { dao.put(AppSettingRow(KEY_DATA_SAVER, mode.name)) }
    }

    fun setPrebufferMode(mode: PrebufferMode) {
        applyUserChange { it.copy(prebufferMode = mode) }
        persist { dao.put(AppSettingRow(KEY_PREBUFFER_MODE, mode.name)) }
    }

    fun setFindVersionWaitStrategy(
        strategy: VersionMatchLogic.WaitStrategy,
    ) {
        applyUserChange {
            it.copy(findVersionWaitStrategy = strategy)
        }
        persist {
            dao.put(AppSettingRow(KEY_WAIT_STRATEGY, strategy.name))
        }
    }

    fun setFindVersionWaitLimitSec(sec: Int) {
        val snapped = WAIT_LIMIT_TIERS.minByOrNull {
            kotlin.math.abs(it - sec)
        } ?: 8
        applyUserChange {
            it.copy(findVersionWaitLimitSec = snapped)
        }
        persist {
            dao.put(AppSettingRow(
                KEY_WAIT_LIMIT_SEC, snapped.toString()))
        }
    }

    fun setPreverifyFirstTracks(enabled: Boolean) {
        applyUserChange {
            it.copy(preverifyFirstTracks = enabled)
        }
        persist {
            dao.put(AppSettingRow(
                KEY_PREVERIFY, enabled.toString()))
        }
    }

    /** kbps = null 表示自动；非空吸附到 LADDER 档位后落盘。 */
    fun setManualBitrateKbps(kbps: Int?) {
        val snapped = kbps?.let { TranscodeTier.snapToLadder(it) }
        applyUserChange { it.copy(manualBitrateKbps = snapped) }
        persist {
            if (snapped == null) dao.deleteByKey(KEY_MANUAL_BITRATE_KBPS)
            else dao.put(
                AppSettingRow(KEY_MANUAL_BITRATE_KBPS, snapped.toString()))
        }
    }

    private fun persist(block: suspend () -> Unit) {
        scope.launch {
            writeMutex.withLock { runCatching { block() } }
        }
    }

    companion object {
        const val KEY_DATA_SAVER = "playback.data_saver"
        const val KEY_MANUAL_BITRATE_KBPS = "playback.manual_bitrate_kbps"
        const val KEY_PREBUFFER_MODE = "playback.prebuffer_mode"
        const val KEY_WAIT_STRATEGY =
            "playback.find_version_wait_strategy"
        const val KEY_WAIT_LIMIT_SEC =
            "playback.find_version_wait_limit_sec"
        const val KEY_PREVERIFY =
            "playback.preverify_first_tracks"

        /** fix293 找版等待上限可选档位（秒）。 */
        val WAIT_LIMIT_TIERS: List<Int> = listOf(5, 8, 15)

        /** 手动码率可选档位（kbps），与 TranscodeTier LADDER 同源。 */
        val MANUAL_BITRATE_TIERS: List<Int> = TranscodeTier.LADDER_KBPS
    }
}
