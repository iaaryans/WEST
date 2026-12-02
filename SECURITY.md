# Security Policy

## Supported versions

Security fixes target the latest official stable WEST release. At the time of this policy, that is v0.5.29 (build 45). Older builds may not receive backports; upgrade using the [official releases](https://github.com/iaaryans/WEST/releases/latest).

## Report a vulnerability privately

Use [GitHub Security](https://github.com/iaaryans/WEST/security) and its private vulnerability reporting option if available. If that option is unavailable, contact a repository maintainer privately via their GitHub profile to arrange a secure reporting channel. Do not post exploit details, tokens, private room codes, credentials or personal data in a public issue.

Include affected version, Android version or service, impact, minimal safe reproduction steps, and redacted supporting evidence. Avoid testing against other users, production abuse, denial of service or accessing data without authorization. Ordinary non-security bugs can use the public issue tracker.

Maintainers should acknowledge and triage reports as capacity permits, coordinate remediation and agree on disclosure timing with the reporter. No fixed response-time guarantee is implied. Never publish sensitive details before a reasonable remediation opportunity.

## Safe distribution and operations

Install releases from the official repository. Verify the published SHA-256 and preserve the official signing identity. WEST validates update checksums, package identity, version and signing certificate before installation. Production credentials belong in approved secret storage, not source or APKs. Keep staging and production isolated, and follow the [production runbook](docs/together-production-candidate.md).

See [privacy notice](PRIVACY.md) for data handling.
