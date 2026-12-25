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
Generated from the controllers on 25 Dec 2026. The live OpenAPI document has request and response shapes.

**academy**: PUT `/academy/assignments/{id}/feedback/{learner}`; PUT `/academy/assignments/{id}/submission`; GET, POST `/academy/courses`; GET, PUT `/academy/courses/{id}`; GET, POST `/academy/courses/{id}/assignments`; POST `/academy/courses/{id}/lessons`; PUT `/academy/courses/{id}/lessons/{lessonId}`; PUT `/academy/courses/{id}/published`; POST `/academy/courses/{id}/questions`; POST `/academy/courses/{id}/quiz`; GET `/academy/courses/{id}/submissions`; PUT `/academy/lessons/{id}/complete`; GET, POST `/academy/paths`; GET `/academy/teaching`.

**account**: POST `/account/delete`; GET `/account/export`; GET `/account/export.zip`; POST `/account/verify-password`; GET `/admin/appeals`; POST `/admin/appeals/{id}`; GET, POST `/me/appeal`.

**admin**: GET `/admin/adoption`; GET `/admin/ai-cost`; GET `/admin/ai-usage`; GET `/admin/analytics`; POST `/admin/announcements`; GET `/admin/audit`; GET `/admin/audit/export`; GET `/admin/businesses`; PUT `/admin/businesses/{id}`; GET `/admin/refunds`; POST `/admin/refunds/{id}/done`; GET `/admin/reports`; POST `/admin/reports/resolve`; GET `/admin/requests`; GET `/admin/retention`; GET, POST `/admin/staff`; DELETE `/admin/staff/{userId}/{role}`; GET `/admin/subscriptions`; GET `/admin/system`; GET `/admin/users`; PUT `/admin/users/{id}`; GET `/me/roles`.

**ai**: GET `/admin/library`; POST `/admin/library/index`; POST `/agent/plan`; GET, PUT `/ai/consent`; DELETE `/ai/history`; GET `/ai/status`; GET, POST, DELETE `/companion`; POST `/companion/photo`; POST `/identify`; GET `/specialists`; POST `/specialists/{key}`.

**auth**: GET `/account/mfa`; POST `/account/mfa/confirm`; POST `/account/mfa/disable`; POST `/account/mfa/setup`; POST `/auth/forgot`; POST `/auth/google`; POST `/auth/login`; POST `/auth/logout`; POST `/auth/refresh`; POST `/auth/register`; POST `/auth/reset`; POST `/auth/verify`; GET `/me/email`; POST `/me/email/verification`.

**billing**: GET `/me/billing`; POST `/me/billing/checkout`; POST `/me/billing/store`.

**biodiversity**: GET, POST `/observations`; GET `/observations/checklist`; GET `/observations/export`; GET `/observations/trends`; DELETE `/observations/{id}`; POST `/observations/{id}/ai-suggestions`; PUT `/observations/{id}/identification`; GET, POST `/observations/{id}/photo`; PUT `/observations/{id}/verification`.

**care**: GET `/care/calendar`; GET `/care/due`; POST `/care/schedules/{id}/complete`; POST `/care/schedules/{id}/snooze`; GET, POST `/plants/{plantId}/schedules`.

**common**: GET `/config/public`.

