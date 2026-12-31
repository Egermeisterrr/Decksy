# Android architecture

## Modules and target responsibilities

The application uses namespace and application ID `dev.egermeister.decksy`, minSdk 29, compile/target 37 and JVM bytecode level 11. See [build and verification](BUILD.md) for the Gradle runtime JDK and CI. The table describes the responsibilities of the four modules as the MVP is built.

| Gradle module | Dependencies inside Decksy | Responsibility |
|---|---|---|
| `:app` Android application | presentation, data, domain | Hilt application and activity, composition root, alarms, notification channel, receivers |
| `:presentation` Android library | domain | Compose Material 3, design system, Navigation 3, MVI, TTS, feature packages |
| `:domain` Kotlin/JVM | none | Models, interfaces, use cases, pure selection, repetition and streak rules |
| `:data` Android library | domain | Room, DataStore, Kotlinx Serialization, seed assets, repository bindings |

Use Kotlin DSL, Gradle wrapper, `gradle/libs.versions.toml`, Hilt and KSP. No convention plugin or separate feature modules initially. Prefer `implementation` and internal visibility. Keep Android SDK, Room, JSON and Hilt APIs out of domain. Bind pure domain constructors in DI providers where needed.

The shell ViewModel imports the bundled deck through the domain `DeckRepository` contract and exposes loading, retry and availability state. Hilt binds it to Room in `:data`. Onboarding is completed atomically in DataStore; the restorable Navigation 3 stack replaces setup with one Home entry. Entry decorators retain saved state and scope Hilt settings ViewModels to each destination. Home observes persisted progress and the repository preview, and starts or resumes training by session ID. `SettingsRepository` exposes preferences from one DataStore file. TrainingRepository is backed by Room transactions for ordered plans, grading, daily credit and one-step exclusion Undo. Pure LearningEngine rules in domain implement selection and scheduling; streaks are derived from day history.

## Boundaries

- Within presentation use `feature.onboarding`, `feature.home`, `feature.decks`, `feature.training` (includes results), `feature.settings`, `designsystem`, `navigation`, `mvi`, `tts`. Screens receive callbacks and immutable UI models. No direct feature-to-feature imports for navigation.
- Domain owns DeckRepository, TrainingRepository and SettingsRepository contracts. DeckManagementRepository owns deck selection, personal content mutations and restoration. Define a ReminderScheduler port for scheduling requests implemented in app. Prefer observable Flow for reads and suspending functions for writes. Simple preferences can use the contract directly. Put policy in use cases such as StartTraining, SubmitAnswer, UndoExclusion and ObserveHomeProgress.
- Inject Clock, current ZoneId provider and a testable source of randomness. Keep algorithms free of I/O. Use actual instants for intervals, calendar dates for streaks. Do not cache the system zone for the lifetime of the app.
- Data maps storage models to domain. Use Room transactions for operations that must commit together. Do not expose DAO, Context or Entity to screens. Never assume a transaction covers DataStore and Room.

## Presentation contract

Preference write queues finish accepted edits after their entry is cleared, then close their worker scope. Settings observations refresh at local midnight and on resume. Settings read failures surface a retry action without substituting defaults or reopening onboarding. The shell owns the startup preference observation; the shell reconciles reminders through the domain port on visible lifecycle resume and relevant successful preference changes. Activity owns only Android window integration.


Use one `onIntent` entry per screen ViewModel, a small shared BaseViewModel for read-only StateFlow and Channel effects, and pure reducers for complex training transitions. StateFlow update lambdas may rerun. Keep I/O, randomization, navigation and analytics outside them. A single collector receives transient effects via `receiveAsFlow()`. Persist information required for recovery, including completed session ID, instead of relying on a one-off event.

Compose routes collect with `collectAsStateWithLifecycle()`. A screen accepts state and callbacks for previews and tests. Use serializable Navigation 3 keys and a restorable back stack. Scope Hilt ViewModels to entries with saved-state and ViewModelStore decorators. Pass only IDs. Reconcile restored routes against persisted status. Replace training with results on completion. Pop to Home on Done. Preserve only one Home entry.

