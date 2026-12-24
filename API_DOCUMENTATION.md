# API
Live OpenAPI: `/v3/api-docs`, UI at `/swagger-ui.html`. All paths are under `/api/v1` and need
`Authorization: Bearer <token>` except `/auth/*` and `/config/public`. Errors use RFC 9457 problem details.

Native clients send `X-Client: mobile` to receive the refresh token in the response body.

Registration requires `adultConfirmed: true`. Accounts without it get 403 on community, places, biodiversity, garden
sharing, project, volunteering and organization endpoints until they call `POST /me/confirm-adult`.

## Batch 6 (under /api/v1)
| Method and path | Notes |
|---|---|
| GET, POST /gardens/{id}/designs; PUT, DELETE .../{designId} | Viewer reads, editor writes |
| GET, POST /gardens/{id}/devices; DELETE .../{deviceId} | Owner manages; the key is shown once |
| POST /iot/readings | `X-Device-Key` header; `{metric: SOIL_MOISTURE, TEMPERATURE or LIGHT, value}` |
| GET /gardens/{id}/insights | Plain-language estimates |
| GET, POST /kids; DELETE /kids/{id}; POST /kids/{id}/activities | Caller's own child profiles |
| POST /account/verify-password | Five tries a minute |
| GET /me/plan; PUT /admin/users/{id}/plan | FREE or PLUS |
| POST, DELETE /me/push-tokens | Expo push token |
| POST /agent/plan | `{goal}`; 503 without AI configuration |