**community**: GET `/blocks`; PUT `/comments/{id}`; PUT `/exchanges/{id}`; GET `/feed`; GET, POST `/groups`; POST `/groups/join-by-code`; GET, POST `/groups/{groupId}/challenges`; PUT, DELETE `/groups/{groupId}/challenges/{id}/membership`; POST `/groups/{groupId}/events`; PUT `/groups/{groupId}/events/{id}/rsvp`; POST `/groups/{groupId}/expenses`; GET `/groups/{groupId}/expenses/shares`; POST `/groups/{groupId}/items`; DELETE `/groups/{groupId}/items/{id}`; PUT `/groups/{groupId}/items/{id}/borrow`; GET, POST `/groups/{groupId}/posts`; POST `/groups/{groupId}/proposals`; PUT `/groups/{groupId}/proposals/{id}/decision`; GET, POST `/groups/{groupId}/proposals/{id}/photo`; PUT `/groups/{groupId}/proposals/{id}/vote`; GET `/groups/{groupId}/reports`; POST `/groups/{groupId}/reports/{reportId}/resolve`; POST `/groups/{groupId}/tasks`; PUT `/groups/{groupId}/tasks/{id}`; GET `/groups/{groupId}/workspace`; GET, DELETE `/groups/{id}`; POST `/groups/{id}/join`; POST `/groups/{id}/join-code`; GET `/groups/{id}/members`; PUT, DELETE `/groups/{id}/members/{userId}`; GET, PUT `/me/public-profile`; GET `/messages`; POST `/messages/report/{messageId}`; GET, POST `/messages/{other}`; PUT, DELETE `/posts/{id}`; GET, POST `/posts/{id}/comments`; PUT, DELETE `/posts/{id}/like`; GET, POST `/posts/{postId}/exchanges`; GET, POST `/posts/{postId}/photo`; POST `/reports`; PUT, DELETE `/users/{id}/block`; PUT, DELETE `/users/{id}/follow`; GET `/users/{id}/profile`.

**content**: GET, POST `/admin/articles`; PUT `/admin/articles/{id}`; POST `/admin/challenges`; GET `/admin/flags`; PUT `/admin/flags/{key}`; POST `/admin/species`; PUT `/admin/species/{id}`; GET `/articles`.

**csr**: GET, POST `/organizations/{orgId}/programmes`; GET, POST `/organizations/{orgId}/programmes/{id}/projects`; GET `/organizations/{orgId}/programmes/{id}/report.csv`; GET `/projects/{projectId}/sponsorships`; PUT `/projects/{projectId}/sponsorships/{programmeId}`.

**dashboard**: GET `/dashboard`; GET `/home/feed`.

**design**: GET, POST `/companion-planting`; GET, POST `/gardens/{gardenId}/designs`; PUT, DELETE `/gardens/{gardenId}/designs/{id}`; PUT `/gardens/{gardenId}/designs/{id}/background`; POST `/gardens/{gardenId}/layout-suggestion`.

**engage**: GET `/badges`; GET `/challenges`; PUT, DELETE `/challenges/{id}/membership`.

**explore**: GET `/citizen-science/nearby`; GET, POST `/places`; DELETE `/places/{id}`; PUT `/places/{id}/favourite`; POST `/places/{id}/visits`; GET, POST `/places/{placeId}/photos`; GET, DELETE `/places/{placeId}/photos/{id}`.

**garden**: GET, POST `/gardens`; POST `/gardens/invitations/accept`; GET, POST `/gardens/{gardenId}/equipment`; DELETE `/gardens/{gardenId}/equipment/{id}`; GET, POST `/gardens/{gardenId}/goals`; POST, PUT `/gardens/{gardenId}/goals/{id}/progress`; GET `/gardens/{gardenId}/health-score`; GET, POST `/gardens/{gardenId}/photos`; DELETE `/gardens/{gardenId}/photos/{id}`; GET `/gardens/{gardenId}/photos/{id}/content`; GET `/gardens/{gardenId}/planting-windows`; GET `/gardens/{gardenId}/weather`; GET, POST `/gardens/{gardenId}/zones`; DELETE `/gardens/{gardenId}/zones/{id}`; GET, PUT, DELETE `/gardens/{id}`; POST `/gardens/{id}/invitations`; GET `/gardens/{id}/members`; DELETE `/gardens/{id}/members/{userId}`; GET, PUT `/plants/{plantId}/growth-stage`.

**growing**: GET `/food-plan`; POST `/gardens/{gardenId}/beds`; POST `/gardens/{gardenId}/compost`; POST `/gardens/{gardenId}/compost/{batchId}/finish`; POST `/gardens/{gardenId}/expenses`; GET `/gardens/{gardenId}/food`; GET `/gardens/{gardenId}/growing`; POST `/gardens/{gardenId}/microgreens`; POST `/gardens/{gardenId}/microgreens/{id}/harvest`; POST `/gardens/{gardenId}/seeds`; POST `/gardens/{gardenId}/soil-tests`; POST `/plants/{plantId}/harvests`.

