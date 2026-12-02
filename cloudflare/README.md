# WEST Cloudflare services

## Together 2.0 production (v0.5.29)

The dedicated `west-together-production` Worker uses SQLite-backed Durable Objects for new rooms. Android targets its configured production origin. Public admission is enabled in production; staging and protected tests must remain separate and disabled for public access.

Read [production operations and rollback](../docs/together-production-candidate.md) before deploying. Do not automatically deploy configuration changes, expose test credentials or share namespaces between environments.

## Legacy gateway (v0.5.27)

The existing `west` Worker optionally proxies legacy room previews and WebSocket connections. Render remains authoritative for legacy rooms and Gemini. Legacy create/join/leave requests go directly to Render; failed legacy edge previews may fall back to Render, and WebSocket connections may alternate paths with the original room token. New v2 rooms do not fail over to Render.

For the legacy gateway, run `node --test src/index.test.mjs` from this directory before a separately approved deployment. Verify the gateway health and native WebSocket upgrade, and set the optional official repository Actions variable `WEST_GATEWAY_URL` to the verified HTTPS Worker origin only if the legacy gateway is desired. Keep the existing signing key, verify both legacy paths and do not ping Render solely to bypass free-tier sleep.

Service quotas and availability apply; private room state must not be cached at the gateway. A repository merge is not a substitute for verifying the deployed version and settings.
