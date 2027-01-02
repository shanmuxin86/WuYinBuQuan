import fs from 'node:fs';
const r = p => fs.readFileSync(p, 'utf8');
let n = 0;
const ok = (c, m) => { n++; if (!c) { console.error('FAIL', m); process.exit(1); } };
const b = r('android/app/build.gradle.kts');
const s = r('server/src/version.ts');
ok(b.includes('?: "0.5.95"') && b.includes('?: 595000'), 'version 0.5.95');
ok(s.includes('"0.5.95"') && s.includes('"fix275"'), 'server fix274');
const mp = r('android/app/src/main/java/com/musicfusion/app/ui/MilestoneProgress.kt');
ok(mp.includes('TOTAL_DONE = 46') && mp.includes('46/175=26.3%'), 'about 46/175 unchanged');
ok(mp.includes(', 36, 107)') && mp.includes('36/107=33.6%'), 'about 36/107 unchanged');

const mine = r('android/app/src/main/java/com/musicfusion/app/ui/MineScreen.kt');
// fix274 改名定版：横幅位置→专题横幅位置、专题封面（区块标题）→横幅卡片、
// 横幅展示位置→横幅图片位置；只改显示文案，枚举/落盘键/逻辑不动
ok(mine.includes('"专题横幅位置"') && !mine.includes('"横幅位置"'),
  'banner anchor renamed');
ok(mine.includes('"横幅卡片"') && !mine.includes('"专题封面"'),
  'topic cover section renamed');
ok(mine.includes('Triple("横幅图片位置"') &&
  !mine.includes('Triple("横幅展示位置"'),
  'banner image position renamed');
// 未点名不改：横幅封面/详情封面/专题固定图保留，顺序横幅图片位置→横幅封面→详情封面
const topicOrder = ['"横幅图片位置"', '"横幅封面"', '"详情封面"']
  .map(x => mine.indexOf('Triple(' + x));
ok(topicOrder[0] > 0 && topicOrder[0] < topicOrder[1] &&
  topicOrder[1] < topicOrder[2] && mine.includes('专题固定图'),
  'unnamed labels kept + order');
// 设置搜索关键词含新名可搜到
ok(mine.includes('横幅卡片 专题横幅位置 横幅图片位置'),
  'settings search keywords new names');

// fix274 首点保存：load 与 set 落盘同 Mutex 串行（迁移写
// 不再锁外冲回首点）、load 前增量合并、落盘写锁内最新状态
const store = r('android/app/src/main/java/com/musicfusion/app/settings/DiscoverSourceSettingsStore.kt');
ok(store.includes('scope.launch { writeMutex.withLock { load() } }') &&
  store.includes('fun mergeDiscoverSettingsDelta(') &&
  store.includes('pendingSnapshot = safe') &&
  store.includes('val safe = _state.value'),
  'first tap persists: load/set serialized + delta merge');
const deltaTest = r('android/app/src/test/java/com/musicfusion/app/settings/DiscoverSettingsDeltaTest.kt');
ok(deltaTest.includes('BEFORE_PLAYLIST') &&
  deltaTest.includes('mergeDiscoverSettingsDelta'),
  'delta merge unit test');

// fix274 同类枚举：全部设置 store load/set 同锁串行+
// 首点增量合并/变换重放，逐个断言不漏
const storeFiles = [
  'settings/DiscoverSourceSettingsStore.kt',
  'settings/DeviceConnectionSettingsStore.kt',
  'settings/PluginSubscriptionSettingsStore.kt',
  'settings/PlayerControlSettingsStore.kt',
  'settings/NavSettingsStore.kt',
  'settings/PlaybackSettingsStore.kt',
  'settings/PlayerAppearanceSettingsStore.kt',
  'settings/QualitySettings.kt',
  'settings/RecognitionSettingsStore.kt',
  'settings/VisualizerSettingsStore.kt',
  'settings/DownloadDirSettingsStore.kt',
];
for (const f of storeFiles) {
  const src = r('android/app/src/main/java/com/musicfusion/app/' + f);
  ok(src.includes('writeMutex.withLock') &&
    (src.includes('finishLoad(') ||
      src.includes('mergeDiscoverSettingsDelta(unified')) &&
    !src.includes('if (!userChanged) _state.value = loaded'),
    'load/set serialized ' + f);
}
const theme = r('android/app/src/main/java/com/musicfusion/app/ui/theme/Theme.kt');
ok(theme.includes('writeMutex.withLock { load() }') &&
  theme.includes('finishLoad(ThemeSettings('),
  'load/set serialized ThemeStore');
const serverCfg = r('android/app/src/main/java/com/musicfusion/app/sync/ServerConfig.kt');
ok((serverCfg.match(/mutex\.withLock/g) || []).length >= 4,
  'ServerConfig load/save/clear serialized');
const health = r('android/app/src/main/java/com/musicfusion/app/plugin/PluginHealth.kt');
ok(health.includes('_health.update { loadedHealth + it }') &&
  health.includes('_userVariables.update { loadedVars + it }'),
  'PluginHealth load merges current wins');
const mergeTest = r('android/app/src/test/java/com/musicfusion/app/settings/SettingsDeltaMergeTest.kt');
ok(mergeTest.includes('mergeDeviceSettingsDelta') &&
  mergeTest.includes('mergePluginSubscriptionDelta') &&
  mergeTest.includes('mergePlayerControlDelta'),
  'snapshot delta merge unit tests');

// fix274 横幅图片位置两模式可辨：背景图大首字铺满靠右、
// 封面方块左侧 56dp，Pager 按模式 key 重挂即时反映；
// 同类展示设置（锚点/卡宽/封面来源/详情封面/榜单排列/
// 印戳位置/合并拆分）传参枚举不断线
const disc = r('android/app/src/main/java/com/musicfusion/app/ui/DiscoverScreen.kt');
ok(disc.includes('key(coverDisplay, coverSource)') &&
  disc.includes('fontSize = 110.sp') &&
  disc.includes('val asBackground = coverDisplay ==') &&
  disc.includes('if (!asBackground)'),
  'banner background vs thumbnail distinguishable');
const nav = r('android/app/src/main/java/com/musicfusion/app/ui/AppNav.kt');
for (const k of ['bannerAnchor', 'cardWidthBanner',
  'topicBannerCoverSource', 'topicBannerCoverDisplay',
  'topicDetailCoverMode', 'chartLayoutMode',
  'chartStampPosition', 'mergedStampMode']) {
  ok(nav.includes(k + ' =') && disc.includes(k),
    'display setting wired ' + k);
}

console.log(`fix274-verify ${n} checks ok`);