**health**: GET `/consultations/open`; POST `/consultations/{id}/answer`; GET, POST `/plants/{plantId}/health`; GET, POST `/plants/{plantId}/health/consultations`; POST `/plants/{plantId}/health/photo`; PUT `/plants/{plantId}/health/{id}/outcome`.

**impact**: GET `/impact`; GET `/impact/community`.

**iot**: GET, POST `/gardens/{gardenId}/devices`; DELETE `/gardens/{gardenId}/devices/{id}`; POST `/gardens/{gardenId}/devices/{id}/commands`; GET, PUT `/gardens/{gardenId}/devices/{id}/control`; GET `/gardens/{gardenId}/devices/{id}/readings`; POST `/gardens/{gardenId}/devices/{id}/rules`; DELETE `/gardens/{gardenId}/devices/{id}/rules/{ruleId}`; POST `/gardens/{gardenId}/devices/{id}/simulate`; GET `/gardens/{gardenId}/insights`; GET `/iot/commands`; POST `/iot/commands/{id}/done`; POST `/iot/readings`.

**journal**: GET `/briefing/weekly`; GET, POST `/journal`; GET `/journal/summary`; POST `/journal/summary/ai`; GET `/journal/timeline`; DELETE `/journal/{id}`.

**kids**: GET, POST `/kids`; DELETE `/kids/{id}`; POST `/kids/{id}/activities`; PUT `/kids/{id}/allowed`.

**market**: GET `/admin/commission`; POST `/admin/commission/{businessId}/{month}`; GET `/admin/qualifications`; PUT `/admin/qualifications/{id}`; GET, POST `/admin/restricted-species`; POST `/market/businesses`; GET `/market/businesses/mine`; GET, PUT `/market/businesses/{id}`; GET `/market/businesses/{id}/commission`; POST `/market/businesses/{id}/commission/{month}/pay`; PUT `/market/businesses/{id}/currency`; GET, PUT `/market/businesses/{id}/delivery-fee`; GET `/market/businesses/{id}/figures`; GET, POST `/market/businesses/{id}/listings`; PUT `/market/businesses/{id}/listings/{listingId}`; GET, PUT `/market/businesses/{id}/profile`; POST `/market/businesses/{id}/quotes`; GET `/market/businesses/{id}/reviews`; GET, POST `/market/businesses/{id}/slots`; GET `/market/listings`; GET `/market/nearby`; GET, POST `/market/orders`; POST `/market/orders/{id}/actions`; PUT `/market/orders/{id}/delivery`; POST `/market/orders/{id}/payment-link`; POST, PUT `/market/orders/{id}/return`; POST `/market/orders/{id}/review`; GET `/market/orders/{id}/summary`; GET `/market/orders/{id}/tracking`; GET `/market/quotes`; POST `/market/quotes/{id}/accept`; POST `/market/quotes/{id}/decline`; GET, POST `/market/quotes/{id}/messages`; PUT `/market/quotes/{id}/offer`; PUT `/market/reviews/{id}/reply`; GET `/market/sales`; POST, DELETE `/market/slots/{slotId}/booking`; POST `/payments/razorpay/webhook`.

**notification**: POST, DELETE `/me/push-tokens`; GET `/notifications`; GET, PUT `/notifications/preferences`; POST `/notifications/read-all`.

**org**: GET, POST `/organizations`; POST `/organizations/join-by-code`; GET `/organizations/{id}`; GET `/organizations/{id}/dashboard`; POST `/organizations/{id}/join-code`; GET `/organizations/{id}/members`; PUT, DELETE `/organizations/{id}/members/{userId}`; GET `/organizations/{id}/report.csv`; GET, POST `/organizations/{orgId}/classes`; GET, POST `/organizations/{orgId}/classes/{classId}/activities`; PUT `/organizations/{orgId}/classes/{classId}/activities/{activityId}/teams/{teamId}`; GET, POST `/organizations/{orgId}/classes/{classId}/teams`.

