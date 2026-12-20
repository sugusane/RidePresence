package me.shedaniel.discordrpc.touring

import kotlin.math.max
import kotlin.math.roundToInt

data class TouringProgress(
    val reachedMeters: Int,
    val remainingMeters: Int,
    val totalMeters: Int,
    val percent: Int,
)

class TouringProgressTracker {
    private var totalMeters = 0
    private var reachedMeters = 0

    fun begin(initialRemainingMeters: Int): TouringProgress {
        totalMeters = initialRemainingMeters.coerceAtLeast(0)
        reachedMeters = 0
        return snapshot(initialRemainingMeters)
    }

    fun update(remainingDistanceMeters: Int): TouringProgress {
        val remaining = remainingDistanceMeters.coerceAtLeast(0)
        if (totalMeters == 0) totalMeters = remaining
        reachedMeters = max(reachedMeters, (totalMeters - remaining).coerceAtLeast(0))
        totalMeters = max(totalMeters, reachedMeters + remaining)
        return snapshot(remaining)
    }

    fun complete(): TouringProgress {
        reachedMeters = totalMeters
        return snapshot(0)
    }

    private fun snapshot(remaining: Int): TouringProgress {
        val total = totalMeters.coerceAtLeast(0)
        val reached = reachedMeters.coerceIn(0, total)
        val percent = if (total == 0) 0 else
            (reached.toDouble() * 100.0 / total).roundToInt().coerceIn(0, 100)
        return TouringProgress(reached, remaining.coerceAtLeast(0), total, percent)
    }
}
