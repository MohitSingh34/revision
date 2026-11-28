package com.example.revision.data.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import java.time.Instant
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter

object SchemaConstants {
    const val SCHEMA_VERSION = "1.2.0"
    val ALLOWED_INTERVALS = listOf(1, 2, 3, 4, 5, 7, 15, 30, 90, 180, 360)
    val VALID_CARD_TYPES = setOf("conceptual", "code_analysis", "coding", "mcq", "msq", "nat", "cloze", "study_note")
    val VALID_DIAGRAM_KINDS = setOf("mermaid", "excalidraw", "cnvs", "svg", "image")
    val VALID_REVIEW_STATUSES = setOf("draft", "verified", "flagged")
    val VALID_RETENTION_STATUSES = setOf("new", "learning", "familiar", "mastered")
    val VALID_SAMPLE_RATES = setOf(16000, 24000, 44100)
    val VALID_MIME_TYPES = setOf("audio/wav", "audio/wave", "audio/x-wav")

    val SLUG_REGEX = Regex("^[a-z0-9][a-z0-9-_]*$")
    val TAG_REGEX = Regex("^#[a-z0-9][a-z0-9-_]*$")
    val AUDIO_FILE_REGEX = Regex("^assets/audio/[a-z0-9][a-z0-9-_]*\\.wav$")

    private val isoFormatter = DateTimeFormatter.ISO_INSTANT.withZone(ZoneOffset.UTC)

    fun utcNowIso(): String = isoFormatter.format(Instant.now())

    fun normalizeTag(raw: String): String? {
        val cleaned = raw.trim().lowercase().let { if (it.startsWith("#")) it else "#$it" }
            .replace(Regex("[^a-z0-9#-_]"), "-")
            .replace(Regex("-+"), "-")
            .trimEnd('-', '_')
        return if (TAG_REGEX.matches(cleaned)) cleaned else null
    }

    fun normalizeTags(rawTags: List<String>?): List<String> {
        if (rawTags == null) return emptyList()
        return rawTags.mapNotNull { normalizeTag(it) }.distinct()
    }

    fun slugify(raw: String, fallback: String = "item"): String {
        val slug = raw.trim().lowercase()
            .replace(Regex("[^a-z0-9-_]+"), "-")
            .trim('-', '_')
        return if (slug.isNotEmpty() && SLUG_REGEX.matches(slug)) slug else fallback
    }
}

@Serializable
data class RevisionDatabase(
    @SerialName("schema_version") val schemaVersion: String = SchemaConstants.SCHEMA_VERSION,
    @SerialName("exported_at") val exportedAt: String = SchemaConstants.utcNowIso(),
    @SerialName("allowed_intervals_days") val allowedIntervalsDays: List<Int> = SchemaConstants.ALLOWED_INTERVALS,
    val profiles: List<Profile> = emptyList(),
    val decks: List<Deck> = emptyList(),
    val cards: List<Card> = emptyList()
) {
    companion object {
        fun createEmpty(now: String = SchemaConstants.utcNowIso()): RevisionDatabase {
            return RevisionDatabase(
                schemaVersion = SchemaConstants.SCHEMA_VERSION,
                exportedAt = now,
                allowedIntervalsDays = SchemaConstants.ALLOWED_INTERVALS,
                profiles = listOf(Profile(id = "default", name = "Default", createdAt = now)),
                decks = emptyList(),
                cards = emptyList()
            )
        }
    }
}

@Serializable
data class Profile(
    val id: String,
    val name: String,
    @SerialName("created_at") val createdAt: String
)

@Serializable
data class Deck(
    val id: String,
    val title: String,
    @SerialName("profile_id") val profileId: String,
    val subject: String,
    val description: String? = null,
    val tags: List<String>? = null,
    @SerialName("created_at") val createdAt: String,
    val topics: List<Topic>? = null
)

@Serializable
data class Topic(
    val name: String,
    val hue: Int? = null
)

