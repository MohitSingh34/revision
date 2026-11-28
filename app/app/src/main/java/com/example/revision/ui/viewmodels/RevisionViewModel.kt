package com.example.revision.ui.viewmodels

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.revision.data.model.AudioNote
import com.example.revision.data.model.Card
import com.example.revision.data.model.Deck
import com.example.revision.data.model.Profile
import com.example.revision.data.model.RevisionDatabase
import com.example.revision.data.model.SchemaConstants
import com.example.revision.data.model.SchemaValidator
import com.example.revision.data.model.StudySession
import com.example.revision.data.repository.DatabaseMerger
import com.example.revision.data.repository.RevisionRepository
import com.example.revision.data.saf.ExportMode
import com.example.revision.data.saf.ZipManager
import com.example.revision.domain.spacedrepetition.SpacedRepetitionEngine
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.io.File
import java.util.UUID

data class FilterState(
    val profileId: String? = null,
    val subject: String? = null,
    val tag: String? = null,
    val examRef: String? = null,
    val reviewStatus: String? = null,
    val retentionStatus: String? = null,
    val dueOnly: Boolean = false,
    val searchQuery: String = "",
    val topicPath: List<String> = emptyList()
) {
    fun hasActiveFilters(): Boolean {
        return profileId != null || subject != null || tag != null || examRef != null ||
            reviewStatus != null || retentionStatus != null || dueOnly ||
            searchQuery.isNotBlank() || topicPath.isNotEmpty()
    }
}

enum class DashboardSection {
    HOME,
    STATS,
    TOPICS_AND_CARDS,
    SETTINGS
}

data class GameSessionStats(
    val xp: Int = 0,
    val streak: Int = 0,
    val bestStreak: Int = 0,
    val reviewedToday: Int = 0,
    val correctCount: Int = 0
)

