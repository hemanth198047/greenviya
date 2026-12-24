# Database design
Schema lives in `backend/src/main/resources/db/migration` (Flyway).

- users, profiles, refresh_tokens, audit_logs
- gardens, garden_members (the authorization boundary), garden_invitations
- species (with review_status)
- plants, care_events (client_ref makes retries safe), growth_measurements, care_schedules
- tasks, journal_entries, notifications, notification_preferences, weather_cache
- photos, file_deletions, ai_usage, ai_messages, health_assessments, harvests, expenses, soil_tests, compost_batches

Deleting a garden or user cascades to owned rows. Audit logs keep the user id without a foreign key.

## Retention (proposed, not yet enforced)
Refresh tokens: purge after expiry. Weather cache: 7 days. Audit logs: 1 year.
