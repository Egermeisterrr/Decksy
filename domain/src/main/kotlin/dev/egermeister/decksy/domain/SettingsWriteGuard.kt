package dev.egermeister.decksy.domain

import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** Orders persisted settings changes against the final reminder eligibility check and post. */
class SettingsWriteGuard {
    private val mutex = Mutex()

    suspend fun <T> withLock(action: suspend () -> T): T = mutex.withLock { action() }
}
