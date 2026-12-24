package dev.egermeister.decksy.domain

import dev.egermeister.decksy.domain.settings.SettingsWriteGuard
import kotlinx.coroutines.async
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
class SettingsWriteGuardTest {
    @Test fun acceptedWritesRetainTheirOrderAcrossOwners() = runTest {
        val guard = SettingsWriteGuard()
        val first = guard.acceptWrite()
        val second = guard.acceptWrite()
        val nextOwner = async { guard.awaitTurn(second) }
        val answer = async { guard.awaitAcceptedWrites() }
        runCurrent()
        assertFalse(nextOwner.isCompleted)
        assertFalse(answer.isCompleted)
        guard.finishWrite(first)
        runCurrent()
        assertTrue(nextOwner.isCompleted)
        assertFalse(answer.isCompleted)
        guard.finishWrite(second)
        runCurrent()
        assertTrue(answer.isCompleted)
    }
}
