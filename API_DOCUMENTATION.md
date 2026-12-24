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

## All endpoints
Generated from the controllers on 24 Dec 2026. The live OpenAPI document has request and response shapes.

**academy**: PUT `/academy/assignments/{id}/feedback/{learner}`; PUT `/academy/assignments/{id}/submission`; GET, POST `/academy/courses`; GET `/academy/courses/{id}`; GET, POST `/academy/courses/{id}/assignments`; POST `/academy/courses/{id}/lessons`; PUT `/academy/courses/{id}/published`; POST `/academy/courses/{id}/questions`; POST `/academy/courses/{id}/quiz`; GET `/academy/courses/{id}/submissions`; PUT `/academy/lessons/{id}/complete`; GET, POST `/academy/paths`; GET `/academy/teaching`

**account**: POST `/account/delete`; GET `/account/export`; GET `/account/mfa`; POST `/account/mfa/confirm`; POST `/account/mfa/disable`; POST `/account/mfa/setup`; POST `/account/verify-password`

**activities**: PUT `/activities/{id}/attendance/{userId}`; GET, POST `/activities/{id}/jobs`; PUT `/activities/{id}/jobs/{jobId}/assignee`; POST `/activities/{id}/jobs/{jobId}/done`; PUT, DELETE `/activities/{id}/signup`; GET `/activities/{id}/volunteer-profiles`; GET `/activities/{id}/volunteers`

**admin**: GET `/admin/adoption`; GET `/admin/ai-cost`; GET `/admin/ai-usage`; GET `/admin/analytics`; POST `/admin/announcements`; GET, POST `/admin/articles`; PUT `/admin/articles/{id}`; GET `/admin/audit`; GET `/admin/businesses`; PUT `/admin/businesses/{id}`; POST `/admin/challenges`; GET `/admin/commission`; POST `/admin/commission/{businessId}/{month}`; GET, PUT `/admin/experts`; GET `/admin/flags`; PUT `/admin/flags/{key}`; GET `/admin/library`; POST `/admin/library/index`; GET `/admin/qualifications`; PUT `/admin/qualifications/{id}`; GET `/admin/refunds`; POST `/admin/refunds/{id}/done`; GET `/admin/reports`; POST `/admin/reports/resolve`; GET `/admin/requests`; GET, POST `/admin/restricted-species`; GET `/admin/retention`; POST `/admin/species`; PUT `/admin/species/{id}`; GET, POST `/admin/staff`; DELETE `/admin/staff/{userId}/{role}`; GET `/admin/subscriptions`; GET `/admin/support`; GET, POST `/admin/support/{id}`; GET `/admin/system`; GET `/admin/users`; PUT `/admin/users/{id}`; PUT `/admin/users/{id}/plan`

**agent**: POST `/agent/plan`

**ai**: GET, PUT `/ai/consent`; DELETE `/ai/history`; GET `/ai/status`

**articles**: GET `/articles`

**auth**: POST `/auth/forgot`; POST `/auth/google`; POST `/auth/login`; POST `/auth/logout`; POST `/auth/refresh`; POST `/auth/register`; POST `/auth/reset`; POST `/auth/verify`

**badges**: GET `/badges`

**blocks**: GET `/blocks`

**briefing**: GET `/briefing/weekly`

**care**: GET `/care/calendar`; GET `/care/due`; POST `/care/schedules/{id}/complete`; POST `/care/schedules/{id}/snooze`

**challenges**: GET `/challenges`; PUT, DELETE `/challenges/{id}/membership`

**citizen-science**: GET `/citizen-science/nearby`

**companion**: GET, POST, DELETE `/companion`; POST `/companion/photo`

**companion-planting**: GET, POST `/companion-planting`

**config**: GET `/config/public`

**consultations**: GET `/consultations/open`; POST `/consultations/{id}/answer`

**dashboard**: GET `/dashboard`

**exchanges**: PUT `/exchanges/{id}`

**feed**: GET `/feed`

**food-plan**: GET `/food-plan`