class RevisionViewModel(
    private val repository: RevisionRepository,
    private val zipManager: ZipManager
) : ViewModel() {

    private val _database = MutableStateFlow<RevisionDatabase?>(null)
    val database: StateFlow<RevisionDatabase?> = _database.asStateFlow()

    private val _filters = MutableStateFlow(FilterState())
    val filters: StateFlow<FilterState> = _filters.asStateFlow()

    private val _isDarkTheme = MutableStateFlow(false)
    val isDarkTheme: StateFlow<Boolean> = _isDarkTheme.asStateFlow()

    private val _gameStats = MutableStateFlow(GameSessionStats())
    val gameStats: StateFlow<GameSessionStats> = _gameStats.asStateFlow()

    private val _statusMessage = MutableStateFlow<String?>(null)
    val statusMessage: StateFlow<String?> = _statusMessage.asStateFlow()

    private val _dashboardSection = MutableStateFlow(DashboardSection.HOME)
    val dashboardSection: StateFlow<DashboardSection> = _dashboardSection.asStateFlow()

    private val _topicsTab = MutableStateFlow(0)
    val topicsTab: StateFlow<Int> = _topicsTab.asStateFlow()

    fun setDashboardSection(section: DashboardSection) {
        _dashboardSection.value = section
    }

    fun setTopicsTab(tab: Int) {
        _topicsTab.value = tab
    }

    val audioDir: File get() = repository.audioDir

    val filteredCards: StateFlow<List<Card>> = combine(_database, _filters) { db, f ->
        val allCards = db?.cards ?: emptyList()
        applyFilters(allCards, f)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val topicTreeCards: StateFlow<List<Card>> = combine(_database, _filters) { db, f ->
        val allCards = db?.cards ?: emptyList()
        applyFilters(allCards, f.copy(topicPath = emptyList()))
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    fun initialize(context: Context) {
        viewModelScope.launch {
            repository.seedFromAssetsIfMissing(context)
            val loaded = repository.readDatabase() ?: RevisionDatabase.createEmpty()
            _database.value = loaded
        }
    }

    fun toggleTheme() {
        _isDarkTheme.value = !_isDarkTheme.value
    }

    fun clearStatusMessage() {
        _statusMessage.value = null
    }

    fun updateFilters(transform: (FilterState) -> FilterState) {
        _filters.value = transform(_filters.value)
    }

    fun clearFilters() {
        _filters.value = FilterState()
    }

    private fun applyFilters(cards: List<Card>, f: FilterState): List<Card> {
        val q = f.searchQuery.trim().lowercase()
        return cards.filter { card ->
            if (f.profileId != null && card.profileId != f.profileId) return@filter false
            if (f.subject != null && card.subject != f.subject) return@filter false
            if (f.tag != null && f.tag !in card.tags) return@filter false
            if (f.examRef != null && f.examRef !in (card.examRefs ?: emptyList())) return@filter false
            if (f.reviewStatus != null && card.reviewStatus != f.reviewStatus) return@filter false
            if (f.retentionStatus != null && card.retention.status != f.retentionStatus) return@filter false
            if (f.dueOnly && !SpacedRepetitionEngine.isDue(card)) return@filter false

            if (f.topicPath.isNotEmpty()) {
                val cardPath = card.effectiveTopicPath()
                if (cardPath.size < f.topicPath.size) return@filter false
                if (cardPath.take(f.topicPath.size) != f.topicPath) return@filter false
            }

            if (q.isNotEmpty()) {
                val matches = card.title.lowercase().contains(q) ||
                    card.prompt.lowercase().contains(q) ||
                    card.answer.lowercase().contains(q) ||
                    (card.notes?.lowercase()?.contains(q) == true) ||
                    card.tags.any { it.lowercase().contains(q) } ||
                    card.subject.lowercase().contains(q)
                if (!matches) return@filter false
            }
            true
        }
    }

    fun recordInteractionResult(isCorrect: Boolean) {
        val current = _gameStats.value
        val newStreak = if (isCorrect) current.streak + 1 else 0
        val bonusXp = if (isCorrect) 15 + (newStreak.coerceAtMost(5) * 5) else 5
        _gameStats.value = current.copy(
            xp = current.xp + bonusXp,
            streak = newStreak,
            bestStreak = maxOf(current.bestStreak, newStreak),
            correctCount = current.correctCount + if (isCorrect) 1 else 0
        )
    }

    fun submitReview(cardId: String, intervalDays: Int, responseTimeMs: Int? = null) {
        val currentDb = _database.value ?: return
        val rating = when {
            intervalDays <= 1 -> 1
            intervalDays <= 4 -> 2
            intervalDays <= 15 -> 3
            else -> 4
        }
        val updatedCards = currentDb.cards.map { card ->
            if (card.id == cardId) {
                val newRetention = SpacedRepetitionEngine.calculateNextRetention(
                    currentRetention = card.retention,
                    selectedIntervalDays = intervalDays,
                    rating = rating,
                    responseTimeMs = responseTimeMs
                )
                card.copy(
                    retention = newRetention,
                    updatedAt = SchemaConstants.utcNowIso()
                )
            } else {
                card
            }
        }
        val currentStats = _gameStats.value
        val xpGain = if (intervalDays >= 7) 25 else 15
        _gameStats.value = currentStats.copy(
            xp = currentStats.xp + xpGain,
            reviewedToday = currentStats.reviewedToday + 1
        )
        persistDatabase(currentDb.copy(cards = updatedCards))
    }

    fun markCardOpened(cardId: String) {
        val currentDb = _database.value ?: return
        val target = currentDb.cards.firstOrNull { it.id == cardId } ?: return
        if (target.firstOpenedAt != null) return
        val nowIso = SchemaConstants.utcNowIso()
        val updatedCards = currentDb.cards.map { card ->
            if (card.id == cardId && card.firstOpenedAt == null) {
                card.copy(firstOpenedAt = nowIso)
            } else {
                card
            }
        }
        persistDatabase(currentDb.copy(cards = updatedCards))
    }

    fun recordStudySession(cardId: String, durationMs: Long) {
        if (durationMs < 1_000L) return
        val currentDb = _database.value ?: return
        val nowIso = SchemaConstants.utcNowIso()
        val counted = durationMs > SpacedRepetitionEngine.MIN_SPEED_SESSION_MS &&
            durationMs <= SpacedRepetitionEngine.MAX_SPEED_SESSION_MS
        val session = StudySession(
            recordedAt = nowIso,
            durationMs = durationMs,
            countedForSpeed = counted
        )
        val updatedCards = currentDb.cards.map { card ->
            if (card.id == cardId) {
                card.copy(
                    firstOpenedAt = card.firstOpenedAt ?: nowIso,
                    studySessions = card.studySessions + session
                )
            } else {
                card
            }
        }
        persistDatabase(currentDb.copy(cards = updatedCards))
    }

    fun markCardCompleted(cardId: String, initialDays: Int? = null) {
        val currentDb = _database.value ?: return
        val nowIso = SchemaConstants.utcNowIso()
        var nextDaysUsed = 1
        val updatedCards = currentDb.cards.map { card ->
            if (card.id == cardId) {
                val newRetention = SpacedRepetitionEngine.markCompleted(
                    currentRetention = card.retention,
                    card = card,
                    selectedInitialDays = initialDays
                )
                nextDaysUsed = newRetention.completionStepDays ?: newRetention.intervalDays
                card.copy(
                    firstOpenedAt = card.firstOpenedAt ?: nowIso,
                    retention = newRetention,
                    updatedAt = nowIso
                )
            } else {
                card
            }
        }
        val currentStats = _gameStats.value
        _gameStats.value = currentStats.copy(
            xp = currentStats.xp + 20,
            reviewedToday = currentStats.reviewedToday + 1
        )
        persistDatabase(currentDb.copy(cards = updatedCards))
        val realm = SpacedRepetitionEngine.realmForDays(nextDaysUsed)
        _statusMessage.value = "Ascended to ${realm.title} (${nextDaysUsed}d)!"
    }

    fun saveCard(card: Card) {
        val currentDb = _database.value ?: RevisionDatabase.createEmpty()
        val now = SchemaConstants.utcNowIso()
        val normalizedCard = card.copy(
            tags = SchemaConstants.normalizeTags(card.tags),
            editedByUser = true,
            updatedAt = now
        )

        val profiles = if (currentDb.profiles.any { it.id == normalizedCard.profileId }) {
            currentDb.profiles
        } else {
            currentDb.profiles + Profile(
                id = normalizedCard.profileId,
                name = normalizedCard.profileId.replaceFirstChar { it.uppercase() },
                createdAt = now
            )
        }

        val decks = if (currentDb.decks.any { it.id == normalizedCard.deckId }) {
            currentDb.decks
        } else {
            currentDb.decks + Deck(
                id = normalizedCard.deckId,
                title = normalizedCard.subject,
                profileId = normalizedCard.profileId,
                subject = normalizedCard.subject,
                createdAt = now
            )
        }

        val existingIndex = currentDb.cards.indexOfFirst { it.id == normalizedCard.id }
        val updatedCards = if (existingIndex >= 0) {
            currentDb.cards.toMutableList().apply { set(existingIndex, normalizedCard) }
        } else {
            currentDb.cards + normalizedCard
        }

        persistDatabase(currentDb.copy(profiles = profiles, decks = decks, cards = updatedCards))
        _statusMessage.value = if (existingIndex >= 0) "Card updated" else "Card created"
    }

    fun createNewCardTemplate(): Card {
        val db = _database.value
        val now = SchemaConstants.utcNowIso()
        val defaultProfile = _filters.value.profileId ?: db?.profiles?.firstOrNull()?.id ?: "default"
        val defaultSubject = _filters.value.subject ?: db?.decks?.firstOrNull()?.subject ?: "General"
        val defaultDeck = db?.decks?.firstOrNull { it.subject == defaultSubject }?.id
            ?: SchemaConstants.slugify(defaultSubject, "default-deck")
        val topicPath = _filters.value.topicPath.ifEmpty { listOf("General") }
        val uniqueId = "card-${UUID.randomUUID().toString().take(8)}"

        return Card(
            id = uniqueId,
            deckId = defaultDeck,
            profileId = defaultProfile,
            subject = defaultSubject,
            category = topicPath.last(),
            topicPath = topicPath,
            type = "conceptual",
            reviewStatus = "draft",
            title = "",
            prompt = "",
            answer = "",
            tags = emptyList(),
            createdAt = now,
            updatedAt = now,
            retention = SpacedRepetitionEngine.defaultRetention(now)
        )
    }

    fun deleteCard(cardId: String) {
        val currentDb = _database.value ?: return
        val updatedCards = currentDb.cards.filterNot { it.id == cardId }
        val updatedDb = currentDb.copy(cards = updatedCards)
        persistDatabaseWithOrphanCleanup(updatedDb, "Card deleted")
    }

    fun deleteDeck(deckId: String) {
        val currentDb = _database.value ?: return
        val updatedDecks = currentDb.decks.filterNot { it.id == deckId }
        val updatedCards = currentDb.cards.filterNot { it.deckId == deckId }
        persistDatabaseWithOrphanCleanup(
            currentDb.copy(decks = updatedDecks, cards = updatedCards),
            "Deck deleted"
        )
    }

    fun deleteSubject(subject: String) {
        val currentDb = _database.value ?: return
        val updatedCards = currentDb.cards.filterNot { it.subject == subject }
        val updatedDecks = currentDb.decks.filterNot { it.subject == subject }
        if (_filters.value.subject == subject) {
            updateFilters { it.copy(subject = null, topicPath = emptyList()) }
        }
        persistDatabaseWithOrphanCleanup(
            currentDb.copy(decks = updatedDecks, cards = updatedCards),
            "Subject \"$subject\" deleted"
        )
    }

    fun deleteTopicBranch(topicPathPrefix: List<String>) {
        if (topicPathPrefix.isEmpty()) return
        val currentDb = _database.value ?: return
        val activeSubject = _filters.value.subject
        val updatedCards = currentDb.cards.filterNot { card ->
            if (activeSubject != null && card.subject != activeSubject) return@filterNot false
            val path = card.effectiveTopicPath()
            path.size >= topicPathPrefix.size && path.take(topicPathPrefix.size) == topicPathPrefix
        }
        if (_filters.value.topicPath.take(topicPathPrefix.size) == topicPathPrefix) {
            updateFilters { it.copy(topicPath = emptyList()) }
        }
        persistDatabaseWithOrphanCleanup(
            currentDb.copy(cards = updatedCards),
            "Topic branch deleted"
        )
    }

    fun verifyAllDrafts() {
        val currentDb = _database.value ?: return
        val targetIds = filteredCards.value.map { it.id }.toSet()
        var verifiedCount = 0
        val now = SchemaConstants.utcNowIso()
        val updatedCards = currentDb.cards.map { card ->
            if (card.id in targetIds && card.reviewStatus == "draft") {
                verifiedCount++
                card.copy(reviewStatus = "verified", updatedAt = now)
            } else {
                card
            }
        }
        if (verifiedCount > 0) {
            persistDatabase(currentDb.copy(cards = updatedCards))
            _statusMessage.value = "Verified $verifiedCount draft card(s)"
        } else {
            _statusMessage.value = "No draft cards in current view"
        }
    }

    fun saveAudioNote(cardId: String, note: AudioNote) {
        val currentDb = _database.value ?: return
        val now = SchemaConstants.utcNowIso()
        val updatedCards = currentDb.cards.map { card ->
            if (card.id == cardId) {
                val existing = card.audioNotes.orEmpty().toMutableList()
                val idx = existing.indexOfFirst { it.id == note.id }
                if (idx >= 0) existing[idx] = note else existing.add(note)
                card.copy(
                    audioNotes = existing,
                    editedByUser = true,
                    updatedAt = now
                )
            } else {
                card
            }
        }
        persistDatabase(currentDb.copy(cards = updatedCards))
        _statusMessage.value = "Voice note saved"
    }

    fun deleteAudioNote(cardId: String, noteId: String) {
        val currentDb = _database.value ?: return
        val now = SchemaConstants.utcNowIso()
        val updatedCards = currentDb.cards.map { card ->
            if (card.id == cardId) {
                val remaining = card.audioNotes.orEmpty().filterNot { it.id == noteId }
                card.copy(
                    audioNotes = remaining.ifEmpty { null },
                    editedByUser = true,
                    updatedAt = now
                )
            } else {
                card
            }
        }
        persistDatabaseWithOrphanCleanup(currentDb.copy(cards = updatedCards), "Voice note deleted")
    }

    fun importFromUri(uri: Uri, mergeMode: Boolean) {
        viewModelScope.launch {
            val result = zipManager.importFromUri(uri, repository.audioDir)
            if (result == null) {
                _statusMessage.value = "Import failed: invalid JSON or ZIP"
                return@launch
            }
            val errors = SchemaValidator.validate(result.database)
            if (errors.isNotEmpty()) {
                _statusMessage.value = "Schema warning: ${errors.first()}"
            }

            val finalDb = if (mergeMode) {
                val base = _database.value ?: RevisionDatabase.createEmpty()
                DatabaseMerger.merge(base, result.database)
            } else {
                result.database
            }

            _database.value = finalDb
            repository.writeDatabase(finalDb)
            if (!mergeMode) {
                repository.cleanupOrphanAudio(finalDb)
            }
            val modeLabel = if (mergeMode) "Merged" else "Replaced"
            _statusMessage.value = "$modeLabel ${result.database.cards.size} cards (${result.extractedAudioCount} audio files)"
        }
    }

    fun importFromJsonString(jsonText: String, mergeMode: Boolean) {
        viewModelScope.launch {
            val parsed = try {
                repository.json.decodeFromString<RevisionDatabase>(jsonText.trim())
            } catch (e: Exception) {
                _statusMessage.value = "Invalid JSON: ${e.message?.take(60) ?: "parse error"}"
                return@launch
            }
            val errors = SchemaValidator.validate(parsed)
            val finalDb = if (mergeMode) {
                val base = _database.value ?: RevisionDatabase.createEmpty()
                DatabaseMerger.merge(base, parsed)
            } else {
                parsed
            }
            _database.value = finalDb
            repository.writeDatabase(finalDb)
            if (!mergeMode) {
                repository.cleanupOrphanAudio(finalDb)
            }
            val modeLabel = if (mergeMode) "Merged" else "Replaced"
            val warn = if (errors.isNotEmpty()) " (warning: ${errors.first()})" else ""
            _statusMessage.value = "$modeLabel ${parsed.cards.size} cards$warn"
        }
    }

    fun exportToUri(uri: Uri, mode: ExportMode) {
        viewModelScope.launch {
            val db = _database.value ?: return@launch
            repository.writeDatabase(db)
            val ok = when (mode) {
                ExportMode.JSON_ONLY -> zipManager.exportJson(uri, repository.dbFile)
                ExportMode.AUDIO_ONLY_ZIP -> zipManager.exportBundle(uri, null, repository.audioDir)
                ExportMode.BOTH_ZIP -> zipManager.exportBundle(uri, repository.dbFile, repository.audioDir)
            }
            _statusMessage.value = if (ok) "Export complete" else "Export failed"
        }
    }

    private fun persistDatabase(updatedDb: RevisionDatabase) {
        _database.value = updatedDb
        viewModelScope.launch {
            repository.writeDatabase(updatedDb)
        }
    }

    private fun persistDatabaseWithOrphanCleanup(updatedDb: RevisionDatabase, message: String) {
        _database.value = updatedDb
        viewModelScope.launch {
            repository.writeDatabase(updatedDb)
            val removed = repository.cleanupOrphanAudio(updatedDb)
            _statusMessage.value = if (removed.isNotEmpty()) {
                "$message (cleaned ${removed.size} orphan audio)"
            } else {
                message
            }
        }
    }
}
