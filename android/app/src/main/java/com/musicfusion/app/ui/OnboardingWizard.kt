package com.musicfusion.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.musicfusion.app.settings.DeviceConnectionSettings
import com.musicfusion.app.settings.DiscoverSourceSettings
import com.musicfusion.app.settings.NavSettings
import com.musicfusion.app.ui.theme.LocalMusicFusionTokens
import com.musicfusion.app.ui.theme.ThemeMode
import com.musicfusion.app.ui.theme.ThemeStyle

/**
 * fix116 新手向导（原型 final-wizard-six-steps 等 6 项确认）：
 * 六步 欢迎 / 场景模式 / 音乐来源 / 设备连接 / 外观主题 /
 * 配置摘要，每步可跳过保留默认，完成或跳过后由 AppNav
 * 落 app_settings 键 wizard.done，不再自动弹；设置一级
 * 「新手向导」可重跑。只复用现有 stores 与 launchers，
 * 不新建配置存储、不改表结构。fix124 场景含演奏、我的默认关；
 * Suno 不开发（明示不在向导内）。
 */

/** 向导完成标记键（app_settings，无 DB 迁移）。 */
const val WIZARD_DONE_KEY = "wizard.done"

/** 场景模式：落底部菜单开关，未启用按钮直接隐藏。 */
enum class WizardScene(
    val label: String,
    val description: String,
    val discover: Boolean,
    val library: Boolean,
    val mv: Boolean,
    val karaoke: Boolean,
    val performance: Boolean,
    val radio: Boolean,
) {
    // fix124：各场景「我的」默认关（设置›底部菜单可开启恢复）
    FULL(
        "全功能", "发现 · MV · K歌 · 演奏 · 电台全开，我的默认关",
        discover = true, library = false, mv = true,
        karaoke = true, performance = true, radio = true,
    ),
    LISTEN(
        "听歌", "只留发现，专注听歌",
        discover = true, library = false, mv = false,
        karaoke = false, performance = false, radio = false,
    ),
    MV(
        "MV", "发现 · MV，看视频为主",
        discover = true, library = false, mv = true,
        karaoke = false, performance = false, radio = false,
    ),
    KARAOKE(
        "K歌", "发现 · K歌，唱歌为主",
        discover = true, library = false, mv = false,
        karaoke = true, performance = false, radio = false,
    ),
    PERFORMANCE(
        "演奏", "发现 · 演奏，乐器演奏与练谱",
        discover = true, library = false, mv = false,
        karaoke = false, performance = true, radio = false,
    ),
    RADIO(
        "收音机", "发现 · 电台，听广播为主",
        discover = true, library = false, mv = false,
        karaoke = false, performance = false, radio = true,
    ),
    ;

    /** 摘要行用的可见入口文案（设置固定最后常驻）。 */
    val visibleTabsLabel: String
        get() = buildList {
            if (discover) add("发现")
            if (mv) add("MV")
            if (karaoke) add("K歌")
            if (performance) add("演奏")
            if (radio) add("电台")
            if (library) add("我的")
            add("设置")
        }.joinToString(" · ")

    companion object {
        /** 由当前底部菜单开关反推场景（重跑向导预选）。 */
        fun fromNav(nav: NavSettings): WizardScene =
            entries.firstOrNull {
                it.discover == nav.discoverEnabled &&
                    it.library == nav.libraryEnabled &&
                    it.mv == nav.mvEnabled &&
                    it.karaoke == nav.karaokeEnabled &&
                    it.performance == nav.performanceEnabled &&
                    it.radio == nav.radioEnabled
            } ?: FULL
    }
}

private val WIZARD_STEP_TITLES = listOf(
    "欢迎使用五音不全", "场景模式", "音乐来源",
    "设备连接", "外观主题", "配置摘要",
)