**photo**: GET, POST, DELETE `/attachments/{kind}/{id}`; DELETE `/photos/{id}`; GET `/photos/{id}/content`; GET, POST `/plants/{plantId}/photos`.

**plan**: PUT `/admin/users/{id}/plan`; GET `/me/plan`.

**plant**: GET, POST `/gardens/{gardenId}/plants`; GET, PUT, DELETE `/plants/{id}`; POST `/plants/{id}/events`; POST `/plants/{id}/measurements`; GET, POST `/plants/{id}/notes`.

**profile**: GET, PUT `/me`; GET `/me/analytics-consent`; GET `/me/id`; GET, PUT `/me/space`; PUT `/me/space/light`; POST `/me/space/photos`; GET, DELETE `/me/space/photos/{id}`; POST `/me/space/photos/{id}/read`; GET `/me/starting-plan`.

**recommend**: GET `/recommendations`.

**restore**: PUT `/activities/{id}/attendance/{userId}`; GET, POST `/activities/{id}/jobs`; PUT `/activities/{id}/jobs/{jobId}/assignee`; POST `/activities/{id}/jobs/{jobId}/done`; PUT, DELETE `/activities/{id}/signup`; GET `/activities/{id}/volunteer-profiles`; GET `/activities/{id}/volunteers`; GET, PUT `/admin/experts`; GET, POST `/projects`; GET, PUT `/projects/{id}`; PUT `/projects/{id}/status`; GET, POST `/projects/{id}/team`; GET, POST `/projects/{id}/updates`; GET, POST `/projects/{projectId}/activities`; GET, POST `/projects/{projectId}/impact`; GET, POST `/projects/{projectId}/impact/{claimId}/evidence`; PUT `/projects/{projectId}/impact/{claimId}/review`; POST `/projects/{projectId}/ledger`; POST `/projects/{projectId}/milestones`; POST `/projects/{projectId}/milestones/{id}/complete`; GET `/projects/{projectId}/people`; GET `/projects/{projectId}/plan-board`; POST `/projects/{projectId}/risks`; POST `/projects/{projectId}/risks/{id}/close`; GET, POST `/projects/{projectId}/sites`; GET, PUT `/projects/{projectId}/sites/{siteId}/assessment`; GET, POST `/projects/{projectId}/sites/{siteId}/plans`; POST `/projects/{projectId}/sites/{siteId}/reviews`; GET `/projects/{projectId}/sites/{siteId}/species-suggestions`; GET `/projects/{projectId}/stages`; GET `/projects/{projectId}/survival`; POST `/projects/{projectId}/template`; GET, POST `/projects/{projectId}/trees`; GET `/projects/{projectId}/trees/export`; GET `/projects/{projectId}/trees/summary`; PUT `/projects/{projectId}/trees/{treeId}/caretaker`; POST `/projects/{projectId}/trees/{treeId}/checks`; POST `/projects/{projectId}/trees/{treeId}/events`; GET `/projects/{projectId}/trees/{treeId}/history`; POST `/projects/{projectId}/trees/{treeId}/replacement`; GET `/reviews/pending`; POST `/reviews/{id}/decision`; GET, PUT `/volunteer-profile`; GET `/volunteering`; GET `/volunteering/matches`.

**species**: GET `/species`; GET `/species/{id}`; GET, PUT `/species/{id}/details`; GET `/taxonomy`; GET, POST `/topics`; DELETE `/topics/{id}`; GET, POST `/topics/{id}/photo`.

**support**: GET `/admin/support`; GET, POST `/admin/support/{id}`; GET, POST `/support`; GET, POST `/support/{id}`.

**task**: GET, POST `/tasks`; DELETE `/tasks/{id}`; POST `/tasks/{id}/complete`.
