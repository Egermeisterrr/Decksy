package dev.egermeister.decksy.domain.model.training

data class TrainingSession(
    val id: String,
    val deckId: String,
    val slots: List<TrainingSlot>,
    val nextSlot: Int,
) {
    val completed: Boolean get() = nextSlot == slots.size
}
