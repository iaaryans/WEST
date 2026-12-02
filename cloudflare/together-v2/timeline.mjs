// Pure migration prototype; not imported by the production Worker.
// Match the existing Go PlaybackState.PositionAt semantics for valid wire state.
export function positionAt(state, serverMs) {
  if (!Number.isSafeInteger(serverMs) || !Number.isSafeInteger(state.anchorMs) ||
      !Number.isSafeInteger(state.positionMs) || state.positionMs < 0 ||
      typeof state.isPlaying !== "boolean") throw new TypeError("Invalid playback anchor");
  if (!state.isPlaying) return state.positionMs;
  const elapsed = Math.max(0, serverMs - state.anchorMs);
  const position = state.positionMs + elapsed;
  if (!Number.isSafeInteger(position)) throw new RangeError("Playback position overflow");
  const duration = state.track?.durationMs;
  return Number.isSafeInteger(duration) && duration > 0 ? Math.min(duration, position) : position;
}

// Revisions are compared only within a single room and authority epoch.
// A future router must pin each session to its original authority.
export function acceptsRevision(current, incoming) {
  return typeof current?.roomId === "string" && current.roomId.length > 0 &&
    typeof current?.epoch === "string" && current.epoch.length > 0 &&
    current.roomId === incoming?.roomId && current.epoch === incoming?.epoch &&
    Number.isSafeInteger(current.seq) && current.seq >= 0 &&
    Number.isSafeInteger(incoming.seq) && incoming.seq > current.seq;
}