/**
 * 向导弹窗宿主：状态全走回调落现有 stores，AppNav 接线。
 * onFinish 在完成/整包跳过时调用（落 wizard.done）；
 * 欢迎步登录/还原与来源步导入走现有 launchers 后关向导，
 * 同样算完成不再自动弹（设置里可重跑）。
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun OnboardingWizardDialog(
    navSettings: NavSettings,
    discoverSourceSettings: DiscoverSourceSettings,
    deviceConnection: DeviceConnectionSettings,
    themeStyle: ThemeStyle,
    themeMode: ThemeMode,
    pluginCount: Int,
    onSceneChange: (WizardScene) -> Unit,
    onDiscoverSourceChange: (DiscoverSourceSettings) -> Unit,
    onDeviceConnectionChange: (DeviceConnectionSettings) -> Unit,
    onThemeStyleChange: (ThemeStyle) -> Unit,
    onThemeModeChange: (ThemeMode) -> Unit,
    /** 欢迎步：去现有 NAS 服务器设置登录还原（关向导并定位）。 */
    onGoNasSettings: () -> Unit,
    /** 来源步：指路设置插件与音源填订阅地址。 */
    onGoPluginSettings: () -> Unit,
    /** 来源步：本地包批量导入（现有 launcher）。 */
    onImportLocalBundle: () -> Unit,
    /** 欢迎/来源步：从加密备份还原（现有 launcher）。 */
    onImportBackup: () -> Unit,
    /** 完成或整包跳过：落完成标记并关闭。 */
    onFinish: () -> Unit,
) {
    val tokens = LocalMusicFusionTokens.current
    var step by rememberSaveable { mutableStateOf(0) }
    var sceneName by rememberSaveable {
        mutableStateOf(WizardScene.fromNav(navSettings).name)
    }
    val scene = WizardScene.entries
        .firstOrNull { it.name == sceneName } ?: WizardScene.FULL
    val lastStep = WIZARD_STEP_TITLES.lastIndex
    AlertDialog(
        // 点外部/返回键等同跳过保留默认，不再自动弹
        onDismissRequest = onFinish,
        title = {
            Column(
                verticalArrangement =
                    Arrangement.spacedBy(tokens.chipSpacing),
            ) {
                Text(
                    WIZARD_STEP_TITLES[step],
                    fontSize = tokens.sectionTitleSize,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    "新手向导 ${step + 1}/${WIZARD_STEP_TITLES.size}",
                    fontSize = tokens.captionSize,
                    color = tokens.onSurfaceMuted,
                )
            }
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth()
                    .heightIn(max = 460.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement =
                    Arrangement.spacedBy(tokens.itemSpacing),
            ) {
                when (step) {
                    0 -> WizardWelcomeStep(
                        onGoNasSettings = onGoNasSettings,
                        onImportBackup = onImportBackup,
                    )
                    1 -> WizardSceneStep(scene) { picked ->
                        sceneName = picked.name
                        onSceneChange(picked)
                    }
                    2 -> WizardSourceStep(
                        settings = discoverSourceSettings,
                        pluginCount = pluginCount,
                        onSettingsChange = onDiscoverSourceChange,
                        onGoPluginSettings = onGoPluginSettings,
                        onImportLocalBundle = onImportLocalBundle,
                        onImportBackup = onImportBackup,
                    )
                    3 -> WizardDeviceStep(
                        settings = deviceConnection,
                        onSettingsChange = onDeviceConnectionChange,
                    )
                    4 -> WizardThemeStep(
                        themeStyle = themeStyle,
                        themeMode = themeMode,
                        onThemeStyleChange = onThemeStyleChange,
                        onThemeModeChange = onThemeModeChange,
                    )
                    else -> WizardSummaryStep(
                        scene = scene,
                        discoverSourceSettings = discoverSourceSettings,
                        deviceConnection = deviceConnection,
                        themeStyle = themeStyle,
                        themeMode = themeMode,
                        pluginCount = pluginCount,
                    )
                }
            }
        },
        confirmButton = {
            if (step < lastStep) {
                TextButton(onClick = { step++ }) { Text("下一步") }
            } else {
                TextButton(onClick = onFinish) { Text("开始使用") }
            }
        },
        dismissButton = {
            Row {
                if (step > 0) {
                    TextButton(onClick = { step-- }) {
                        Text("上一步")
                    }
                }
                if (step < lastStep) {
                    // 每步可跳过保留默认：本步不改直接进下一步
                    TextButton(onClick = { step++ }) {
                        Text("跳过本步")
                    }
                }
                TextButton(onClick = onFinish) {
                    Text(if (step == 0) "跳过，本地使用" else "跳过向导")
                }
            }
        },
    )
}

@Composable
private fun WizardBodyText(text: String) {
    val tokens = LocalMusicFusionTokens.current
    Text(
        text, fontSize = tokens.bodySize,
        color = tokens.onSurfaceMuted,
    )
}

@Composable
private fun WizardActionCard(
    title: String,
    subtitle: String,
    onClick: () -> Unit,
) {
    val tokens = LocalMusicFusionTokens.current
    Card(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(tokens.cardRadius),
        colors = CardDefaults.cardColors(
            containerColor = tokens.card,
            contentColor = tokens.onSurface,
        ),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth()
                .padding(tokens.cardPadding),
            verticalArrangement =
                Arrangement.spacedBy(tokens.chipSpacing),
        ) {
            Text(
                title, fontSize = tokens.itemTitleSize,
                fontWeight = FontWeight.Medium,
            )
            Text(
                subtitle, fontSize = tokens.captionSize,
                color = tokens.onSurfaceMuted,
            )
        }
    }
}

