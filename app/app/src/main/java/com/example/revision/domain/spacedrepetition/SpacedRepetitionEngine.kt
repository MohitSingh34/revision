package com.example.revision.domain.spacedrepetition

import com.example.revision.data.model.Card
import com.example.revision.data.model.Retention
import com.example.revision.data.model.ReviewEvent
import com.example.revision.data.model.SchemaConstants
import java.time.Instant
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit

enum class CultivationRealm(
    val title: String,
    val chinese: String,
    val minDays: Int,
    val colorHex: Long
) {
    MORTAL("Mortal", "凡人", 0, 0xFF8B949E),
    SPARK("Spark", "斗者", 1, 0xFF58A6FF),
    SPIRIT("Spirit", "斗灵", 3, 0xFF39C5CF),
    HUANG("Huang", "斗皇", 7, 0xFF3FB950),
    ANCESTOR("Ancestor", "斗宗", 15, 0xFFA371F7),
    VENERATE("Venerate", "斗尊", 30, 0xFFD29922),
    SAINT("Saint", "斗圣", 90, 0xFFF85149)
}

data class SubjectCultivation(
    val subject: String,
    val heldRealm: CultivationRealm,
    val heldCount: Int,
    val peakRealm: CultivationRealm,
    val peakCount: Int,
    val totalCards: Int,
    val backlogCount: Int
)

data class OverallCultivation(
    val realm: CultivationRealm,
    val heldSubjectsCount: Int,
    val totalSubjectsCount: Int,
    val peakRealm: CultivationRealm,
    val peakSubjectsCount: Int,
    val totalBacklogCount: Int
)

object SpacedRepetitionEngine {

    val ALLOWED_INTERVALS: List<Int> = SchemaConstants.ALLOWED_INTERVALS
    val COMPLETION_LADDER: List<Int> = listOf(1, 3, 7, 15, 30, 90)
    const val COVERAGE_THRESHOLD: Double = 0.90
    const val DEFAULT_LINES_PER_MINUTE: Double = 2.0
    const val MIN_SPEED_SESSION_MS: Long = 180_000L // > 3 minutes required to count toward lines/min
    const val MAX_SPEED_SESSION_MS: Long = 7_200_000L // 2 hour sanity cap

    private val formatter = DateTimeFormatter.ISO_INSTANT.withZone(ZoneOffset.UTC)

    fun defaultRetention(
        createdAt: String = SchemaConstants.utcNowIso(),
        dueImmediately: Boolean = true
    ): Retention {
        val nextReview = if (dueImmediately) {
            createdAt
        } else {
            val base = runCatching { Instant.parse(createdAt) }.getOrElse { Instant.now() }
            formatter.format(base.plus(1, ChronoUnit.DAYS))
        }
        return Retention(
            intervalDays = 1,
            status = "new",
            lastReviewedAt = null,
            nextReviewAt = nextReview,
            reviewCount = 0,
            history = emptyList()
        )
    }

    fun calculateNextRetention(
        currentRetention: Retention,
        selectedIntervalDays: Int,
        rating: Int? = null,
        responseTimeMs: Int? = null,
        now: Instant = Instant.now()
    ): Retention {
        val validInterval = if (selectedIntervalDays in ALLOWED_INTERVALS) selectedIntervalDays else 1
        val nowIso = formatter.format(now)
        val nextReviewIso = formatter.format(now.plus(validInterval.toLong(), ChronoUnit.DAYS))

        val newReviewCount = currentRetention.reviewCount + 1
        val newStatus = determineStatus(newReviewCount, validInterval)

        val reviewEvent = ReviewEvent(
            reviewedAt = nowIso,
            selectedIntervalDays = validInterval,
            previousIntervalDays = currentRetention.intervalDays,
            rating = rating,
            responseTimeMs = responseTimeMs
        )

        return currentRetention.copy(
            intervalDays = validInterval,
            status = newStatus,
            lastReviewedAt = nowIso,
            nextReviewAt = nextReviewIso,
            reviewCount = newReviewCount,
            history = currentRetention.history + reviewEvent
        )
    }

    fun determineStatus(reviewCount: Int, intervalDays: Int): String {
        return when {
            reviewCount <= 0 -> "new"
            intervalDays <= 5 -> "learning"
            intervalDays <= 30 -> "familiar"
            else -> "mastered"
        }
    }

