import fs from 'node:fs';
const r = p => fs.readFileSync(p, 'utf8');
let n = 0;
const ok = (c, m) => { n++; if (!c) { console.error('FAIL', m); process.exit(1); } };
const b = r('android/app/build.gradle.kts');
const s = r('server/src/version.ts');
ok(b.includes('?: "0.6.10"') && b.includes('?: 610000'), 'version 0.6.3');
ok(s.includes('"0.6.10"') && s.includes('"fix290"'), 'server fix278');
const mp = r('android/app/src/main/java/com/musicfusion/app/ui/MilestoneProgress.kt');
ok(mp.includes('TOTAL_DONE = 46') && mp.includes('46/175=26.3%'), 'about 46/175 unchanged');
ok(mp.includes(', 36, 107)') && mp.includes('36/107=33.6%'), 'about 36/107 unchanged');
const store = r('android/app/src/main/java/com/musicfusion/app/settings/DiscoverSourceSettingsStore.kt');
const discover = r('android/app/src/main/java/com/musicfusion/app/ui/DiscoverScreen.kt');
const mine = r('android/app/src/main/java/com/musicfusion/app/ui/MineScreen.kt');
const appnav = r('android/app/src/main/java/com/musicfusion/app/ui/AppNav.kt');
// 1 默认水平并排方形封面+印戳左右并排，垂直可选保留
ok(store.includes('val chartLayoutMode: ChartLayoutMode =\n        ChartLayoutMode.HORIZONTAL') &&
  store.includes('HORIZONTAL("水平并排")') &&
  store.includes('VERTICAL("上下垂直")') &&
  store.includes('?: ChartLayoutMode.HORIZONTAL'),
  'default horizontal, vertical optional');
ok(mine.includes('默认水平并排：方形封面块和印戳') &&
  mine.includes('上下垂直为长形') &&
  mine.includes('ChartLayoutMode.entries'),
  'settings default wording');
// 2 垂直卡有图不叠榜名、无图居中、印戳居中对齐
const vStart = discover.indexOf('fix278 上下垂直');
const vEnd = discover.indexOf('} else Row(', vStart);
const vBlock = discover.slice(vStart, vEnd);
ok(vStart > 0 && vBlock.includes('只留封面图片，不叠榜名') &&
  !vBlock.includes('Color.Black') &&
  vBlock.includes('Alignment.CenterHorizontally') &&
  vBlock.includes('card.chartTitle.length > 8') &&
  vBlock.includes('SourceStampCard(card.pluginName)'),
  'vertical no overlay title, stamp centered');
// 水平冻结：印戳去后缀固定槽位
ok(discover.includes('chartShortLabel(') &&
  discover.includes('Modifier.width(64.dp)'),
  'horizontal frozen');
// 3 更多行开关全链路（fix280 两模式都可开关、默认开）
ok(store.includes('val chartScrollShowMore: Boolean = true') &&
  store.includes('"discover.chart_scroll_show_more"') &&
  store.includes('chartScrollShowMore = pick(pending.chartScrollShowMore,') &&
  store.includes('safe.chartScrollShowMore.toString()') &&
  store.includes('dao.get(KEY_CHART_SCROLL_SHOW_MORE) != "false"'),
  'show-more persist/load/merge default on');
ok(mine.includes('显示「更多」行') &&
  mine.includes('chartScrollShowMore =\n                                                enabled'),
  'settings switch');
ok(appnav.includes('chartScrollShowMore =\n                        discoverSourceSettings\n                            .chartScrollShowMore'),
  'appnav wiring');
// 4 更多行门控：fix280 两模式开关开才显；查看全部保留
ok(discover.includes('chartScrollShowMore &&') && !discover.includes('(chartGridMode || chartScrollShowMore)') &&
  discover.includes('更多在线音乐平台榜单') &&
  discover.includes('查看全部榜单'),
  'more row gated in both modes');
console.log(`fix278-verify ${n} checks ok`);
