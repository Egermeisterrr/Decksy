package dev.egermeister.decksy.domain.model.training

data class TrainingSnapshot(
    val session: TrainingSession?,
    val progress: StudyProgress,
    val nextPlanSize: Int = 0,
)
