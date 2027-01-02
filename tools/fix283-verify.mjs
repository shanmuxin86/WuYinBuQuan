import fs from 'node:fs';
const r = p => fs.readFileSync(p, 'utf8');
let n = 0;
const ok = (c, m) => { n++; if (!c) { console.error('FAIL', m); process.exit(1); } };
const b = r('android/app/build.gradle.kts');
const s = r('server/src/version.ts');
ok(b.includes('?: "0.6.13"') && b.includes('?: 613000'), 'version 0.6.3');
ok(s.includes('"0.6.13"') && s.includes('"fix293"'), 'server fix283');
const logic = r('android/app/src/main/java/com/musicfusion/app/player/ArtistMatchLogic.kt');
ok(logic.includes('fun identityMismatch') &&
  logic.includes('翻唱版?'), 'identity mismatch + cover mark');
const queue = r('android/app/src/main/java/com/musicfusion/app/player/PlaybackQueue.kt');
ok(queue.includes('identityMismatch(') &&
  queue.includes('疑似错配'), 'main source identity guard');
const adapters = r('android/app/src/main/java/com/musicfusion/app/plugin/Adapters.kt');
ok(adapters.includes('"durationMs"') && adapters.includes('"dt"'),
  'duration aliases parsed');
const discover = r('android/app/src/main/java/com/musicfusion/app/ui/viewmodel/DiscoverViewModel.kt');
ok(discover.includes('trackArtists = track.artists'),
  'main badge carries artists');
const player = r('android/app/src/main/java/com/musicfusion/app/ui/viewmodel/PlayerViewModel.kt');
ok(!player.includes('8_000L))') &&
  player.includes('ArtistMatchLogic\n                            .strictMatch') ||
  player.includes('.strictMatch('), 'mv to music strict match');
const test = r('android/app/src/test/java/com/musicfusion/app/player/ArtistMatchLogicTest.kt');
ok(test.includes('郑润泽') && test.includes('邓紫棋'),
  'yushi mismatch unit test');
console.log(`fix283-verify ${n} checks ok`);