@Serializable
data class Card(
    val id: String,
    @SerialName("deck_id") val deckId: String,
    @SerialName("profile_id") val profileId: String,
    val subject: String,
    val category: String,
    @SerialName("topic_path") val topicPath: List<String>? = null,
    val type: String, // "conceptual", "code_analysis", "coding", "mcq", "msq", "nat", "cloze"
    val types: List<String>? = null, // Optional combined card types (1..7)
    @SerialName("review_status") val reviewStatus: String = "draft", // "draft", "verified", "flagged"
    @SerialName("generated_by") val generatedBy: String? = null,
    val language: String? = null,
    val title: String,
    val prompt: String,
    val options: List<String>? = null,
    @SerialName("correct_options") val correctOptions: List<Int>? = null,
    @SerialName("numerical_answer") val numericalAnswer: NumericalAnswer? = null,
    val answer: String,
    val notes: String? = null,
    @SerialName("study_notes") val studyNotes: String? = null,
    @SerialName("obsidian_ref") val obsidianRef: String? = null,
    val diagrams: List<Diagram>? = null,
    @SerialName("edited_by_user") val editedByUser: Boolean = false,
    val assets: List<String>? = null,
    @SerialName("exam_refs") val examRefs: List<String>? = null,
    val tags: List<String> = emptyList(),
    @SerialName("source_ref") val sourceRef: SourceRef? = null,
    @SerialName("audio_notes") val audioNotes: List<AudioNote>? = null,
    @SerialName("first_opened_at") val firstOpenedAt: String? = null,
    @SerialName("study_sessions") val studySessions: List<StudySession> = emptyList(),
    @SerialName("created_at") val createdAt: String,
    @SerialName("updated_at") val updatedAt: String,
    val retention: Retention
) {
    fun effectiveTopicPath(): List<String> {
        val tp = topicPath?.filter { it.isNotBlank() }
        return if (!tp.isNullOrEmpty()) tp else listOf(category.ifBlank { "General" })
    }

    fun effectiveTypes(): List<String> {
        val t = types?.filter { it in SchemaConstants.VALID_CARD_TYPES }?.distinct()
        return if (!t.isNullOrEmpty()) t else listOf(type)
    }
}

@Serializable
data class NumericalAnswer(
    val value: Double? = null,
    val min: Double? = null,
    val max: Double? = null,
    val unit: String? = null
)

@Serializable
data class SourceRef(
    val file: String,
    @SerialName("line_start") val lineStart: Int,
    @SerialName("line_end") val lineEnd: Int,
    @SerialName("content_hash") val contentHash: String? = null
)

@Serializable
data class Diagram(
    val id: String,
    val kind: String, // "mermaid", "markmap", "excalidraw", "cnvs", "svg", "image"
    val title: String,
    val source: String? = null,
    val file: String? = null,
    val caption: String? = null
)

@Serializable
data class AudioNote(
    val id: String,
    val label: String,
    val file: String,
    @SerialName("mime_type") val mimeType: String = "audio/wav",
    @SerialName("duration_ms") val durationMs: Int,
    @SerialName("sample_rate") val sampleRate: Int? = 24000,
    @SerialName("created_at") val createdAt: String,
    @SerialName("updated_at") val updatedAt: String
)

@Serializable
data class StudySession(
    @SerialName("recorded_at") val recordedAt: String,
    @SerialName("duration_ms") val durationMs: Long,
    @SerialName("counted_for_speed") val countedForSpeed: Boolean = false
)

@Serializable
data class Retention(
    @SerialName("interval_days") val intervalDays: Int = 1,
    val status: String = "new", // "new", "learning", "familiar", "mastered"
    @SerialName("last_reviewed_at") val lastReviewedAt: String? = null,
    @SerialName("next_review_at") val nextReviewAt: String,
    @SerialName("review_count") val reviewCount: Int = 0,
    @SerialName("completed_at") val completedAt: String? = null,
    @SerialName("completed_until") val completedUntil: String? = null,
    @SerialName("completion_step_days") val completionStepDays: Int? = null,
    val history: List<ReviewEvent> = emptyList()
)

@Serializable
data class ReviewEvent(
    @SerialName("reviewed_at") val reviewedAt: String,
    @SerialName("selected_interval_days") val selectedIntervalDays: Int,
    @SerialName("previous_interval_days") val previousIntervalDays: Int,
    val rating: Int? = null,
    @SerialName("response_time_ms") val responseTimeMs: Int? = null
)

