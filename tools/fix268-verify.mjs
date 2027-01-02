import fs from 'node:fs';
const r = p => fs.readFileSync(p, 'utf8');
let n = 0;
const ok = (c, m) => { n++; if (!c) { console.error('FAIL', m); process.exit(1); } };
const ui = f => r('android/app/src/main/java/com/musicfusion/app/ui/' + f);
const b = r('android/app/build.gradle.kts');
const s = r('server/src/version.ts');
ok(b.includes('?: "0.5.94"') && b.includes('?: 594000'), 'version 0.5.89');
ok(s.includes('"0.5.94"') && s.includes('"fix274"'), 'server fix268');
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
const mvChannel = ui('MvChannelScreen.kt');
const karaoke = ui('KaraokeScreen.kt');
const stamp = ui('SourceStamp.kt');
const discoverStore = r('android/app/src/main/java/com/musicfusion/app/settings/DiscoverSourceSettingsStore.kt');
const priority = r('android/app/src/main/java/com/musicfusion/app/settings/SearchPriority.kt');
const syncMgr = r('android/app/src/main/java/com/musicfusion/app/sync/SyncManager.kt');
const repairLogic = r('android/app/src/main/java/com/musicfusion/app/sync/SyncRepairLogic.kt');
const adapters = r('android/app/src/main/java/com/musicfusion/app/plugin/Adapters.kt');
const engine = r('android/app/src/main/java/com/musicfusion/app/plugin/PluginEngine.kt');
const batchTest = r('android/app/src/test/java/com/musicfusion/app/ui/DiscoverBatchTest.kt');
const stampTest = r('android/app/src/test/java/com/musicfusion/app/ui/SourceStampColorsTest.kt');
const repairTest = r('android/app/src/test/java/com/musicfusion/app/sync/SyncRepairLogicTest.kt');

// 1 MV底部页深化：合成卡/分类/榜单/继续看，不动模式返回
ok(mvChannel.includes('MvChannelLogic') &&
  mvChannel.includes('mergeRecommended') &&
  mvChannel.includes('"推荐"') &&
  mvChannel.includes('个来源') &&
  mvChannel.includes('个平台来源'),
  'mv merged recommended cards multi-platform');
ok(mvChannel.includes('CATEGORIES') &&
  mvChannel.includes('"榜单"') &&
  mvChannel.includes('播放量降序') &&
  mvChannel.includes('继续看（本机/NAS已入库）'),
  'mv category chart continue sections');
ok(batchTest.includes('mvMergedCategoryChartLogic'),
  'mv logic unit test');

// 2 K歌底部页：选歌/伴奏候选/开麦链路，清空带入不变
ok(karaoke.includes('"选歌"') &&
  karaoke.includes('开麦链路') &&
  karaoke.includes('① 选歌') &&
  karaoke.includes('④ 开唱'),
  'karaoke bottom sections + mic chain');
ok(karaoke.includes('伴奏候选（'),
  'karaoke accompaniment candidates kept');

// 3 邀请图标：听歌分两端删96占位、MV挨分享等高
ok(!player.includes('Spacer(Modifier.size(96.dp))') &&
  player.indexOf('InviteTogetherButton(watch = false') <
    player.indexOf('contentDescription = "分享歌曲"'),
  'player invite left end, 96dp spacer deleted');
ok(invite.includes('buttonSize') &&
  mv.includes('buttonSize = 44.dp'),
  'invite equal height with share both pages');

// 4 榜单排列+合并印戳拆分
ok(discoverStore.includes('ChartLayoutMode') &&
  discoverStore.includes('HORIZONTAL("水平并排")') &&
  discoverStore.includes('VERTICAL("上下垂直")') &&
  discoverStore.includes('MergedStampMode') &&
  discoverStore.includes('discover.chart_layout_mode') &&
  discoverStore.includes('discover.merged_stamp_mode'),
  'chart layout + merged stamp settings persisted');
ok(ds.includes('chartShortLabel') &&
  ds.includes('Modifier.width(64.dp)') &&
  ds.includes('end = 6.dp') &&
  ds.includes('印戳全称在下'),
  'chart horizontal short stamp fixed slot, vertical full name');
