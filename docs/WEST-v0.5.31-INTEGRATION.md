# WEST 0.5.31 interim preview

Includes Winter Studio, original launcher artwork, tilt snow, seasonal discovery, 48-hour played Search results, removal of Search pins, navigation resume changes, Together invitations and playlist link/file fallback.

Device testing is pending. Live previews require website configuration and shared snowballs require a compatible worker. The offline preview uses JobScheduler in place of the standard WorkManager update job.

The experimental west-cloud Worker expects a D1 binding named DB with schema.sql applied and GOOGLE_CLIENT_ID matching the Google token audience. Run node --test cloudflare/west-cloud/library.test.mjs with Node 24. The initial playlist and favourite API has local SQLite coverage only. Android sign-in, automatic import, multi-device sync, account management and social features are pending. No production deployment.
