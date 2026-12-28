# Decksy · MVP specification

Learn English in short offline sessions. Decksy has one bundled deck, personal decks, bidirectional practice and an English interface. No accounts, network dependency, categories, quiz modes or mastery percentages. See [visual references](DESIGN.md) and [deferred work](BACKLOG.md).

## 1. Entry and settings

On first launch show the Decksy mark, Set your daily goal and chips for 10, 20, 30, 50 and 100 cards. Select 20 initially. Daily reminder is off, with disabled Reminder time showing 19:00 local. Enabling reminders allows a time selection and the platform notification request when needed. Denial must never block study. Start learning saves the selection, completes onboarding once and opens Home. Back from Home must not reopen setup.

Settings opens from the gear. Persist changes immediately. Repeat goal and reminder controls, plus Auto pronunciation (on) and Theme (System, Light, Dark). Apply theme changes without losing the session. A disabled reminder leaves its saved time visible and inactive. No permission prompts on a routine cold start.

## 2. Home

- Today shows the local day's counted answers and goal. The ring saturates at 100%, while the number continues to 30/20 and beyond. Monday-first week dots mark completed dates only.
- Until today's goal is reached, show yesterday's consecutive completed days and a gray flame. A missed yesterday means zero. At the threshold include today and switch to orange. Extra work never adds a second day. No flame animation. Recompute on return, date change and midnight while visible.
- The selected deck tile opens Decks. Show distinct cards ever rated or excluded over the selected deck size and a rounded whole percentage. Do not display 100% until every card has been seen. Repetitions never increase coverage. Undo of a first exclusion can reverse coverage.
- Choose EN → RU (default), RU → EN or Mixed below the deck tile. Remember the choice and refresh the preview. Changing the practice mode of a deck with an unfinished session requires confirmation. Cancel or dismissal leaves it intact. Confirmation ends the session and preserves only earned credit. Reuse the selected mode for 10 more cards.
- Preview the planned session split, e.g. `7 reviews · 3 new`. The next session must use that plan if the inputs have not changed. Keep `Start 10 cards` even when resuming an interrupted ten-card session. An active session takes precedence over generating a new one.
- Show a loading state during first import. On failure expose Retry while preserving prior data. A fully seen deck stays playable through reviews.

## 3. Session composition

A normal exercise contains ten distinct eligible card IDs. Determine eligibility, scheduling and newness independently for each direction. Excluding one direction leaves the other eligible. Count distinct IDs across both directions for Seen. All answers share daily credit and streaks.

In Mixed, reserve up to three new IDs across both directions, aim for a 5/5 split and fill shortages from the other direction. Never select both directions of one ID in a session. Save each slot’s direction with its order and newness. A review is due at or after its stored instant. The shipped order interleaves approximate difficulty and is the learning order for new cards.

1. Reserve up to three new cards, or all remaining new cards if fewer than three.
2. Fill open slots with due cards. Prioritize failed cards due again, then other due cards. Within each group take oldest due time first, then stable ID.
3. Fill any gaps with additional new cards in learning order.
4. Only then add early reviews, taking the least recently seen first, then earliest due time and stable ID.
5. Shuffle the selected IDs once, save order and new/review flags. A restart, rotation or returning Home must not reshuffle. Never repeat within the same exercise, even if an interval expires.

| Available new | Due | New selected | Due selected | Early selected if available |
|---:|---:|---:|---:|---:|
| 1000 | 0 | 10 | 0 | 0 |
| 100 | 4 | 6 | 4 | 0 |
| 100 | 50 | 3 | 7 | 0 |
| 2 | 4 | 2 | 4 | 4 |
| 0 | 0 | 0 | 0 | 10 |

## 4. Training

Show close, current position out of actual planned length, progress and the card. No daily progress, streak or settings. The front shows the English term, speaker, Tap to flip and `I already know this word` below. The back shows the term, speaker, Russian translation and an English example with the exact highlight in bold. No sentence translation or interval hints. Tap the card body to toggle sides. The speaker and actions consume their own taps. No swipe grading.

For RU → EN, show the Russian translation and optional context on the front. Hint reveals word initials and blanks without flipping or affecting ratings. Keep the term, example and audio out of the front and its accessibility tree. Use the same English answer side and rating actions in both directions.

With auto pronunciation enabled, speak the English term once when it first appears in the slot, on entry for EN → RU and on reveal for RU → EN. Flips and recomposition must not replay speech. Manual playback always works when a voice is available. Prefer an offline en-US voice. If absent, keep learning usable and explain unavailability on tap. Stop obsolete playback and release TTS on leaving training.

