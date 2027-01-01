import fs from 'node:fs';
const r = p => fs.readFileSync(p, 'utf8');
let n = 0;
const ok = (c, m) => { n++; if (!c) { console.error('FAIL', m); process.exit(1); } };
const b = r('android/app/build.gradle.kts');
const s = r('server/src/version.ts');
ok(b.includes('?: "0.5.91"') && b.includes('?: 591000'), 'version 0.5.91');
ok(s.includes('"0.5.91"') && s.includes('"fix271"'), 'server fix270');
const mp = r('android/app/src/main/java/com/musicfusion/app/ui/MilestoneProgress.kt');
ok(mp.includes('TOTAL_DONE = 46') && mp.includes('46/175=26.3%'), 'about 46/175 unchanged');
ok(mp.includes(', 36, 107)') && mp.includes('36/107=33.6%'), 'about 36/107 unchanged');

const plug = f => r('android/app/src/main/java/com/musicfusion/app/plugin/' + f);
const synth = plug('MvRecommendSynthesis.kt');
const adapters = plug('Adapters.kt');
const engine = plug('PluginEngine.kt');
const store = plug('PluginStore.kt');
const mvVm = r('android/app/src/main/java/com/musicfusion/app/ui/viewmodel/MvChannelViewModel.kt');
const discoverVm = r('android/app/src/main/java/com/musicfusion/app/ui/viewmodel/DiscoverViewModel.kt');
const mvScreen = r('android/app/src/main/java/com/musicfusion/app/ui/MvChannelScreen.kt');

// 1 共用一份合成实现：发现页 deep=false 旧口径、MV页 deep=true
ok(synth.includes('suspend fun synthesizeMvCandidates(') &&
  synth.includes('deep: Boolean'),
  'shared synthesis one implementation');
ok(discoverVm.includes('synthesizeMvCandidates(\n                            plugin, deep = false)') ||
  discoverVm.includes('plugin, deep = false'),
  'discover uses legacy scope');
ok(mvVm.includes('plugin, deep = true'),
  'mv page uses deep synthesis');
ok(!discoverVm.includes('.put("id", t.mvId)'),
  'discover old rawJson拼字段 removed');

// 2 合成保留原始对象全字段（聚合源标识不丢）
ok(synth.includes('JSONObject(rawJson)') &&
  synth.includes('raw.put("id", mvId)') &&
  synth.includes('withPlatform(raw, pluginName)'),
  'synthesis preserves raw fields');
ok(adapters.includes('Object.assign({}, item, {') &&
  adapters.includes('__fromMvId: true'),
  'mvSearch synthetic candidate preserves item fields');

// 3 深扫：多榜/多页/热门词整批扫 + getMusicInfo 补 mvId
ok(synth.includes('charts.take(3)') &&
  synth.includes('plugin.chartTracks(chart, 2)') &&
  synth.includes('"热门歌曲", "抖音热歌"') &&
  synth.includes('plugin.musicInfo(head)'),
  'deep scan multi-chart page hotword musicInfo');
ok(engine.includes('suspend fun musicInfo(track: PluginTrack): PluginTrack? = null'),
  'musicInfo interface default null');
ok(adapters.includes('override suspend fun musicInfo(') &&
  adapters.includes('p.getMusicInfo || p.getMusicDetail') &&
  adapters.includes('Object.assign({}, ${track.rawJson})') &&
  adapters.includes('v !== null && v !== undefined'),
  'musicInfo adapter merges original fields');

// 4 失败分开明示不静默：阶段归因 + B站风控/咪咕上游标注
ok(synth.includes('榜单/搜索均未返回') &&
  synth.includes('均无 MV 标识') &&
  synth.includes('平台风控（412）需登录态，未硬修') &&
  synth.includes('插件搜索上游失败已知，排后'),
  'synthesis stage notes explicit');
ok(mvVm.includes('recommendedNotes') &&
  mvScreen.includes('state.recommendedNotes'),
  'mv page shows per-platform notes');

// 5 只有 mvUrl 别名的插件也进 MV 通道
ok(store.includes('it.manifest.hasMvUrl ||'),
  'mvPlugins includes hasMvUrl-only plugins');

// 冻结面抽查：音悦台 search 本体 MV、推荐别名链、合成卡合并不变
ok(adapters.includes('isMvMusicPlatform(manifest.name)') &&
  adapters.includes('p.getMvList('),
  'yinyuetai + getMvList paths kept');
ok(mvScreen.includes('mergeRecommended') &&
  mvVm.includes('plugin.recommendedMvs()'),
  'merged card + recommended first kept');
console.log(`fix270-verify: ${n} checks ok`);
