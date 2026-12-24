package dev.egermeister.decksy.reminders

import kotlin.time.Duration
import kotlinx.coroutines.withTimeoutOrNull

/** Own timeout recovers scheduling. Parent cancellation still propagates. */
internal suspend fun runReminderWork(
    timeout: Duration,
    recover: () -> Unit,
    finish: () -> Unit,
    action: suspend () -> Unit,
) {
    try {
        val completed =
            withTimeoutOrNull(timeout) {
                action()
                true
            }
        if (completed == null) recover()
    } finally {
        finish()
    }
}
