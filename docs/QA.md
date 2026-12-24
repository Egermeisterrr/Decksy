# Acceptance matrix

These are planned checks. Record actual results in the corresponding PR. A stage 2 document or board is not evidence that the app passed.

See the [D08 verification report](qa/D08.md) for executed checks, screenshots and remaining acceptance gaps.

| ID | Exercise | Expected result |
|---|---|---|
| Q01 | Clean start in airplane mode, import twice | Exactly 1,000 stable cards. Second import preserves progress. No online dependency. |
| Q02 | Deny notifications on setup, choose 20, tap Start learning, then restart | Home appears directly, time disabled, speech on and System theme selected. |
| Q03 | Start with 0, 4 and 20 due cards and ample new material | 10, 6 and 3 new respectively. No duplicate or excluded card. |
| Q04 | Start with two new cards, four due cards and at least four cards eligible for early review, then study a fully seen deck | First plan fills four early slots. A fully seen deck still offers reviews. |
| Q05 | Answer each first rating at a fixed instant | Due after 5 minutes, 4 hours and 24 hours respectively. Test 1 ms before, at and after due. |
| Q06 | Apply all ratings at levels 1–8 and repeat early | Again resets. Hard floors at 1. Due success caps at 8. Early success preserves due time. |
| Q07 | Double tap, cancel mid-write, simulate DB failure | At most one credit per slot. History, totals, schedule and cursor agree after reopening. |
| Q08 | Background after three answers, kill process and relaunch | Same session order, fourth card, three persisted credits. Home button still Start 10 cards. |
| Q09 | Exclude new and previously seen terms, Undo each, including last slot | No replacement. Exactly one daily credit until undone. Correct unique coverage. No stale Undo. |
| Q10 | Flip twice, rotate, replay, disable autoplay and remove offline voice | No duplicate speech. Replay works with voice installed. Missing voice never blocks grading. |
| Q11 | Complete 10, 20 and 30 cards against 20 after five completed days | Gray 5, orange 6, orange 6. Ring caps at full. Correct title and session breakdown totaling ten each time. |
| Q12 | Skip a day, change goal after a credit, cross midnight mid-session | Streak resets. Historical targets stay fixed. Only new answers count on new date. |
| Q13 | Tap Done, Back and 10 more cards, including fast repeats | No duplicate sessions or return to an already credited card. |
| Q14 | Disable reminder, deny notification permission, complete goal before delivery | No reminder under any of these conditions. Time row inactive when off. |
| Q15 | Boot, unlock without launching, adjust time zone and cross DST | One next local occurrence. No duplicate or catch-up alerts. Tap opens Home. Distinguish force-stop from process death. |
| Q16 | Test long phrase and translation, enlarged text, screen reader, both themes | No clipping, no answer exposed before flip, meaningful action names and visible focus. |
| Q17 | Corrupt seed and retry, simulate zero and seven eligible cards | No partial import, safe Retry, empty-state explanation or seven distinct slots. |
| Q18 | Upgrade an installed build with changed deck wording and unchanged IDs | Old progress, exclusions and pending session survive. |

## Automation and sign-off

- JVM first. Use JUnit, kotlinx-coroutines-test, Turbine and small fakes. Use MockK where fakes obscure the assertion. Inject time, zone and randomness.
- Room instrumentation for rollback, migration and restart. Compose UI tests for the main journey. Run device checks separately until emulator CI is in scope.
- For step 8 ([#17](https://github.com/Egermeisterrr/Decksy/issues/17)), record commit, API level, device, theme, test IDs, observed outcome and linked bugs. Exercise API 29 and a recent Android release. Use an Android Emulator for speech and reboot checks; physical devices are excluded from development verification. Follow the [testing environments](BUILD.md#testing-environments) and report unavailable capabilities. Never mark unrun checks as passed.
