package dev.egermeister.decksy.domain.learning

import dev.egermeister.decksy.domain.model.training.Candidate
import dev.egermeister.decksy.domain.model.training.Direction
import dev.egermeister.decksy.domain.model.training.PlannedCard

private data class Counts(val size: Int, val reverse: Int, val reserved: Int) {
    val balance get() = minOf(reverse, size - reverse)
}

private data class Choice(val candidate: Candidate, val due: Boolean, val rank: Int)

private data class Plan(val cards: List<Choice> = emptyList()) {
    val due = cards.count { it.due }
    val fresh = cards.count { it.candidate.progress == null }
    val reverse = cards.count { it.candidate.direction == Direction.RU_TO_EN }

    fun beats(other: Plan): Boolean {
        // At equal quotas, prefer the earliest differing review or learning-order rank.
        val first = cards.indices.firstOrNull { cards[it].rank != other.cards[it].rank }
        return when {
            due != other.due -> due > other.due
            fresh != other.fresh -> fresh > other.fresh
            first != null -> cards[first].rank < other.cards[first].rank
            else -> false
        }
    }
}

// A greedy split can consume the only IDs available in the scarcer direction.
// Keep the best prefix per quota combination, processing both variants of an ID together.
internal fun mixedPlan(
    due: List<Candidate>,
    new: List<Candidate>,
    early: List<Candidate>,
    size: Int,
    quota: Int,
): List<PlannedCard> {
    // At most size - 1 better IDs in any one category can be occupied by other slots.
    fun shortlist(group: List<Candidate>): List<Candidate> {
        val counts = IntArray(Direction.entries.size)
        return group.filter { counts[it.direction.ordinal]++ < size }
    }

    val reviews = shortlist(due)
    val choices = (reviews + shortlist(new) + shortlist(early))
        .mapIndexed { rank, card -> Choice(card, rank < reviews.size, rank) }
    val plans = mutableMapOf(Counts(0, 0, 0) to Plan())
    for (variants in choices.groupBy { it.candidate.cardId }.values) {
        val prefixes = plans.values.filter { it.cards.size < size }
        for (prefix in prefixes) {
            for (variant in variants) {
                val plan = Plan((prefix.cards + variant).sortedBy { it.rank })
                val key = Counts(plan.cards.size, plan.reverse, minOf(plan.fresh, quota))
                val previous = plans[key]
                if (previous == null || plan.beats(previous)) plans[key] = plan
            }
        }
    }
    val target = plans.keys.maxWith(compareBy({ it.size }, { it.reserved }, { it.balance }))
    return plans.filterKeys { it.size == target.size && it.reserved == target.reserved && it.balance == target.balance }
        .values.reduce { best, plan -> if (plan.beats(best)) plan else best }
        .cards.map { it.candidate }.map { PlannedCard(it.cardId, it.progress == null, it.direction) }
}
