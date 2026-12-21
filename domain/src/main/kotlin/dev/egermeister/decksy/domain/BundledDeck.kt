package dev.egermeister.decksy.domain

/** Availability of the bundled deck until the storage and import flow is installed. */
interface BundledDeck {
    suspend fun isAvailable(): Boolean
}
