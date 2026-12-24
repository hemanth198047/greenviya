# Known issues
- No automated tests (deferred by owner).
- Care and dashboard requests can call the weather provider once per garden location when the cache is cold.
- Care engine weather adjustment applies when a task is completed; earlier due dates do not move on forecast changes.
- Scheduled notifications assume a single API instance.
- See the notes column in IMPLEMENTATION_STATUS.md for per-feature gaps.
- Registration has no age check and Community is open to every account. Resolve before any public launch.
- Removing content by auto-hide needs a site moderator screen (batch 5) to review places and observations.
- A sensitive species that is not on the short list, not flagged and not suggested by anyone shows a coarse location.
- Account deletion passes owned groups to another member.
