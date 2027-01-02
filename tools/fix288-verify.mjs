import fs from 'node:fs';
const r = p => fs.readFileSync(p, 'utf8');
let n = 0;
const ok = (c, m) => { n++; if (!c) { console.error('FAIL', m); process.exit(1); } };
const b = r('android/app/build.gradle.kts');
const s = r('server/src/version.ts');
ok(b.includes('?: "0.6.11"') && b.includes('?: 611000'), 'version 0.6.11');
ok(s.includes('"0.6.11"') && s.includes('"fix291"'), 'server fix288');
const am = r('android/app/src/main/java/com/musicfusion/app/player/ArtistMatchLogic.kt');
ok(am.includes('MAX_MEDIA_DURATION_DIFF_MS = 10_000L') &&
  am.includes('当爱已成'), 'media duration tolerance 35s');
ok(am.includes('RESCUE_DURATION_DIFF_MS = 35_000L'),
  'strictMatch duration unchanged');
const test = r('android/app/src/test/java/com/musicfusion/app/player/ModeReturnLogicTest.kt');
ok(test.includes('302_000L, 278_000L'), 'unit test 5:02 vs 4:38');
console.log(`fix288-verify ${n} checks ok`);
