package dev.egermeister.decksy.domain.time

import java.time.Clock
import java.time.Duration
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.flow

/** Refreshes at midnight and within one minute of a system time or zone change. */
fun observeLocalDate(clock: Clock, zone: CurrentZone) = flow {
    while (true) {
        val now = clock.instant()
        val currentZone = zone.get()
        val date = now.atZone(currentZone).toLocalDate()
        emit(date)
        val midnight = date.plusDays(1).atStartOfDay(currentZone).toInstant()
        delay(Duration.between(now, midnight).toMillis().coerceIn(1, DATE_POLL_MILLIS))
    }
}

private const val DATE_POLL_MILLIS = 60_000L