@Composable
private fun WizardWelcomeStep(
    onGoNasSettings: () -> Unit,
    onImportBackup: () -> Unit,
) {
    WizardBodyText(
        "搜 / 听 / 看 / 唱 / 存都在一个应用里。" +
            "有 NAS 服务器账号可先登录还原曲库与设置；" +
            "没有也可以跳过，本地使用，之后随时在设置里连接。")
    WizardActionCard(
        title = "登录 NAS 服务器还原",
        subtitle = "去设置 › 曲库与存储填写服务器" +
            "（五音 / Jellyfin / Navidrome）",
        onClick = onGoNasSettings,
    )
    WizardActionCard(
        title = "从备份还原",
        subtitle = "加密备份一键还原插件、订阅与 NAS 设置",
        onClick = onImportBackup,
    )
    WizardBodyText(
        "云同步（服务端加密备份、双向清单与自动增量）" +
            "在下一批接入，本步先用 NAS 登录或本地使用。")
}

@Composable
private fun WizardSceneStep(
    scene: WizardScene,
    onSceneChange: (WizardScene) -> Unit,
) {
    val tokens = LocalMusicFusionTokens.current
    WizardBodyText(
        "选一个常用场景，底部菜单只留用得上的入口，" +
            "未启用的按钮直接隐藏；之后可在" +
            "设置 › 界面与导航 › 底部菜单随时改。")
    WizardScene.entries.forEach { item ->
        Card(
            onClick = { onSceneChange(item) },
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(tokens.cardRadius),
            colors = CardDefaults.cardColors(
                containerColor = tokens.card,
                contentColor = tokens.onSurface,
            ),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth()
                    .padding(tokens.cardPadding),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(
                    verticalArrangement =
                        Arrangement.spacedBy(tokens.chipSpacing),
                ) {
                    Text(
                        item.label,
                        fontSize = tokens.itemTitleSize,
                        fontWeight = FontWeight.Medium,
                    )
                    Text(
                        item.description,
                        fontSize = tokens.captionSize,
                        color = tokens.onSurfaceMuted,
                    )
                }
                Text(
                    if (item == scene) "已选" else "选择",
                    fontSize = tokens.bodySize,
                    color = if (item == scene) tokens.primary
                        else tokens.onSurfaceMuted,
                    fontWeight = if (item == scene)
                        FontWeight.SemiBold else FontWeight.Normal,
                )
            }
        }
    }
    WizardBodyText(
        "演奏已上线骨架（六乐器/练谱入口）；「我的」默认不显示，" +
            "可在设置›底部菜单开启。Suno 不开发。")
}

