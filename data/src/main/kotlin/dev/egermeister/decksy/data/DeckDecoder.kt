package dev.egermeister.decksy.data

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.util.Locale
import java.util.UUID

internal data class DecodedDeck(
    val deck: DeckEntity,
    val cards: List<CardEntity>,
)

internal object DeckDecoder {
    private const val SCHEMA_VERSION = 1
    private const val INITIAL_VERSION = 1
    private const val INITIAL_CARD_COUNT = 1_000
    private const val MIN_EXAMPLE_WORDS = 5
    private const val MAX_EXAMPLE_WORDS = 12
    private const val DECK_ID = "decksy.everyday-english.en-ru"
    private val words = Regex("\\s+")
    private val initialPartsOfSpeech =
        mapOf("verb" to 350, "noun" to 303, "adjective" to 197, "adverb" to 100, "phrasal_verb" to 50)
    private val initialLevels = mapOf("A2" to 150, "B1" to 500, "B2" to 350)

    fun decode(content: String): DecodedDeck {
        val source = Json.decodeFromString<DeckDocument>(content)
        validateDeck(source)
        val ids = HashSet<String>()
        val terms = HashSet<String>()
        val cards =
            source.cards.mapIndexed { ordinal, card ->
                validateCard(card, ordinal)
                require(ids.add(card.id)) { "Duplicate card ID at ordinal $ordinal" }
                require(terms.add(card.term.trim().lowercase(Locale.ROOT))) { "Duplicate term at ordinal $ordinal" }
                card.toEntity(source.deckId, ordinal)
            }
        return DecodedDeck(
            DeckEntity(source.deckId, source.version, source.name, source.sourceLanguage, source.targetLanguage),
            cards,
        )
    }

    private fun validateDeck(source: DeckDocument) {
        require(source.schemaVersion == SCHEMA_VERSION) { "Unsupported dictionary schema" }
        require(source.version >= INITIAL_VERSION) { "Invalid deck version" }
        require(source.deckId == DECK_ID && source.name.isNotBlank()) { "Invalid deck metadata" }
        require(source.sourceLanguage == "en-US" && source.targetLanguage == "ru-RU") { "Unsupported deck locales" }
        require(source.cards.isNotEmpty()) { "The bundled deck is empty" }
        if (source.version == INITIAL_VERSION) {
            require(source.cards.size == INITIAL_CARD_COUNT) { "Unexpected version 1 card count" }
            require(
                source.cards.groupingBy { it.partOfSpeech }.eachCount() == initialPartsOfSpeech,
            ) { "Invalid version 1 part-of-speech distribution" }
            require(source.cards.groupingBy { it.level }.eachCount() == initialLevels) {
                "Invalid version 1 difficulty distribution"
            }
        }
    }

    private fun validateCard(
        card: CardDocument,
        ordinal: Int,
    ) {
        require(UUID.fromString(card.id).toString() == card.id) { "Invalid UUID at ordinal $ordinal" }
        require(card.term.isNotBlank() && card.translation.isNotBlank()) { "Missing text at ordinal $ordinal" }
        require(card.partOfSpeech in initialPartsOfSpeech && card.level in initialLevels) {
            "Invalid classification at ordinal $ordinal"
        }
        val wordCount =
            card.example
                .trim()
                .split(words)
                .size
        require(wordCount in MIN_EXAMPLE_WORDS..MAX_EXAMPLE_WORDS) { "Invalid example length at ordinal $ordinal" }
        require(card.highlight.equals(card.term, ignoreCase = true)) {
            "Highlight differs from term at ordinal $ordinal"
        }
        val start = card.example.indexOf(card.highlight)
        require(start >= 0 && card.example.indexOf(card.highlight, start + 1) == -1) {
            "Highlight must occur exactly once at ordinal $ordinal"
        }
    }
}

@Serializable
private data class DeckDocument(
    val schemaVersion: Int,
    val deckId: String,
    val version: Int,
    val name: String,
    val sourceLanguage: String,
    val targetLanguage: String,
    val cards: List<CardDocument>,
)

@Serializable
private data class CardDocument(
    val id: String,
    val term: String,
    val translation: String,
    val example: String,
    val highlight: String,
    val partOfSpeech: String,
    val level: String,
) {
    fun toEntity(
        deckId: String,
        ordinal: Int,
    ): CardEntity = CardEntity(deckId, id, term, translation, example, highlight, partOfSpeech, level, ordinal)
}
