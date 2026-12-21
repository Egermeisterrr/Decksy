# Deferred work

The [issue index](ISSUES.md) tracks infrastructure, MVP and release work. The items below do not change the MVP acceptance criteria.

## After MVP acceptance

- Step 9 ([#18](https://github.com/Egermeisterrr/Decksy/issues/18)) covers the signed APK and public README. Verify installation and upgrades before the owner publishes the tagged APK and checksum.
- Write the README after MVP acceptance. Include real light and dark screenshots, features, known limits, architecture, build instructions, CI badges and the download link when published.

## Deck management

- Create, rename, select, edit and delete personal decks. Edit individual cards. Decide how changes affect an active session before implementing.
- Show a list of manually excluded cards with search and Restore. Preserve coverage. Resolve whether the former interval resumes.
- Support EN → RU and RU → EN selection. Track schedules separately per direction so recognition cannot advance recall. Mixed practice remains a proposal. Define ambiguity handling for Russian prompts and prevent English auto-speech from leaking answers.

## Import and content

- Paste words or translation pairs. Detect separators, preview parsed values, flag duplicates and support optional translation with explicit data-sharing choices.
- Create a dedicated everyday expressions deck. Consider a second vocabulary pack and focused phrasal verbs or work English later.
- Retain stable IDs when curating the current pack. Review vocabulary quality independently from structural validation. Before any license decision, consider code and content separately.