object SchemaValidator {
    fun validate(db: RevisionDatabase): List<String> {
        val errors = mutableListOf<String>()
        if (!Regex("^[0-9]+\\.[0-9]+\\.[0-9]+$").matches(db.schemaVersion)) {
            errors.add("Invalid schema_version: ${db.schemaVersion}")
        }
        if (db.allowedIntervalsDays.toSet() != SchemaConstants.ALLOWED_INTERVALS.toSet()) {
            errors.add("allowed_intervals_days must match ${SchemaConstants.ALLOWED_INTERVALS}")
        }

        val profileIds = mutableSetOf<String>()
        db.profiles.forEachIndexed { i, p ->
            if (!SchemaConstants.SLUG_REGEX.matches(p.id)) errors.add("profiles[$i].id invalid: ${p.id}")
            if (p.name.isBlank()) errors.add("profiles[$i].name is blank")
            if (!profileIds.add(p.id)) errors.add("Duplicate profile id: ${p.id}")
        }

        val deckIds = mutableSetOf<String>()
        db.decks.forEachIndexed { i, d ->
            if (!SchemaConstants.SLUG_REGEX.matches(d.id)) errors.add("decks[$i].id invalid: ${d.id}")
            if (d.title.isBlank()) errors.add("decks[$i].title is blank")
            if (!deckIds.add(d.id)) errors.add("Duplicate deck id: ${d.id}")
        }

        val cardIds = mutableSetOf<String>()
        val audioIds = mutableSetOf<String>()
        db.cards.forEachIndexed { i, c ->
            if (!SchemaConstants.SLUG_REGEX.matches(c.id)) errors.add("cards[$i].id invalid: ${c.id}")
            if (!cardIds.add(c.id)) errors.add("Duplicate card id: ${c.id}")
            if (c.type !in SchemaConstants.VALID_CARD_TYPES) errors.add("cards[$i].type invalid: ${c.type}")
            c.types?.let { tList ->
                if (tList.isEmpty() || tList.any { it !in SchemaConstants.VALID_CARD_TYPES }) {
                    errors.add("cards[$i].types contains invalid type")
                } else if (tList.distinct().size != tList.size) {
                    errors.add("cards[$i].types contains duplicate types")
                } else if (c.type in SchemaConstants.VALID_CARD_TYPES && c.type !in tList) {
                    errors.add("cards[$i].types must include primary type ${c.type}")
                }
            }
            if (c.reviewStatus !in SchemaConstants.VALID_REVIEW_STATUSES) errors.add("cards[$i].review_status invalid: ${c.reviewStatus}")
            if (c.title.isBlank()) errors.add("cards[$i].title is blank")
            if (c.prompt.isBlank()) errors.add("cards[$i].prompt is blank")
            if (c.answer.isBlank()) errors.add("cards[$i].answer is blank")
            c.tags.forEach { t ->
                if (!SchemaConstants.TAG_REGEX.matches(t)) errors.add("cards[$i].tags invalid: $t")
            }
            val activeTypes = c.effectiveTypes().toSet()
            if ("mcq" in activeTypes || "msq" in activeTypes) {
                val opts = c.options
                val corr = c.correctOptions
                if (opts == null || opts.size < 2) errors.add("cards[$i] (mcq/msq) requires at least 2 options")
                if (corr.isNullOrEmpty()) errors.add("cards[$i] (mcq/msq) requires correct_options")
                if ("mcq" in activeTypes && "msq" !in activeTypes && (corr?.size ?: 0) != 1) {
                    errors.add("cards[$i] (mcq) requires exactly 1 correct_option")
                }
                if (opts != null && corr != null && corr.any { it < 0 || it >= opts.size }) {
                    errors.add("cards[$i].correct_options out of bounds")
                }
            }
            if ("nat" in activeTypes) {
                val na = c.numericalAnswer
                if (na == null || (na.value == null && (na.min == null || na.max == null))) {
                    errors.add("cards[$i] (nat) requires numerical_answer with value or min/max")
                }
            }
            if (c.retention.intervalDays !in SchemaConstants.ALLOWED_INTERVALS) {
                errors.add("cards[$i].retention.interval_days invalid: ${c.retention.intervalDays}")
            }
            if (c.retention.status !in SchemaConstants.VALID_RETENTION_STATUSES) {
                errors.add("cards[$i].retention.status invalid: ${c.retention.status}")
            }
            c.audioNotes?.forEachIndexed { j, an ->
                if (!SchemaConstants.SLUG_REGEX.matches(an.id)) errors.add("cards[$i].audio_notes[$j].id invalid: ${an.id}")
                if (!audioIds.add(an.id)) errors.add("Duplicate audio_note id: ${an.id}")
                if (!SchemaConstants.AUDIO_FILE_REGEX.matches(an.file)) errors.add("cards[$i].audio_notes[$j].file invalid: ${an.file}")
                if (an.mimeType !in SchemaConstants.VALID_MIME_TYPES) errors.add("cards[$i].audio_notes[$j].mime_type invalid: ${an.mimeType}")
                if (an.sampleRate != null && an.sampleRate !in SchemaConstants.VALID_SAMPLE_RATES) {
                    errors.add("cards[$i].audio_notes[$j].sample_rate invalid: ${an.sampleRate}")
                }
            }
        }
        return errors
    }
}
