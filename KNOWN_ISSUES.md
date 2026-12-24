# Known issues
- No automated tests (deferred by owner).
- Care and dashboard requests can call the weather provider once per garden location when the cache is cold.
- Care engine weather adjustment applies when a task is completed; earlier due dates do not move on forecast changes.
- Scheduled notifications assume a single API instance.
- See the notes column in IMPLEMENTATION_STATUS.md for per-feature gaps.
