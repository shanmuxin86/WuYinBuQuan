import fs from 'node:fs';
const r = p => fs.readFileSync(p, 'utf8');
let n = 0;
const ok = (c, m) => { n++; if (!c) { console.error('FAIL', m); process.exit(1); } };
const b = r('android/app/build.gradle.kts');
const s = r('server/src/version.ts');
ok(b.includes('?: "0.6.0"') && b.includes('?: 600000'), 'version 0.6.0');
ok(s.includes('"0.6.0"') && s.includes('"fix280"'), 'server fix280');
const mp = r('android/app/src/main/java/com/musicfusion/app/ui/MilestoneProgress.kt');
ok(mp.includes('MilestoneProgress("v0.6", "MV", 2, 14)') &&
  mp.includes('fix280 升 v0.6.0 进入 MV 阶段') &&
  mp.includes('TOTAL_DONE = 46'), 'roadmap v0.6 MV current, counts unchanged');
const store = r('android/app/src/main/java/com/musicfusion/app/settings/DiscoverSourceSettingsStore.kt');
const discover = r('android/app/src/main/java/com/musicfusion/app/ui/DiscoverScreen.kt');
const mine = r('android/app/src/main/java/com/musicfusion/app/ui/MineScreen.kt');
const appnav = r('android/app/src/main/java/com/musicfusion/app/ui/AppNav.kt');
// 1 默认组合：水平并排 + 两行两列 + 更多行开
ok(store.includes('val chartLayoutMode: ChartLayoutMode =\n        ChartLayoutMode.HORIZONTAL') &&
  store.includes('val chartDisplayMode: ChartDisplayMode =\n        ChartDisplayMode.GRID_2X2') &&
  store.includes('val chartScrollShowMore: Boolean = true'),
  'default combo horizontal+grid+more on');
// 2 已自定义保留：落盘键不变，明确关过读回关、未设置默认开
ok(store.includes('"discover.chart_scroll_show_more"') &&
  store.includes('dao.get(KEY_CHART_SCROLL_SHOW_MORE) != "false"') &&
  store.includes('chartScrollShowMore = pick(pending.chartScrollShowMore,') &&
  store.includes('safe.chartScrollShowMore.toString()'),
  'customized preserved, unset default on');
// 3 两模式都可开关：门控不再网格始终显示
ok(discover.includes('val showMoreChartsButton =\n            chartScrollShowMore &&') &&
  !discover.includes('(chartGridMode || chartScrollShowMore)') &&
  discover.includes('chartScrollShowMore: Boolean = true') &&
  discover.includes('更多在线音乐平台榜单') &&
  discover.includes('查看全部榜单'),
  'more row switch both modes');
// 4 设置文案通俗、两模式都生效，搜索关键词同步
ok(mine.includes('"显示「更多」行"') &&
  mine.includes('开（默认）：两行两列和横滑') &&
  mine.includes('两种') && mine.includes('展现都不显示该行') &&
  !mine.includes('横滑时显示「更多」行') &&
  mine.includes('榜单更多行 显示更多行'),
  'settings wording both modes');
ok(appnav.includes('chartScrollShowMore =\n                        discoverSourceSettings\n                            .chartScrollShowMore'),
  'appnav wiring');
// 5 MV 邀请+分享移播放量后，标题占满整行
const mv = r('android/app/src/main/java/com/musicfusion/app/ui/MvDetailScreen.kt');
ok(mv.includes('fix280 标题占满整行') &&
  mv.includes('fix280 歌手+播放量两行高度内') &&
  mv.indexOf('InviteTogetherButton(') > mv.indexOf('val metaLine') &&
  mv.includes('R.drawable.ic_share'),
  'invite+share after playcount');
// 6 画中画：清单声明/进入/恢复/不支持明示/精简态
const manifest = r('android/app/src/main/AndroidManifest.xml');
const main = r('android/app/src/main/java/com/musicfusion/app/MainActivity.kt');
const pip = r('android/app/src/main/java/com/musicfusion/app/ui/PictureInPicture.kt');
ok(manifest.includes('android:supportsPictureInPicture="true"') &&
  manifest.includes('smallestScreenSize|screenLayout'),
  'manifest pip');
ok(pip.includes('enterPictureInPictureMode(params)') &&
  pip.includes('RemoteAction(') &&
  pip.includes('R.drawable.ic_pip_restore') &&
  pip.includes('FEATURE_PICTURE_IN_PICTURE') &&
  pip.includes('Rational(16, 9)'),
  'pip enter+restore action');
ok(main.includes('onPictureInPictureModeChanged') &&
  main.includes('MvPipState.inPip'),
  'pip state callback');
ok(mv.includes('if (MvPipState.inPip)') &&
  mv.includes('restoreFromMvPip(pipContext)') &&
  mv.includes('此设备不支持画中画') &&
  mv.includes('画中画未开启，请在系统设置允许') &&
  mv.includes('R.drawable.ic_pip_enter'),
  'pip slim ui + unsupported wording');
console.log(`fix280-verify ${n} checks ok`);