**gardens**: GET, POST `/gardens`; POST `/gardens/invitations/accept`; POST `/gardens/{gardenId}/beds`; POST `/gardens/{gardenId}/compost`; POST `/gardens/{gardenId}/compost/{batchId}/finish`; GET, POST `/gardens/{gardenId}/designs`; PUT, DELETE `/gardens/{gardenId}/designs/{id}`; PUT `/gardens/{gardenId}/designs/{id}/background`; GET, POST `/gardens/{gardenId}/devices`; DELETE `/gardens/{gardenId}/devices/{id}`; POST `/gardens/{gardenId}/devices/{id}/commands`; GET, PUT `/gardens/{gardenId}/devices/{id}/control`; GET `/gardens/{gardenId}/devices/{id}/readings`; POST `/gardens/{gardenId}/devices/{id}/rules`; DELETE `/gardens/{gardenId}/devices/{id}/rules/{ruleId}`; POST `/gardens/{gardenId}/devices/{id}/simulate`; GET, POST `/gardens/{gardenId}/equipment`; DELETE `/gardens/{gardenId}/equipment/{id}`; POST `/gardens/{gardenId}/expenses`; GET `/gardens/{gardenId}/food`; GET, POST `/gardens/{gardenId}/goals`; POST, PUT `/gardens/{gardenId}/goals/{id}/progress`; GET `/gardens/{gardenId}/growing`; GET `/gardens/{gardenId}/health-score`; GET `/gardens/{gardenId}/insights`; POST `/gardens/{gardenId}/layout-suggestion`; POST `/gardens/{gardenId}/microgreens`; POST `/gardens/{gardenId}/microgreens/{id}/harvest`; GET, POST `/gardens/{gardenId}/photos`; DELETE `/gardens/{gardenId}/photos/{id}`; GET `/gardens/{gardenId}/photos/{id}/content`; GET `/gardens/{gardenId}/planting-windows`; GET, POST `/gardens/{gardenId}/plants`; POST `/gardens/{gardenId}/seeds`; POST `/gardens/{gardenId}/soil-tests`; GET `/gardens/{gardenId}/weather`; GET, POST `/gardens/{gardenId}/zones`; DELETE `/gardens/{gardenId}/zones/{id}`; GET, PUT, DELETE `/gardens/{id}`; POST `/gardens/{id}/invitations`; GET `/gardens/{id}/members`; DELETE `/gardens/{id}/members/{userId}`

**groups**: GET, POST `/groups`; POST `/groups/join-by-code`; POST `/groups/{groupId}/events`; PUT `/groups/{groupId}/events/{id}/rsvp`; POST `/groups/{groupId}/expenses`; POST `/groups/{groupId}/items`; DELETE `/groups/{groupId}/items/{id}`; PUT `/groups/{groupId}/items/{id}/borrow`; GET, POST `/groups/{groupId}/posts`; POST `/groups/{groupId}/proposals`; PUT `/groups/{groupId}/proposals/{id}/decision`; GET, POST `/groups/{groupId}/proposals/{id}/photo`; PUT `/groups/{groupId}/proposals/{id}/vote`; GET `/groups/{groupId}/reports`; POST `/groups/{groupId}/reports/{reportId}/resolve`; POST `/groups/{groupId}/tasks`; PUT `/groups/{groupId}/tasks/{id}`; GET `/groups/{groupId}/workspace`; GET, DELETE `/groups/{id}`; POST `/groups/{id}/join`; POST `/groups/{id}/join-code`; GET `/groups/{id}/members`; PUT, DELETE `/groups/{id}/members/{userId}`

**home**: GET `/home/feed`

**identify**: POST `/identify`

**impact**: GET `/impact`

**iot**: GET `/iot/commands`; POST `/iot/commands/{id}/done`; POST `/iot/readings`

**journal**: GET, POST `/journal`; GET `/journal/summary`; POST `/journal/summary/ai`; GET `/journal/timeline`; DELETE `/journal/{id}`

**kids**: GET, POST `/kids`; DELETE `/kids/{id}`; POST `/kids/{id}/activities`; PUT `/kids/{id}/allowed`

**market**: POST `/market/businesses`; GET `/market/businesses/mine`; GET `/market/businesses/{id}`; GET `/market/businesses/{id}/commission`; PUT `/market/businesses/{id}/currency`; GET, PUT `/market/businesses/{id}/delivery-fee`; GET `/market/businesses/{id}/figures`; GET, POST `/market/businesses/{id}/listings`; PUT `/market/businesses/{id}/listings/{listingId}`; GET, PUT `/market/businesses/{id}/profile`; POST `/market/businesses/{id}/quotes`; GET `/market/businesses/{id}/reviews`; GET, POST `/market/businesses/{id}/slots`; GET `/market/listings`; GET `/market/nearby`; GET, POST `/market/orders`; POST `/market/orders/{id}/actions`; PUT `/market/orders/{id}/delivery`; POST `/market/orders/{id}/payment-link`; POST, PUT `/market/orders/{id}/return`; POST `/market/orders/{id}/review`; GET `/market/orders/{id}/tracking`; GET `/market/quotes`; POST `/market/quotes/{id}/accept`; POST `/market/quotes/{id}/decline`; PUT `/market/quotes/{id}/offer`; GET `/market/sales`; POST, DELETE `/market/slots/{slotId}/booking`

**me**: GET, PUT `/me`; GET `/me/analytics-consent`; GET `/me/billing`; POST `/me/billing/checkout`; POST `/me/billing/store`; GET `/me/email`; POST `/me/email/verification`; GET `/me/id`; GET `/me/plan`; POST, DELETE `/me/push-tokens`; GET `/me/roles`; GET, PUT `/me/space`; PUT `/me/space/light`; POST `/me/space/photos`; GET, DELETE `/me/space/photos/{id}`; POST `/me/space/photos/{id}/read`; GET `/me/starting-plan`

**messages**: GET `/messages`; POST `/messages/report/{messageId}`; GET, POST `/messages/{other}`

**notifications**: GET `/notifications`; GET, PUT `/notifications/preferences`; POST `/notifications/read-all`

