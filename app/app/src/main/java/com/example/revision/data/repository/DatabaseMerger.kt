package com.example.revision.data.repository

import com.example.revision.data.model.Card
import com.example.revision.data.model.Deck
import com.example.revision.data.model.Profile
import com.example.revision.data.model.RevisionDatabase
import com.example.revision.data.model.SchemaConstants
import java.security.MessageDigest

object DatabaseMerger {

    fun cardFingerprint(card: Card): String {
        val payload = buildString {
            append(card.type)
            append("|")
            append(card.prompt.trim())
            append("|")
            append((card.options ?: emptyList()).joinToString("\u0000") { it.trim() })
        }
        val digest = MessageDigest.getInstance("SHA-256").digest(payload.toByteArray(Charsets.UTF_8))
        return "sha256:" + digest.joinToString("") { "%02x".format(it) }
    }

    /**
     * Merges [incoming] into [base], preserving existing retention, notes, audio_notes,
     * and skipping overwrite of cards with edited_by_user == true unless [overwriteEdited] is true.
     */
    fun merge(
        base: RevisionDatabase,
        incoming: RevisionDatabase,
        overwriteEdited: Boolean = false,
        now: String = SchemaConstants.utcNowIso()
    ): RevisionDatabase {
        val mergedProfiles = base.profiles.toMutableList()
        val profileIdx = mergedProfiles.mapIndexed { idx, p -> p.id to idx }.toMap().toMutableMap()
        for (incProf in incoming.profiles) {
            val existingIdx = profileIdx[incProf.id]
            if (existingIdx != null) {
                val created = mergedProfiles[existingIdx].createdAt
                mergedProfiles[existingIdx] = incProf.copy(createdAt = created)
            } else {
                profileIdx[incProf.id] = mergedProfiles.size
                mergedProfiles.add(incProf)
            }
        }

        val mergedDecks = base.decks.toMutableList()
        val deckIdx = mergedDecks.mapIndexed { idx, d -> d.id to idx }.toMap().toMutableMap()
        for (incDeck in incoming.decks) {
            val normalizedTags = incDeck.tags?.let { SchemaConstants.normalizeTags(it) }
            val existingIdx = deckIdx[incDeck.id]
            if (existingIdx != null) {
                val created = mergedDecks[existingIdx].createdAt
                mergedDecks[existingIdx] = incDeck.copy(
                    createdAt = created,
                    tags = normalizedTags
                )
            } else {
                deckIdx[incDeck.id] = mergedDecks.size
                mergedDecks.add(incDeck.copy(tags = normalizedTags))
            }
        }

        val mergedCards = base.cards.toMutableList()
        val cardIdx = mergedCards.mapIndexed { idx, c -> c.id to idx }.toMap().toMutableMap()
        val seenFingerprints = mergedCards.associateBy { it.deckId to cardFingerprint(it) }.toMutableMap()

        for (incCard in incoming.cards) {
            val normalizedCard = incCard.copy(
                tags = SchemaConstants.normalizeTags(incCard.tags),
                examRefs = incCard.examRefs?.map { it.trim() }?.filter { it.isNotEmpty() }?.distinct(),
                assets = incCard.assets?.map { it.trim() }?.filter { it.isNotEmpty() }?.distinct()
            )
            val fpKey = normalizedCard.deckId to cardFingerprint(normalizedCard)
            val existingIdx = cardIdx[normalizedCard.id]

            if (existingIdx == null && seenFingerprints.containsKey(fpKey)) {
                continue
            }

            if (existingIdx != null) {
                val existing = mergedCards[existingIdx]
                if (existing.editedByUser && !overwriteEdited) {
                    continue
                }
                mergedCards[existingIdx] = normalizedCard.copy(
                    createdAt = existing.createdAt,
                    updatedAt = normalizedCard.updatedAt.ifBlank { now },
                    retention = existing.retention,
                    notes = normalizedCard.notes ?: existing.notes,
                    studyNotes = normalizedCard.studyNotes ?: existing.studyNotes,
                    obsidianRef = normalizedCard.obsidianRef ?: existing.obsidianRef,
                    diagrams = normalizedCard.diagrams ?: existing.diagrams,
                    audioNotes = normalizedCard.audioNotes ?: existing.audioNotes
                )
            } else {
                cardIdx[normalizedCard.id] = mergedCards.size
                mergedCards.add(normalizedCard)
            }
            seenFingerprints[fpKey] = normalizedCard
        }

        return base.copy(
            schemaVersion = SchemaConstants.SCHEMA_VERSION,
            exportedAt = now,
            allowedIntervalsDays = SchemaConstants.ALLOWED_INTERVALS,
            profiles = mergedProfiles,
            decks = mergedDecks,
            cards = mergedCards
        )
    }
}
