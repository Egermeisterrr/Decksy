---
id: decksy-storage
paths:
  - "data/**/*.kt"
  - "data/schemas/**/*.json"
---

Check transaction boundaries, concurrent submissions, stale undo, stable IDs on import and migration safety. Verify that a crash cannot leave partial daily credit or erase progress. Check handling of malformed input, cancellation and dispatchers. Flag destructive migration, UI imports and exposure of DAOs to presentation. Request a minimal reproducer for any suspected race.

Report actionable issues introduced by the diff. Explain the effect and the smallest practical fix in English. Respect staged rollout and the owner's manual merge policy.
