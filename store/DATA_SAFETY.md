# Answers for Apple App Privacy and Google Data Safety (mobile app)
Draft from the code. Check again against the deployed configuration before submitting.

| Data | Collected | Why | Linked to user | Shared / tracking |
|---|---|---|---|---|
| Email, name | Yes | Account | Yes | No tracking |
| Photos (camera) | Yes, when taken | Plant timeline, observations | Yes | AI service only if the user allows it (web identification) |
| User content (journal, observations, records) | Yes | App function | Yes | Observations visible to others only when shared |
| Push token | Yes, if reminders are on | Reminders | Yes | Push service |
| Location | Not by the mobile app | | | |
| Advertising ID, analytics SDKs | Not collected | | | |

Encrypted in transit: yes, when the server is served over HTTPS. Deletion: in the app and at `/delete-account`.
