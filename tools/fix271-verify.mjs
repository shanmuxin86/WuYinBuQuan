import fs from 'node:fs';
const r = p => fs.readFileSync(p, 'utf8');
let n = 0;
const ok = (c, m) => { n++; if (!c) { console.error('FAIL', m); process.exit(1); } };
const b = r('android/app/build.gradle.kts');
const s = r('server/src/version.ts');
ok(b.includes('?: "0.5.95"') && b.includes('?: 595000'), 'version 0.5.95');
ok(s.includes('"0.5.95"') && s.includes('"fix275"'), 'server fix271');
const mp = r('android/app/src/main/java/com/musicfusion/app/ui/MilestoneProgress.kt');
ok(mp.includes('TOTAL_DONE = 46') && mp.includes('46/175=26.3%'), 'about 46/175 unchanged');
ok(mp.includes(', 36, 107)') && mp.includes('36/107=33.6%'), 'about 36/107 unchanged');

const ui = f => r('android/app/src/main/java/com/musicfusion/app/ui/' + f);
const mv = ui('MvChannelScreen.kt');
const lib = ui('LibraryScreen.kt');
const disc = ui('DiscoverScreen.kt');
const mine = ui('MineScreen.kt');
const kar = ui('KaraokeScreen.kt');
const player = ui('PlayerScreen.kt');
const header = ui('PageHeader.kt');
const playlist = ui('PlaylistDetailScreen.kt');
const nav = ui('AppNav.kt');

// 1 MV页眉副标题同行 + 页签精简 + 搜索框页签上共用
ok(mv.includes('subtitle = "在线候选 · 本机与 NAS 曲库"') &&
  !mv.includes('"在线候选 · 本机与 NAS 曲库",\n            fontSize'),
  'mv subtitle same line as title');
ok(mv.includes('"推荐", "榜单", "本地", "NAS"') &&
  !mv.includes('"MV推荐", "MV榜单"'),
  'mv tabs shortened');
ok(mv.indexOf('PageSearchBar(') < mv.indexOf('RoundedCapsuleTabs(') &&
  mv.indexOf('PageSearchBar(') > mv.indexOf('PageHeader('),
  'mv search above tabs');
ok(mv.includes('mvTab = 0\n                if (!state.searching) onSearchOnline()') &&
  mv.includes('visibleLocalMvs') && mv.includes('visibleNasMvs'),
  'mv search shared keyword filter + search to recommend');
ok(!mv.includes('item(key = "mv-search")'),
  'mv search removed from recommend list');

// 2 圆角胶囊页签两处共用，计数保留
ok(header.includes('fun RoundedCapsuleTabs(') &&
  header.includes('RoundedCornerShape(percent = 50)') &&
  header.includes('tokens.onPrimary'),
  'capsule tabs component');
ok(mv.includes('RoundedCapsuleTabs(') && !mv.includes('TabRow('),
  'mv capsule tabs no TabRow');
ok(lib.includes('RoundedCapsuleTabs(') && !lib.includes('TabRow(') &&
  lib.includes('subLabels = badges.map') &&
  lib.includes('LibraryTab.DOWNLOADS'),
  'library capsule tabs with counts');

// 3 榜单上下垂直长胶囊封面在上印戳在下；水平冻结
ok(disc.includes('fix271 上下垂直：封面方块改长形胶囊') &&
  disc.includes('fillParent = true') &&
  disc.includes('chartShortLabel'),
  'chart vertical capsule cover, horizontal stamp kept');
ok(disc.includes('Modifier.width(64.dp)'),
  'chart horizontal fixed stamp slot kept');

// 4 合并卡印戳拆分全局化五处补接 + 设置文案全局
ok(mine.includes('合并卡印戳（全部歌曲列表）') &&
  mine.includes('全局统一设置'),
  'mine stamp setting global wording');
for (const [name, src] of [['playlist', playlist], ['library', lib],
    ['karaoke', kar], ['discover', disc]]) {
  ok(src.includes('mergedStampMode') &&
    src.includes('MergedStampMode.SPLIT'),
    name + ' stamp split wired');
}
ok((lib.match(/splitMerged = mergedStampMode/g) || []).length >= 3,
  'library three stamp rows split');
ok((nav.match(/mergedStampMode =/g) || []).length >= 6,
  'appnav stamp wiring discover+playlist+library+karaoke x2+mv');
// MV卡合并印戳拆分（真机追加，并入子项4）；
// 名称照插件子分类名原样 kuwo/qq/agg 不改官方名
const stamp = ui('SourceStamp.kt');
ok(!stamp.includes('officialLabel') &&
  !mv.includes('officialLabel') &&
  mv.includes('kuwo/qq/agg 不改官方名'),
  'stamp names raw subcategory no official mapping');
ok(mv.includes('stampLabels = merged.sources.map') &&
  mv.includes('compareByDescending<String>') &&
  mv.includes('labels.joinToString("·")'),
  'mv merged card stamps split/merged follow global');
ok(!disc.includes('officialLabel'),
  'discover mv/playlist card stamp raw plugin name');
ok(disc.includes('recommendationSection(\n                    mergedStampMode = mergedStampMode,'),
  'discover recent stamp wired');

// 5 K歌伴奏候选区常显空态共用组件
ok(kar.includes('fun AccompanimentCandidatesSection(') &&
  kar.includes('alwaysShow = true') &&
  kar.includes('alwaysShow = false') &&
  kar.includes('点歌后自动搜伴奏'),
  'karaoke accompaniment always-show empty state');
ok(kar.indexOf('alwaysShow = true') <
  kar.indexOf('// 歌名 + 分数占位'),
  'accompaniment section under chain card');

// 6 听歌校准面板缩窄；fix275 MV同步缩窄+步进输入
ok(player.includes('Modifier.width(132.dp)') &&
  player.includes('Modifier.width(80.dp)') &&
  !player.includes('"按这首歌保存"'),
  'lyric panel narrowed, hint removed');
const mvDetail = ui('MvDetailScreen.kt');
ok(mvDetail.includes('Modifier.width(132.dp)') &&
  mvDetail.includes('LyricCalibrationStepInput('),
  'mv calibration panel narrowed 132 + step input fix275');

// 冻结面抽查：fix270合成接线、邀请、继续听、全屏去白条
ok(mv.includes('state.recommendedNotes') &&
  mv.includes('mergeRecommended'),
  'fix270 synthesis surface kept');
console.log(`fix271-verify: ${n} checks ok`);
