import fs from 'node:fs';
const r = p => fs.readFileSync(p, 'utf8');
let n = 0;
const ok = (c, m) => { n++; if (!c) { console.error('FAIL', m); process.exit(1); } };
const b = r('android/app/build.gradle.kts');
const s = r('server/src/version.ts');
ok(b.includes('?: "0.6.10"') && b.includes('?: 610000'), 'version 0.6.3');
ok(s.includes('"0.6.10"') && s.includes('"fix290"'), 'server fix283');
const pip = r('android/app/src/main/java/com/musicfusion/app/ui/PictureInPicture.kt');
ok((pip.match(/RemoteAction\(/g) || []).length === 1 &&
  pip.includes('setActions(listOf(restoreAction))'),
  'single restore RemoteAction');
ok(pip.includes('PendingIntent.getBroadcast') &&
  pip.includes('ACTION_PIP_RESTORE') &&
  !pip.includes('getActivity'),
  'restore via broadcast pending intent');
const mv = r('android/app/src/main/java/com/musicfusion/app/ui/MvDetailScreen.kt');
const pipBlock = mv.slice(mv.indexOf('if (MvPipState.inPip)'),
  mv.indexOf('return', mv.indexOf('if (MvPipState.inPip)')));
ok(pipBlock.includes('MvVideoSurface') &&
  !pipBlock.includes('ic_pip_restore') &&
  !pipBlock.includes('ControlIconTipButton'),
  'pip window video only, no drawn restore button');
const main = r('android/app/src/main/java/com/musicfusion/app/MainActivity.kt');
ok(main.includes('ACTION_PIP_RESTORE') &&
  main.includes('FLAG_ACTIVITY_REORDER_TO_FRONT') &&
  main.includes('RECEIVER_NOT_EXPORTED') &&
  main.includes('unregisterReceiver'),
  'main activity receives restore and fronts task');
const icon = r('android/app/src/main/res/drawable/ic_pip_restore.xml');
ok(!icon.includes('M9,4H4v5'), 'restore icon not fullscreen corners');
console.log(`fix283-verify ${n} checks ok`);