- Again, Hard and Got it are available only on the back. A committed rating advances exactly one slot. Persist before advancing. Reject duplicate submissions for the same slot. A failed write leaves a retryable card without adding credit.
- Excluding is a separate action. Count it once toward the exercise, day and Seen. Keep that direction out of later plans until restored. Do not replace it or rate it. Keep the original three-new quota at planning time only.
- Offer `Marked as known` with Undo. Undo restores the previous card and its earlier progress, exclusion flag and original day's counts. It cannot reverse a later answer. If this was the last slot, allow Undo on Results and restore training. After the Undo window closes, restore either direction from the deck’s Excluded tab.
- Close or Back saves the current unanswered slot and returns Home. Starting again resumes the same exercise. A completed exercise cannot be graded twice.

## 5. Spaced repetition

Levels are internal. Use elapsed durations from the actual answer instant. A day here is 24 hours. Store all instants consistently. A null due time on an unseen card does not make it an early review.

| Level | 1 | 2 | 3 | 4 | 5 | 6 | 7 | 8 |
|---|---|---|---|---|---|---|---|---|
| Interval | 5 min | 4 h | 1 day | 3 days | 5 days | 10 days | 21 days | 45 days |

| Situation at answer time | Again | Hard | Got it |
|---|---|---|---|
| New | 1 | 2 | 3 |
| Due | 1 | max(1, level − 1) | min(8, level + 1) |
| Early | 1 | max(1, level − 1) | Keep level and original due instant |

For every numeric result set the next due instant to answer time plus that level's interval. Always update review history and daily credit, including early successes. Example: a first Got it on Monday 09:00 UTC is due Tuesday 09:00 UTC. An early Got it Monday evening leaves Tuesday unchanged. A due Got it on Tuesday at 09:00 advances to level 4, due Friday 09:00 UTC.

## 6. Results

| Daily outcome | Heading | Flame |
|---|---|---|
| Still short | Nice work! | Gray |
| First reaches the goal in this session | Goal reached! | Orange |
| Goal already met before the session | Great job! | Orange |

Show the day total separately from This session. Count Again, Hard and Got it, plus Already known only when positive. Their sum equals the number of committed slots. Done is always primary and returns Home. Back does the same. The secondary action opens a fresh exercise and shows its available card count. Hide it when no cards are eligible. Remove completed training from the back stack.

## 7. Reminders

Schedule approximately at the selected local time. No exact delivery promise. Recheck notification permission, enabled state, day and current progress at delivery. If no cards were rated, invite the user to practice. For partial progress include the remaining count with correct pluralization. Never remind after goal completion. Tap leads to Home. Reschedule across reboots, time and time-zone changes. See [implementation notes](ARCHITECTURE.md).

## 8. Proposed defaults for edge cases

These details were unspecified. Use as testable defaults pending owner feedback.

- Freeze a day's goal on its first credited answer. Before that, changes apply immediately. Afterward show that the new goal starts tomorrow. Preserve historical goals. Credit each answer to its local date, never move completed events when changing zone. A session crossing midnight retains order. Evaluate Results for the last answer's day.
- During resume show the original plan split. Reopen on the unanswered front. The Undo window ends at snackbar dismissal, the next accepted action or leaving the flow. Undo can reverse a just-earned streak day.
- With only 1–9 eligible cards shorten the exercise and use the actual count in labels. With zero, disable study and explain that no active cards remain. Do not create progress or send unusable reminders. An empty personal deck offers Add card.
- Discard a reminder for an earlier calendar date. If the device starts after today's chosen time, schedule the next future occurrence. Do not send catch-up notifications. Use the first valid instant after a DST gap and only the first occurrence of an overlapping time.

## 9. Deck management

- Decks lists the built-in and personal decks with per-deck Seen counts. Select a row to return Home with that deck selected. Use its details action to open Cards and Excluded. Keep one unfinished session per deck and resume the selected deck’s plan.
- Both tabs search English terms and Russian translations. Excluded lists a separate restorable entry for each excluded direction. Restoring marks that direction due immediately, keeps any prior level and leaves Seen, existing plans and daily credit intact. A restored card with no review level receives its initial level on the first rating.
- Create, rename and delete personal decks offline. Require an English term and a Russian translation on personal cards. An example and reverse context are optional. Editing preserves identity and schedule. Replace a word by adding a new card.
- Ask before editing or deleting a card in an unfinished plan. Confirming ends that plan and retains earned credit. Deleting a deck removes its cards, practice progress and sessions after confirmation. If it was selected, Home falls back to Everyday English. Daily credit and streak history are shared across decks and survive deletion.
