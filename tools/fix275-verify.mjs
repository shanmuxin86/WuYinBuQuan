import fs from 'node:fs';
const r = p => fs.readFileSync(p, 'utf8');
let n = 0;
const ok = (c, m) => { n++; if (!c) { console.error('FAIL', m); process.exit(1); } };
const b = r('android/app/build.gradle.kts');
const s = r('server/src/version.ts');
ok(b.includes('?: "0.5.99"') && b.includes('?: 599000'), 'version 0.5.99');
ok(s.includes('"0.5.99"') && s.includes('"fix279"'), 'server fix275');
const mp = r('android/app/src/main/java/com/musicfusion/app/ui/MilestoneProgress.kt');
ok(mp.includes('TOTAL_DONE = 46') && mp.includes('46/175=26.3%'), 'about 46/175 unchanged');
ok(mp.includes(', 36, 107)') && mp.includes('36/107=33.6%'), 'about 36/107 unchanged');

const ui = f => r('android/app/src/main/java/com/musicfusion/app/ui/' + f);
const shared = ui('LyricCalibrationStepInput.kt');
const player = ui('PlayerScreen.kt');
const mv = ui('MvDetailScreen.kt');

// fix275 共用步进秒数输入组件：80dp、步进秒数标签、
// 自定义合法值回写步进毫秒、中间态文本保留
ok(shared.includes('fun LyricCalibrationStepInput(') &&
  shared.includes('label = { Text("步进秒数"') &&
  shared.includes('Modifier.width(80.dp)') &&
  shared.includes('it in 0.1..maxStepSec') &&
  shared.includes('onStepMsChange('),
  'shared step input component');
// 三处校准面板枚举都有输入框：听歌/歌词全屏原
// LyricOffsetPanel 内置输入冻结不动（0.1–30s），
// MV详情面板补同款（上限60s）
ok(player.includes('label = { Text("步进秒数"') &&
  player.includes('it in 0.1..30.0') &&
  !player.includes('LyricCalibrationStepInput('),
  'listening/fullscreen panel frozen with step input');
ok(mv.includes('LyricCalibrationStepInput(') &&
  mv.includes('maxStepSec = 60.0') &&
  mv.includes('onStepMsChange = { stepMs = it }'),
  'mv panel step input 60s');
// MV 三档与自定义互斥：点三档同步回写文本，
// 选中态以 stepMs 相等判定；上/下按当前步进调整
ok(mv.includes('stepText = lyricStepTextOf(ms)') &&
  mv.includes('val selected = stepMs == ms') &&
  mv.includes('onAdjust(-stepMs)') &&
  mv.includes('onAdjust(stepMs)'),
  'mv chips/custom mutually exclusive, adjust by step');
// MV 面板宽与听歌缩窄后一致 132dp 不撑宽，
// 去保存提示文字（听歌本就没有），√/×保留
ok(mv.includes('Modifier.width(132.dp)') &&
  !mv.includes('"按这支 MV 保存') &&
  !player.includes('"按这首歌保存"') &&
  mv.includes('description = "保存生效"') &&
  mv.includes('description = "关闭歌词校准面板"'),
  'mv panel 132dp, save caption removed, check/cross kept');
ok(player.includes('Modifier.width(132.dp)'),
  'listening panel 132dp unchanged');
console.log(`fix275-verify: ${n} checks ok`);
