import fs from 'node:fs';
const r = p => fs.readFileSync(p, 'utf8');
let n = 0;
const ok = (c, m) => { n++; if (!c) { console.error('FAIL', m); process.exit(1); } };
const b = r('android/app/build.gradle.kts');
const s = r('server/src/version.ts');
ok(b.includes('?: "0.5.97"') && b.includes('?: 597000'), 'version 0.5.97');
ok(s.includes('"0.5.97"') && s.includes('"fix277"'), 'server fix272');
const mp = r('android/app/src/main/java/com/musicfusion/app/ui/MilestoneProgress.kt');
ok(mp.includes('TOTAL_DONE = 46') && mp.includes('46/175=26.3%'), 'about 46/175 unchanged');
ok(mp.includes(', 36, 107)') && mp.includes('36/107=33.6%'), 'about 36/107 unchanged');

const ui = f => r('android/app/src/main/java/com/musicfusion/app/ui/' + f);
const disc = ui('DiscoverScreen.kt');
const nav = ui('AppNav.kt');
const lib = ui('LibraryScreen.kt');
const mine = ui('MineScreen.kt');
const vv = ui('VisualizerView.kt');
const store = r('android/app/src/main/java/com/musicfusion/app/settings/DiscoverSourceSettingsStore.kt');

// 1 横幅 key 含锚点/展示/来源五处 + 首字背景放大 + 落盘串行
ok((disc.match(/discover-banner\|" \+ bannerAnchor\.name/g) || []).length === 5 &&
  (disc.match(/topicBannerCoverDisplay\.name/g) || []).length >= 5 &&
  (disc.match(/topicBannerCoverSource\.name/g) || []).length >= 5,
  'banner item key anchor/display/source x5');
ok(disc.includes('fix272 首字背景图') && disc.includes('fontSize = 110.sp') &&
  disc.includes('alpha = 0.38f'),
  'first-char background big char on gradient');
ok(store.includes('writeMutex = Mutex()') &&
  store.includes('writeMutex.withLock') &&
  store.includes('import kotlinx.coroutines.sync.withLock'),
  'settings write serialized mutex');

// 2 可视化任一开关请求权限 + 占位胶囊明示
ok(nav.includes('lyricVisualizerSettings.enabled, recordAudioGranted') &&
  nav.includes('(visualizerSettings.enabled ||'),
  'viz permission either switch');
ok(vv.includes('import androidx.compose.ui.unit.dp') &&
  vv.includes('fix272 占位明示原因') &&
  vv.includes('RoundedCornerShape(percent = 50)') &&
  vv.includes('音频可视化需录音权限读取真实频谱'),
  'viz placeholder pill discernible');

// 3 同步重复逐首勾选，无系统预定
ok(lib.includes('fix272 重复收藏逐首由用户勾选') &&
  lib.includes('"duplicate:" + member.id') &&
  lib.includes('整组全部勾选') &&
  !lib.includes('dedupeGroups') &&
  !lib.includes('recordingIds.drop(1)'),
  'duplicate per-member user choice no drop(1)');

// 4 账号登录界面
ok(mine.includes('val serverUsername: String = ""') &&
  mine.includes('当前账号：${state.serverUsername}') &&
  mine.includes('当前账号：${cfg.username}'),
  'current account rows wuyin+jellyfin');
ok(mine.includes('private fun NasLoginForm(') &&
  (mine.match(/NasLoginForm\(/g) || []).length >= 3 &&
  mine.includes('登录账号表单卡内常显') &&
  mine.includes('登录账号并同步'),
  'login form inline card + dialog shared');
ok(mine.includes('服务器开放模式，账号仅作') &&
  mine.includes('serverAuthRequired'),
  'open mode label from health flag');
const sc = r('android/app/src/main/java/com/musicfusion/app/sync/ServerClient.kt');
const sm = r('android/app/src/main/java/com/musicfusion/app/sync/SyncManager.kt');
const srv = r('server/src/index.ts');
ok(sc.includes('json.has("authRequired")') &&
  sm.includes('_serverAuthRequired') &&
  srv.includes('authRequired: authRequired()'),
  'health authRequired end to end');
ok(nav.includes('serverUsername =') &&
  nav.includes('serverAuthRequired = serverAuthRequired'),
  'appnav account wiring');

// 冻结面抽查
ok(!mine.includes('officialLabel') && !lib.includes('officialLabel'),
  'stamp names raw no official mapping');
console.log('fix272-verify', n, 'checks ok');