**observations**: GET, POST `/observations`; GET `/observations/checklist`; GET `/observations/export`; GET `/observations/trends`; DELETE `/observations/{id}`; POST `/observations/{id}/ai-suggestions`; PUT `/observations/{id}/identification`; GET, POST `/observations/{id}/photo`; PUT `/observations/{id}/verification`

**organizations**: GET, POST `/organizations`; POST `/organizations/join-by-code`; GET `/organizations/{id}`; GET `/organizations/{id}/dashboard`; POST `/organizations/{id}/join-code`; GET `/organizations/{id}/members`; PUT, DELETE `/organizations/{id}/members/{userId}`; GET, POST `/organizations/{orgId}/classes`; GET, POST `/organizations/{orgId}/classes/{classId}/activities`; PUT `/organizations/{orgId}/classes/{classId}/activities/{activityId}/teams/{teamId}`; GET, POST `/organizations/{orgId}/classes/{classId}/teams`; GET, POST `/organizations/{orgId}/programmes`; GET, POST `/organizations/{orgId}/programmes/{id}/projects`; GET `/organizations/{orgId}/programmes/{id}/report.csv`

**payments**: POST `/payments/razorpay/webhook`

**photos**: DELETE `/photos/{id}`; GET `/photos/{id}/content`

**places**: GET, POST `/places`; DELETE `/places/{id}`; PUT `/places/{id}/favourite`; POST `/places/{id}/visits`; GET, POST `/places/{placeId}/photos`; GET, DELETE `/places/{placeId}/photos/{id}`

**plants**: GET, PUT, DELETE `/plants/{id}`; POST `/plants/{id}/events`; POST `/plants/{id}/measurements`; GET, POST `/plants/{id}/notes`; GET, PUT `/plants/{plantId}/growth-stage`; POST `/plants/{plantId}/harvests`; GET, POST `/plants/{plantId}/health`; GET, POST `/plants/{plantId}/health/consultations`; POST `/plants/{plantId}/health/photo`; PUT `/plants/{plantId}/health/{id}/outcome`; GET, POST `/plants/{plantId}/photos`; GET, POST `/plants/{plantId}/schedules`

**posts**: DELETE `/posts/{id}`; GET, POST `/posts/{id}/comments`; PUT, DELETE `/posts/{id}/like`; GET, POST `/posts/{postId}/exchanges`; GET, POST `/posts/{postId}/photo`

**projects**: GET, POST `/projects`; GET `/projects/{id}`; PUT `/projects/{id}/status`; GET, POST `/projects/{id}/team`; GET, POST `/projects/{id}/updates`; GET, POST `/projects/{projectId}/activities`; GET, POST `/projects/{projectId}/impact`; GET, POST `/projects/{projectId}/impact/{claimId}/evidence`; PUT `/projects/{projectId}/impact/{claimId}/review`; POST `/projects/{projectId}/ledger`; POST `/projects/{projectId}/milestones`; POST `/projects/{projectId}/milestones/{id}/complete`; GET `/projects/{projectId}/people`; GET `/projects/{projectId}/plan-board`; POST `/projects/{projectId}/risks`; POST `/projects/{projectId}/risks/{id}/close`; GET, POST `/projects/{projectId}/sites`; GET, PUT `/projects/{projectId}/sites/{siteId}/assessment`; GET, POST `/projects/{projectId}/sites/{siteId}/plans`; POST `/projects/{projectId}/sites/{siteId}/reviews`; GET `/projects/{projectId}/sites/{siteId}/species-suggestions`; GET `/projects/{projectId}/sponsorships`; PUT `/projects/{projectId}/sponsorships/{programmeId}`; GET `/projects/{projectId}/stages`; GET `/projects/{projectId}/survival`; POST `/projects/{projectId}/template`; GET, POST `/projects/{projectId}/trees`; GET `/projects/{projectId}/trees/export`; GET `/projects/{projectId}/trees/summary`; PUT `/projects/{projectId}/trees/{treeId}/caretaker`; POST `/projects/{projectId}/trees/{treeId}/checks`; POST `/projects/{projectId}/trees/{treeId}/events`; GET `/projects/{projectId}/trees/{treeId}/history`; POST `/projects/{projectId}/trees/{treeId}/replacement`

**recommendations**: GET `/recommendations`

**reports**: POST `/reports`

**reviews**: GET `/reviews/pending`; POST `/reviews/{id}/decision`

**specialists**: GET `/specialists`; POST `/specialists/{key}`

**species**: GET `/species`; GET `/species/{id}`; GET, PUT `/species/{id}/details`

**support**: GET, POST `/support`; GET, POST `/support/{id}`

**tasks**: GET, POST `/tasks`; DELETE `/tasks/{id}`; POST `/tasks/{id}/complete`

**taxonomy**: GET `/taxonomy`

**topics**: GET, POST `/topics`; DELETE `/topics/{id}`; GET, POST `/topics/{id}/photo`

**users**: PUT, DELETE `/users/{id}/block`; PUT, DELETE `/users/{id}/follow`

**volunteer-profile**: GET, PUT `/volunteer-profile`

**volunteering**: GET `/volunteering`
