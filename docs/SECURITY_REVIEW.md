# Security self-review (24 Dec 2026)

Written by the same AI that wrote the code, from reading it and from the automated tests. **It is not an independent review or a penetration test.** Get one before launch.

## In place
- Passwords hashed; failed sign-ins limited; refresh tokens rotated; optional two-step sign-in, which can be required for administrators.
- Garden and plant access goes through one check; non-members get 404.
- Uploaded pictures are re-encoded, which drops metadata. Optional virus scanning and encryption of stored files.
- Payment and store purchases are confirmed by the provider, never by what the app says.
- AI reads fixed, person-scoped records; it proposes and never acts.

## Fixed in this review
- Turning two-step sign-in on or off allowed unlimited code guesses. Wrong codes are now limited.
- An access token used to stay valid after sign-out. It is now refused.

## Known gaps
- Per-address rate limits are held in memory: they reset on restart and are not shared between servers.
- Email verification is required only if `REQUIRE_VERIFIED_EMAIL` is on.
- Database encryption at rest and TLS are the host's job; neither is set up by this repository.
- The two-step key is derived from `JWT_SECRET` unless `MFA_KEY` is set. Changing it locks enrolled accounts out until an operator clears their enrolment.
- `npm audit` on 24 Dec 2026: web 0 findings; mobile 3 moderate findings in its dependencies, not yet fixed.
- Java dependencies have not been scanned for known vulnerabilities.
- Open Dependabot pull requests have not been reviewed.