Home combines settings, persisted study days and deck coverage with an injected clock and current zone. It refreshes on resume, at local midnight and at most one minute after a time or zone change while visible. A credited day's stored goal takes precedence over the current preference. Its Monday-first week and static streak use completed calendar dates; the daily ring caps at one while the count stays uncapped. Coverage rounds to a whole percentage but reaches 100 only when every active card has been seen. The session split and button count use the full repository preview, including answered slots when resuming an active plan. Start is serialized in the Home ViewModel and passes the committed session ID to navigation; storage failures expose Retry without changing progress.

Own TextToSpeech at the training route via a lifecycle-aware adapter. Account for asynchronous initialization and obsolete callbacks. Gate autoplay by session and slot identity, even after configuration changes. Cancel previous utterances, release via shutdown on disposal and avoid Activity references in long-lived objects. Use an installed offline English voice. Add the Android TTS service query where required.

## Room schema

| Table | Identity and relevant fields |
|---|---|
| Deck | deckId, contentVersion, sourceLanguage, targetLanguage, name, practiceMode, personal, selected |
| Card | deckId + cardId, term, translation, example, highlight, partOfSpeech, level, ordinal, retired, reverseHint |
| CardProgress | deckId + cardId + direction, seenAt, excluded, reviewLevel, dueAt, lastSeenAt, lastRating |
| StudySession | sessionId, deckId, direction, status, nextSlot, startedAt, finishedAt |
| SessionSlot | sessionId + index, unique card per session, cardId, direction, originallyNew, answer, answeredAt, localDate, undo snapshot, attempt revision, hintRevealed |
| StudyDay | localDate, goalSnapshot, creditedCount, reminder status |

`level` on Card is editorial difficulty. `reviewLevel` is the separate internal repetition state. Schema v4 adds a nullable reverse hint and defaults both deck mode and slot direction to EN_TO_RU. Schema v5 stores the letter hint on the slot, initially hidden. Undo creates a fresh attempt with its hint hidden. Schema v6 adds deck ownership and selection flags whose defaults preserve existing bundled rows. The session direction stores the selected mode, including MIXED. Each slot stores only its actual direction. Mode changes and ending a confirmed active session commit together in Room. ENDED sessions retain their history and cannot be resumed or graded. Instants use epoch milliseconds and local days use ISO dates. Keep schema migrations explicit and check in the [exported schemas](../data/schemas/). A goal snapshot in Room is independent of the current daily goal in Preferences DataStore. An entry created for a reminder can leave the goal unset until first credit. The snapshot write belongs to the training step.

Deck selection commits in Room, with Everyday English as the fallback when no explicit selection remains. Daily study rows are shared across decks. Card changes that affect an unfinished plan check its confirmed session ID and end it in the same transaction. Retired cards stay available to historical session references. Deleting a personal deck removes its deck-scoped rows in a single transaction, and restoration only changes the selected direction’s exclusion and due time.

### Training write path

1. Read the goal preference for a new day. Serialize preference edits and submissions where needed. In a Room transaction load or create the active plan once. Reuse an existing one. Check current progress before committing a preview.
2. On submit require expected session ID, slot, card ID and persisted attempt revision. Conditionally claim an unanswered current slot, check the affected row count and ignore stale taps. Derive the new state from persisted progress and answer time. Record previous values needed for Undo.
3. Update progress, daily totals and session cursor/status in the same transaction. Mark the final session complete exactly once. Derive breakdown from slots. Publish state from committed records.
4. Undo conditionally restores only the latest exclusion, including the original day, prior due date and session state. Reject stale actions, even across a new session. Recompute the streak from daily history. A failure anywhere rolls back.
5. Keep cancellation cooperative. Never convert cancellation into an ordinary user error. Run blocking I/O off Main. Reconcile after process death from Room even when the previous UI never observed success.

