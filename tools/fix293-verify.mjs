import fs from 'node:fs';
const r = p => fs.readFileSync(p, 'utf8');
let n = 0;
const ok = (c, m) => { n++; if (!c) { console.error('FAIL', m); process.exit(1); } };
const b = r('android/app/build.gradle.kts');
const s = r('server/src/version.ts');
ok(b.includes('?: "0.6.13"') && b.includes('?: 613000'), 'version 0.6.13');
ok(s.includes('"0.6.13"') && s.includes('"fix293"'), 'server fix293');

// A 背景样式第一项改名取色渐变，落盘枚举不变
const appearance = r('android/app/src/main/java/com/musicfusion/app/settings/PlayerAppearanceSettingsStore.kt');
ok(appearance.indexOf('CURRENT("取色渐变")') >= 0 &&
   appearance.indexOf('CURRENT("取色渐变")') < appearance.indexOf('FLOW("流光")'),
   'background first is 取色渐变');
ok(appearance.includes('val backgroundStyle: BackgroundStyle = BackgroundStyle.CURRENT'),
   'background default CURRENT unchanged');
const editor = r('android/app/src/main/java/com/musicfusion/app/ui/PlayerAppearanceEditor.kt');
ok(editor.includes('取色渐变按封面颜色生成渐变背景'), 'editor description renamed');
const mine = r('android/app/src/main/java/com/musicfusion/app/ui/MineScreen.kt');
ok(mine.includes('SettingsEntry("取色渐变"') &&
   mine.includes('取色渐变 当前样式 背景样式'),
   'settings search alias keeps old name only as alias');
for (const f of [
  'android/app/src/main/java/com/musicfusion/app/settings/PlayerAppearanceSettingsStore.kt',
  'android/app/src/main/java/com/musicfusion/app/settings/ThemeBundle.kt',
  'android/app/src/main/java/com/musicfusion/app/ui/PlayerAppearanceEditor.kt',
  'android/app/src/main/java/com/musicfusion/app/ui/PlayerScreen.kt',
]) ok(!r(f).includes('当前样式'), `no 当前样式 in ${f}`);

// B1/B2 候选池与打分
const logic = r('android/app/src/main/java/com/musicfusion/app/player/VersionMatchLogic.kt');
ok(logic.includes('MAX_CANDIDATES_PER_PLUGIN = 5'), 'per plugin cap 5');
ok(logic.includes('FIND_VERSION_BUDGET_MS = 30_000L'), 'round budget 30s');
ok(logic.includes('BLACKLIST_TTL_MS'), 'blacklist ttl');
ok(logic.includes('fun rank(') && logic.includes('fun verifyMediaDuration('),
   'rank and media verify');
const discover = r('android/app/src/main/java/com/musicfusion/app/ui/viewmodel/DiscoverViewModel.kt');
ok(discover.includes('excludeLocators') &&
   discover.includes('MAX_CANDIDATES_PER_PLUGIN'),
   'rescue pool excludes failed, cap per plugin');
ok(!discover.includes('it.manifest.id !in existing'),
   'rescue does not exclude whole plugin');
ok(discover.includes('queryNamesArtist') &&
   discover.includes('searchArtistRank'),
   'search artist rank');
ok(discover.includes('isBlacklisted(it.locator)'),
   'search skips blacklist');

// B3/B4/B5/B7/B9 队列
const queue = r('android/app/src/main/java/com/musicfusion/app/player/PlaybackQueue.kt');
ok(queue.includes('verifyMediaDuration(') &&
   queue.includes('originalDurationMs\n                                ?: badge.trackDurationMs'),
   'media verify against original duration');
ok(queue.includes('noteRejected(') &&
   queue.includes('已拒绝 $rejectedCount 个错版'),
   'reject count and reason notice');
ok(queue.includes('onVerifiedSource(track, badge)') &&
   queue.includes('verifiedLocatorOf(track)'),
   'verified source record and direct');
ok(queue.includes('markCurrentWrongVersion()'),
   'mark wrong version in queue');
ok(queue.includes('startFindVersionTimer(') &&
   queue.includes('appInForeground()'),
   'wait timer foreground gate');
