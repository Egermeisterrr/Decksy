package dev.egermeister.decksy.reminders

import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ReminderWorkTest {
    @Test fun ownTimeoutRecoversAndFinishes() = runTest {
        var recovered = 0
        var finished = 0
        runReminderWork(9.seconds, { recovered++ }, { finished++ }) { awaitCancellation() }
        assertEquals(1, recovered)
        assertEquals(1, finished)
    }

    @Test fun parentCancellationFinishesAndPropagates() = runTest {
        var recovered = false
        var finished = false
        var cancelled = false
        try {
            runReminderWork(9.seconds, {
                recovered = true
            }, { finished = true }) { throw CancellationException("parent") }
        } catch (_: CancellationException) {
            cancelled = true
        }
        assertTrue(cancelled)
        assertTrue(finished)
        assertEquals(false, recovered)
    }
}