ok(stamp.includes('splitLabels') &&
  stamp.includes('splitMerged') &&
  mine.includes('"榜单排列方式"') &&
  mine.includes('"合并卡印戳（全部歌曲列表）"'),
  'merged stamp split option + settings home');
ok(stampTest.includes('splitLabelsLongestFirstAndChartShort'),
  'stamp split unit test');

// 5 专题封面设置顺序文案
ok(discoverStore.includes('CUSTOM_ART("专题固定图")') &&
  discoverStore.includes('TOPIC_ART("专题固定图")') &&
  discoverStore.includes('THUMBNAIL("封面方块")') &&
  !discoverStore.includes('自制固定图') &&
  !discoverStore.includes('方块缩略图'),
  'topic cover labels unified');
const topicOrder = ['"横幅图片位置"', '"横幅封面"', '"详情封面"']
  .map(x => mine.indexOf('Triple(' + x));
ok(topicOrder[0] > 0 && topicOrder[0] < topicOrder[1] &&
  topicOrder[1] < topicOrder[2],
  'topic cover settings order banner-display/banner/detail');

// 6 六专题质量+预加载+人物照+常用序
ok(ds.includes('isPlaylistStyleTopicTitle') &&
  ds.includes('isAccountStyleArtist') &&
  ds.includes('demoteQishuiOnly') &&
  ds.includes('isVarietyCover'),
  'six-topic qishui/account/variety logic');
ok(dvm.includes('isPlaylistStyleTopicTitle') &&
  dvm.includes('demoteQishuiOnly') &&
  dvm.includes('preloadSixTopics') &&
  dvm.includes('topicCache') &&
  dvm.includes('buildTopicTracks'),
  'six-topic pipeline + preload cache');
ok(engine.includes('searchArtists') &&
  adapters.includes('\\"artist\\"') &&
  dvm.includes('fetchArtistPhotos'),
  'artist type search photo channel');
ok(priority.includes(
  'listOf("网易云", "酷狗", "QQ", "汽水")'),
  'chart default order aligned global common');
ok(batchTest.includes('playlistStyleAndAccountArtistFiltered') &&
  batchTest.includes('qishuiOnlyDemotedAndLimited'),
  'six-topic unit tests');

// 7 同步界面
ok(lib.includes('KeepRemoveRow') &&
  lib.includes('removeLocalFavoriteIds') &&
  lib.includes('保留勾选为不同歌曲') &&
  lib.includes('查看不一致报告 / 修复记录') &&
  !lib.includes('‹ 返回我的音乐'),
  'sync keep/remove + match check + report + no left back');
ok(syncMgr.includes('removeServerFavoriteIds') &&
  syncMgr.includes('remainingInconsistent') &&
  repairLogic.includes('duplicateFavorites.isNotEmpty()'),
  'sync removal tombstones + duplicate remaining');
ok(repairTest.includes('重复收藏计入不一致'),
  'sync remaining unit test');

// 8 设置去重
ok(!mine.includes('"播放页外观", expandAppearanceCard') &&
  !mine.includes('SettingsEntry("播放页外观"') &&
  mine.includes('SettingsEntry("打开可视化窗口"') &&
  mine.includes('"打开可视化窗口"'),
  'appearance card deleted, visualizer window relocated');
ok(!mine.includes('"歌词校准图标"') &&
  calibIcon.includes('LyricCalibrationIconPicker') &&
  player.includes('LyricCalibrationIconPicker') &&
  !mv.includes('LyricCalibrationIconPicker'),
  'calibration icon picker in total-settings only (fix269)');
ok(mine.includes('"MV页", expandMvPage'),
  'mv page shell card retained');

// 冻结面抽查：胶囊开关/榜单56dp/六专题去重仍在
ok(nav.includes('capsuleEnabled &&') &&
  ds.includes('val chartCoverSize = 56.dp') &&
  ds.includes('dedupeTopicTracks'),
  'frozen capsule/chart56/topic dedupe kept');

ok(ds.includes('ContinueIconCanvas') &&
  ds.includes('ContinueIcon.HEART') &&
  !ds.includes('iconScale'),
  'continue cards icon vector unified fix269');
console.log(`fix268-verify: ${n} checks ok`);
