package com.example.revision

import com.example.revision.data.model.AudioNote
import com.example.revision.data.model.Card
import com.example.revision.data.model.Deck
import com.example.revision.data.model.Profile
import com.example.revision.data.model.Retention
import com.example.revision.data.model.RevisionDatabase
import com.example.revision.data.model.SchemaConstants
import com.example.revision.data.model.SchemaValidator
import com.example.revision.data.repository.DatabaseMerger
import com.example.revision.data.repository.RevisionRepository
import com.example.revision.domain.spacedrepetition.SpacedRepetitionEngine
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class RevisionSpecTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private val json = Json {
        ignoreUnknownKeys = true
        prettyPrint = true
        encodeDefaults = true
    }

    private fun sampleCard(
        id: String = "card-1",
        editedByUser: Boolean = false,
        notes: String? = null,
        audioNotes: List<AudioNote>? = null
    ): Card {
        val now = "2026-11-28T00:00:00Z"
        return Card(
            id = id,
            deckId = "deck-1",
            profileId = "default",
            subject = "Computer Networks",
            category = "Intro",
            topicPath = listOf("Chapter 1", "Intro"),
            type = "conceptual",
            reviewStatus = "draft",
            title = "What is TCP?",
            prompt = "Explain TCP",
            answer = "Transmission Control Protocol",
            notes = notes,
            editedByUser = editedByUser,
            tags = listOf("#networking"),
            audioNotes = audioNotes,
            createdAt = now,
            updatedAt = now,
            retention = SpacedRepetitionEngine.defaultRetention(now)
        )
    }

    @Test
    fun testSchemaRoundTripAndValidation() {
        val now = "2026-11-28T00:00:00Z"
        val db = RevisionDatabase(
            schemaVersion = SchemaConstants.SCHEMA_VERSION,
            exportedAt = now,
            allowedIntervalsDays = SchemaConstants.ALLOWED_INTERVALS,
            profiles = listOf(Profile("default", "Default", now)),
            decks = listOf(Deck("deck-1", "CN", "default", "Computer Networks", createdAt = now)),
            cards = listOf(sampleCard())
        )
        val encoded = json.encodeToString(RevisionDatabase.serializer(), db)
        val decoded = json.decodeFromString<RevisionDatabase>(encoded)
        assertEquals(db, decoded)
        assertTrue(SchemaValidator.validate(decoded).isEmpty())
    }

    @Test
    fun testRetentionTransitions() {
        val initial = SpacedRepetitionEngine.defaultRetention("2026-11-28T00:00:00Z")
        assertEquals("new", initial.status)
        assertEquals(0, initial.reviewCount)

        val learning = SpacedRepetitionEngine.calculateNextRetention(initial, 5)
        assertEquals("learning", learning.status)
        assertEquals(1, learning.reviewCount)

        val familiar = SpacedRepetitionEngine.calculateNextRetention(learning, 30)
        assertEquals("familiar", familiar.status)

        val mastered = SpacedRepetitionEngine.calculateNextRetention(familiar, 90)
        assertEquals("mastered", mastered.status)
        assertEquals(3, mastered.history.size)
    }

    @Test
    fun testMergePreservesRetentionNotesAudioAndEditedByUser() {
        val now = "2026-11-28T00:00:00Z"
        val existingRetention = Retention(
            intervalDays = 30,
            status = "familiar",
            lastReviewedAt = now,
            nextReviewAt = "2026-12-28T00:00:00Z",
            reviewCount = 4
        )
        val audio = AudioNote(
            id = "note-1",
            label = "Voice 1",
            file = "assets/audio/note-1.wav",
            mimeType = "audio/wav",
            durationMs = 1200,
            sampleRate = 24000,
            createdAt = now,
            updatedAt = now
        )
        val editedCard = sampleCard(
            id = "card-edited",
            editedByUser = true,
            notes = "My personal note",
            audioNotes = listOf(audio)
        ).copy(title = "Edited Title", retention = existingRetention)

        val uneditedCard = sampleCard(
            id = "card-unedited",
            editedByUser = false,
            notes = "Keep my note",
            audioNotes = listOf(audio)
        ).copy(retention = existingRetention)

        val base = RevisionDatabase.createEmpty(now).copy(cards = listOf(editedCard, uneditedCard))

        val incomingEdited = sampleCard(id = "card-edited").copy(title = "Incoming Overwrite")
        val incomingUnedited = sampleCard(id = "card-unedited").copy(title = "Updated Prompt Title")
        val incoming = RevisionDatabase.createEmpty(now).copy(cards = listOf(incomingEdited, incomingUnedited))

        val merged = DatabaseMerger.merge(base, incoming)
        val resultEdited = merged.cards.first { it.id == "card-edited" }
        val resultUnedited = merged.cards.first { it.id == "card-unedited" }

        assertEquals("Edited Title", resultEdited.title)
        assertEquals("Updated Prompt Title", resultUnedited.title)
        assertEquals(30, resultUnedited.retention.intervalDays)
        assertEquals("Keep my note", resultUnedited.notes)
        assertEquals(1, resultUnedited.audioNotes?.size)
    }

    @Test
    fun testOrphanWavCleanup() {
        val root = tempFolder.newFolder("app_root")
        val repo = RevisionRepository(root)
        val keepFile = File(repo.audioDir, "keep-1.wav").apply { writeText("wav1") }
        val orphanFile = File(repo.audioDir, "orphan-2.wav").apply { writeText("wav2") }

        val now = "2026-11-28T00:00:00Z"
        val note = AudioNote(
            id = "keep-1",
            label = "Keep",
            file = "assets/audio/keep-1.wav",
            mimeType = "audio/wav",
            durationMs = 500,
            sampleRate = 24000,
            createdAt = now,
            updatedAt = now
        )
        val db = RevisionDatabase.createEmpty(now).copy(
            cards = listOf(sampleCard(audioNotes = listOf(note)))
        )

        val deleted = repo.cleanupOrphanAudio(db)
        assertTrue(keepFile.exists())
        assertFalse(orphanFile.exists())
        assertEquals(listOf("assets/audio/orphan-2.wav"), deleted)
    }
}
