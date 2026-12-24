package dev.egermeister.decksy.domain.model.training

data class SessionResults(
    val outcome: GoalOutcome,
    val count: Int,
    val goal: Int,
    val streak: Int,
    val answers: Map<Answer, Int>,
)