@Composable
private fun WizardSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    val tokens = LocalMusicFusionTokens.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement =
                Arrangement.spacedBy(tokens.chipSpacing),
        ) {
            Text(
                title, fontSize = tokens.itemTitleSize,
                fontWeight = FontWeight.Medium,
            )
            Text(
                subtitle, fontSize = tokens.captionSize,
                color = tokens.onSurfaceMuted,
            )
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun WizardSourceStep(
    settings: DiscoverSourceSettings,
    pluginCount: Int,
    onSettingsChange: (DiscoverSourceSettings) -> Unit,
    onGoPluginSettings: () -> Unit,
    onImportLocalBundle: () -> Unit,
    onImportBackup: () -> Unit,
) {
    WizardBodyText(
        if (pluginCount > 0)
            "已装 $pluginCount 个音源插件。订阅地址、" +
                "本地包与备份还原都在下面，本地与 NAS " +
                "来源开关即时生效。"
        else
            "还没有音源插件，在线搜索需要先导入。" +
                "订阅地址、本地包与备份还原都在下面，" +
                "本地与 NAS 来源开关即时生效。")
    WizardActionCard(
        title = "填订阅地址导入",
        subtitle = "去设置 › 插件与音源添加在线订阅",
        onClick = onGoPluginSettings,
    )
    WizardActionCard(
        title = "批量导入本地包",
        subtitle = "选 zip / 清单 json，一次导入多个插件",
        onClick = onImportLocalBundle,
    )
    WizardActionCard(
        title = "从备份还原",
        subtitle = "加密备份一键还原插件、订阅与 NAS 设置",
        onClick = onImportBackup,
    )
    WizardSwitchRow(
        title = "本地音乐",
        subtitle = "发现页显示本地文件来源",
        checked = settings.showLocal,
    ) { onSettingsChange(settings.copy(showLocal = it)) }
    WizardSwitchRow(
        title = "NAS曲库",
        subtitle = "发现页显示 NAS 曲库来源",
        checked = settings.showNas,
    ) { onSettingsChange(settings.copy(showNas = it)) }
    WizardBodyText(
        "更细的来源顺序与常用插件在" +
            "设置 › 界面与导航 › 发现页调整。")
}

@Composable
private fun WizardDeviceStep(
    settings: DeviceConnectionSettings,
    onSettingsChange: (DeviceConnectionSettings) -> Unit,
) {
    WizardBodyText(
        "连上车载蓝牙等设备时的播放行为，" +
            "与设置 › 设备连接同一套开关。")
    WizardSwitchRow(
        title = "连接自动播放",
        subtitle = "连上车载蓝牙自动接着播",
        checked = settings.carAutoPlay,
    ) { onSettingsChange(settings.copy(carAutoPlay = it)) }
    WizardSwitchRow(
        title = "断开自动暂停",
        subtitle = "下车断开自动暂停，不外放",
        checked = settings.carAutoPause,
    ) { onSettingsChange(settings.copy(carAutoPause = it)) }
    if (!settings.carAutoPlay && !settings.carAutoPause) {
        WizardBodyText(
            "两个都关：默认用本机扬声器播放，" +
                "连接或断开设备都不自动播/停。")
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun WizardThemeStep(
    themeStyle: ThemeStyle,
    themeMode: ThemeMode,
    onThemeStyleChange: (ThemeStyle) -> Unit,
    onThemeModeChange: (ThemeMode) -> Unit,
) {
    val tokens = LocalMusicFusionTokens.current
    WizardBodyText("选界面风格与白天/黑夜，点选即时预览整页换肤。")
    FlowRow(
        horizontalArrangement =
            Arrangement.spacedBy(tokens.chipSpacing),
    ) {
        ThemeStyle.entries.forEach { style ->
            FilterChip(
                selected = style == themeStyle,
                onClick = { onThemeStyleChange(style) },
                label = {
                    Text(style.label, fontSize = tokens.bodySize)
                },
            )
        }
    }
    Text(
        themeStyle.description, fontSize = tokens.captionSize,
        color = tokens.onSurfaceMuted,
    )
    FlowRow(
        horizontalArrangement =
            Arrangement.spacedBy(tokens.chipSpacing),
    ) {
        ThemeMode.entries.forEach { mode ->
            FilterChip(
                selected = mode == themeMode,
                onClick = { onThemeModeChange(mode) },
                label = {
                    Text(mode.label, fontSize = tokens.bodySize)
                },
            )
        }
    }
}

@Composable
private fun WizardSummaryStep(
    scene: WizardScene,
    discoverSourceSettings: DiscoverSourceSettings,
    deviceConnection: DeviceConnectionSettings,
    themeStyle: ThemeStyle,
    themeMode: ThemeMode,
    pluginCount: Int,
) {
    val tokens = LocalMusicFusionTokens.current
    WizardBodyText("确认一下刚才的选择，之后都能在设置里改。")
    val rows = listOf(
        "场景模式" to "${scene.label}（底部菜单：" +
            "${scene.visibleTabsLabel}）",
        "音乐来源" to buildString {
            append("插件 $pluginCount 个")
            append(" · 本地音乐")
            append(if (discoverSourceSettings.showLocal) "开" else "关")
            append(" · NAS曲库")
            append(if (discoverSourceSettings.showNas) "开" else "关")
        },
        "设备连接" to buildString {
            append("连接自动播放")
            append(if (deviceConnection.carAutoPlay) "开" else "关")
            append(" · 断开自动暂停")
            append(if (deviceConnection.carAutoPause) "开" else "关")
            if (!deviceConnection.carAutoPlay &&
                !deviceConnection.carAutoPause
            ) append("（默认本机扬声器）")
        },
        "外观主题" to "${themeStyle.label} · ${themeMode.label}",
    )
    rows.forEach { (label, value) ->
        Column(
            verticalArrangement =
                Arrangement.spacedBy(tokens.chipSpacing),
        ) {
            Text(
                label, fontSize = tokens.captionSize,
                color = tokens.onSurfaceMuted,
            )
            Text(
                value, fontSize = tokens.bodySize,
                fontWeight = FontWeight.Medium,
            )
        }
    }
    WizardBodyText(
        "点「开始使用」完成向导；想重跑随时去" +
            "设置一级「新手向导」。")
}
