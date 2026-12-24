package dev.egermeister.decksy.domain.settings

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** Acquire before Room transactions. Never await accepted writes while holding this lock. */
class SettingsWriteGuard {
    private val mutex = Mutex()
    private val pending = linkedMapOf<CompletableDeferred<Unit>, CompletableDeferred<Unit>?>()
    private val failure = MutableStateFlow(false)
    val writeFailed = failure.asStateFlow()

    @Synchronized fun acceptWrite(): CompletableDeferred<Unit> = CompletableDeferred<Unit>().also {
        pending[it] =
            pending.keys.lastOrNull()
    }

    @Synchronized fun finishWrite(ticket: CompletableDeferred<Unit>) {
        pending.remove(ticket)
        ticket.complete(Unit)
    }

    @Synchronized private fun acceptedWrites() = pending.keys.toList()

    @Synchronized private fun predecessor(ticket: CompletableDeferred<Unit>) = pending[ticket]

    suspend fun awaitTurn(ticket: CompletableDeferred<Unit>) {
        predecessor(ticket)?.await()
    }

    suspend fun awaitAcceptedWrites() {
        acceptedWrites().forEach { it.await() }
    }

    fun reportWriteFailure() {
        failure.value = true
    }

    fun dismissWriteFailure() {
        failure.value = false
    }

    suspend fun <T> withLock(action: suspend () -> T): T = mutex.withLock { action() }
}
