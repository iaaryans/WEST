# Together 2.0 production operations

WEST v0.5.29 (versionCode 45) uses the dedicated `west-together-production` Worker and its SQLite-backed Durable Objects. The public release and activation took place on 2 December 2026. The existing legacy gateway and Render service are separate authorities. Never silently move an active room between them.

## Production admission and limits

- Production source declares `WEST_PUBLIC_ENABLED = "true"`, matching the active deployment. The handler still fails closed if the flag or required rate-limit bindings are absent or invalid.
- Six-character invitations identify rooms, not users; anyone with an active code can attempt to join. Read, leave and WebSocket requests require a server-issued 256-bit member bearer token.
- Regional/best-effort admission limits are 60 requests/minute and 5 room creates/minute per connecting IP. Rooms support 2–10 members, up to 25 queue tracks and a six-hour lifetime. Disconnect grace is 45 seconds.
- Keep production, legacy gateway and staging namespaces separate. Check binding and migration compatibility before changing or deploying configuration.

## Deployment and rollback

1. Review the exact commit, run production Worker tests and local runtime checks, and confirm the target account, script, namespace, bindings and route before any deployment.
2. Deploy only from an approved production revision using Wrangler >=4.36.0. The checked-in production configuration enables public admission; do not use it for protected tests or deploy it during an emergency shutdown. Repository changes alone are not a deployment instruction.
3. After an intentional production deployment, confirm active settings, `GET /v2/health`, and a real signed-APK create/join/playback/leave smoke test. Keep preview URLs disabled.
4. For an emergency shutdown, explicitly set the live flag to false, verify unauthenticated health returns 503, and suspend any automated redeployment that could restore the production default. Existing upgraded sockets may require separate shutdown handling; do not assume changing the flag immediately revokes them.
5. Restore a previously verified compatible Worker version if necessary; inspect bindings, migrations and the live admission flag before re-enabling. Android cannot ordinarily downgrade code 45 to 43 or 44. A corrective APK needs the official certificate and a higher code.

## Protected runtime verification

Use a separate, dedicated non-public test deployment and namespace. Explicitly set `WEST_PUBLIC_ENABLED=false` and `preview_urls=false`; do not apply the public production config to that environment. If using the guarded test mode, set `WEST_RUNTIME_TEST_KEY` (random 64-hex) and `WEST_RUNTIME_TEST_UNTIL` (UTC ISO-8601, at most 24 hours ahead) as runtime secrets. Send the test header on every endpoint and a member token where required. Missing, invalid or expired credentials return 503. Never embed test credentials in an APK, source, logs or chat. Remove both secrets after testing. Normal public APKs do not send this header.

## Ongoing validation

Normal Together operation has been reported working on four real devices. Continue validating slow buffering, simultaneous controls, network changes, abrupt restart recovery, duplicate request handling and abuse/quotas. Encrypted membership recovery is supported from Android API 23; older supported Android versions do not have that recovery feature. Do not claim a coordinated readiness barrier or unlimited capacity.
