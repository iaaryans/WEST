# WEST v0.5.27 Cloudflare gateway

Render remains authoritative for room state and Gemini. Cloudflare is optional for preview reads and room WebSocket connections. Create/join/leave POSTs always go directly to Render. Failed edge previews fall back to Render; failed WebSocket connections alternate paths using the original room token. No independent room replication or guarantee against Render outages.

1. Connect the existing Cloudflare Worker named west to branch west-cloudflare-v0.5.27, root cloudflare. Build command: node --test src/index.test.mjs. Deploy command: npx wrangler deploy. Alternatively use Wrangler CLI from this directory.
2. Test the generated workers.dev URL /gateway-health and /healthz manually. Verify real native WebSocket upgrades and Render proxy IP handling.
3. Only after deployment and verification set repository Actions variable WEST_GATEWAY_URL to that exact HTTPS workers.dev origin in the repository that builds the APK (iaaryans/WEST for official releases). No secrets are needed for the Worker. If unset, Android uses Render directly.
4. Build with the original signing key. Test two-device room create, join, playback, reconnect, and leave through both paths before releasing v0.5.27. Verify existing Gemini and updater behavior. Do not automatically ping Render to keep the free instance awake.

Use the Workers Free plan; check your usage limits. No new paid services, API keys or domain purchase required. No Cloudflare caching of private state. No deployment automatically occurs merely by merging this branch.