    fun isDue(card: Card, now: Instant = Instant.now()): Boolean {
        return try {
            !Instant.parse(card.retention.nextReviewAt).isAfter(now)
        } catch (_: Exception) {
            true
        }
    }

    fun isCompleted(card: Card, now: Instant = Instant.now()): Boolean {
        val until = card.retention.completedUntil ?: return false
        return try {
            Instant.parse(until).isAfter(now)
        } catch (_: Exception) {
            false
        }
    }

    fun isInBacklog(card: Card, now: Instant = Instant.now()): Boolean {
        val hadCompletion = card.retention.completedAt != null || card.retention.completionStepDays != null
        return hadCompletion && !isCompleted(card, now)
    }

    fun nextCompletionDays(card: Card, selectedInitialDays: Int? = null, now: Instant = Instant.now()): Int {
        val initial = (selectedInitialDays ?: card.retention.intervalDays).let { d ->
            COMPLETION_LADDER.firstOrNull { it >= d } ?: 1
        }
        // If frozen in backlog (B end > 0), must clear backlog at current tier before promoting
        if (isInBacklog(card, now)) {
            val currentStep = card.retention.completionStepDays ?: card.retention.intervalDays
            return COMPLETION_LADDER.lastOrNull { it <= currentStep } ?: 1
        }
        if (!isCompleted(card, now)) {
            return initial
        }
        val currentStep = card.retention.completionStepDays ?: card.retention.intervalDays
        return COMPLETION_LADDER.firstOrNull { it > currentStep } ?: COMPLETION_LADDER.last()
    }

    fun realmForDays(days: Int): CultivationRealm {
        return when {
            days >= 90 -> CultivationRealm.SAINT
            days >= 30 -> CultivationRealm.VENERATE
            days >= 15 -> CultivationRealm.ANCESTOR
            days >= 7 -> CultivationRealm.HUANG
            days >= 3 -> CultivationRealm.SPIRIT
            days >= 1 -> CultivationRealm.SPARK
            else -> CultivationRealm.MORTAL
        }
    }

    fun cardRealm(card: Card, now: Instant = Instant.now()): CultivationRealm {
        if (!isCompleted(card, now)) return CultivationRealm.MORTAL
        val days = card.retention.completionStepDays ?: card.retention.intervalDays
        return realmForDays(days)
    }

    fun subjectCultivation(
        subject: String,
        subjCards: List<Card>,
        now: Instant = Instant.now()
    ): SubjectCultivation {
        if (subjCards.isEmpty()) {
            return SubjectCultivation(subject, CultivationRealm.MORTAL, 0, CultivationRealm.MORTAL, 0, 0, 0)
        }
        val total = subjCards.size
        val backlogCount = subjCards.count { isInBacklog(it, now) }
        val activeCards = subjCards.filter { isCompleted(it, now) }

        var heldRealm = CultivationRealm.MORTAL
        var heldCount = 0
        var peakRealm = CultivationRealm.MORTAL
        var peakCount = 0

        for (tier in COMPLETION_LADDER.reversed()) {
            val countAtTier = activeCards.count {
                (it.retention.completionStepDays ?: it.retention.intervalDays) >= tier
            }
            if (peakRealm == CultivationRealm.MORTAL && countAtTier > 0) {
                peakRealm = realmForDays(tier)
                peakCount = countAtTier
            }
            if (heldRealm == CultivationRealm.MORTAL && countAtTier.toDouble() / total >= COVERAGE_THRESHOLD) {
                heldRealm = realmForDays(tier)
                heldCount = countAtTier
            }
        }

        return SubjectCultivation(
            subject = subject,
            heldRealm = heldRealm,
            heldCount = heldCount,
            peakRealm = peakRealm,
            peakCount = peakCount,
            totalCards = total,
            backlogCount = backlogCount
        )
    }

