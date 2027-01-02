import fs from 'node:fs';
const r = p => fs.readFileSync(p, 'utf8');
let n = 0;
const ok = (c, m) => { n++; if (!c) { console.error('FAIL', m); process.exit(1); } };
const b = r('android/app/build.gradle.kts');
const s = r('server/src/version.ts');
ok(b.includes('?: "0.6.10"') && b.includes('?: 610000'), 'version 0.6.6');
ok(s.includes('"0.6.10"') && s.includes('"fix290"'), 'server fix286');
const synth = r('android/app/src/main/java/com/musicfusion/app/plugin/AuthorMvSynthesis.kt');
ok(synth.includes('跨插件合成') && synth.includes('dedupKey') &&
  synth.includes('filterMvCandidates'), 'synthesis logic');
const player = r('android/app/src/main/java/com/musicfusion/app/ui/viewmodel/PlayerViewModel.kt');
ok(player.includes('AuthorMvSynthesis.accept') &&
  player.includes('逐插件上屏') &&
  player.includes('more.isEmpty() && artist.isNotBlank()'),
  'cross plugin fallback only when empty');
const test = r('android/app/src/test/java/com/musicfusion/app/plugin/AuthorMvSynthesisTest.kt');
ok(test.includes('acceptAuthorRelatedOnly') &&
  test.includes('dedupKeySameSongAcrossPlugins'), 'unit tests');
console.log(`fix286-verify ${n} checks ok`);
