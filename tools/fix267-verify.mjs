import fs from 'node:fs';
const r = p => fs.readFileSync(p, 'utf8');
let n = 0;
const ok = (c, m) => { n++; if (!c) { console.error('FAIL', m); process.exit(1); } };
const ui = f => r('android/app/src/main/java/com/musicfusion/app/ui/' + f);
const b = r('android/app/build.gradle.kts');
const s = r('server/src/version.ts');
ok(b.includes('?: "0.5.91"') && b.includes('?: 591000'), 'version 0.5.89');
ok(s.includes('"0.5.91"') && s.includes('"fix271"'), 'server fix268');
const mp = ui('MilestoneProgress.kt');
ok(mp.includes('TOTAL_DONE = 46') && mp.includes('46/175=26.3%'), 'about 46/175 unchanged');
ok(mp.includes(', 36, 107)') && mp.includes('36/107=33.6%'), 'about 36/107 unchanged');

const player = ui('PlayerScreen.kt');
const mv = ui('MvDetailScreen.kt');
const mine = ui('MineScreen.kt');
const nav = ui('AppNav.kt');
const ds = ui('DiscoverScreen.kt');
const dvm = r('android/app/src/main/java/com/musicfusion/app/ui/viewmodel/DiscoverViewModel.kt');
const lib = ui('LibraryScreen.kt');
const invite = ui('InviteTogether.kt');
const calibIcon = ui('LyricCalibrationIcon.kt');
const navStore = r('android/app/src/main/java/com/musicfusion/app/settings/NavSettingsStore.kt');
const discoverStore = r('android/app/src/main/java/com/musicfusion/app/settings/DiscoverSourceSettingsStore.kt');
const dlLogic = r('android/app/src/main/java/com/musicfusion/app/sync/DownloadSyncLogic.kt');
const syncMgr = r('android/app/src/main/java/com/musicfusion/app/sync/SyncManager.kt');
const batchTest = r('android/app/src/test/java/com/musicfusion/app/ui/DiscoverBatchTest.kt');
const dlTest = r('android/app/src/test/java/com/musicfusion/app/sync/DownloadSyncLogicTest.kt');
const repairTest = r('android/app/src/test/java/com/musicfusion/app/sync/SyncRepairLogicTest.kt');

// 1 邀请一起听/一起看纯图标+占位面板明示未接通
ok(invite.includes('邀请一起听') && invite.includes('邀请一起看') &&
  invite.includes('实时同步未接通，服务器房间后续开通'),
  'invite together placeholder honest');
ok(player.includes('InviteTogetherButton') &&
  mv.includes('InviteTogetherButton'),
  'invite icon beside share both detail pages');
ok(fs.existsSync('android/app/src/main/res/drawable/ic_invite_together.xml'),
  'invite drawable exists');

// 2 专题封面默认同行+上传图片+详情首字
ok(discoverStore.includes('FIRST_CHAR("首字封面")') &&
  discoverStore.includes('UPLOADED("上传图片")') &&
  discoverStore.includes('topic_uploaded_cover_path'),
  'topic cover first-char + uploaded persisted');
ok(mine.includes('GetContent') && mine.includes('topic-cover'),
  'topic cover upload via system picker to app local');
const coll = ui('CollectionDetailScreen.kt');
ok(coll.includes('FIRST_CHAR') && coll.includes('topicCoverFirstChar'),
  'topic detail first-char render');
ok(ds.includes('uploadedCoverPath'), 'banner uploaded cover render');

// 3 榜单方封面统一 56dp+印戳入行不重叠
ok(ds.includes('val chartCoverSize = 56.dp') &&
  ds.includes('印戳入行占位'),
  'chart cover unified 56dp stamp in-row');

// 4 六专题质量门+去重+歌手行+宣传照通道
ok(ds.includes('SIX_TOPIC_IDS') &&
  ds.includes('isMarketingTopicTitle') &&
  ds.includes('cleanTopicArtistName') &&
  ds.includes('dedupeTopicTracks'),
  'six-topic quality gate pure logic');
ok(dvm.includes('SIX_TOPIC_IDS') && dvm.includes('dedupeTopicTracks'),
  'topic publish applies gate+dedupe');
ok(dvm.includes('artistCoverUrl'), 'artist promo photo channel');
ok(batchTest.includes('marketingTopicTitlesFiltered') &&
  batchTest.includes('dedupeTopicTracksMergesSources') &&
  batchTest.includes('30年前，50年后'),
  'topic gate unit tests incl JingWei guard');

// 5 下载同步洞 sync nas/mv 上行+具体歌名
ok(dlLogic.includes('sync:') && dlLogic.includes('"nas"') &&
  dlLogic.includes('"mv"'), 'sync nas/mv upload record id');
ok(syncMgr.includes('》服务器缺失此'),
  'repair reason with concrete title');
ok(dlTest.includes('sync行nas与mv按本地自有记录上行补齐') &&
  repairTest.includes('下载缺失原因写具体歌名'),
  'sync hole unit tests');

// 6 胶囊开关+发现胶囊默认全收起
ok(navStore.includes('capsuleEnabled') &&
  navStore.includes('nav.capsule_enabled'),
  'capsule switch persisted default on');
ok(mine.includes('显示播放胶囊'), 'capsule switch in settings');
ok(nav.includes('capsuleEnabled &&'), 'capsule off reclaims reserve');
ok(mine.includes('fix267-expandDiscoverPage') &&
  mine.includes('默认全收起无例外'),
  'interface capsules default collapsed reset keys');

