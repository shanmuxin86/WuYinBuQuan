import assert from "node:assert";
// fix266子项8 服务器重建后本地为准对齐实跑验证：
// 收藏同名折叠/空标题/墓碑同批不挡存活、下载镜像
// 记录补齐、待确认队列列表与保留处理。
import { spawn } from "node:child_process";
import { mkdtempSync, mkdirSync, rmSync } from "node:fs";
import { tmpdir } from "node:os";
import { join } from "node:path";
const root = mkdtempSync(join(tmpdir(), "fix266-sync-"));
const dataDir = join(root, "data"), musicDir = join(root, "music");
mkdirSync(dataDir, { recursive: true }); mkdirSync(musicDir, { recursive: true });
const child = spawn(process.execPath,
  [new URL("../server/src/index.ts", import.meta.url).pathname],
  { env: { ...process.env, PORT: "0", DATA_DIR: dataDir, MUSIC_DIR: musicDir },
    stdio: ["ignore", "pipe", "pipe"] });
let out = "", err = "";
child.stderr.on("data", d => err += d);
const base = await new Promise((res, rej) => {
  child.stdout.on("data", d => { out += d;
    const m = /listening on :(\d+)/.exec(out);
    if (m) res(`http://127.0.0.1:${m[1]}`); });
  child.on("exit", c => rej(new Error(`exit ${c} ${err}`)));
  setTimeout(() => rej(new Error("timeout " + err)), 15000);
});
const post = async (path, body) => {
  const r = await fetch(base + path, { method: "POST",
    headers: { "content-type": "application/json" },
    body: JSON.stringify(body) });
  return { status: r.status, body: await r.json() };
};
const get = async path => (await fetch(base + path)).json();
const env = (entity, updatedAt, extra = {}) =>
  ({ entity, version: 1, updatedAt, ...extra });