The production training binding injects a UTC Clock, reads the current system ZoneId for every answer and uses a random source only when making a plan. Preview caches a plan while the candidate state and selected IDs are unchanged. Start revalidates it inside the transaction and persists order and original new/review flags. The UI must copy the persisted attempt revision from TrainingSlot into SlotIdentity for every mutation, including dismissUndo when the snackbar closes or the user leaves training/results. Undo increments that slot revision atomically so delayed submit, Undo and dismissal callbacks cannot affect a later attempt. Slot answer history stays in Room; only the latest exclusion retains its previous-progress snapshot. Starting a new exercise invalidates the previous Undo. Room schema v2 adds a default-zero attempt revision using an additive automatic migration from v1. Schema v3 adds an index on session_slots.undoSnapshot so clearing the latest Undo avoids scanning historical slots. Automatic migrations retain plans, progress and Undo snapshots. Exported v1/v2 schemas are preserved under both the historical and current database names. Session reads return full DeckCard content through a slot join, including retired cards; new plans still query only active cards. Session lookups use ID, ordered active-session and EXISTS queries without loading completed-session history.

## Training presentation

Training and Results use a route-scoped TrainingViewModel with immutable state and one intent entry point. Every card action carries the persisted session, slot, card and attempt revision. The model gates writes until it has re-read the committed cursor; a failed write preserves the current side for retry. Undo and dismissal wait behind pending mutations and revalidate the original attempt after the wait; ratings remain gated. A failed Undo write reoffers the same snackbar so dismissal and restoration can be retried. Rating-save errors are separate from Undo-operation errors and remain visible until the learner retries the rating. A restored unanswered slot opens on its front. Routes reconcile the persisted completion flag and replace Training with Results, or Results with Training after final-slot Undo. Done clears the study flow back to one Home entry. Terminal destinations are retained in SavedStateHandle until navigation removes the entry; the repository reuses an active plan after interruption.

TrainingSlot exposes only whether the persisted exclusion snapshot is available, never the storage snapshot itself. The snackbar can therefore recover on Results or recreation. Dismissal and leaving the flow submit the original attempt identity. Starting a new exercise and later accepted answers invalidate Undo in the existing Room transaction.

The training route owns TextToSpeech through TrainingSpeech using application context. It selects an installed offline English voice, preferring en-US, flushes obsolete utterances, stops on pause and shuts down on disposal. A SavedStateHandle autoplay claim includes session, slot and attempt; flipping and configuration changes do not claim it again. Asynchronous initialization waits for a resumed, current slot. Playback errors from obsolete utterances and callbacks after disposal are ignored. Missing offline speech explains itself beside the speaker and brings that message into the viewport, including with large text, without waiting behind the Undo snackbar. Outgoing card speakers are disabled during slot transitions. Results use the final answer's stored local date and the frozen StudyDay goal. The session breakdown comes from committed slots; its credits on that date determine whether the goal was already met before the session.

## Content contract

[Bundled JSON](../data/src/main/assets/decksy_everyday_english.json) · UTF-8 · schemaVersion 1 · version 2 · deckId `decksy.everyday-english.en-ru` · en-US → ru-RU. Read `cards` in array order. Each card contains seven required strings and an optional reverseHint.

| Key | Rule |
|---|---|
| id | Stable UUID. Preserve on wording fixes. Never derive progress identity from position or display text. |
| term | English lemma or short disambiguating phrase, used for speech |
| translation | Russian display string with one sense, potentially multiple close equivalents |
| reverseHint | Optional nonblank Russian context for recall, shown before flipping |
| example | English sentence of 5–12 whitespace-separated words |
| highlight | Exact substring occurring once, equal to term ignoring case |
| partOfSpeech | verb 350, noun 303, adjective 197, adverb 100, phrasal_verb 50 |
| level | A2 150, B1 500, B2 350. Editorial estimates, not certified scores |

Verify the v1 counts and uniqueness before shipping. Keep future deck versions free to change these editorial targets deliberately. Decode and validate before transaction. Seed atomically once per version. Check version again inside the transaction. Update content by stable key without replacing progress or cascading deletes. Retire removed entries while referenced. A bad upgrade must leave the last valid deck intact.

