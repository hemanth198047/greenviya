# External integrations
Verify current terms before commercial launch.

| Service | Use | State | Notes |
|---|---|---|---|
| Open-Meteo | Weather | Adapter written, not verified against the live service | Free tier non-commercial only; CC BY 4.0 attribution |
| Pl@ntNet | Identification | Not integrated | Quota and commercial terms to verify |
| Anthropic / OpenAI-compatible / Ollama | AI | Adapters written, not verified | Paid or self-hosted |
| Map tiles (e.g. OpenStreetMap) | Maps | Opt-in via VITE_MAP_TILE_URL, not verified | Public OSM tiles are for light use only |
| iNaturalist, GBIF, eBird, WFO, POWO | Species data | Not integrated | Licences to verify |

## Payments (Razorpay Payment Links)
Off by default. Set `PAYMENT_PROVIDER=razorpay`, `RAZORPAY_KEY_ID`, `RAZORPAY_KEY_SECRET` and
`RAZORPAY_WEBHOOK_SECRET`, and point a webhook for `payment_link.paid` at `/api/v1/payments/razorpay/webhook`.
Built from the public documentation and checked only against a local stand-in. Use test keys first.

## Expo push (not verified)
Set `PUSH_PROVIDER=expo`. The mobile app also needs an EAS project ID in `app.json` (`expo.extra.eas.projectId`) and
FCM/APNs credentials in EAS. Notification titles and text pass through Expo, Google and Apple.

## Email (SMTP), Google sign-in, Plus (not verified)
Set `EMAIL_PROVIDER=smtp`, `SMTP_*`, `EMAIL_FROM`, `WEB_URL`. Google sign-in also needs `GOOGLE_CLIENT_ID` (web
client, with the web origin authorised). Plus needs the Razorpay settings and `PLUS_PRICE_MINOR`.
