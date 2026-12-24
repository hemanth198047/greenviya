# Security
Implemented: BCrypt(12); short-lived JWT; rotating refresh tokens with reuse detection; garden-level authorization;
input validation; auth rate limiting; audit log; approximate (about 1 km) coordinates sent to weather providers.

Not done: email verification, password reset, MFA, malware scanning, encryption at rest (deployment concern),
security testing, GDPR and India DPDP review. No compliance claim is made.

Secrets come from the environment only. Report vulnerabilities privately to the repository owner.
