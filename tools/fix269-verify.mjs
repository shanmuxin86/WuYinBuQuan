import fs from 'node:fs';
const r = p => fs.readFileSync(p, 'utf8');
let n = 0;
const ok = (c, m) => { n++; if (!c) { console.error('FAIL', m); process.exit(1); } };
const ui = f => r('android/app/src/main/java/com/musicfusion/app/ui/' + f);
const b = r('android/app/build.gradle.kts');
const s = r('server/src/version.ts');
ok(b.includes('?: "0.5.90"') && b.includes('?: 590000'), 'version 0.5.89');
ok(s.includes('"0.5.90"') && s.includes('"fix270"'), 'server fix269');
const mp = ui('MilestoneProgress.kt');
ok(mp.includes('TOTAL_DONE = 46') && mp.includes('46/175=26.3%'), 'about 46/175 unchanged');
ok(mp.includes(', 36, 107)') && mp.includes('36/107=33.6%'), 'about 36/107 unchanged');

const ds = ui('DiscoverScreen.kt');
const mv = ui('MvChannelScreen.kt');

// 1 继续听四卡图标：矢量同盒同高同左距，以爱心为参照
ok(ds.includes('enum class ContinueIcon') &&
  ds.includes('ContinueIcon.CLOCK') &&
  ds.includes('ContinueIcon.HEART') &&
  ds.includes('ContinueIcon.LIST') &&
  ds.includes('ContinueIcon.NOTE'),
  'continue four cards vector icons');
ok(ds.includes('fun ContinueIconCanvas') &&
  ds.includes('size.height / 18.4f') &&
  ds.includes('width = sizeDp * 1.12f, height = sizeDp') &&
  ds.includes('sizeDp = tokens.itemTitleSize.value.dp'),
  'continue icons same box height left edge');
ok(!ds.includes('iconScale') &&
  !ds.includes('icon = "◷"') &&
  !ds.includes('icon = "♪"'),
  'glyph icon scaling removed');

// 2 MV 四页签：默认 MV推荐、各自滚动状态、TabRow 同曲库样式
ok(mv.includes('val TABS = listOf(') &&
  mv.includes('"MV推荐", "MV榜单", "本地MV库", "NAS曲库"') &&
  mv.includes('var mvTab by remember { mutableStateOf(0) }'),
  'mv four tabs default recommend');
ok(mv.includes('val recommendListState = rememberLazyListState()') &&
  mv.includes('val chartListState = rememberLazyListState()') &&
  mv.includes('val localListState = rememberLazyListState()') &&
  mv.includes('val nasListState = rememberLazyListState()') &&
  mv.includes('state = recommendListState') &&
  mv.includes('state = chartListState') &&
  mv.includes('state = localListState') &&
  mv.includes('state = nasListState'),
  'mv tabs keep own scroll state');
ok(mv.includes('TabRow(') &&
  mv.includes('containerColor = tokens.songCardBackground') &&
  mv.includes('MvChannelLogic.TABS.forEachIndexed'),
  'mv tab row reuses library tab style');

// 3 标题后副信息下一行两行显示
ok(mv.includes('subtitle: String? = null') &&
  mv.includes('"在线候选 · 本机与 NAS 曲库"') &&
  !mv.includes('subtitle = "在线候选'),
  'mv header subtitle on own line');
ok(mv.includes('subtitle = "${mergedAll.size} 支 · "') &&
  mv.includes('subtitle = "播放量降序 · "') &&
  mv.includes('subtitle = "「${state.searchedKeyword}」"'),
  'mv section subtitles second line');

// 4 NAS曲库页签接真数据 + 空态明示；本地/榜单空态
ok(mv.includes('"NAS曲库"') &&
  mv.includes('visibleNasMvs') &&
  mv.includes('NasMvCard(') &&
  mv.includes('NAS服务器未连接') &&
  mv.includes('NAS 暂无 MV'),
  'nas tab real data + empty states');
ok(mv.includes('本地MV库暂无 MV') &&
  mv.includes('暂无榜单数据') &&
  mv.includes('暂无 MV推荐'),
  'local chart recommend empty states explicit');

// 冻结面抽查：合成卡/分类/取链队列口径不变
ok(mv.includes('mergeRecommended') &&
  mv.includes('MvChannelLogic.CATEGORIES') &&
  mv.includes('onPlayCandidate(\n                                    source, merged.sources)'),
  'frozen merged card category queue kept');
// 5 MV全屏沉浸隐藏系统栏（底部白色手势条），退出恢复
const th = ui('MvTheatreScreen.kt');
ok(th.includes('hide(WindowInsetsCompat.Type.systemBars())') &&
  th.includes('BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE') &&
  th.includes('show(WindowInsetsCompat.Type.systemBars())'),
  'mv theatre hides system bars restores on exit');
// 6 校准图标移总设置独立界面,校准面板只留偏移+√×
const mvDetail = ui('MvDetailScreen.kt');
const player = ui('PlayerScreen.kt');
const editor = ui('PlayerAppearanceEditor.kt');
ok(!mvDetail.includes('LyricCalibrationIconPicker') &&
  player.includes('歌词校准图标') &&
  editor.includes('sectionCalibrationIcon') &&
  editor.includes('LyricCalibrationIconPicker'),
  'calibration icon in total settings ordered');
ok(mvDetail.includes('ic_lyric_save') &&
  player.includes('ic_lyric_save'),
  'calibration panels save check both sides');
console.log(`fix269-verify: ${n} checks ok`);
