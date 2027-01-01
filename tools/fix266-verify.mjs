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

const ds = ui('DiscoverScreen.kt');
const dvm = r('android/app/src/main/java/com/musicfusion/app/ui/viewmodel/DiscoverViewModel.kt');
const pvm = r('android/app/src/main/java/com/musicfusion/app/ui/viewmodel/PlayerViewModel.kt');
const player = ui('PlayerScreen.kt');
const mine = ui('MineScreen.kt');
const nav = ui('AppNav.kt');
const queue = r('android/app/src/main/java/com/musicfusion/app/player/PlaybackQueue.kt');
const modeLogic = r('android/app/src/main/java/com/musicfusion/app/player/ModeReturnLogic.kt');
const batchTest = r('android/app/src/test/java/com/musicfusion/app/ui/DiscoverBatchTest.kt');
const modeTest = r('android/app/src/test/java/com/musicfusion/app/player/ModeReturnLogicTest.kt');

// 1 专题封面选项行换行自适应，随机动态不挤出屏
ok(mine.includes('选项行换行自适应') &&
  mine.includes('FlowRow(') &&
  mine.includes('Modifier.weight(1f)'),
  'topic cover options FlowRow wrap');

// 1追加 横幅封面默认首字四选，详情口径不变
const dss = r('android/app/src/main/java/com/musicfusion/' +
  'app/settings/DiscoverSourceSettingsStore.kt');
ok(dss.includes('FIRST_CHAR("首字封面")') &&
  dss.indexOf('FIRST_CHAR("首字封面")') <
    dss.indexOf('TOPIC_ART("专题固定图")') &&
  dss.includes('topicBannerCoverSource: TopicBannerCoverSource =\n        TopicBannerCoverSource.FIRST_CHAR') &&
  dss.includes('fun resolveTopicBannerCoverSource(') &&
  dss.includes('KEY_TOPIC_BANNER_FIRST_CHAR_FIX266') &&
  dss.includes('topicDetailCoverMode: TopicDetailCoverMode =\n        TopicDetailCoverMode.CUSTOM_ART') &&
  ds.includes('fun topicCoverFirstChar(') &&
  ds.includes('TopicBannerCoverSource.FIRST_CHAR') &&
  ds.includes('topicCoverFirstChar(banner.word)') &&
  mine.includes('横幅封面') &&
  mine.includes('默认专题标题首字') &&
  batchTest.includes('topicBannerFirstCharCoverDefault'),
  'banner cover first-char default four options detail unchanged');

// 1追加UI 榜单卡印戳与方形封面垂直居中+等距最右
// fix267 口径更新：居中印戳改入行占位（防长印戳与封面重叠），
// 不再 CenterEnd 悬浮；与封面同高/最右/等距口径不变
ok(ds.includes('印戳入行占位') &&
  ds.includes('val chartCoverSize = 56.dp') &&
  ds.includes('发现榜单墙与全部榜单页共用本卡'),
  'chart stamp vertically centered with square cover equal margin');
ok(dss.includes('enum class ChartStampPosition') &&
  dss.indexOf('CENTERED_WITH_COVER("与封面居中")') <
    dss.indexOf('TOP_END("右上角")') &&
  dss.includes('KEY_CHART_STAMP_POSITION') &&
  dss.includes('discover.chart_stamp_position') &&
  mine.includes('榜单卡印戳位置') &&
  mine.includes('ChartStampPosition.entries') &&
  mine.includes('chartStampPosition =') &&
  ds.includes('stampPosition = chartStampPosition') &&
  ds.includes('stampPosition = stampPosition') &&
  batchTest.includes('chartStampPositionDefaultCenteredFirst'),
  'chart stamp position customizable persisted default centered');

// 2 歌名含专题名过滤扩六专题，真歌不误杀
ok(ds.includes('OWN_TOPIC_PHRASE') &&
  ds.includes('"daily" to "每日推荐"') &&
  ds.includes('stripped.startsWith(own)') &&
  batchTest.includes('每日推荐 (Daily Recommendation)') &&
  batchTest.includes('写给每日推荐的歌'),
  'topic title filter all six topics');

// 3 封面兜底修通：容错匹配+歌手优先+并发+变体
ok(ds.includes('fun coverMatch(') &&
  ds.includes('fun coverArtistTokens(') &&
  ds.includes('fun coverTitleCore(') &&
  dvm.includes('noAvatarArtists') &&
  dvm.includes('take(24)') &&
  dvm.includes('Semaphore(3)') &&
  dvm.includes('primaryArtist') &&
  batchTest.includes('coverMatchTolerantArtistFormats') &&
  batchTest.includes('马也_Crabbit'),
  'cover fallback tolerant match prioritized concurrent');

// 4 MV/K歌会话守卫：听歌事件不切走+取消在途取链
ok(modeLogic.includes('fun songEventMayResetSurface(') &&
  queue.includes('fun pauseAndCancelPending()') &&
  pvm.includes('queue.pauseAndCancelPending()') &&
  pvm.includes('setKaraokeSessionActive') &&
  nav.includes('setKaraokeSessionActive(') &&
  modeTest.includes('MV和K歌会话守卫听歌事件不切走'),
  'mv karaoke session guard against song events');

// 5 下拉滑溜取消：只认拖拽源+按住+未收尾
ok(ds.includes('fun shouldAccumulate(') &&
  ds.includes('NestedScrollSource.Drag') &&
  ds.includes('pullGestureFinished') &&
  ds.includes('pullPointerDown') &&
  ds.includes('const val PULL_THRESHOLD_DP = 72') &&
  ds.includes('const val PULL_HOLD_MS = 500L') &&
  batchTest.includes('shouldAccumulate'),
  'pull fling inertia cancelled drag only');

