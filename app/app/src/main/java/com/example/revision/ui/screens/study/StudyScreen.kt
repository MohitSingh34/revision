package com.example.revision.ui.screens.study

import android.os.SystemClock
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.example.revision.data.model.AudioNote
import com.example.revision.data.model.Card
import com.example.revision.ui.components.CardStudyViewer
import com.example.revision.ui.viewmodels.GameSessionStats
import kotlinx.coroutines.launch
import java.io.File

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun StudyScreen(
    cards: List<Card>,
    initialIndex: Int = 0,
    isDarkTheme: Boolean,
    audioDir: File,
    gameStats: GameSessionStats,
    onBack: () -> Unit,
    onEditCard: (Card) -> Unit,
    onReviewSubmitted: (cardId: String, interval: Int) -> Unit,
    onMarkCompleted: (cardId: String, initialDays: Int?) -> Unit = { _, _ -> },
    onRecordStudySession: (cardId: String, durationMs: Long) -> Unit = { _, _ -> },
    onMarkCardOpened: (cardId: String) -> Unit = {},
    onInteractionChecked: (Boolean) -> Unit,
    onSaveAudioNote: (cardId: String, AudioNote) -> Unit,
    onDeleteAudioNote: (cardId: String, noteId: String) -> Unit
) {
    if (cards.isEmpty()) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text("No cards to study in this selection.")
                Button(onClick = onBack, modifier = Modifier.padding(top = 16.dp)) {
                    Text("Go Back")
                }
            }
        }
        return
    }

    val clampedInitial = initialIndex.coerceIn(0, cards.lastIndex)
    val pagerState = rememberPagerState(initialPage = clampedInitial, pageCount = { cards.size })
    val coroutineScope = rememberCoroutineScope()

    val safeIndex = pagerState.currentPage.coerceIn(0, cards.lastIndex)
    val currentCard = cards[safeIndex]
    val lifecycleOwner = LocalLifecycleOwner.current

    DisposableEffect(currentCard.id, lifecycleOwner) {
        onMarkCardOpened(currentCard.id)
        var activeStartMs: Long? = SystemClock.elapsedRealtime()
        var accumulatedMs = 0L

        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> {
                    if (activeStartMs == null) activeStartMs = SystemClock.elapsedRealtime()
                }
                Lifecycle.Event.ON_PAUSE -> {
                    activeStartMs?.let {
                        accumulatedMs += (SystemClock.elapsedRealtime() - it).coerceAtLeast(0L)
                        activeStartMs = null
                    }
                }
                else -> {}
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            activeStartMs?.let {
                accumulatedMs += (SystemClock.elapsedRealtime() - it).coerceAtLeast(0L)
            }
            if (accumulatedMs >= 1_000L) {
                onRecordStudySession(currentCard.id, accumulatedMs)
            }
        }
    }

    Scaffold(
        topBar = {
            Column {
                TopAppBar(
                    title = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("${safeIndex + 1} / ${cards.size}", fontWeight = FontWeight.Bold)
                            Spacer(modifier = Modifier.width(12.dp))
                            Text(
                                text = "⚡${gameStats.xp}  🔥${gameStats.streak}",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    },
                    navigationIcon = {
                        IconButton(onClick = onBack) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                        }
                    },
                    actions = {
                        IconButton(onClick = { onEditCard(currentCard) }) {
                            Icon(Icons.Default.Edit, contentDescription = "Edit Card")
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.surface,
                        titleContentColor = MaterialTheme.colorScheme.onSurface
                    )
                )
                LinearProgressIndicator(
                    progress = { (safeIndex + 1).toFloat() / cards.size.toFloat() },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        bottomBar = {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                OutlinedButton(
                    onClick = {
                        if (safeIndex > 0) {
                            coroutineScope.launch { pagerState.animateScrollToPage(safeIndex - 1) }
                        }
                    },
                    enabled = safeIndex > 0
                ) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null)
                    Spacer(Modifier.width(4.dp))
                    Text("Prev")
                }
                OutlinedButton(
                    onClick = {
                        if (safeIndex < cards.lastIndex) {
                            coroutineScope.launch { pagerState.animateScrollToPage(safeIndex + 1) }
                        }
                    },
                    enabled = safeIndex < cards.lastIndex
                ) {
                    Text("Next")
                    Spacer(Modifier.width(4.dp))
                    Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null)
                }
            }
        }
    ) { paddingValues ->
        HorizontalPager(
            state = pagerState,
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues),
            key = { page -> cards[page].id }
        ) { page ->
            val card = cards[page]
            CardStudyViewer(
                card = card,
                isDarkTheme = isDarkTheme,
                audioDir = audioDir,
                onIntervalSelected = { interval ->
                    onReviewSubmitted(card.id, interval)
                    if (page < cards.lastIndex) {
                        coroutineScope.launch { pagerState.animateScrollToPage(page + 1) }
                    } else {
                        onBack()
                    }
                },
                onInteractionChecked = onInteractionChecked,
                onMarkCompleted = { initialDays -> onMarkCompleted(card.id, initialDays) },
                onSaveAudioNote = { note -> onSaveAudioNote(card.id, note) },
                onDeleteAudioNote = { noteId -> onDeleteAudioNote(card.id, noteId) }
            )
        }
    }
}
