# API
Live OpenAPI: `/v3/api-docs`, UI at `/swagger-ui.html`. All paths are under `/api/v1` and need
`Authorization: Bearer <token>` except `/auth/*` and `/config/public`. Errors use RFC 9457 problem details.

Native clients send `X-Client: mobile` to receive the refresh token in the response body.

Registration requires `adultConfirmed: true`. Accounts without it get 403 on community, places, biodiversity, garden
sharing, project, volunteering and organization endpoints until they call `POST /me/confirm-adult`.