const t1 = "2026-01-01T00:00:00.000Z", t2 = "2026-01-02T00:00:00.000Z";
try {
  // 重建空服务器：两首本地收藏同名同歌手同时长（旧口径模糊折叠少1）
  // + 一首空标题收藏 + 他条墓碑折叠 + 合并墓碑未知id + 下载镜像记录
  const push = await post("/api/sync", {
    recordings: [
      env({ id: "r1", title: "同名歌", artists: ["歌手"], durationMs: 200000, createdAt: t1, updatedAt: t1 }, t1),
      env({ id: "r2", title: "同名歌", artists: ["歌手"], durationMs: 200000, createdAt: t1, updatedAt: t1 }, t1),
      env({ id: "r3", title: "", artists: [], createdAt: t1, updatedAt: t1 }, t1),
      env({ id: "r_gone", title: "", artists: [], createdAt: t2, updatedAt: t2 }, t2, { deleted: true }),
    ],
    sources: [
      env({ id: "local-list:r_gone", recordingId: "r_gone", kind: "local_file", locator: "local-list:r_gone", availability: "unknown", createdAt: t2, updatedAt: t2 }, t2, { deleted: true }),
    ],
    playlists: [], history: [],
    favorites: [
      env({ recordingId: "r1", createdAt: t1 }, t1),
      env({ recordingId: "r2", createdAt: t1 }, t1),
      env({ recordingId: "r3", createdAt: t1 }, t1),
      env({ recordingId: "r_gone", createdAt: t2 }, t2, { deleted: true }),
    ],
    downloadRecords: [
      { id: "dl_mirror", title: "镜像歌", artists: ["歌手"], status: "done", target: "nas", createdAt: t1, updatedAt: t1 },
      { id: "local_dl", title: "本机歌", artists: ["歌手"], status: "done", target: "device", createdAt: t1, updatedAt: t1 },
    ],
    downloadRecordTombstones: [],
    cursor: "0",
  });
  assert.equal(push.status, 200, JSON.stringify(push.body));
  console.log("push pending", push.body.pendingMatches,
    "queue", push.body.matchQueuePending,
    "skipped", JSON.stringify(push.body.syncSkipped),
    "merged", push.body.mergedRecordings);
  assert.equal(push.body.pendingMatches, 0);
  assert.equal(push.body.matchQueuePending, 0);
  const counts = await get("/api/sync/counts");
  console.log("counts", JSON.stringify(counts));
  assert.equal(counts.favoriteCount, 3, "收藏3首全量对齐");
  assert.equal(counts.downloadRecordCount, 2, "下载2条全量对齐");
  // 墓碑折叠同id：r1 存活收藏 + r1 墓碑同批（墓碑时刻更新）→ 存活优先
  const push2 = await post("/api/sync", {
    recordings: [], sources: [], playlists: [], history: [],
    favorites: [
      env({ recordingId: "r1", createdAt: t1 }, t1),
      env({ recordingId: "r1", createdAt: t2 }, t2, { deleted: true }),
    ],
    downloadRecords: [], cursor: "0",
  });
  assert.equal(push2.status, 200);
  const counts2 = await get("/api/sync/counts");
  assert.equal(counts2.favoriteCount, 3, "同批墓碑不挡存活收藏");
  // 修复报告逐条明细：收藏/下载 id+歌名齐全
  const report = await get("/api/sync/repair-report");
  assert.equal(report.favorites.length, 3);
  assert.equal(report.downloadRecords.length, 2);
  assert.ok(report.downloadRecords.every(r => r.hasRecord));
  assert.ok(report.favorites.some(r => r.recordingId === "r1"));
  // 合并/跳过明细：同 ISRC 双收藏精确合并计 mergedDetails，
  // 未知收藏计 skippedDetails（39 条混数拆分定位）
  const pushDiag = await post("/api/sync", {
    recordings: [
      env({ id: "r_isrc1", title: "同源歌", artists: ["歌手"], isrc: "ISRC-DUP-1", createdAt: t1, updatedAt: t1 }, t1),
      env({ id: "r_isrc2", title: "同源歌", artists: ["歌手"], isrc: "ISRC-DUP-1", createdAt: t1, updatedAt: t1 }, t1),
    ],
    sources: [], playlists: [], history: [],
    favorites: [
      env({ recordingId: "r_isrc1", createdAt: t1 }, t1),
      env({ recordingId: "r_isrc2", createdAt: t1 }, t1),
      env({ recordingId: "r_unknown", createdAt: t1 }, t1),
    ],
    downloadRecords: [], cursor: "0",
  });
  assert.equal(pushDiag.body.mergedDetails.length, 1,
    JSON.stringify(pushDiag.body.mergedDetails));
  assert.equal(pushDiag.body.mergedDetails[0].clientId, "r_isrc2");
  assert.ok(pushDiag.body.skippedDetails.some(
    d => d.kind === "favorites" && d.id === "r_unknown" &&
      d.reason === "unknown_recording"),
    JSON.stringify(pushDiag.body.skippedDetails));
  assert.equal(pushDiag.body.syncSkipped.favorites, 1);
  // 低置信入队 + 列表/保留处理
  const push3 = await post("/api/sync", {
    recordings: [
      env({ id: "r_low", title: "同名歌", artists: ["别人"], durationMs: 300000, createdAt: t1, updatedAt: t1 }, t1),
    ],
    sources: [], playlists: [], history: [], favorites: [],
    downloadRecords: [], cursor: "0",
  });
  console.log("low push queue", push3.body.matchQueuePending);
  const queue = await get("/api/sync/match-queue");
  console.log("queue items", JSON.stringify(queue.items));
  if (queue.items.length > 0) {
    const rej = await post(`/api/sync/match-queue/${queue.items[0].id}/reject`, {});
    assert.equal(rej.status, 200, JSON.stringify(rej.body));
    const queue2 = await get("/api/sync/match-queue");
    assert.equal(queue2.items.length, queue.items.length - 1);
  }
  // 复核阻断2 顺序两种：本地A未收藏+B已收藏同歌同批，
  // 无论A先B后都不模糊折叠，B收藏独立落库不丢
  const favIds = async () =>
    (await get("/api/sync/repair-report")).favorites
      .map(r => r.recordingId ?? r.id);
  for (const [tag, order] of [["一", ["a", "b"]], ["二", ["b", "a"]]]) {
    const recs = {
      a: env({ id: `ord${tag}a`, title: `顺序歌${tag}`, artists: ["歌手"], durationMs: 200000, createdAt: t1, updatedAt: t1 }, t1),
      b: env({ id: `ord${tag}b`, title: `顺序歌${tag}`, artists: ["歌手"], durationMs: 200000, createdAt: t1, updatedAt: t1 }, t1),
    };
    const pushOrd = await post("/api/sync", {
      recordings: order.map(k => recs[k]),
      sources: [], playlists: [], history: [],
      favorites: [env({ recordingId: `ord${tag}b`, createdAt: t1 }, t1)],
      downloadRecords: [], cursor: "0",
    });
    assert.equal(pushOrd.status, 200, JSON.stringify(pushOrd.body));
    assert.ok(!pushOrd.body.mergedDetails.some(
      d => d.clientId === `ord${tag}b` || d.clientId === `ord${tag}a`),
      `顺序${tag}同批不折叠 ` + JSON.stringify(pushOrd.body.mergedDetails));
    assert.ok((await favIds()).includes(`ord${tag}b`),
      `顺序${tag}已收藏B独立落库`);
  }
  // 复核阻断2 跨端 candidate 不在本批仍合并
  // （plugin-match/跨端同歌口径不破）：c1 与既有 r1 同歌
  const pushCross = await post("/api/sync", {
    recordings: [
      env({ id: "cross1", title: "同名歌", artists: ["歌手"], durationMs: 200000, createdAt: t1, updatedAt: t1 }, t1),
    ],
    sources: [], playlists: [], history: [], favorites: [],
    downloadRecords: [], cursor: "0",
  });
  assert.ok(pushCross.body.mergedDetails.some(
    d => d.clientId === "cross1"),
    "跨端同歌仍合并 " + JSON.stringify(pushCross.body.mergedDetails));
  // 复核非阻断 空标题下载记录照常落库不跳过成死循环
  const dlBefore = (await get("/api/sync/counts")).downloadRecordCount;
  const pushEmptyDl = await post("/api/sync", {
    recordings: [], sources: [], playlists: [], history: [],
    favorites: [],
    downloadRecords: [
      { id: "dl_empty_title", title: "", artists: [], status: "done", target: "nas", createdAt: t1, updatedAt: t1 },
    ],
    cursor: "0",
  });
  assert.equal(pushEmptyDl.body.syncSkipped.downloads, 0,
    JSON.stringify(pushEmptyDl.body.syncSkipped));
  assert.equal((await get("/api/sync/counts")).downloadRecordCount,
    dlBefore + 1, "空标题下载记录计数对齐");
  const reportEmpty = await get("/api/sync/repair-report");
  assert.ok(reportEmpty.downloadRecords.some(
    r => r.id === "dl_empty_title" && r.hasRecord),
    "空标题下载记录进修复报告 hasRecord");
  // 复核阻断3 墓碑新于收藏后 revive 新时刻上行一次对齐：
  // 收藏→墓碑(t2)→存活收藏旧createdAt+新updatedAt(t3)
  const t3 = "2026-01-03T00:00:00.000Z";
  await post("/api/sync", {
    recordings: [
      env({ id: "r_tomb", title: "墓碑歌", artists: ["歌手"], createdAt: t1, updatedAt: t1 }, t1),
    ],
    sources: [], playlists: [], history: [],
    favorites: [env({ recordingId: "r_tomb", createdAt: t1 }, t1)],
    downloadRecords: [], cursor: "0",
  });
  await post("/api/sync", {
    recordings: [], sources: [], playlists: [], history: [],
    favorites: [env({ recordingId: "r_tomb", createdAt: t2 }, t2, { deleted: true })],
    downloadRecords: [], cursor: "0",
  });
  assert.ok(!(await favIds()).includes("r_tomb"), "墓碑后收藏已删");
  await post("/api/sync", {
    recordings: [], sources: [], playlists: [], history: [],
    favorites: [env({ recordingId: "r_tomb", createdAt: t1 }, t3)],
    downloadRecords: [], cursor: "0",
  });
  assert.ok((await favIds()).includes("r_tomb"),
    "revive新时刻越过墓碑一次对齐");
  console.log("fix266-sync-verify ok");
} finally {
  child.kill("SIGKILL");
  rmSync(root, { recursive: true, force: true });
}
