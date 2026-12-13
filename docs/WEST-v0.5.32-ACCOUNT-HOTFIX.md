# WEST v0.5.32 — Account & Cloud hotfix

Production 0.5.31 shipped without Cloud activation. This patch removes misleading guest UI, exposes account settings, and replaces the production package restriction with explicit build configuration.

Set both WEST_CLOUD_GOOGLE_CLIENT_ID (public Google OAuth web client audience) and WEST_CLOUD_PRODUCTION_URL (separate HTTPS workers.dev origin) in the signed build environment. Register the production Android package and actual release SHA-1 with Google; configure the consent screen. Apply cloudflare/west-cloud/schema.sql to a separate production D1 database, bind DB and the matching GOOGLE_CLIENT_ID on the production Worker. Never use staging for release. Both build values are public, not secrets.

Release gates: pass CI, verify production credentials and signed upgrade from v0.5.31; back up a legacy library before first login; verify nonempty remote merge, account switching, offline edits, data isolation and restore on a second phone. Review payload validation and quotas. Add build environment variables to the release workflow before enabling Cloud. No production database or OAuth credentials are provisioned by this patch. No audio cache, history or preferences are synchronized.

Unconfigured builds remain local and explain why Cloud is unavailable. First-login favourites are preserved against old remote tombstones. This does not replace full migration and physical-device testing.
