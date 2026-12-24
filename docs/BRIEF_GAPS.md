# What the brief asks for that is not built
Updated on 24 Dec 2026 after batch 16, against `docs/MASTER_PROMPT.md`. A review by reading, not testing, so treat it
as a minimum: a section not listed here can still fall short in detail. Nothing has been formally tested.

## Not built
| Brief section | Missing |
|---|---|
| 30, 31 Agents | Separate agents with their own tools. There is one companion with lookups, and a task planner |
| 41 Architecture | PostGIS and pgvector. Distances are computed in the application and search is plain text matching |
| 42 AI | Choosing a model by task (there is a fallback only) |
| 45 Security | Multi-factor sign-in for administrators; database encryption (left to the host); no security review |
| 46 Internationalisation | Market prices in rupees only; only English, Hindi and Kannada |
| 47 Monetisation | App store billing; checkout for family, professional, community and enterprise plans; collecting commission |
| 49 Analytics | Retention measures |
| 51 Testing | Only a starter set; no browser, device, accessibility, performance or payment tests |
| 52 Phase 7 | An actual deployment; marketing assets |

## Built in a narrower form than the brief describes
- Mobile app: most features from batches 11 to 16 are on the web only. Offline editing covers plant name and notes.
- Onboarding details (climate, existing plants, space photos) are stored but not used by recommendations.
- Home adds sections by persona; it does not have separate layouts.
- Lesson videos are links to other sites. Green Kids has one character.
- Sensors and watering requests have never met real hardware.
- The plant catalogue is small and not expert reviewed. Encyclopedia entries beyond plants are empty until experts write them.
- The AI evaluation set is four wording checks.

## Needs the owner, not code
AI, weather, push, email, Google, Razorpay, Pl@ntNet and eBird accounts and keys; hosting; Apple and Google developer
accounts; lawyer review; botanist and ecologist review of content; named experts; native review of Hindi and Kannada.
