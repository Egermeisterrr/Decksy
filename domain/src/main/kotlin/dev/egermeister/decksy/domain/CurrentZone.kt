package dev.egermeister.decksy.domain

import java.time.ZoneId

/** Resolve on each use so a running app observes system time-zone changes. */
fun interface CurrentZone {
    fun get(): ZoneId
}
