# Database design
Schema lives in `backend/src/main/resources/db/migration` (Flyway).

- users, profiles, refresh_tokens, audit_logs
- gardens, garden_members (the authorization boundary), garden_invitations
- species (with review_status)
- plants, care_events (client_ref makes retries safe), growth_measurements, care_schedules
- tasks, journal_entries, notifications, notification_preferences, weather_cache
- photos, file_deletions, ai_usage, ai_messages, health_assessments, harvests, expenses, soil_tests, compost_batches
- groups, group_members, group_bans, posts, comments, post_likes, follows, blocks, reports
- proposals, proposal_votes, group_tasks, group_events, event_rsvps, group_expenses, shared_items
- places, place_favourites, place_visits, observations, identifications, sensitive_taxa
- courses, lessons, quiz_questions, lesson_progress, quiz_attempts

Deleting a garden or user cascades to owned rows. Audit logs keep the user id without a foreign key.

## Retention (proposed, not yet enforced)
Refresh tokens: purge after expiry. Weather cache: 7 days. Audit logs: 1 year.