    fun overallCultivation(cards: List<Card>, now: Instant = Instant.now()): OverallCultivation {
        if (cards.isEmpty()) {
            return OverallCultivation(CultivationRealm.MORTAL, 0, 0, CultivationRealm.MORTAL, 0, 0)
        }
        val bySubject = cards.groupBy { it.subject }
        val subjectResults = bySubject.map { (subj, list) -> subjectCultivation(subj, list, now) }
        val totalSubjects = subjectResults.size
        val totalBacklog = subjectResults.sumOf { it.backlogCount }

        var overallRealm = CultivationRealm.MORTAL
        var heldSubjectsCount = 0
        var peakRealm = CultivationRealm.MORTAL
        var peakSubjectsCount = 0

        for (tier in COMPLETION_LADDER.reversed()) {
            val countAtTier = subjectResults.count { it.heldRealm.minDays >= tier }
            if (peakRealm == CultivationRealm.MORTAL && countAtTier > 0) {
                peakRealm = realmForDays(tier)
                peakSubjectsCount = countAtTier
            }
            if (overallRealm == CultivationRealm.MORTAL &&
                countAtTier.toDouble() / totalSubjects >= COVERAGE_THRESHOLD
            ) {
                overallRealm = realmForDays(tier)
                heldSubjectsCount = countAtTier
            }
        }

        return OverallCultivation(
            realm = overallRealm,
            heldSubjectsCount = heldSubjectsCount,
            totalSubjectsCount = totalSubjects,
            peakRealm = peakRealm,
            peakSubjectsCount = peakSubjectsCount,
            totalBacklogCount = totalBacklog
        )
    }

    fun markCompleted(
        currentRetention: Retention,
        card: Card,
        selectedInitialDays: Int? = null,
        now: Instant = Instant.now()
    ): Retention {
        val nextDays = nextCompletionDays(card, selectedInitialDays, now)
        val validInterval = if (nextDays in ALLOWED_INTERVALS) nextDays else 1
        val nowIso = formatter.format(now)
        val untilIso = formatter.format(now.plus(nextDays.toLong(), ChronoUnit.DAYS))
        val newReviewCount = currentRetention.reviewCount + 1
        val newStatus = determineStatus(newReviewCount, validInterval)

        val reviewEvent = ReviewEvent(
            reviewedAt = nowIso,
            selectedIntervalDays = validInterval,
            previousIntervalDays = currentRetention.intervalDays,
            rating = if (validInterval >= 7) 4 else 3,
            responseTimeMs = null
        )

        return currentRetention.copy(
            intervalDays = validInterval,
            status = newStatus,
            lastReviewedAt = nowIso,
            nextReviewAt = untilIso,
            reviewCount = newReviewCount,
            completedAt = nowIso,
            completedUntil = untilIso,
            completionStepDays = nextDays,
            history = currentRetention.history + reviewEvent
        )
    }

    fun countCardLines(card: Card): Int {
        val combined = listOfNotNull(card.prompt, card.answer, card.studyNotes, card.notes)
            .joinToString("\n")
        return combined.lines().count { it.isNotBlank() }.coerceAtLeast(1)
    }

    fun calculateLinesPerMinute(cards: List<Card>): Pair<Double, Boolean> {
        var totalLines = 0L
        var totalMs = 0L
        for (card in cards) {
            val validSessions = card.studySessions.filter { it.countedForSpeed }
            if (validSessions.isEmpty()) continue
            val lines = countCardLines(card).toLong()
            for (s in validSessions) {
                totalLines += lines
                totalMs += s.durationMs
            }
        }
        if (totalLines > 0L && totalMs > 0L) {
            val minutes = totalMs / 60_000.0
            val lpm = (totalLines / minutes).coerceIn(0.25, 30.0)
            return lpm to true
        }
        return DEFAULT_LINES_PER_MINUTE to false
    }

    fun estimateRemainingMinutes(cards: List<Card>, now: Instant = Instant.now()): Double {
        val (lpm, _) = calculateLinesPerMinute(cards)
        val remainingLines = cards
            .filter { !isCompleted(it, now) }
            .sumOf { countCardLines(it) }
        return remainingLines / lpm
    }

    fun totalTimeSpentMs(card: Card): Long = card.studySessions.sumOf { it.durationMs }

    fun formatDuration(ms: Long): String {
        val totalSec = (ms / 1000L).coerceAtLeast(0L)
        val hours = totalSec / 3600L
        val mins = (totalSec % 3600L) / 60L
        val secs = totalSec % 60L
        return when {
            hours > 0 -> "${hours}h ${mins}m"
            mins > 0 -> "${mins}m ${secs}s"
            else -> "${secs}s"
        }
    }

    fun formatMinutesEstimate(minutes: Double): String {
        val totalMins = kotlin.math.ceil(minutes).toLong().coerceAtLeast(0L)
        val hours = totalMins / 60L
        val mins = totalMins % 60L
        return when {
            totalMins == 0L -> "0m"
            hours > 0 -> "${hours}h ${mins}m"
            else -> "${mins}m"
        }
    }
}
