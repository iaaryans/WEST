# Optional WEST AI on existing Render

Set GEMINI_API_KEY and GEMINI_MODEL in the existing Render service environment (never in GitHub source or the APK). Select a model currently available on your free plan. Optionally set WEST_AI_DAILY_LIMIT (1–100, default 10). Deploy the updated backend. Without credentials the endpoint returns 503 and ordinary music search remains available.

Only explicit user requests send typed text to Gemini; no library/history upload. Google may use free-tier data to improve its products. Public endpoint quotas are shared and in-memory per process; daily and minute caps reset on restart. Provider-side quota and billing controls are required before production activation. Public callers may exhaust the quota. Existing Together endpoints and authority remain unchanged. No Cloudflare deployment is required.

Run go test ./... inside backend; test signed Android release and live AI before publishing. Keep the original signing key and provide all signing environment variables. Previously exposed signing credentials require review; removing fallbacks does not erase git history.
