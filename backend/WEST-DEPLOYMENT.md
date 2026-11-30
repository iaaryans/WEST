# WEST Together

The room server is adapted from BitChord's GPL-3.0 Listen Together backend.
Original source: https://github.com/kushagrasinghx/BitChord (the upstream Go
module identifies the original repository as KabirSinghBhatia/BitChord).
The repository's GPL-3.0 license applies. Original notices and source history
references are retained.

Deploy a separate Go web service on Render or a VPS:

- Root directory: `backend`
- Build command: `go build -o server .`
- Start command: `./server`
- Health check: `/healthz`
- Single instance (room state is in memory)
- Set `JAM_PUBLIC_ORIGIN` to the deployed HTTPS address.

In WEST, open Settings > WEST Together or Together in the expanded player.
Enter the deployed HTTPS URL and a nickname, create a room, then share its
invitation. Guests may join by code or the invite page. Names are self-reported,
not verified account identities. Room tokens remain in memory.

The server is not deployed by committing these files. Before release, run
`go test ./...`, Android unit tests and a two-device playback/queue/reconnect
test with the actual deployed HTTPS server. Free hosting may suspend idle
instances, which can end rooms.
