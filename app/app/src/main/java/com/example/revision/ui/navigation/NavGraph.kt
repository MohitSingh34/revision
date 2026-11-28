package com.example.revision.ui.navigation

import android.net.Uri
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.navArgument
import com.example.revision.ui.screens.DashboardScreen
import com.example.revision.ui.screens.NotesGenerationScreen
import com.example.revision.ui.screens.cardeditor.CardEditorScreen
import com.example.revision.ui.screens.study.StudyScreen
import com.example.revision.ui.viewmodels.RevisionViewModel

@Composable
fun RevisionNavGraph(
    navController: NavHostController,
    viewModel: RevisionViewModel
) {
    val database by viewModel.database.collectAsState()
    val isDarkTheme by viewModel.isDarkTheme.collectAsState()
    val gameStats by viewModel.gameStats.collectAsState()
    val cards = database?.cards ?: emptyList()

    NavHost(
        navController = navController,
        startDestination = "dashboard"
    ) {
        composable("dashboard") {
            DashboardScreen(
                viewModel = viewModel,
                onNavigateToStudy = { selectedCards, startIndex ->
                    val ids = Uri.encode(selectedCards.joinToString(",") { it.id })
                    navController.navigate("study/$ids?startIndex=$startIndex")
                },
                onNavigateToEditor = { cardId ->
                    if (cardId == null) {
                        navController.navigate("editor")
                    } else {
                        navController.navigate("editor?cardId=${Uri.encode(cardId)}")
                    }
                },
                onNavigateToNotesGen = {
                    navController.navigate("notes_generation")
                }
            )
        }

        composable(
            route = "study/{cardIds}?startIndex={startIndex}",
            arguments = listOf(
                navArgument("startIndex") {
                    type = NavType.IntType
                    defaultValue = 0
                }
            )
        ) { backStackEntry ->
            val idString = Uri.decode(backStackEntry.arguments?.getString("cardIds") ?: "")
            val startIndex = backStackEntry.arguments?.getInt("startIndex") ?: 0
            val orderedIds = idString.split(",").filter { it.isNotEmpty() }
            val studyQueue = remember(cards, orderedIds) {
                val map = cards.associateBy { it.id }
                orderedIds.mapNotNull { map[it] }
            }

            StudyScreen(
                cards = studyQueue,
                initialIndex = startIndex,
                isDarkTheme = isDarkTheme,
                audioDir = viewModel.audioDir,
                gameStats = gameStats,
                onBack = { navController.popBackStack() },
                onEditCard = { card ->
                    navController.navigate("editor?cardId=${Uri.encode(card.id)}")
                },
                onReviewSubmitted = { cardId, interval ->
                    viewModel.submitReview(cardId, interval)
                },
                onMarkCompleted = { cardId, initialDays ->
                    viewModel.markCardCompleted(cardId, initialDays)
                },
                onRecordStudySession = { cardId, durationMs ->
                    viewModel.recordStudySession(cardId, durationMs)
                },
                onMarkCardOpened = { cardId ->
                    viewModel.markCardOpened(cardId)
                },
                onInteractionChecked = { isCorrect ->
                    viewModel.recordInteractionResult(isCorrect)
                },
                onSaveAudioNote = { cardId, note ->
                    viewModel.saveAudioNote(cardId, note)
                },
                onDeleteAudioNote = { cardId, noteId ->
                    viewModel.deleteAudioNote(cardId, noteId)
                }
            )
        }

        composable(
            route = "editor?cardId={cardId}",
            arguments = listOf(navArgument("cardId") {
                type = NavType.StringType
                nullable = true
                defaultValue = null
            })
        ) { backStackEntry ->
            val cardId = backStackEntry.arguments?.getString("cardId")
            val cardToEdit = remember(cards, cardId) {
                cards.firstOrNull { it.id == cardId } ?: viewModel.createNewCardTemplate()
            }

            CardEditorScreen(
                card = cardToEdit,
                audioDir = viewModel.audioDir,
                onSave = { updated -> viewModel.saveCard(updated) },
                onSaveAudioNote = { note -> viewModel.saveAudioNote(cardToEdit.id, note) },
                onDeleteAudioNote = { noteId -> viewModel.deleteAudioNote(cardToEdit.id, noteId) },
                onBack = { navController.popBackStack() }
            )
        }

        composable("notes_generation") {
            val importMergeLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
                androidx.activity.result.contract.ActivityResultContracts.OpenDocument()
            ) { uri ->
                uri?.let {
                    viewModel.importFromUri(it, mergeMode = true)
                    navController.popBackStack()
                }
            }
            NotesGenerationScreen(
                onBack = { navController.popBackStack() },
                onImportFileMerge = {
                    importMergeLauncher.launch(arrayOf("application/json", "application/zip", "*/*"))
                },
                onPasteJsonImport = { jsonText, merge ->
                    viewModel.importFromJsonString(jsonText, merge)
                    navController.popBackStack()
                }
            )
        }
    }
}
