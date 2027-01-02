import fs from 'node:fs';
const r = p => fs.readFileSync(p, 'utf8');
let n = 0;
const ok = (c, m) => { n++; if (!c) { console.error('FAIL', m); process.exit(1); } };
const b = r('android/app/build.gradle.kts');
const s = r('server/src/version.ts');
ok(b.includes('?: "0.5.96"') && b.includes('?: 596000'), 'version 0.5.96');
ok(s.includes('"0.5.96"') && s.includes('"fix276"'), 'server fix273');
const mp = r('android/app/src/main/java/com/musicfusion/app/ui/MilestoneProgress.kt');
ok(mp.includes('TOTAL_DONE = 46') && mp.includes('46/175=26.3%'), 'about 46/175 unchanged');
ok(mp.includes(', 36, 107)') && mp.includes('36/107=33.6%'), 'about 36/107 unchanged');

const ui = f => r('android/app/src/main/java/com/musicfusion/app/ui/' + f);
const disc = ui('DiscoverScreen.kt');
const dvm = ui('viewmodel/DiscoverViewModel.kt');
const pvm = ui('viewmodel/PlayerViewModel.kt');
const nav = ui('AppNav.kt');
const ad = r('android/app/src/main/java/com/musicfusion/app/plugin/Adapters.kt');
const pe = r('android/app/src/main/java/com/musicfusion/app/plugin/PluginEngine.kt');
const mv = r('android/app/src/main/java/com/musicfusion/app/player/MvPlayer.kt');
const ac = r('android/app/src/main/java/com/musicfusion/app/AppContainer.kt');

// 1 横滑放开全池 + 榜单横滑
ok(disc.includes('fun <T> fullPoolBatchCommon(') &&
  disc.includes('val front = windowBatchCommon(') &&
  (disc.match(/fullPoolBatchCommon\(/g) || []).length >= 4,
  'full pool batch keeps front window + rest');
ok(disc.includes('fix273 榜单横滑全池') &&
  disc.includes('"discover-charts-row|"') &&
  !disc.includes('rotatedCharts.take(6)') &&
  !disc.includes('visibleChartIndexed.chunked('),
  'charts horizontal full pool no take6/grid');
ok(disc.includes('更多在线音乐平台榜单') &&
  disc.includes('查看全部榜单'),
  'more/all charts entries kept');

// 2 发现 MV 深扫
ok(dvm.includes('val mvDeepGate = Semaphore(2)') &&
  dvm.includes('synthesisOnly =') &&
  dvm.includes('deep = true') &&
  dvm.includes('plugin.manifest.hasMvUrl') &&
  !dvm.includes('plugin.manifest.name in\n                                                    mvTier1'),
  'discover mv deep synthesis all hasMvUrl low gate');
ok(dvm.includes('if (deep) 90_000 else 25_000') &&
  dvm.includes('synthesizeMvCandidates(\n                            plugin, deep = deep)'),
  'deep timeout 90s shared synthesis');
ok(dvm.includes('fix273-mv-deep-v3') &&
  dvm.includes('.put("v", 3)') &&
  dvm.includes('root.optInt("v") != 3') &&
  dvm.includes('var mvsDeep = false') &&
  dvm.includes('cache.mvsDeep = deep'),
  'cache signature v3 + deep flag writeback');

// 3 直链升 https + 缓存键
ok(ad.includes('internal fun normalizeStreamUrl(') &&
  ad.includes('val url = normalizeStreamUrl(rawUrl)') &&
  ad.includes('val playUrl = normalizeStreamUrl(url)') &&
  ad.includes('normalizeStreamUrl(it)'),
  'mv/accompaniment/vocal https normalize');
ok(ad.includes('val cacheKey = manifest.id + "|"'),
  'mvUrl cache key includes plugin id');
ok(mv.includes('setAllowCrossProtocolRedirects(true)'),
  'cross protocol redirects');

// 4 换源兜底 + 错误码
ok(nav.includes('fix273 取链空试同卡下一来源') &&
  nav.includes('sameSongGroup = sameSongGroup') &&
  nav.includes('failReasons.joinToString'),
  'appnav resolve failover same card');
ok(pvm.includes('nextSameSongSourceIndex') &&
  pvm.includes('sourceFailover = true') &&
  pvm.includes('自动换 $nextPlugin 来源') &&
  pvm.includes('MV 全部来源播放失败') &&
  pvm.includes('mvQueueSameSongGroup'),
  'player error rotation + group ended stop');
ok(mv.includes('error.errorCodeName') &&
  mv.includes('InvalidResponseCodeException') &&
  mv.includes('uri.host'),
  'error code + http status + host only');

// 5 画质检测
ok(pe.includes('val qualities: List<String> = emptyList(),\n    val qualityLabels') &&
  pe.includes('val width: Int? = null'),
  'MvUrlResult quality fields');
ok(ad.includes('fix273 画质检测') &&
  ad.includes('o.optStringOrNull("definition")') &&
  ad.includes('qualities: cand.qualities'),
  'quality parse aliases + qualities table');
ok(mv.includes('onVideoSizeChanged') &&
  pvm.includes('fun onMvVideoSize(') &&
  ac.includes('onVideoSize = { w, h ->'),
  'video size quality fallback wired');
ok(nav.includes('result.height?.let { "${it}p" }') &&
  pvm.includes('result.height?.let { "${it}p" }'),
  'seed current quality from height');

ok(mv.includes('DefaultDataSource.Factory(context, httpFactory)'),
  'local file mv datasource wrapped');
ok(nav.includes('sameSongGroup: Boolean = false') &&
  ui('MvChannelScreen.kt').includes('source, merged.sources, true'),
  'same song group explicit from merged card');
console.log(`fix273-verify ${n} checks ok`);
