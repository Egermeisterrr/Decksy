package dev.egermeister.decksy.domain.model.training

data class StudyProgress(
    val seen: Int,
    val total: Int,
    val days: List<StudyDay>,
    val mode: PracticeMode = PracticeMode.EN_TO_RU,
    val activeSessionId: String? = null,
)
