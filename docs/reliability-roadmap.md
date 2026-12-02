# Reliability migration status

The v0.5.28 branch improves privacy, updater integrity, cache presets, Together diagnostics, Gemini repeated-query caching and update polling. These are not performance benchmarks. Local crash reports do not upload.

## Pending: durable room authority
Do not enable a second independent room authority. A later migration must implement the full authenticated room protocol in a Durable Object (or another single durable owner), persist revisioned playback anchors, membership and bounded queues, restore from hibernation, and use versioned routing so existing Render rooms remain on Render until drained. Test host transfer, reconnect, concurrent commands, cold starts, rollback and migration before activation. Current Cloudflare Worker remains a proxy only. No live migration in this branch.

## Pending: real music metadata
Use verified artist/recording identifiers and cached, rate-limited metadata lookup with provider attribution. Never infer genre or language from script alone. Evaluate relevance against real listening sessions before changing ranking weights. This branch only filters unwanted title variants in automatic search seeding.

## Pending: measured performance
Measure playback underruns, wake locks, memory, frame timing and battery on real devices. The current change only reduces updater polling; it does not change audio foreground-service behavior.

## Deployment gates
Run all CI checks; verify SHA-256 and signer using official release keys; test update from v0.5.27, privacy toggles, crash report opt-in, both Together routes, and Render Gemini settings. Existing published release remains v0.5.27 until an official signed v0.5.28 release is built and tested. Do not increase Gemini provider quota without reviewing billing limits. Cache stores only hashed keys and short responses, bounded in memory; repeated queries still obey per-IP limit. Key rotation is not supported by the strict current-signer match and needs a dedicated migration.
