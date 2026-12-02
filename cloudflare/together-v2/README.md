# WEST Together 2.0 — migration preparation (not deployable)

Base: v0.5.28 candidate commit 0931c273499d3ccccd36ee2a13f1f1bff1bf3f62. Rebase/merge the final upstream main after PR #31 passes CI and merges. The production Worker entrypoint, wrangler.toml, Android version and Render routes are intentionally unchanged.

## Authority and rollout
Use a separate staging Worker and SQLite-backed Durable Object per room. A room has exactly one authority for its lifetime. Reserve a versioned namespace and explicit versioned invites; never infer the authority from the legacy six-character code. v0.5.27/v0.5.28 clients remain on Render. A v2 client may use Render for legacy invites, but must never switch an existing v2 room to Render after socket failure. Do not retry a create across authorities without an idempotency contract. Rollback stops new v2 creations while existing rooms drain; it does not silently recreate rooms on Render.

Create a new SQLite class using Wrangler new_sqlite_classes migration only in staging at first. Implement WebSocket Hibernation API and socket attachments, durable token hashes, transactional state and revision writes, bounded input, per-room quotas and a global create/join abuse guard. Store no raw tokens in public responses or logs. Keep Gemini, presence/stats and music streaming unchanged. Free plan quotas are not a guarantee of unlimited use.

## Protocol parity checklist
Based on backend/protocol/protocol.go, backend/main.go, backend/party/party.go and Android WestTogether.kt.

HTTP: POST /api/parties (201), POST /api/parties/{code}/join (200), GET /api/parties/{code}, GET /api/parties/{code}/preview, POST /api/parties/{code}/leave, GET /api/time, GET /ws/parties/{code} (upgrade). These are legacy paths; staging needs explicit v2 routing. Create/join response: code, token, you, party. Preview must never expose playback, queue, private IDs or tokens. Authenticate REST and sockets consistently. Preserve room limits, device identity validation and host permissions.

Server frames: welcome, state, queue, members, pong, error, bye, activity.
Client frames: ping, control, sync, syncQueue, report, ready.
Controls: play, pause, seek, setTrack, setQueue, queueAdd, queueRemove, queueClear, queueMove, next, previous, kick, setMaxMembers, setAutoplay, setHostOnlyControl.
Preserve full wire fields, separate seq and queueSeq, queue ordering, autoplay supplier and host-only controls. Preserve coordinated-start ready barriers (seq + videoId), adaptive lead, future anchor, disconnect grace and deterministic host succession. A disconnect from a replaced socket must not mark the new connection offline.

## Durable state and recovery
Persist authoritative anchor (track, positionMs, anchorMs, isPlaying, preparing), queue, seq, queueSeq, epoch, room settings, member identities and hashed authentication tokens. Validate every command and reject stale or duplicate commands. Persist accepted changes atomically before publishing the new revision. Recover durable state after eviction; rebuild socket membership from hibernation attachments; schedule bounded alarms for expiration and pending ready barriers. Do not write the continuously advancing playhead on every heartbeat. Retain periodic client resync until Android parity is proven; avoid unnecessary wakeups. Define retention/cleanup, quota limits and backup/rollback before production.

## Staging acceptance gates
1. Port complete Go protocol and run common fixtures in both implementations.
2. Run real Worker runtime tests for storage, hibernation, auth, close/reconnect, racing commands, stale revisions and expiry.
3. Run Android two-device create/join, queue edits, ready barrier, host succession, playback seek and drift correction; measure latency rather than claiming a fixed improvement.
4. Verify old clients and old invites are unaffected; never route one room to two authorities.
5. Verify Cloudflare request/storage/compute budget, abuse resistance, privacy and rollback.
6. Only then enable a v2 Android opt-in, increment version to 0.5.29 and build a signed test candidate. No production deploy from this prep branch.

The included Node tests cover only pure timeline/revision helpers; they do not prove a Durable Object exists or that a room is persistent.

References:
- https://developers.cloudflare.com/durable-objects/api/sqlite-storage-api/
- https://developers.cloudflare.com/durable-objects/best-practices/websockets/
- https://developers.cloudflare.com/durable-objects/platform/pricing/
