import fs from 'node:fs';
const r = p => fs.readFileSync(p, 'utf8');
let n = 0;
const ok = (c, m) => { n++; if (!c) { console.error('FAIL', m); process.exit(1); } };
const b = r('android/app/build.gradle.kts');
const s = r('server/src/version.ts');
ok(b.includes('?: "0.6.11"') && b.includes('?: 611000'), 'version 0.6.3');
ok(s.includes('"0.6.11"') && s.includes('"fix291"'), 'server fix281');
const mine = r('android/app/src/main/java/com/musicfusion/app/ui/MineScreen.kt');
const loginAt = mine.indexOf('"账号登录信息"');
const formAt = mine.indexOf('NasLoginForm(', loginAt);
const dividerAt = mine.indexOf('HorizontalDivider(color = tokens.outline)', formAt);
const resultAt = mine.indexOf('"数据同步结果"');
ok(loginAt > 0 && formAt > loginAt && dividerAt > formAt && resultAt > dividerAt,
  'login info first, divider, sync result after');
ok(mine.includes('initialUrl = state.serverUrl') &&
  mine.includes('initialUsername = state.serverUsername') &&
  mine.includes('PasswordVisualTransformation'),
  'prefill kept, password masked');
ok(!mine.includes('当前账号：') &&
  !mine.includes('服务器地址：${state.serverUrl}') &&
  !mine.includes('服务器地址：${cfg.baseUrl}'),
  'no duplicate address/username in result');
ok(mine.includes('服务器鉴权模式') && mine.includes('上次同步时间：') &&
  mine.includes('"NAS曲库"') && mine.includes('待确认匹配') &&
  mine.includes('立即同步全部') && mine.includes('断开连接'),
  'sync result contents kept');
ok(mine.includes('未连接：已配置但当前连不上') &&
  mine.includes('未连接：还没配置 NAS 服务器'),
  'unconnected result explicit');
console.log(`fix281-verify ${n} checks ok`);
