# Changelog

## 0.23.0 (25 Dec 2026)
- Mobile: marketplace, orders, quotations, community, projects, organisations, Green Kids.
- Mobile: edit and delete gardens and plants, photo gallery, plant identification, profile and email verification.
Type checked; never run on a device.

## 0.22.0 (25 Dec 2026)
- Photos for groups, listings, businesses, trees and support requests.
- Opt-in public profiles, group challenges, announcement notices.
- Volunteer opportunity matching and reminder email.
- Organisation CSV report, printable order summary, quotation messages, course editing screen.
Not formally tested.

## 0.21.0 (25 Dec 2026)
- Signing out ends access at once. Failed sign-ins are counted in the database. `REQUIRE_VERIFIED_EMAIL` is new.
- Suspended people can appeal. Audit log search and CSV download.
- ZIP export with photos. Deleting an account keeps shared gardens.
- Edit projects, posts, comments, businesses and (API only) courses. Seller replies to reviews.
- Group expense balances, community impact totals, commission payment links, sensor history pruning.
Not formally tested.

## 0.20.0 (24 Dec 2026)
- Space photo reading; offline lesson and goal progress on mobile; guess limit on two-step codes.
- Logo, social card, landing page, store listing draft, security self-review.
- Hindi and Kannada for the newest screens; Tamil and Telugu for the core screens (machine drafted).
Not formally tested.

## 0.19.0 (24 Dec 2026)
- PostGIS and pgvector used when the database allows; search by meaning with a configured embeddings service.
- Seller currencies; online payment stays rupee-only.
- Server-side Google Play and App Store purchase checks. The mobile app has no purchase button yet.
- Home page order follows the person's role.
Not formally tested. Store checks have never been run against Apple or Google.

## 0.18.0 (24 Dec 2026)
- Mobile app: around you, plant suggestions, specialist assistants, messages, courses, volunteering record, garden goals, sensors, two-step sign-in.
Typechecked only; not run on a device.

## 0.17.0 (24 Dec 2026)
- Two-step sign-in with authenticator codes and recovery codes; `ADMIN_MFA_REQUIRED` for administrators.
- Ten specialist assistants, each limited to the records its job needs.
- `AI_MODEL_<TASK>` picks a model per task.
- Checkout for all paid plans, billing history with plans, commission statements, retention figures.
- Recommendations use climate and plants already owned.
Not formally tested.
## 0.16.1 (24 Dec 2026)
NFC tag writing, composting and water guides, Plus checkout no longer replaces a larger plan, Hindi and Kannada for the
new screens, updated documentation.

## 0.16.0 (24 Dec 2026)
Batch 16: encrypted and S3 storage, virus scanning, request log, backup and restore check, HTTPS deployment files, AI
fallback, cache, cost estimate, evaluation set and settings, staff roles, offline plant edits, Pl@ntNet, sightings,
timeline.
## 0.15.0 (24 Dec 2026)
Batch 15: course authoring, lesson video links, assignments, learning paths, kids game controls and guide, onboarding
climate, plants and space photos, Home sections, themes, plant drawings, sensor alert rules, manual watering requests,
device health.
## 0.14.0 (24 Dec 2026)
Batch 14: designer elements, floor plan tracing, AI layout, companion planting, shared goals, direct messages, post
and proposal photos, seed exchange, seller checks, location, figures, commission and appointments, restricted
species, more plans, notification categories, operations screens, analytics consent.
## 0.13.0 (24 Dec 2026)
Batch 13: further plant facts, expert corrections, topics beyond plants, multi-photo and wildlife identification,
expert verification, place distance search and photos, citizen science export, GBIF check, companion with cited
sources and photo questions, journal summaries, weekly briefing.
## 0.12.0 (24 Dec 2026)
Batch 12: weather warnings per garden, soil and growth stage in care intervals, planting windows, recommendation
filters, garden photos, light zones, equipment, health score, photo health reading, follow-up, expert questions,
microgreens, seeds, crop rotation, family plan, savings, imperial display units on the web.
## 0.11.0 (24 Dec 2026)
Batch 11: site assessment and planting safeguards, expert review, native species suggestions, tree care log,
caretakers, replacements, survival reports, tree stages, milestones, risks, templates, volunteer skills and jobs.
**Behaviour change:** trees can only be registered against an assessed site with permission.
## 0.10.0 (24 Dec 2026)
Batch 10: Hindi and Kannada across web and mobile screens, mobile account deletion, privacy/terms/deletion pages,
sign-in hardening, security headers, API documentation off by default, accessibility basics, store preparation,
first automated tests and Dependabot.
## 0.9.0 (24 Dec 2026)
Batch 9: mobile gardens, plants, care records, camera, tasks, journal, observations, encyclopedia, alerts, tree
inspections and an offline send queue. Records sent twice are stored once.
## 0.8.0 (24 Dec 2026)
Batch 8: basket, delivery stages and charge, returns, quotations, seller figures, drag-and-drop plan, layout
suggestions, shopping list, sensor simulator and history charts.
## 0.7.0 (24 Dec 2026)
Batch 7: password reset, email confirmation, Google sign-in and email summaries (need configuration), Plus purchase and
billing history, badges, challenges, flashcards, a story, support requests, feature switches, and administrator editing
of plants, articles and challenges.
## 0.6.0 (24 Dec 2026)
Batch 6: web offline care queue, phone push (needs configuration), garden designer with a simple 3D view, plant
encyclopedia, Free/Plus plans without billing, garden sensors, care insights, planning agent (needs AI), browser voice
input and read-aloud, partial Hindi and Kannada, iOS configuration, and Green Kids profiles and children's mode.
## 0.5.0 (24 Dec 2026)
Batch 5: nursery and service-provider portal, marketplace orders and bookings, reviews, payment links (needs
configuration), refund tracking, CSR programmes, admin approvals, moderation, suspension, audit log and analytics.
## 0.4.0 (24 Dec 2026)
Sign-up now requires confirming you are 18 or older (API field `adultConfirmed`). Batch 4: restoration projects, site
boundaries, Forest Builder, tree lifecycle, volunteering, impact reporting with second-person review, organizations and
school classes, tree QR labels, volunteer activity reminders.
## 0.3.0 (24 Dec 2026)
Batch 3: groups, posts, following, moderation, apartment proposals, task board and gardening days, shared expenses and
shelf, nature places and maps, biodiversity observations with location protection, community identification, checklist,
Nature Academy, first Green Kids activities.
## 0.2.0 (24 Dec 2026)
Batch 2: photo timeline, AI gateway with consent and quotas, plant identification, companion, health triage,
recommendations, harvests and expenses, soil and compost, impact totals, data export and account deletion, QR
labels, Expo mobile foundation. Added screens to edit gardens and plants and to remove members.
## 0.1.0 (24 Dec 2026)
Batch 1: authentication, onboarding, profile, gardens and sharing, plant catalogue, plant passports, growth records,
adaptive care, tasks and calendar, weather, journal, notifications, dashboard, web design system and PWA shell.
