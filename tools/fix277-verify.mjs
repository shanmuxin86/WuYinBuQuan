import fs from 'node:fs';
const r = p => fs.readFileSync(p, 'utf8');
let n = 0;
const ok = (c, m) => { n++; if (!c) { console.error('FAIL', m); process.exit(1); } };
const b = r('android/app/build.gradle.kts');
const s = r('server/src/version.ts');
ok(b.includes('?: "0.6.12"') && b.includes('?: 612000'), 'version 0.6.3');
ok(s.includes('"0.6.12"') && s.includes('"fix292"'), 'server fix277');
const mp = r('android/app/src/main/java/com/musicfusion/app/ui/MilestoneProgress.kt');
ok(mp.includes('TOTAL_DONE = 46') && mp.includes('46/175=26.3%'), 'about 46/175 unchanged');
ok(mp.includes(', 36, 107)') && mp.includes('36/107=33.6%'), 'about 36/107 unchanged');

const mv = r('android/app/src/main/java/com/musicfusion/app/ui/MvDetailScreen.kt');
const ps = r('android/app/src/main/java/com/musicfusion/app/ui/PlayerScreen.kt');

// MV 设置图标移顶栏右上角，听歌同款特效一份实现
ok(mv.includes('showCustomize = true') &&
  mv.includes('settingIconFxEnabled = settingIconFxEnabled') &&
  mv.includes('settingIconSyncCoverImage =\n                    settingIconSyncCoverImage'),
  'mv topbar customize with fx');
ok(!mv.includes('showCustomize = false'), 'mv topbar no hidden customize');
// PlayerScreen 传同一 appearance 状态源
ok(ps.includes('settingIconFxEnabled =\n                        appearance.settingIconFxEnabled') &&
  ps.includes('coverStyle = appearance.coverStyle'),
  'mv fx same appearance source');
// fix280 标题占满整行，邀请+分享移播放量后两行高内
const titleRow = mv.slice(mv.indexOf('detail.title.ifBlank'),
  mv.indexOf('detail.artistText.isNotBlank'));
ok(!titleRow.includes('InviteTogetherButton') &&
  !titleRow.includes('ic_share') &&
  titleRow.includes('maxLines = 2') &&
  titleRow.includes('Modifier.fillMaxWidth()'),
  'title full width');
// 邀请与分享等高48在播放量后；动作行原邀请位换画中画
ok(mv.includes('InviteTogetherButton(\n                    watch = true, tint = tokens.onSurface,\n                    buttonSize = 48.dp)') &&
  mv.includes('R.drawable.ic_pip_enter'),
  'invite+share after playcount, pip in action row');
ok(!mv.includes('description = "MV播放控制"'),
  'action row no old customize button');
// MV 独立设置面板同步图标特效自定义
ok(ps.includes('"开启设置图标特效"') &&
  ps.includes('appearance.settingIconFxEnabled,\n                onSettingIconFxEnabledChange') &&
  ps.includes('SettingIconFx.entries.forEach') &&
  ps.includes('"同步封面图片"'),
  'mv overlay icon fx custom');
// 两处 overlay 调用都接线
ok((ps.match(/onSettingIconFxChange = onSettingIconFxChange/g) || []).length >= 2,
  'overlay wiring both calls');
// 听歌/歌词全屏冻结：顶栏特效接线仍在
ok((ps.match(/settingIconFx = appearance\.settingIconFx/g) || []).length >= 2,
  'listening topbar fx intact');
console.log(`fix277-verify ${n} checks ok`);
