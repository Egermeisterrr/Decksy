# Delivery plan

[GitHub Issues](https://github.com/Egermeisterrr/Decksy/issues) are authoritative for live status. This is the initial dependency order. A task may start when its dependencies have landed. Work on one PR at a time for simpler owner review. Read [AGENTS.md](../AGENTS.md) first.

## Infrastructure

| Issue | Depends on | Suggested branch |
|---|---|---|
| [#1 · Project bootstrap](https://github.com/Egermeisterrr/Decksy/issues/1) | None | `tech_project_docs` |
| [#2 · Set up the four Gradle modules and Hilt](https://github.com/Egermeisterrr/Decksy/issues/2) | #1 | `tech_modules` |
| [#3 · Configure Kotlin and Android quality checks](https://github.com/Egermeisterrr/Decksy/issues/3) | #2 | `tech_quality_checks` |
| [#4 · Validate the bundled dictionary](https://github.com/Egermeisterrr/Decksy/issues/4) | #1 | `tech_dictionary_validation` |
| [#5 · Run CI, archive debug builds and configure Dependabot](https://github.com/Egermeisterrr/Decksy/issues/5) | #3, #4 | `tech_github_actions` |
| [#6 · Verify PR review and protect main](https://github.com/Egermeisterrr/Decksy/issues/6) | #5 | `tech_branch_protection` |

## MVP

| Issue | Depends on | Suggested branch |
|---|---|---|
| [#7 · Implement spaced repetition and session selection](https://github.com/Egermeisterrr/Decksy/issues/7) | #2 | `feature_session_engine` |
| [#8 · Import the bundled deck into Room](https://github.com/Egermeisterrr/Decksy/issues/8) | #2, #4 | `feature_deck_storage` |
| [#9 · Persist sessions, daily activity and undo](https://github.com/Egermeisterrr/Decksy/issues/9) | #7, #8 | `feature_training_progress` |
| [#10 · Persist preferences and onboarding state](https://github.com/Egermeisterrr/Decksy/issues/10) | #2 | `feature_preferences` |
| [#11 · Build the design system and navigation shell](https://github.com/Egermeisterrr/Decksy/issues/11) | #2, #10 | `feature_navigation_ui` |
| [#12 · Implement local daily reminders](https://github.com/Egermeisterrr/Decksy/issues/12) | #9, #10 | `feature_daily_reminders` |
| [#13 · Implement onboarding and settings](https://github.com/Egermeisterrr/Decksy/issues/13) | #11, #12 | `feature_settings` |
| [#14 · Implement Home and deck progress](https://github.com/Egermeisterrr/Decksy/issues/14) | #9, #11 | `feature_home` |
| [#15 · Implement the flashcard training flow and speech](https://github.com/Egermeisterrr/Decksy/issues/15) | #9, #11, #14 | `feature_training` |
| [#16 · Implement session results and continuation](https://github.com/Egermeisterrr/Decksy/issues/16) | #15 | `feature_results` |
| [#17 · Validate the offline MVP on Android](https://github.com/Egermeisterrr/Decksy/issues/17) | #6, #13, #16 | `tech_mvp_acceptance` |

## After MVP

| Issue | Depends on | Suggested branch |
|---|---|---|
| [#18 · Prepare signed release delivery and v1.0.0](https://github.com/Egermeisterrr/Decksy/issues/18) | #17 | `tech_release_delivery` |
| [#19 · Write the public README after MVP](https://github.com/Egermeisterrr/Decksy/issues/19) | #17 | `tech_readme` |

## Bootstrap handoff

For #1 start from the local Decksy checkout, branch `tech_project_docs`. Extract the archive at repository root including dot directories. Review the diff before staging. Keep the existing Gradle project and application files. The data folder contains only the future library asset until #2. The bootstrap PR may need its description filled manually because the template is not yet on main.

Suggested first Codex task after extraction:

> Work on Egermeisterrr/Decksy issue #1 only. Read AGENTS.md. Keep the extracted stage 2 files on tech_project_docs. Verify links, the five boards, CodeRabbit paths and the 1,000-card JSON. Preserve existing project files. Show the diff summary, commit only the stage 2 files, push that branch and open a PR against main using .github/pull_request_template.md with Closes #1. Do not merge or modify repository settings.

## Review and delivery

- Keep CodeRabbit web settings in place. The archive adds V3 Markdown guidance in `.coderabbit/instructions/` without a root YAML override. Check the effective settings on a matching code change after #1. If automatic review skips a small public repo, request `@coderabbitai review` in a PR comment. [CodeRabbit guide](https://docs.coderabbit.ai/configuration/guides/migrate-to-v3).
- Only the owner performs squash merges. Owner credentials shared with a local agent carry the owner's permissions. The no-merge rule is an instruction, not a separate identity. Use restricted credentials for technical isolation. Do not give CI write permissions for PR builds.
- Required CI starts after #5 has produced real check names. The owner performs #6. PRs may require zero external approvals and still require CI success and resolved discussions.
- See [the acceptance matrix](QA.md), [product spec](SPECIFICATION.md), [architecture](ARCHITECTURE.md), [boards](DESIGN.md) and [later features](BACKLOG.md).
