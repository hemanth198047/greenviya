# Security
Implemented: BCrypt(12); short-lived JWT; rotating refresh tokens with reuse detection; garden-level authorization;
input validation; auth rate limiting; audit log; approximate (about 1 km) coordinates sent to weather providers.

Community: private groups are hidden from non-members; blocking is mutual; three reports hide content (this can be
abused by coordinated reporting). Other people see observation locations rounded to about 11 km, and no location,
habitat or notes for listed or flagged sensitive species.

Sign-up requires an 18+ self-declaration, and the server blocks features that connect people for accounts without it.
Restoration: private projects and organizations return 404 to outsiders; exact boundaries and individual trees are for
participants; nobody records their own hours or reviews their own impact figure.
Marketplace and admin: administrators are account ids in `ADMIN_USER_IDS`; admin pages return 404 to others; suspension
ends sessions. Payments use hosted pages, so card and bank details never reach Greenviya. The webhook is accepted only
with a valid HMAC signature and the exact stored amount. All money would land in the platform's own provider account:
paying third-party sellers needs split settlement (for example Razorpay Route) and legal advice on Indian payment
aggregator rules before this is switched on.
Not done: age verification (the declaration can be false), email verification, password reset, MFA, malware scanning, encryption at rest (deployment concern),
security testing, GDPR and India DPDP review. No compliance claim is made.

Secrets come from the environment only. Report vulnerabilities privately to the repository owner.
