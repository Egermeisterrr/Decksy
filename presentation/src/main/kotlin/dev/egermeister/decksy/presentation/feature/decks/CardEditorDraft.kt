package dev.egermeister.decksy.presentation.feature.decks

import androidx.lifecycle.SavedStateHandle
import dev.egermeister.decksy.domain.model.deck.CardChange
import dev.egermeister.decksy.domain.model.deck.CardText
import java.util.UUID

internal class CardEditorDraft(private val saved: SavedStateHandle) {
    fun update(deckId: String?, dialog: DeckDialog?) {
        when (dialog) {
            is DeckDialog.EditCard -> save(requireNotNull(deckId), dialog)
            is DeckDialog.DeleteCard, is DeckDialog.EndSession -> Unit // Keep only the underlying editor.
            else -> DRAFT_KEYS.forEach { saved.remove<String>(it) }
        }
    }

    fun change(editor: DeckDialog.EditCard): CardChange = editor.card?.let {
        CardChange.Edit(it.id, editor.text)
    } ?: CardChange.Create(requireNotNull(saved.get<String>(NEW_ID)), editor.text)

    private fun save(deckId: String, editor: DeckDialog.EditCard) {
        if (editor.card == null && saved.get<String>(NEW_ID) == null) {
            saved[NEW_ID] = UUID.randomUUID().toString()
        }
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
            saved.get<String>(DRAFT_DECK) == deck.id -> readEditor(details)?.also { save(deck.id, it) }
            openEditor && saved.get<Boolean>(ADD_CARD_OPENED) != true -> {
                saved[ADD_CARD_OPENED] = true
                DeckDialog.EditCard().also { save(deck.id, it) }
            }
            else -> null
        }
    }

    private fun readEditor(details: DeckDetails): DeckDialog.EditCard? {
        val createdId = saved.get<String>(NEW_ID)
        if (createdId != null && details.cards.any { it.id == createdId }) {
            // Room committed after Android took the saved-state snapshot.
            update(null, null)
            return null
        }
        val cardId = saved.get<String>(DRAFT_CARD)
        val card = cardId?.let { id -> details.cards.firstOrNull { it.id == id } }
        val text = CardText(
            saved.get<String>(TERM).orEmpty(),
            saved.get<String>(TRANSLATION).orEmpty(),
            saved.get<String>(EXAMPLE).orEmpty(),
            saved.get<String>(HINT).orEmpty(),
        )
        return if (cardId == null || card != null) DeckDialog.EditCard(card, text) else null
    }

    private companion object {
        const val NEW_ID = "draft_new_id"
        const val DRAFT_DECK = "draft_deck"
        const val DRAFT_CARD = "draft_card"
        const val TERM = "draft_term"
        const val TRANSLATION = "draft_translation"
        const val EXAMPLE = "draft_example"
        const val HINT = "draft_hint"
        val DRAFT_KEYS = listOf(NEW_ID, DRAFT_DECK, DRAFT_CARD, TERM, TRANSLATION, EXAMPLE, HINT)
        const val ADD_CARD_OPENED = "add_card_opened"
    }
}
