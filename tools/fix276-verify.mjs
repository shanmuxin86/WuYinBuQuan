import fs from 'node:fs';
const r = p => fs.readFileSync(p, 'utf8');
let n = 0;
const ok = (c, m) => { n++; if (!c) { console.error('FAIL', m); process.exit(1); } };
const b = r('android/app/build.gradle.kts');
const s = r('server/src/version.ts');
ok(b.includes('?: "0.5.98"') && b.includes('?: 598000'), 'version 0.5.98');
ok(s.includes('"0.5.98"') && s.includes('"fix278"'), 'server fix277');
const mp = r('android/app/src/main/java/com/musicfusion/app/ui/MilestoneProgress.kt');
ok(mp.includes('TOTAL_DONE = 46') && mp.includes('46/175=26.3%'), 'about 46/175 unchanged');
ok(mp.includes(', 36, 107)') && mp.includes('36/107=33.6%'), 'about 36/107 unchanged');

const store = r('android/app/src/main/java/com/musicfusion/app/settings/DiscoverSourceSettingsStore.kt');
const discover = r('android/app/src/main/java/com/musicfusion/app/ui/DiscoverScreen.kt');
const mine = r('android/app/src/main/java/com/musicfusion/app/ui/MineScreen.kt');
const appnav = r('android/app/src/main/java/com/musicfusion/app/ui/AppNav.kt');

// 展现方式枚举：两行两列默认/横滑，未设置默认两行两列
ok(store.includes('enum class ChartDisplayMode') &&
  store.includes('GRID_2X2("两行两列")') &&
  store.includes('HORIZONTAL_SCROLL("横滑")') &&
  store.includes('val chartDisplayMode: ChartDisplayMode =\n        ChartDisplayMode.GRID_2X2'),
  'chart display mode default grid');
// 落盘/读回/首点增量合并三处齐
ok(store.includes('KEY_CHART_DISPLAY_MODE') &&
  store.includes('"discover.chart_display_mode"') &&
  store.includes('chartDisplayMode = pick(pending.chartDisplayMode,') &&
  store.includes('safe.chartDisplayMode.name'),
  'chart display persist/load/merge');
// 设置页选项与卡内排列并存不冲突
ok(mine.includes('"榜单展现方式"') &&
  mine.includes('ChartDisplayMode.entries') &&
  mine.includes('chartDisplayMode =\n                                                        mode') &&
  mine.includes('"榜单排列方式"') &&
  mine.includes('ChartLayoutMode.entries'),
  'settings display+layout chips');
// AppNav 接线
ok(appnav.includes('chartDisplayMode =\n                        discoverSourceSettings\n                            .chartDisplayMode'),
  'appnav wiring');
// 两行两列只露窗口（默认4/单平台6）、横滑全池、展开全部
ok(discover.includes('val chartGridMode = chartDisplayMode ==') &&
  discover.includes('DiscoverBatchLogic.windowBatchCommon(') &&
  discover.includes('DiscoverBatchLogic.fullPoolBatchCommon(') &&
  discover.includes('if (chartsExpanded)'),
  'grid window vs scroll full pool');
// 网格渲染：两列 chunked、等高 IntrinsicSize、占位补齐
ok(discover.includes('"discover-charts-grid|"') &&
  discover.includes('gridCells.chunked(2)') &&
  discover.includes('IntrinsicSize.Max') &&
  discover.includes('.fillMaxHeight()'),
  'grid render 2col equal height');
// 横滑渲染保留 + 更多/查看全部保留
ok(discover.includes('"discover-charts-row|"') &&
  discover.includes('更多在线音乐平台榜单') &&
  discover.includes('查看全部榜单'),
  'scroll + more/all retained');
// 上下垂直（fix278 口径）：有图只留图片不叠榜名，
// 无图榜名居中长名缩字号，印戳居中对齐
const vStart = discover.indexOf('fix278 上下垂直');
const vEnd = discover.indexOf('} else Row(', vStart);
const vBlock = discover.slice(vStart, vEnd);
ok(vStart > 0 && vBlock.includes('contentAlignment = Alignment.Center') &&
  vBlock.includes('fix278 只留封面图片，不叠榜名') &&
  vBlock.includes('card.chartTitle.length > 8') &&
  vBlock.includes('TextAlign.Center') &&
  vBlock.includes('Alignment.CenterHorizontally') &&
  vBlock.includes('SourceStampCard(card.pluginName)') &&
  !vBlock.includes('take(2)') &&
  !vBlock.includes('Color.Black'),
  'vertical cover image only, stamp centered');
// 水平并排冻结：印戳去后缀固定槽位仍在
ok(discover.includes('chartShortLabel(') &&
  discover.includes('Modifier.width(64.dp)'),
  'horizontal layout frozen');
// fix276 改名：横幅位置/图片位置/封面样式，横幅卡片不变，旧名留搜索别名
ok(mine.includes('"横幅位置"') && !mine.includes('"专题横幅位置"') &&
  mine.includes('Triple("图片位置"') &&
  mine.includes('Triple("封面样式"') &&
  mine.includes('"封面样式" -> cur.copy(') &&
  mine.includes('"横幅卡片"') &&
  mine.includes('横幅卡片 横幅位置 图片位置 封面样式 专题横幅位置 横幅图片位置 横幅封面'),
  'banner labels renamed, aliases kept');
console.log(`fix276-verify ${n} checks ok`);