## Personal content and platform services

Keep Android backup and device transfer enabled for the shared Room database, including personal content and learning history. Deleting live rows does not recall earlier platform copies. Use the same Auto pronunciation preference for bundled and personal terms. Both automatic and manual playback pass the English term to the selected Android TTS engine. Offline voice selection does not enforce engine data handling. See the [user-facing explanation](../README.md#personal-decks-and-android-services).

## Daily reminders

`LocalReminderScheduler` implements the domain scheduling port in app. It persists one pending occurrence and the last notified local date in private platform preferences, independently of learning progress. A mutex serializes reconciliation and delivery; the receiver validates the persisted occurrence before claiming a date. A shared settings-write guard orders persisted preference changes, deck selection, deck deletion, card changes, restoration, practice mode switches, answer/Undo transactions and the final eligibility read and notification post. Accepted preference edits register ordered completion tickets synchronously in the UI and drain through a bounded queue after entry removal. Answer transactions await earlier tickets before acquiring the guard, then acquire Room. Reminder delivery waits for earlier tickets, acquires the guard, reads the current day again and rechecks content availability and current time before posting. No caller awaits queued writes while holding the guard. Failures are retained for the shell to report after navigation. Claims precede notification posting for at-most-once delivery after a process restart. A crash between claim and post can omit that day's reminder. Failed rearming attempts register a separate inexact recovery alarm approximately five minutes later; successful reconciliation cancels that recovery token. Alarm registration precedes persisting its occurrence. If AlarmManager itself remains unavailable, registration can still fail and is logged. Settings observations and Activity start reconcile without requesting permission; receiver work has a bounded Kotlin Duration timeout and always finishes its pending result. Its own timeout registers a recovery alarm, while external coroutine cancellation propagates. Pure time rules accept explicit instants and zones, including DST gaps and overlaps. Clock and the current-zone provider are injected.


Use AlarmManager RTC_WAKEUP, `setAndAllowWhileIdle` and an explicit immutable broadcast PendingIntent with stable identity. Reschedule one local occurrence each time. Use the same identity when replacing and canceling. No exact alarm permission, periodic worker or persistent service. The user-selected time is approximate.

Keep the alarm receiver private. Register boot and system time receivers in the manifest, including RECEIVE_BOOT_COMPLETED. Handle BOOT_COMPLETED after unlock, TIME_SET and TIMEZONE_CHANGED. Reconcile at app start and after settings changes. A force stop needs subsequent user interaction. Do not promise delivery while restricted.

Keep receiver work short. For asynchronous reads call goAsync and finish in finally. Re-read settings, compute the next future alarm when enabled even if today's reminder is skipped, validate the scheduled occurrence and check daily state. Reject stale intents and deduplicate by local date. Use a stable notification ID to prevent stacked duplicates. Request POST_NOTIFICATIONS on API 33+ from visible UI on opt-in. Handle channel or system denial. Never undo a committed grade because scheduling or speech failed.

See [QA](QA.md) for executable scenarios and [Issues](ISSUES.md) for implementation order.

## Source organization and tooling

Data separates di, repository, mapper, local.database, local.dao, local.entity, local.preferences and source.deck/dto packages. Domain separates models, repository contracts, learning, reminder, settings, time and usecase code. Room entities and serialized DTOs remain inside data. Training results policy is pure domain code.

Presentation keeps State, Intent and ViewModel in separate files. Feature routes own lifecycle integration. Onboarding has its own feature package. Feature Compose instrumentation belongs to presentation so screen and model internals remain internal. The public presentation surface consists of the application root, theme and shared Android notification-availability policy. Home suspends its expensive observation while its destination is paused. Training reads session and study progress from one Room snapshot for consistent Results.

The shared .editorconfig preserves same-line injected constructors and separate Serializable annotations. Detekt recognizes Compose naming centrally. Preview uses debug-only ui-tooling and pure sample state. Settings permission interaction is isolated in a route adapter which avoids platform calls in inspection mode.
