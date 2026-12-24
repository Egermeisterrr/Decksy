package dev.egermeister.decksy.domain.repository

class DeckImportException(
    cause: Throwable,
) : Exception("Could not import the bundled deck", cause)
