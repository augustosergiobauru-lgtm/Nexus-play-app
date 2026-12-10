# Nexus Play Premium V4

Baseline: a667fa67748f629c83d4504b5c2605a8f5ed3d38. Preserve stable/premium-v3-20261210, production backend, users and subscriptions. No paid services without approval.

## Phases
1. Audit existing catalog, authentication, M3U importer and playback; define versioned central API contract with pagination, cache, incremental sync, RLS and subscription/device checks. Keep supplier credentials server-side; never log secrets.
2. Add authorized Xtream adapter alongside M3U, idempotent imports, deduplication, source health, rate limits and rollback. Direct authorized playback; no video proxy by default.
3. Add anime and sports classification, EPG integration, intelligent filters, metadata only from commercially permitted sources with attribution and quota checks.
4. Add parental PIN and improve resume synchronization; evaluate watch-party separately.
5. Regression tests: login, subscriptions, device limit, live/movie/series playback, mini/fullscreen transitions, PiP, multiscreen, Agenda, favorites, resume and catalog performance. Build separate test APK; promote only after approval.

No production migrations or deployments until reviewed. Free-tier feasibility must be measured, not assumed. HypeTV private API is not a dependency. This document is a plan, not implemented functionality.