ok(queue.includes('PREVERIFY_COUNT') &&
   queue.includes('preverifyFirstTracks'),
   'preverify first tracks');
ok(queue.includes('metadataRejectReason(track, badge) == null'),
   'prefetch verify before cache');
ok(queue.includes('breakerCountKey('),
   'breaker dedup same song plugin');
ok(queue.includes('poolMode') && queue.includes('delay(800L * order)'),
   'pool staggered parallel race');
ok(queue.includes('没找到正确版本'), 'not found explicit');

// B4/B5 存储
const store = r('android/app/src/main/java/com/musicfusion/app/settings/VersionMatchStore.kt');
ok(store.includes('KEY_BLACKLIST') && store.includes('KEY_VERIFIED') &&
   store.includes('clearAllBlacklisted'),
   'blacklist and verified persisted');

// B8 设置
const playbackSettings = r('android/app/src/main/java/com/musicfusion/app/settings/PlaybackSettingsStore.kt');
ok(playbackSettings.includes('WaitStrategy.AUTO_SKIP') &&
   playbackSettings.includes('findVersionWaitLimitSec: Int = 8') &&
   playbackSettings.includes('preverifyFirstTracks: Boolean = true'),
   'find version settings defaults');
ok(mine.includes('找版设置') && mine.includes('等待策略') &&
   mine.includes('错版黑名单') && mine.includes('清除全部错版黑名单'),
   'settings UI find version and blacklist');

// B6 卡片时长
ok(r('android/app/src/main/java/com/musicfusion/app/ui/PlaylistDetailScreen.kt')
   .includes('歌曲卡显示时长'), 'playlist card duration');
ok(r('android/app/src/main/java/com/musicfusion/app/ui/CollectionDetailScreen.kt')
   .includes('歌手+时长'), 'collection card duration');

// 详情标记与弹窗
const screen = r('android/app/src/main/java/com/musicfusion/app/ui/PlayerScreen.kt');
ok(screen.includes('这不是我要的版本'), 'detail mark wrong version');
ok(screen.includes('findVersionPrompt') &&
   screen.includes('继续找') && screen.includes('换下一首') &&
   screen.includes('以后自动跳过'), 'wait prompt dialog');

// 粒子律动扩散（定版）：改名/波次/律动/大粒子/requiredSize
ok(appearance.includes('PARTICLES_OUTWARD("粒子律动扩散")'),
   'renamed particles outward label, enum unchanged');
ok(screen.includes('requiredSize(size * 1.8f)'),
   'outward canvas not clamped');
ok(screen.includes('val waves = 4') &&
   screen.includes('waveAlpha'),
   'multi wave overlapping fade');
ok(screen.includes('0.55f + level * 1.1f'),
   'diffusion speed follows audio level');
ok(screen.includes('3.2f + seed3 * 3.4f'),
   'random big particle size');
ok(appearance.includes('PARTICLES("双环粒子摇摆")'),
   'renamed particles swing label, enum unchanged');
ok(appearance.includes('CoverFx.PARTICLES -> SettingIconFx.PARTICLES_SWAY') &&
   appearance.includes('CoverFx.PARTICLES_OUTWARD ->') &&
   appearance.includes('SettingIconFx.NO_FORM'),
   'sync icon fx same shape all cover fx, no glow fallback');
ok(appearance.includes('SYNC_COVER("同封面")'),
   'renamed same-cover label, enum unchanged migration');
ok(mine.includes('粒子律动扩散 粒子外散'),
   'old name only search alias');
// 现有粒子原样保留
ok(screen.includes('radius = 2f + seed2 * 4f'),
   'existing particles untouched');

// 计数不变
const milestone = r('android/app/src/main/java/com/musicfusion/app/ui/MilestoneProgress.kt');
ok(milestone.includes('TOTAL_DONE = 46') &&
   milestone.includes('TOTAL_TASKS = 175') &&
   milestone.includes('MilestoneProgress("v0.6", "MV", 2, 14)'),
   'counts unchanged 46/175 v0.6 2/14');

console.log(`fix293-verify ${n} checks ok`);
