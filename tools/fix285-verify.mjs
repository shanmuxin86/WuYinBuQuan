import fs from 'node:fs';
const r = p => fs.readFileSync(p, 'utf8');
let n = 0;
const ok = (c, m) => { n++; if (!c) { console.error('FAIL', m); process.exit(1); } };
const b = r('android/app/build.gradle.kts');
const s = r('server/src/version.ts');
ok(b.includes('?: "0.6.13"') && b.includes('?: 613000'), 'version 0.6.6');
ok(s.includes('"0.6.13"') && s.includes('"fix293"'), 'server fix286');
const f = r('android/app/src/main/java/com/musicfusion/app/plugin/MvVirtualPerformanceFilter.kt');
ok(f.includes('虚拟演奏') && f.includes('piano roll') &&
  f.includes('synthesia') && f.includes('扒谱演示'),
  'strong marks');
ok(f.includes('officialMarks') && f.includes('官方mv') &&
  f.includes('live'), 'official live exemption');
ok(f.includes('演奏底部页（v0.8）') && f.includes('勿删'),
  'perform page reserve note');
const player = r('android/app/src/main/java/com/musicfusion/app/ui/viewmodel/PlayerViewModel.kt');
ok((player.match(/filterRelatedMvCandidates/g) || []).length >= 2,
  'related fallback more filtered');
const synth = r('android/app/src/main/java/com/musicfusion/app/plugin/MvRecommendSynthesis.kt');
ok(synth.includes('filterMvCandidates'), 'synthesis filtered');
const test = r('android/app/src/test/java/com/musicfusion/app/plugin/MvVirtualPerformanceFilterTest.kt');
ok(test.includes('officialAndLiveNotKilled') &&
  test.includes('雨爱'), 'unit tests');
ok(f.includes('filterRelatedMvCandidates') && f.includes('同歌手'), 'related strong filter');
console.log(`fix286-verify ${n} checks ok`);
