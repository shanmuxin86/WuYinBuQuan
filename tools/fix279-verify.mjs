import fs from 'node:fs';
const r = p => fs.readFileSync(p, 'utf8');
let n = 0;
const ok = (c, m) => { n++; if (!c) { console.error('FAIL', m); process.exit(1); } };
const b = r('android/app/build.gradle.kts');
const s = r('server/src/version.ts');
ok(b.includes('?: "0.5.99"') && b.includes('?: 599000'), 'version 0.5.99');
ok(s.includes('"0.5.99"') && s.includes('"fix279"'), 'server fix279');
const mp = r('android/app/src/main/java/com/musicfusion/app/ui/MilestoneProgress.kt');
ok(mp.includes('TOTAL_DONE = 46') && mp.includes('46/175=26.3%'), 'about 46/175 unchanged');
ok(mp.includes(', 36, 107)') && mp.includes('36/107=33.6%'), 'about 36/107 unchanged');
const mine = r('android/app/src/main/java/com/musicfusion/app/ui/MineScreen.kt');
const stamp = r('android/app/src/main/java/com/musicfusion/app/ui/SourceStamp.kt');
const coll = r('android/app/src/main/java/com/musicfusion/app/ui/CollectionDetailScreen.kt');
const disc = r('android/app/src/main/java/com/musicfusion/app/ui/DiscoverScreen.kt');
const mv = r('android/app/src/main/java/com/musicfusion/app/ui/MvChannelScreen.kt');
const store = r('android/app/src/main/java/com/musicfusion/app/settings/DiscoverSourceSettingsStore.kt');
// 1 设置移通用›歌曲卡片，榜单区不再有，落盘键不变
const songCardAt = mine.indexOf('"歌曲卡片", expandSongCardCard');
const mergedAt = mine.indexOf('合并卡印戳（全部歌曲列表）');
const chartAt = mine.indexOf('DiscoverSubTitle("榜单")');
ok(songCardAt > 0 && mergedAt > songCardAt && chartAt > mergedAt,
  'merged stamp setting in general song-card, before discover chart');
ok(mine.split('合并卡印戳（全部歌曲列表）').length === 2,
  'merged stamp setting only once');
ok(mine.includes('SettingsEntry("歌曲卡片", "设置 › 界面与导航 › 通用"') &&
  mine.includes('合并显示 拆分逐行'),
  'search entry general');
ok(store.includes('discover.merged_stamp_mode') ||
  store.includes('KEY_MERGED_STAMP_MODE'), 'persist key unchanged');
// 2 拆分逐行按来源标签列表，专题/搜索/MV 同口径
ok(stamp.includes('fun sortStampLabels') &&
  stamp.includes('labels: List<String> = emptyList()') &&
  stamp.includes('sortStampLabels(\n            labels.ifEmpty'),
  'watermark splits by label list');
ok(coll.includes('labels = track.sources.map { it.label }') &&
  coll.includes('sourceStampReserveSplitLabels('),
  'topic detail labels');
ok(disc.includes('labels = stampLabels') &&
  disc.includes('sourceStampReserveSplitLabels('),
  'search/recommend labels');
ok(mv.includes('sortStampLabels(labels)'), 'mv card same sort');
// 3 账号登录表单常显+密码掩码
ok(mine.includes('配置 / 重新登录') &&
  mine.includes('initialUsername = state.serverUsername') &&
  mine.includes('PasswordVisualTransformation'),
  'account form always visible masked');
const formAt = mine.indexOf('配置 / 重新登录');
ok(mine.indexOf('NasLoginForm(', formAt) > formAt,
  'form after connected status');
console.log(`fix279-verify ${n} checks ok`);
