# Delivery plan

[GitHub Issues](https://github.com/Egermeisterrr/Decksy/issues) are authoritative for live status. Work on one step at a time after the preceding step lands. Read [AGENTS.md](../AGENTS.md) before starting.

| Step | Issue | Depends on | Suggested branch |
|---:|---|---|---|
| 1 | [#1 · Project bootstrap](https://github.com/Egermeisterrr/Decksy/issues/1) | None | `tech_project_docs` |
| 2 | [#2 · Set up modules, quality checks and CI](https://github.com/Egermeisterrr/Decksy/issues/2) | #1 | `tech_project_setup` |
| 3 | [#8 · Build the data layer with Room, DataStore and dictionary import](https://github.com/Egermeisterrr/Decksy/issues/8) | #2 | `feature_data_layer` |
| 4 | [#7 · Implement the learning engine, session progress and streaks](https://github.com/Egermeisterrr/Decksy/issues/7) | #8 | `feature_learning_engine` |
| 5 | [#11 · Build the UI shell, onboarding, settings and reminders](https://github.com/Egermeisterrr/Decksy/issues/11) | #7 | `feature_app_shell` |
| 6 | [#14 · Implement Home and deck progress](https://github.com/Egermeisterrr/Decksy/issues/14) | #11 | `feature_home` |
| 7 | [#15 · Implement flashcard training, speech and results](https://github.com/Egermeisterrr/Decksy/issues/15) | #14 | `feature_training` |
| 8 | [#17 · Test the offline MVP and fix regressions](https://github.com/Egermeisterrr/Decksy/issues/17) | #15 | `tech_mvp_acceptance` |
| 9 | [#18 · Prepare release delivery, v1.0.0 and the public README](https://github.com/Egermeisterrr/Decksy/issues/18) | #17 | `tech_release_delivery` |

Step 1 landed in [bootstrap PR #20](https://github.com/Egermeisterrr/Decksy/pull/20). Step 2 establishes the module and CI infrastructure. The owner verifies the rules for `main` after CI has reported checks. See [build and verification](BUILD.md) for the checks, review configuration and owner verification steps.

Use the [product specification](SPECIFICATION.md), [architecture](ARCHITECTURE.md), [design boards](DESIGN.md) and [acceptance matrix](QA.md) when working on the MVP. The [backlog](BACKLOG.md) covers deferred features.
