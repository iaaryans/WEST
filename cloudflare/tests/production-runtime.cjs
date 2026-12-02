const { Miniflare } = require("miniflare");
const { buildSync } = require("esbuild");
const { randomBytes } = require("crypto");
const assert = require("node:assert/strict");
const { mkdtempSync, rmSync } = require("node:fs");
const { tmpdir } = require("node:os");
const { join } = require("node:path");
const stateDir = mkdtempSync(join(tmpdir(), "west-room-"));
const key = randomBytes(32).toString("hex");
const options = {
  script: buildSync({
    entryPoints: ["cloudflare/together-production/worker.mjs"],
    write: false,
    bundle: true,
    format: "esm",
    external: ["cloudflare:workers"],
  }).outputFiles[0].text,
  modules: true,
  compatibilityDate: "2025-09-01",
  durableObjects: {
    WEST_PUBLIC_ROOMS: { className: "WestPublicRoom", useSQLite: true },
  },
  durableObjectsPersist: stateDir,
  ratelimits: {
    WEST_REQUEST_LIMIT: { simple: { limit: 60, period: 60 } },
    WEST_CREATE_LIMIT: { simple: { limit: 5, period: 60 } },
  },
  bindings: {
    WEST_PUBLIC_ENABLED: "false",
    WEST_RUNTIME_TEST_KEY: key,
    WEST_RUNTIME_TEST_UNTIL: new Date(Date.now() + 3600000).toISOString(),
  },
  cf: false,
};
let mf = new Miniflare(options);
async function call(path, { body, token, header = key, socket = false } = {}) {
  const headers = { "CF-Connecting-IP": "127.0.0.1" };
  if (header) headers["x-west-runtime-test-key"] = header;
  if (token) headers.authorization = "Bearer " + token;
  if (socket) headers.upgrade = "websocket";
  return mf.dispatchFetch("https://test.local/v2/" + path, {
    headers,
    method: body ? "POST" : "GET",
    body: body && JSON.stringify(body),
  });
}
(async () => {
  assert.equal((await call("health", { header: null })).status, 503);
  assert.equal((await call("health", { header: "f".repeat(64) })).status, 503);
  assert.equal((await call("health")).status, 200);
  let response = await call("rooms", {
    body: { displayName: "Host", maxMembers: 2 },
  });
  assert.equal(response.status, 201);
  const host = await response.json(),
    path = "rooms/" + host.room.roomId;
  const joins = await Promise.all(
    [1, 2].map((n) =>
      call(path + "/join", { body: { displayName: "Guest" + n } }),
    ),
  );
  assert.deepEqual(joins.map((r) => r.status).sort(), [200, 409]);
  const guest = await joins.find((r) => r.status === 200).json();
  assert.equal((await call(path, { token: "0".repeat(64) })).status, 401);
  assert.equal((await call(path, { token: host.token })).status, 200);
  const open = async (token) => {
    const r = await call(path + "/socket", { token, socket: true });
    assert.equal(r.status, 101);
    const ws = r.webSocket;
    ws.accept();
    return ws;
  };
  const hs = await open(host.token),
    gs = await open(guest.token);
  const gRead = async () =>
    (await (await call(path, { token: guest.token })).json()).room;
  const room = await gRead();
  const track = { videoId: "abcdefghijk", title: "Song", artist: "Artist" };
  const cmd = {
    type: "control",
    action: "publishPlayback",
    epoch: room.epoch,
    expectedSeq: room.seq,
    queue: [track],
    queueIndex: 0,
    isPlaying: true,
    positionMs: 100,
  };
  function waitFrame(ws, type) {
    return new Promise((resolve, reject) => {
      const timer = setTimeout(() => {
        ws.removeEventListener("message", handler);
        reject(Error("frame timeout " + type));
      }, 5000);
      function handler(e) {
        const f = JSON.parse(e.data);
        if (f.type === type) {
          clearTimeout(timer);
          ws.removeEventListener("message", handler);
          resolve(f);
        }
      }
      ws.addEventListener("message", handler);
    });
  }
  let f = waitFrame(gs, "error");
  gs.send(JSON.stringify(cmd));
  assert.equal((await f).error, "host_only");
  f = waitFrame(gs, "state");
  hs.send(JSON.stringify(cmd));
  await f;
  assert.equal((await gRead()).track.videoId, track.videoId);
  f = waitFrame(hs, "error");
  hs.send(JSON.stringify(cmd));
  assert.equal((await f).error, "stale_revision");
  const replaced = new Promise((resolve) =>
    hs.addEventListener("close", (e) => resolve(e.code), { once: true }),
  );
  const h2 = await open(host.token);
  assert.equal(await replaced, 4001);
  h2.close(1000, "disconnect");
  console.log(
    "Passed protected admission, concurrent capacity, auth, socket, host/guest controls, atomic queue and stale revision.",
  );
  await new Promise((r) => setTimeout(r, 46500));
  assert.equal(
    (await gRead()).members.find((m) => m.id === guest.memberId).isHost,
    true,
  );
  gs.close(1000, "restart");
  await mf.dispose();
  mf = new Miniflare(options);
  assert.equal((await gRead()).track.videoId, track.videoId);
  assert.equal(
    (await call(path + "/leave", { body: {}, token: guest.token })).status,
    200,
  );
  assert.equal((await call(path + "/preview")).status, 404);
  for (let i = 0; i < 4; i++)
    assert.equal(
      (await call("rooms", { body: { displayName: "Test" } })).status,
      201,
    );
  // Local rate-limit windows may reset during the migration wait; issue one
  // more create before expecting rejection in the current minute.
  await call("rooms", { body: { displayName: "Test" } });
  assert.equal(
    (await call("rooms", { body: { displayName: "Test" } })).status,
    429,
  );
  console.log(
    "Passed disconnect grace, host migration and SQLite recovery across local runtime restart.",
  );
})()
  .catch((e) => {
    console.error(e.message);
    process.exitCode = 1;
  })
  .finally(async () => {
    await mf.dispose();
    rmSync(stateDir, { recursive: true, force: true });
  });
