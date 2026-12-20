---
id: decksy-build
paths:
  - "**/*.gradle.kts"
  - "gradle/*.toml"
  - ".github/workflows/*.yml"
  - ".github/workflows/*.yaml"
---

Check module direction, version catalog use, task coverage and whether a broken check can falsely pass. Flag exposed secrets, untrusted PR code running with write access or signing credentials, and unintended publishing or merges. Do not duplicate mechanical formatting findings already reported by CI.

Report actionable issues introduced by the diff. Explain the effect and the smallest practical fix in English. Respect staged rollout and the owner's manual merge policy.
