package dev.egermeister.decksy.presentation.feature.decks

import androidx.lifecycle.SavedStateHandle
import dev.egermeister.decksy.domain.model.deck.CardText

internal class CardEditorDraft(private val saved: SavedStateHandle) {
    fun update(deckId: String?, dialog: DeckDialog?) {
        when (dialog) {
            is DeckDialog.EditCard -> save(requireNotNull(deckId), dialog)
            is DeckDialog.DeleteCard, is DeckDialog.EndSession -> Unit // Keep only the underlying editor.
            else -> DRAFT_KEYS.forEach { saved.remove<String>(it) }
        }
    }

    private fun save(deckId: String, editor: DeckDialog.EditCard) {
        saved[DRAFT_DECK] = deckId
        saved[DRAFT_CARD] = editor.card?.id
        saved[TERM] = editor.text.term
        saved[TRANSLATION] = editor.text.translation
        saved[EXAMPLE] = editor.text.example
        saved[HINT] = editor.text.reverseHint
    }

    fun restore(details: DeckDetails, openEditor: Boolean): DeckDialog.EditCard? {
        val deck = details.deck?.takeIf { it.personal } ?: return null
        return when {
            saved.get<String>(DRAFT_DECK) == deck.id -> readEditor(details)
            openEditor && saved.get<Boolean>(ADD_CARD_OPENED) != true -> {
                saved[ADD_CARD_OPENED] = true
                DeckDialog.EditCard().also { save(deck.id, it) }
            }
            else -> null
        }
    }

    private fun readEditor(details: DeckDetails): DeckDialog.EditCard? {
        val cardId = saved.get<String>(DRAFT_CARD)
        val card = cardId?.let { id -> details.cards.firstOrNull { it.id == id } ?: return null }
        val text = CardText(
            saved.get<String>(TERM).orEmpty(),
            saved.get<String>(TRANSLATION).orEmpty(),
            saved.get<String>(EXAMPLE).orEmpty(),
            saved.get<String>(HINT).orEmpty(),
        )
        return DeckDialog.EditCard(card, text)
    }

    private companion object {
        const val DRAFT_DECK = "draft_deck"
        const val DRAFT_CARD = "draft_card"
        const val TERM = "draft_term"
        const val TRANSLATION = "draft_translation"
        const val EXAMPLE = "draft_example"
        const val HINT = "draft_hint"
        val DRAFT_KEYS = listOf(DRAFT_DECK, DRAFT_CARD, TERM, TRANSLATION, EXAMPLE, HINT)
        const val ADD_CARD_OPENED = "add_card_opened"
    }
}
