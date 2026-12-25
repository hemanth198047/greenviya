# What the brief asks for that is not built
Updated on 25 Dec 2026 after batch 21, against `docs/MASTER_PROMPT.md`. A review by reading, not testing, so treat it
as a minimum. Nothing has been formally tested.

## Not built, or only partly
| Brief section | Missing |
|---|---|
| 46 Languages | Tamil and Telugu cover navigation, sign-in and daily screens only. Spanish, French and German are not started. The brief places these in later phases |
| 47 Monetisation | No purchase button inside the mobile app (the server can verify a store purchase). Commission is paid by the seller through a payment link, never run against Razorpay |
| Photos | None for groups, listings, trees, businesses, support or proposals |
| Community and projects | No group challenges, member notifications for announcements, public profiles, skills matching, volunteer reminders by push or email, organisation reports |
| Market | No quote thread, availability calendar, multi-item orders in the web app, invoices |
| Garden tools | No map polygon drawing, drag-to-move designer, crop rotation, spacing and companion rules, soil and compost guides |
| Screens | Course and lesson editing has no screen |
| 51 Testing | Only a starter set; no browser, device, accessibility, performance or payment tests |
| 52 Phase 7 | An actual deployment; store screenshots and artwork beyond a logo, social card and landing page |
| Mobile | Marketplace, projects other than tree inspections, organisations, designer and Green Kids are web only |
| 45 Security | A self-review only (`docs/SECURITY_REVIEW.md`); no independent review |

## Built in a narrower form than the brief describes
- Specialist assistants each get a fixed set of records; they do not choose tools themselves. Some agents in the
  brief's list are covered by one assistant or by identification and health checks.
- Home changes the order of sections by persona; it is not a separate layout for each.
- Offline on mobile: records, plant edits, goal progress, lesson completion. Not messages or new goals.
- Lesson videos are links to other sites. Green Kids has one character.
- Sensors and watering requests have never met real hardware.
- The plant catalogue is small and not expert reviewed.
- The AI evaluation set is four wording checks.

## Needs the owner, not code
AI, embeddings, weather, push, email, Google, Razorpay, Pl@ntNet and eBird accounts and keys; hosting; Apple and Google
developer accounts and product ids; lawyer review; botanist and ecologist review of content; named experts; native
review of translations; approval of the store listing.