// 7 歌词校准统一+图标四选项默认B+面板小字
ok(!player.includes('歌词同步微调') && !mv.includes('步调') &&
  player.includes('歌词校准') && mv.includes('歌词校准'),
  'lyric calibration naming unified');
ok(navStore.includes('LyricCalibrationIconStyle') &&
  navStore.includes('nav.lyric_calibration_icon'),
  'calibration icon style persisted');
ok(calibIcon.includes('LyricCalibrationIcon') &&
  calibIcon.includes('LyricCalibrationIconPicker') &&
  !mine.includes('"歌词校准图标"'),
  'calibration icon picker in detail panels fix268');
ok(!player.includes('"按这首歌保存"') &&
  mv.includes('按这支 MV 保存'),
  'calibration save-scope captions fix271 player hint removed');
ok(player.includes('Modifier.width(132.dp)') &&
  mv.includes('Modifier.width(148.dp)'),
  'calibration player narrowed fix271 mv unchanged');
ok(nav.includes('lyricCalibrationIcon =') &&
  mv.includes('lyricCalibrationIcon = lyricCalibrationIcon'),
  'calibration icon wired both entries');

// 8 设置拆账号登录/下载存储+我的页独立同步界面
ok(mine.includes('SettingsPage.ACCOUNT') &&
  mine.includes('SettingsPage.DOWNLOAD_STORAGE') &&
  !mine.includes('SettingsPage.LIBRARY'),
  'settings split account/download-storage');
ok(mine.includes('"账号登录"') && mine.includes('"下载存储"'),
  'settings split labels');
ok(lib.includes('syncSettingsOpen') && lib.includes('同步设置') &&
  lib.includes('ic_library_sync'),
  'library sync settings screen entry');
ok((lib.match(/NasHintCard\(/g) || []).length === 2,
  'nas card only in sync screen (def+call)');

// 复核 B1 结构：界面与导航块含主题/播放胶囊等卡，
// 且胶囊之前无 DOWNLOAD_STORAGE 门控（提前闭合+
// 错位门控会让界面与导航剩空页、卡全跑下载存储页）
const uiNavStart = mine.indexOf(
  'if (settingsPage == SettingsPage.UI_NAV) {');
const uiNavBlock = mine.slice(uiNavStart,
  mine.indexOf('if (settingsPage == SettingsPage.PLUGINS) {'));
const capsuleIdx = uiNavBlock.indexOf('"播放胶囊"');
ok(uiNavStart >= 0 && capsuleIdx > 0 &&
  uiNavBlock.includes('"主题"') &&
  !uiNavBlock.slice(0, capsuleIdx)
    .includes('DOWNLOAD_STORAGE'),
  'B1 UI_NAV block holds theme/capsule, no download gate before capsule');
ok(uiNavBlock.slice(0, uiNavBlock.indexOf('"主题"'))
    .includes('highlightModifier(sectionBase + 2)'),
  'B1 theme card highlight index matches search entry');
// 复核 B1 结构：存储管理+下载设置在 DOWNLOAD_STORAGE
// 门控之后（账号登录页不显示），存储卡高亮 nasIndex
const acctBlock = mine.slice(mine.indexOf(
  'if (settingsPage == SettingsPage.ACCOUNT ||'),
  mine.indexOf('if (settingsPage == SettingsPage.PLAYBACK) {'));
const dlGate = acctBlock.search(
  /if \(settingsPage ==\s+SettingsPage\.DOWNLOAD_STORAGE\) \{/);
ok(dlGate > acctBlock.indexOf('"NAS服务器"') &&
  dlGate < acctBlock.indexOf('"存储管理"') &&
  dlGate < acctBlock.indexOf('"下载设置"'),
  'B1 storage/download cards gated by DOWNLOAD_STORAGE after NAS card');
ok(acctBlock.slice(dlGate, acctBlock.indexOf('"存储管理"'))
    .includes('highlightModifier(nasIndex)'),
  'B1 storage card highlight nasIndex');
// 复核 B3 结构：修复弹窗触发+本体在 LibraryScreen
// 顶层常驻（syncSettingsOpen 块之前组合），
// NasHintCard 内无弹窗本体/状态、只留修复入口
const syncOpenIdx = lib.indexOf('if (syncSettingsOpen) {');
const libTop = lib.slice(0, syncOpenIdx);
ok(libTop.includes('SyncRepairDialog(') &&
  libTop.includes('repairReport.signature != dismissedSignature') &&
  libTop.includes('NasConnectionState.CONNECTED'),
  'B3 repair dialog trigger+body resident above sync screen');
const nasCard = lib.slice(lib.indexOf('private fun NasHintCard'),
  lib.indexOf('private fun SyncRepairDialog'));
ok(!nasCard.includes('SyncRepairDialog(') &&
  !nasCard.includes('showRepairDialog') &&
  nasCard.includes('onRepairClick') &&
  nasCard.includes('查看不一致报告 / 修复记录'),
  'B3 NasHintCard keeps compare/pending/repair entry only');
// 复核小项：上传封面时间戳文件名+删旧防 Coil 旧图；
// B2 枚举断言同步五项
ok(mine.includes('"uploaded-cover-"') &&
  mine.includes('currentTimeMillis') &&
  mine.includes('it.delete()'),
  'uploaded cover timestamp name + old file deleted');
ok(batchTest.includes('"随机动态", "上传图片"') &&
  batchTest.includes('assertEquals(5,'),
  'B2 banner/detail cover enums asserted five entries');

console.log(`fix267-verify: ${n} checks ok`);
