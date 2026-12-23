package com.example.domain

import com.example.data.model.LiveComment
import com.example.data.model.MatchedWinner

/**
 * Pure, lock-free-friendly in-memory matcher running on a single ordered coroutine consumer.
 * Guarantees deterministic rank ordering using monotonic arrival timestamps and sequence numbers.
 */
class LiveMatchEngine {

    private var roundStartNano: Long = 0L
    private var firstWinnerNano: Long? = null
    private var activeRawAnswers: List<String> = emptyList()
    private var activeNormalizedTargets: List<Pair<String, String>> = emptyList()
    private var smartArabic: Boolean = true

    private val seenUsers = HashSet<String>(256)
    private val winners = ArrayList<MatchedWinner>(64)
    private var totalCommentsProcessed: Int = 0

    fun startRound(
        rawAnswers: List<String>,
        smartArabicMatch: Boolean,
        startNano: Long = System.nanoTime()
    ) {
        roundStartNano = startNano
        firstWinnerNano = null
        smartArabic = smartArabicMatch
        activeRawAnswers = rawAnswers.map { it.trim() }.filter { it.isNotEmpty() }.take(10)
        activeNormalizedTargets = activeRawAnswers.mapNotNull { raw ->
            val norm = ArabicNormalizer.normalize(raw, smartArabic)
            if (norm.isEmpty()) null else raw to norm
        }
        seenUsers.clear()
        winners.clear()
        totalCommentsProcessed = 0
    }

    fun clearRound() {
        activeRawAnswers = emptyList()
        activeNormalizedTargets = emptyList()
        seenUsers.clear()
        winners.clear()
        firstWinnerNano = null
        totalCommentsProcessed = 0
    }

    fun hasActiveTargets(): Boolean = activeNormalizedTargets.isNotEmpty()

    fun getCurrentWinners(): List<MatchedWinner> = winners.toList()

    fun getTotalCommentsProcessed(): Int = totalCommentsProcessed

    /**
     * Evaluates a single comment in arrival order.
     * Returns the newly recorded [MatchedWinner] if it matches and the user hasn't already won this round.
     */
    fun processComment(comment: LiveComment): MatchedWinner? {
        if (activeNormalizedTargets.isEmpty()) return null
        totalCommentsProcessed++

        val userKey = comment.uniqueUsername.ifBlank { comment.userId }.lowercase()
        if (seenUsers.contains(userKey)) return null

        val normalizedComment = ArabicNormalizer.normalize(comment.text, smartArabic)
        if (normalizedComment.isEmpty()) return null

        val matchedPair = activeNormalizedTargets.firstOrNull { (_, targetNorm) ->
            normalizedComment == targetNorm ||
                (" $normalizedComment ").contains(" $targetNorm ")
        } ?: return null

        seenUsers.add(userKey)
        val firstNano = firstWinnerNano ?: comment.arrivedNano.also { firstWinnerNano = it }
        val deltaFromStartMs = ((comment.arrivedNano - roundStartNano).coerceAtLeast(0L)) / 1_000_000L
        val deltaFromFirstMs = ((comment.arrivedNano - firstNano).coerceAtLeast(0L)) / 1_000_000L

        val winner = MatchedWinner(
            rank = winners.size + 1,
            userId = comment.userId,
            uniqueUsername = comment.uniqueUsername,
            displayName = comment.displayName.ifBlank { comment.uniqueUsername },
            avatarUrl = comment.avatarUrl,
            commentText = comment.text,
            matchedWord = matchedPair.first,
            arrivedEpochMs = comment.arrivedEpochMs,
            deltaFromStartMs = deltaFromStartMs,
            deltaFromFirstMs = deltaFromFirstMs
        )
        winners.add(winner)
        return winner
    }
}