// 6 歌词校准面板细化：0.5s/1s/5s+行宽104+重置居中
ok(player.includes('500L to "0.5s"') &&
  player.includes('1_000L to "1s"') &&
  player.includes('5_000L to "5s"') &&
  player.includes('Modifier.width(100.dp)') &&
  player.includes('Modifier.width(48.dp)') &&
  player.includes('右侧竖排上箭头/重置/下箭头') &&
  player.includes('步进秒数宽度 104→80dp'),
  'pace panel labels narrow row reset middle');

// 审查B1 三词不进共享表，hot含经典老歌真歌保留
ok(!ds.includes('"每日推荐", "新歌速递", "经典老歌"') &&
  batchTest.includes('经典老歌里的你') &&
  batchTest.includes('fix266审查B1'),
  'review B1 shared topic phrases not expanded');
// 审查B2 删 byTitle 按歌名回填，只认 coverMatch
ok(!ds.includes('val byTitle') &&
  batchTest.includes('fix266审查B2'),
  'review B2 no title-only cover backfill');
// 审查B3 playQueue/resumeAfterKaraoke 入口同步清守卫
const playQueueAt = pvm.indexOf('fun playQueue(');
const setQueueAt = pvm.indexOf('queue.setQueue(', playQueueAt);
const clearInPlay = pvm.indexOf(
  'karaokeSessionActive = false', playQueueAt);
const resumeAt = pvm.indexOf('fun resumeAfterKaraoke(');
const resumeInternalAt = pvm.indexOf(
  'resumeAfterKaraokeInternal(returnToMv)', resumeAt);
const clearInResume = pvm.indexOf(
  'karaokeSessionActive = false', resumeAt);
ok(clearInPlay > playQueueAt && clearInPlay < setQueueAt &&
  clearInResume > resumeAt &&
  clearInResume < resumeInternalAt,
  'review B3 user intent clears karaoke guard sync');
// 小修 feat.拆名+单字歌手头像同口径
ok(ds.includes('(?=\\\\s|$)') &&
  ds.includes('fun coverArtistOverlap(') &&
  dvm.includes('coverArtistOverlap(') &&
  batchTest.includes('Alice feat. Bob'),
  'feat token split and single-char artist overlap');
// 7 NAS服务器类型三选 FlowRow 不挤压竖排
ok(mine.includes('NasServerKind.entries.forEach') &&
  mine.includes('fix266子项7 三类型完整一行或换行') &&
  mine.includes('softWrap = false'),
  'nas server kind chips flow row no wrap');
// 8 本地为准同步对齐+待确认可处理
const syncMgr = r('android/app/src/main/java/com/musicfusion/app/sync/SyncManager.kt');
const dlLogic = r('android/app/src/main/java/com/musicfusion/app/sync/DownloadSyncLogic.kt');
const server = r('server/src/index.ts');
const library = ui('LibraryScreen.kt');
ok(dlLogic.includes('uploadRecordId') &&
  syncMgr.includes('DownloadSyncLogic.uploadRecordId') &&
  syncMgr.includes('remoteDeletionKeepsLocal') &&
  syncMgr.includes('KEY_FAVORITE_REVIVE') &&
  server.includes('batchRecordingIds') &&
  server.includes('tombstonedFavoriteIds') &&
  server.includes('/api/sync/match-queue') &&
  server.includes('matchQueuePending') &&
  library.includes('待确认匹配') &&
  library.includes('保留不同歌曲'),
  'sync local-authoritative align and match queue entry');

// 8定版 是否修复记录弹窗+逐条明细+确认修复
const repairLogic = r('android/app/src/main/java/com/musicfusion/app/sync/SyncRepairLogic.kt');
ok(library.includes('是否修复记录') &&
  library.includes('确定修复') &&
  library.includes('暂不修复') &&
  library.includes('勾选去重只保留下面') &&
  syncMgr.includes('suspend fun repairSyncRecords(') &&
  syncMgr.includes('自动下载修复') &&
  syncMgr.includes('refreshRepairReport') &&
  repairLogic.includes('duplicateFavorites') &&
  server.includes('/api/sync/repair-report') &&
  server.includes('mergedDetails') &&
  server.includes('skippedDetails'),
  'sync repair confirm dialog with item details');

// 8复核阻断小修：duplicate死循环/同批折叠/墓碑
// 一次修复/重复组误删/旧报告残留+非阻断兜底
const repairTest = r('android/app/src/test/java/com/musicfusion/app/sync/SyncRepairLogicTest.kt');
ok(syncMgr.includes('KEY_DOWNLOAD_DUPLICATE_CONFIRMED') &&
  repairLogic.includes('taskMissingExcludingDuplicateConfirmed') &&
  server.includes('batchRecordingIds.has(String(candidate.id))') &&
  repairLogic.includes('reviveIdsForRepair') &&
  syncMgr.includes('修复前预记缺失收藏 revive') &&
  repairLogic.includes('空标题（归一后为空）不分组') &&
  library.includes('memberDetailText(member)') &&
  library.includes('标「保留」的首条') &&
  syncMgr.includes('拉不到明细（旧服务端无接口/') &&
  syncMgr.includes('_matchQueue.value = emptyList()') &&
  library.includes('NasConnectionState.CONNECTED) {') &&
  library.includes('SyncRepairDismissStore') &&
  server.includes('空标题下载记录照常落库') &&
  repairTest.includes('空标题收藏不进重复分组防误删') &&
  repairTest.includes('duplicate确认后不再计任务缺失') &&
  repairTest.includes('修复预记revive排除去重与本地不存在'),
  'sync review blockers small fixes');
console.log('fix266-verify', n, 'ok');
