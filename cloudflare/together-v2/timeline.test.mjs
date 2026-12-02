import { test } from "node:test";
import assert from "node:assert/strict";
import { positionAt, acceptsRevision } from "./timeline.mjs";

const anchor = { positionMs: 1000, anchorMs: 2000, isPlaying: true, track: { durationMs: 5000 } };
test("future coordinated start holds position", () => assert.equal(positionAt(anchor, 1500), 1000));
test("playing anchor advances without periodic writes", () => assert.equal(positionAt(anchor, 3500), 2500));
test("playing anchor clamps to known duration", () => assert.equal(positionAt(anchor, 10000), 5000));
test("paused state remains fixed", () => assert.equal(positionAt({...anchor,isPlaying:false}, 10000), 1000));
test("unknown duration is not fabricated", () => assert.equal(positionAt({...anchor,track:null}, 10000), 9000));
test("invalid numeric input rejected", () => assert.throws(() => positionAt(anchor, NaN), TypeError));
test("revisions stay within their authoritative room and epoch", () => {
  const current = { roomId: "room-a", epoch: "epoch-a", seq: 10 };
  assert.equal(acceptsRevision(current, {...current,seq:11}), true);
  assert.equal(acceptsRevision(current, {...current,seq:10}), false);
  assert.equal(acceptsRevision(current, {...current,seq:9}), false);
  assert.equal(acceptsRevision(current, {...current,epoch:"epoch-b",seq:11}), false);
  assert.equal(acceptsRevision(current, {...current,roomId:"room-b",seq:11}), false);
});
