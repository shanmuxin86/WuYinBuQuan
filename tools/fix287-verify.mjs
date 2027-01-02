import fs from 'node:fs';
const r = p => fs.readFileSync(p, 'utf8');
let n = 0;
const ok = (c, m) => { n++; if (!c) { console.error('FAIL', m); process.exit(1); } };
const b = r('android/app/build.gradle.kts');
const s = r('server/src/version.ts');
ok(b.includes('?: "0.6.10"') && b.includes('?: 610000'), 'version 0.6.10');
ok(s.includes('"0.6.10"') && s.includes('"fix290"'), 'server fix288');
const ex = r('android/app/src/main/java/com/musicfusion/app/plugin/MvTitleSongExtractor.kt');
ok(ex.includes('programMarks') && ex.includes('舞台首秀') &&
  ex.includes('与歌手相邻'), 'extractor logic');
const player = r('android/app/src/main/java/com/musicfusion/app/ui/viewmodel/PlayerViewModel.kt');
ok(player.includes('MvTitleSongExtractor.extract(title, artist)'),
  'related fallback uses extractor');
const test = r('android/app/src/test/java/com/musicfusion/app/plugin/MvTitleSongExtractorTest.kt');
ok(test.includes('extractVarietyLongTitle') &&
  test.includes('旁观者') && test.includes('plainTitleUnchanged'),
  'unit tests');
console.log(`fix288-verify ${n} checks ok`);
