package com.example.revision.ui.screens

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.FormatQuote
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.NotificationsNone
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.Style
import androidx.compose.material.icons.filled.Upload
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.revision.R
import java.time.LocalTime
import com.example.revision.ui.theme.WarmCreamBgAlt
import com.example.revision.ui.theme.WarmCreamBorder
import com.example.revision.ui.theme.WarmLavender
import com.example.revision.ui.theme.WarmLavenderPill
import com.example.revision.ui.theme.WarmLavenderSoft
import com.example.revision.ui.theme.WarmPeach
import com.example.revision.ui.theme.WarmPeachSoft
import com.example.revision.ui.theme.WarmPlumPrimary
import com.example.revision.ui.theme.WarmQuoteEnd
import com.example.revision.ui.theme.WarmQuoteStart
import com.example.revision.data.model.Card
import com.example.revision.data.model.Profile
import com.example.revision.ui.viewmodels.DashboardSection
import com.example.revision.data.saf.ExportMode
import com.example.revision.domain.spacedrepetition.SpacedRepetitionEngine
import com.example.revision.ui.components.DashboardStatsBar
import com.example.revision.ui.components.TopicTree
import com.example.revision.ui.theme.GitHubDanger
import com.example.revision.ui.theme.GitHubPrimary
import com.example.revision.ui.theme.GitHubPrimaryVariant
import com.example.revision.ui.theme.GitHubPurple
import com.example.revision.ui.theme.GitHubSuccess
import com.example.revision.ui.theme.GitHubWarning
import com.example.revision.ui.viewmodels.GameSessionStats
import com.example.revision.ui.viewmodels.RevisionViewModel
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DashboardScreen(
    viewModel: RevisionViewModel,
    onNavigateToStudy: (List<Card>, Int) -> Unit,
    onNavigateToEditor: (String?) -> Unit,
    onNavigateToNotesGen: () -> Unit
) {
    val database by viewModel.database.collectAsState()
    val filteredCards by viewModel.filteredCards.collectAsState()
    val topicTreeCards by viewModel.topicTreeCards.collectAsState()
    val filters by viewModel.filters.collectAsState()
    val isDarkTheme by viewModel.isDarkTheme.collectAsState()
    val gameStats by viewModel.gameStats.collectAsState()
    val statusMessage by viewModel.statusMessage.collectAsState()

    val allCards = database?.cards ?: emptyList()
    val profiles = database?.profiles ?: emptyList()

    // Profile-scoped cards for Home & TopicTree when a specific user is selected
    val userScopedCards = remember(allCards, filters.profileId) {
        if (filters.profileId == null) allCards
        else allCards.filter { it.profileId == filters.profileId }
    }

    val snackbarHostState = remember { SnackbarHostState() }
    val drawerState = rememberDrawerState(DrawerValue.Closed)
    val scope = rememberCoroutineScope()

    val currentSection by viewModel.dashboardSection.collectAsState()
    val topicsTab by viewModel.topicsTab.collectAsState()
    var showSearchBar by remember { mutableStateOf(false) }

    BackHandler(
        enabled = drawerState.isOpen ||
            showSearchBar ||
            currentSection == DashboardSection.TOPICS_AND_CARDS
    ) {
        when {
            drawerState.isOpen -> scope.launch { drawerState.close() }
            showSearchBar -> showSearchBar = false
            topicsTab == 1 -> viewModel.setTopicsTab(0)
            filters.topicPath.isNotEmpty() -> {
                viewModel.updateFilters { it.copy(topicPath = it.topicPath.dropLast(1)) }
            }
            else -> viewModel.setDashboardSection(DashboardSection.HOME)
        }
    }

    LaunchedEffect(statusMessage) {
        statusMessage?.let {
            snackbarHostState.showSnackbar(it)
            viewModel.clearStatusMessage()
        }
    }

    var pendingMergeImport by remember { mutableStateOf(true) }
    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let { viewModel.importFromUri(it, pendingMergeImport) }
    }
    var pendingExportMode by remember { mutableStateOf(ExportMode.BOTH_ZIP) }
    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { uri ->
        uri?.let { viewModel.exportToUri(it, pendingExportMode) }
    }

    var confirmDeleteTopic by remember { mutableStateOf<List<String>?>(null) }
    var confirmDeleteSubject by remember { mutableStateOf<String?>(null) }

    ModalNavigationDrawer(
        drawerState = drawerState,
        drawerContent = {
            ModalDrawerSheet(modifier = Modifier.width(300.dp)) {
                DrawerContent(
                    profiles = profiles,
                    selectedProfileId = filters.profileId,
                    gameStats = gameStats,
                    currentSection = currentSection,
                    isDarkTheme = isDarkTheme,
                    selectedSubject = filters.subject,
                    onSelectProfile = { profileId ->
                        viewModel.updateFilters { it.copy(profileId = profileId, topicPath = emptyList()) }
                    },
                    onSelectSection = { section ->
                        viewModel.setDashboardSection(section)
                        scope.launch { drawerState.close() }
                    },
                    onNewCard = {
                        scope.launch { drawerState.close() }
                        onNavigateToEditor(null)
                    },
                    onOpenNotesGen = {
                        scope.launch { drawerState.close() }
                        onNavigateToNotesGen()
                    },
                    onVerifyDrafts = {
                        scope.launch { drawerState.close() }
                        viewModel.verifyAllDrafts()
                    },
                    onImport = { merge ->
                        scope.launch { drawerState.close() }
                        pendingMergeImport = merge
                        importLauncher.launch(arrayOf("application/json", "application/zip", "*/*"))
                    },
                    onExport = { mode, filename ->
                        scope.launch { drawerState.close() }
                        pendingExportMode = mode
                        exportLauncher.launch(filename)
                    },
                    onToggleTheme = { viewModel.toggleTheme() },
                    onDeleteSubject = { subj ->
                        scope.launch { drawerState.close() }
                        confirmDeleteSubject = subj
                    }
                )
            }
        }
    ) {
        Scaffold(
            snackbarHost = { SnackbarHost(snackbarHostState) },
            containerColor = MaterialTheme.colorScheme.background,
            topBar = {
                TopAppBar(
                    navigationIcon = {
                        IconButton(onClick = { scope.launch { drawerState.open() } }) {
                            Icon(Icons.Default.Menu, contentDescription = "Menu")
                        }
                    },
                    title = {
                        if (currentSection != DashboardSection.HOME) {
                            Text(
                                text = when (currentSection) {
                                    DashboardSection.STATS -> "Statistics"
                                    DashboardSection.TOPICS_AND_CARDS -> "Topics & Cards"
                                    DashboardSection.SETTINGS -> "Settings"
                                    else -> ""
                                },
                                fontFamily = FontFamily.Serif,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    },
                    actions = {
                        if (currentSection == DashboardSection.HOME) {
                            val dueCount = userScopedCards.count { SpacedRepetitionEngine.isDue(it) }
                            IconButton(onClick = {
                                val due = userScopedCards.filter { SpacedRepetitionEngine.isDue(it) }
                                if (due.isNotEmpty()) {
                                    onNavigateToStudy(due, 0)
                                } else {
                                    scope.launch { snackbarHostState.showSnackbar("All cards caught up!") }
                                }
                            }) {
                                Box {
                                    Icon(Icons.Default.NotificationsNone, contentDescription = "Due Cards")
                                    if (dueCount > 0) {
                                        Box(
                                            modifier = Modifier
                                                .size(8.dp)
                                                .align(Alignment.TopEnd)
                                                .clip(CircleShape)
                                                .background(WarmPlumPrimary)
                                        )
                                    }
                                }
                            }
                        } else {
                            val activeProfileName = profiles.firstOrNull { it.id == filters.profileId }?.name
                                ?: filters.profileId
                                ?: "All Users"
                            UserSelectorPill(
                                activeLabel = activeProfileName,
                                profiles = profiles,
                                allCards = allCards,
                                selectedProfileId = filters.profileId,
                                onSelectProfile = { pid ->
                                    viewModel.updateFilters { it.copy(profileId = pid, topicPath = emptyList()) }
                                }
                            )
                            if (currentSection == DashboardSection.TOPICS_AND_CARDS) {
                                IconButton(onClick = { onNavigateToEditor(null) }) {
                                    Icon(Icons.Default.Add, contentDescription = "New Card")
                                }
                                IconButton(onClick = { showSearchBar = !showSearchBar }) {
                                    Icon(Icons.Default.Search, contentDescription = "Search")
                                }
                            }
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.background,
                        titleContentColor = MaterialTheme.colorScheme.onBackground
                    )
                )
            },
            bottomBar = {
                Surface(
                    shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
                    color = MaterialTheme.colorScheme.surface,
                    shadowElevation = 8.dp
                ) {
                    NavigationBar(
                        containerColor = Color.Transparent,
                        tonalElevation = 0.dp
                    ) {
                        val navColors = NavigationBarItemDefaults.colors(
                            selectedIconColor = MaterialTheme.colorScheme.primary,
                            selectedTextColor = MaterialTheme.colorScheme.primary,
                            indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                            unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                            unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        NavigationBarItem(
                            selected = currentSection == DashboardSection.HOME,
                            onClick = { viewModel.setDashboardSection(DashboardSection.HOME) },
                            icon = { Icon(Icons.Default.Home, contentDescription = "Home") },
                            label = { Text("Home", fontWeight = FontWeight.SemiBold) },
                            colors = navColors
                        )
                        NavigationBarItem(
                            selected = currentSection == DashboardSection.STATS,
                            onClick = { viewModel.setDashboardSection(DashboardSection.STATS) },
                            icon = { Icon(Icons.Default.BarChart, contentDescription = "Stats") },
                            label = { Text("Stats", fontWeight = FontWeight.SemiBold) },
                            colors = navColors
                        )
                        NavigationBarItem(
                            selected = currentSection == DashboardSection.TOPICS_AND_CARDS,
                            onClick = { viewModel.setDashboardSection(DashboardSection.TOPICS_AND_CARDS) },
                            icon = { Icon(Icons.Default.Style, contentDescription = "Cards") },
                            label = { Text("Cards", fontWeight = FontWeight.SemiBold) },
                            colors = navColors
                        )
                        NavigationBarItem(
                            selected = currentSection == DashboardSection.SETTINGS,
                            onClick = { viewModel.setDashboardSection(DashboardSection.SETTINGS) },
                            icon = { Icon(Icons.Default.Settings, contentDescription = "Settings") },
                            label = { Text("Settings", fontWeight = FontWeight.SemiBold) },
                            colors = navColors
                        )
                    }
                }
            },
            floatingActionButton = {
                if (currentSection == DashboardSection.TOPICS_AND_CARDS) {
                    if (filteredCards.isNotEmpty()) {
                        FloatingActionButton(
                            onClick = { onNavigateToStudy(filteredCards, 0) },
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 16.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Default.PlayArrow, contentDescription = "Study")
                                Spacer(Modifier.width(4.dp))
                                Text("Study (${filteredCards.size})", fontWeight = FontWeight.Bold)
                            }
                        }
                    } else {
                        FloatingActionButton(
                            onClick = { onNavigateToEditor(null) },
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary
                        ) {
                            Icon(Icons.Default.Add, contentDescription = "New Card")
                        }
                    }
                }
            }
        ) { paddingValues ->
            when (currentSection) {
                DashboardSection.HOME -> {
                    CreativeHomeScreen(
                        cards = userScopedCards,
                        activeProfileName = profiles.firstOrNull { it.id == filters.profileId }?.name ?: "All Users",
                        gameStats = gameStats,
                        onStartDueStudy = {
                            val due = userScopedCards.filter { SpacedRepetitionEngine.isDue(it) }
                            onNavigateToStudy(due.ifEmpty { userScopedCards }, 0)
                        },
                        onOpenSubject = { subject ->
                            viewModel.updateFilters { it.copy(subject = subject, topicPath = emptyList()) }
                            viewModel.setTopicsTab(0)
                            viewModel.setDashboardSection(DashboardSection.TOPICS_AND_CARDS)
                        },
                        onBrowseTopics = {
                            viewModel.setTopicsTab(0)
                            viewModel.setDashboardSection(DashboardSection.TOPICS_AND_CARDS)
                        },
                        onViewStats = {
                            viewModel.setDashboardSection(DashboardSection.STATS)
                        },
                        onStudyCard = { card ->
                            val idx = userScopedCards.indexOfFirst { it.id == card.id }.coerceAtLeast(0)
                            onNavigateToStudy(userScopedCards, idx)
                        },
                        modifier = Modifier.padding(paddingValues)
                    )
                }
                DashboardSection.STATS -> {
                    StatsOverviewScreen(
                        cards = userScopedCards,
                        gameStats = gameStats,
                        onOpenSubject = { subject ->
                            viewModel.updateFilters { it.copy(subject = subject, topicPath = emptyList()) }
                            viewModel.setTopicsTab(0)
                            viewModel.setDashboardSection(DashboardSection.TOPICS_AND_CARDS)
                        },
                        modifier = Modifier.padding(paddingValues)
                    )
                }
                DashboardSection.TOPICS_AND_CARDS -> {
                    TopicsAndCardsWorkspace(
                        viewModel = viewModel,
                        userScopedCards = userScopedCards,
                        topicTreeCards = topicTreeCards,
                        filteredCards = filteredCards,
                        showSearchBar = showSearchBar,
                        onNavigateToStudy = onNavigateToStudy,
                        onNavigateToEditor = onNavigateToEditor,
                        onRequestDeleteTopic = { confirmDeleteTopic = it },
                        modifier = Modifier.padding(paddingValues)
                    )
                }
                DashboardSection.SETTINGS -> {
                    SettingsOverviewScreen(
                        profiles = profiles,
                        allCards = allCards,
                        selectedProfileId = filters.profileId,
                        isDarkTheme = isDarkTheme,
                        selectedSubject = filters.subject,
                        onSelectProfile = { pid ->
                            viewModel.updateFilters { it.copy(profileId = pid, topicPath = emptyList()) }
                        },
                        onToggleTheme = { viewModel.toggleTheme() },
                        onNewCard = { onNavigateToEditor(null) },
                        onOpenNotesGen = onNavigateToNotesGen,
                        onVerifyDrafts = { viewModel.verifyAllDrafts() },
                        onImport = { merge ->
                            pendingMergeImport = merge
                            importLauncher.launch(arrayOf("application/json", "application/zip", "*/*"))
                        },
                        onExport = { mode, filename ->
                            pendingExportMode = mode
                            exportLauncher.launch(filename)
                        },
                        onDeleteSubject = { subj -> confirmDeleteSubject = subj },
                        modifier = Modifier.padding(paddingValues)
                    )
                }
            }
        }
    }

    confirmDeleteTopic?.let { path ->
        AlertDialog(
            onDismissRequest = { confirmDeleteTopic = null },
            title = { Text("Delete Topic Branch?") },
            text = { Text("Delete all cards under \"${path.joinToString(" / ")}\" and clean up orphan audio?") },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.deleteTopicBranch(path)
                    confirmDeleteTopic = null
                }) { Text("Delete", color = GitHubDanger) }
            },
            dismissButton = {
                TextButton(onClick = { confirmDeleteTopic = null }) { Text("Cancel") }
            }
        )
    }

    confirmDeleteSubject?.let { subj ->
        AlertDialog(
            onDismissRequest = { confirmDeleteSubject = null },
            title = { Text("Delete Subject?") },
            text = { Text("Delete all decks and cards in \"$subj\" and clean up orphan audio?") },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.deleteSubject(subj)
                    confirmDeleteSubject = null
                }) { Text("Delete", color = GitHubDanger) }
            },
            dismissButton = {
                TextButton(onClick = { confirmDeleteSubject = null }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun CreativeHomeScreen(
    cards: List<Card>,
    activeProfileName: String,
    gameStats: GameSessionStats,
    onStartDueStudy: () -> Unit,
    onOpenSubject: (String) -> Unit,
    onBrowseTopics: () -> Unit,
    onViewStats: () -> Unit,
    onStudyCard: (Card) -> Unit,
    modifier: Modifier = Modifier
) {
    val completedCount = remember(cards) { cards.count { SpacedRepetitionEngine.isCompleted(it) } }
    val cultivation = remember(cards) { SpacedRepetitionEngine.overallCultivation(cards) }
    val (linesPerMin, _) = remember(cards) { SpacedRepetitionEngine.calculateLinesPerMinute(cards) }
    val estMinutesLeft = remember(cards) { SpacedRepetitionEngine.estimateRemainingMinutes(cards) }
    val estTimeLabel = SpacedRepetitionEngine.formatMinutesEstimate(estMinutesLeft)
    val subjects = remember(cards) {
        cards.groupBy { it.subject }.entries.sortedByDescending { it.value.size }
    }
    val currentHour = remember { LocalTime.now().hour }
    val (greeting, greetingSubtitle, heroDrawable) = remember(currentHour) {
        when (currentHour) {
            in 5..11 -> Triple("Good Morning!", "Let's make today count. ♡", R.drawable.girl_morning)
            in 12..16 -> Triple("Good Afternoon!", "Keep your momentum going. ☀", R.drawable.girl_afternoon)
            in 17..20 -> Triple("Good Evening!", "Unwind and review calmly. ✨", R.drawable.girl_evening)
            in 21..22 -> Triple("Good Night!", "One quiet step before bed. 🌙", R.drawable.girl_night)
            else -> Triple("Good Night!", "Rest well, dream big. 💤", R.drawable.girl_sleep)
        }
    }
    val hourlyThought = remember(currentHour) {
        val quotes = listOf(
            "Small steps every day\nlead to big results. ✨",
            "Quiet focus now builds\nlasting clarity later. ✨",
            "One page at a time\nturns effort into skill. ✨",
            "Consistency beats intensity\nwhen memory grows deep. ✨",
            "Every review strengthens\nwhat you already know. ✨",
            "Stay patient with progress;\nroots grow before blooms. ✨",
            "Short, honest sessions\nbeat rushed cramming. ✨",
            "Calm minds remember more\nthan hurried ones ever do. ✨",
            "Show up for ten minutes;\nmomentum does the rest. ✨",
            "Mastery is just repetition\nwith a little more care. ✨",
            "What you revisit today\nstays with you tomorrow. ✨",
            "Gentle discipline today\nmakes future exams light. ✨",
            "Keep the streak alive\none thoughtful card at a time. ✨",
            "Deep understanding grows\nfrom revisiting the basics. ✨",
            "Progress feels invisible\nuntil everything clicks. ✨",
            "Slow down, read well,\nand let concepts settle. ✨",
            "Your future self thanks\nthe focus you give today. ✨",
            "Clear one small topic;\nclarity compounds fast. ✨",
            "Steady daily practice\nturns doubt into ease. ✨",
            "Reviewing today saves\nhours of relearning later. ✨",
            "A calm evening review\nlocks in what you learned. ✨",
            "End the day proud of\nevery concept you kept. ✨",
            "Rest is part of memory;\nlet your mind absorb it. ✨",
            "Even a quiet night card\nkeeps your spark alive. ✨"
        )
        quotes[currentHour % quotes.size]
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 18.dp)
            .padding(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Greeting Header
        Column(modifier = Modifier.padding(top = 2.dp)) {
            Text(
                text = greeting,
                fontFamily = FontFamily.Serif,
                fontSize = 32.sp,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onBackground
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = greetingSubtitle,
                fontFamily = FontFamily.Serif,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        // Time-of-Day Girl Illustration (Left) + Vertical Progress Card (Right)
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Image(
                painter = painterResource(id = heroDrawable),
                contentDescription = greeting,
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .weight(1.1f)
                    .height(195.dp)
            )

            Surface(
                modifier = Modifier.weight(0.95f),
                shape = RoundedCornerShape(24.dp),
                color = MaterialTheme.colorScheme.surface,
                shadowElevation = 2.dp
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(
                                    MaterialTheme.colorScheme.surface,
                                    WarmCreamBgAlt.copy(alpha = 0.55f)
                                )
                            )
                        )
                        .padding(horizontal = 14.dp, vertical = 16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.primaryContainer
                    ) {
                        val badgeText = if (cultivation.heldSubjectsCount > 0) {
                            "${cultivation.realm.title} ×${cultivation.heldSubjectsCount}"
                        } else {
                            cultivation.realm.title
                        }
                        Text(
                            text = badgeText,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
                        )
                    }
                    Spacer(Modifier.height(10.dp))
                    Text(
                        text = "Your Progress",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = "$completedCount / ${cards.size}",
                        fontFamily = FontFamily.Serif,
                        fontSize = 30.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "Cards Completed",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(12.dp))
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(18.dp))
                            .clickable { onStartDueStudy() },
                        shape = RoundedCornerShape(18.dp),
                        color = MaterialTheme.colorScheme.primaryContainer
                    ) {
                        Text(
                            text = "Let's Study →",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                        )
                    }
                }
            }
        }

        // Your Study Plan Card (6-tier ladder up to Day 90 ONLY)
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(22.dp),
            color = MaterialTheme.colorScheme.surface,
            shadowElevation = 2.dp
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            Icons.Default.CalendarMonth,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "Your Study Plan",
                            fontFamily = FontFamily.Serif,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    Text(
                        text = "View All →",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.clickable { onViewStats() }
                    )
                }

                Spacer(Modifier.height(16.dp))

                // 6-step ladder: Day 1, Day 3, Day 7, Day 15, Day 30, Day 90
                val ladder = SpacedRepetitionEngine.COMPLETION_LADDER
                val currentHeldDays = cultivation.realm.minDays
                val nextTargetDays = ladder.firstOrNull { it > currentHeldDays } ?: 90
                val nextTargetRealm = SpacedRepetitionEngine.realmForDays(nextTargetDays)

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    ladder.forEachIndexed { idx, days ->
                        val isHeld = currentHeldDays >= days
                        val isNextTarget = days == nextTargetDays && !isHeld
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier.weight(1f)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(CircleShape)
                                    .background(
                                        when {
                                            isNextTarget || isHeld -> WarmLavender
                                            else -> MaterialTheme.colorScheme.surfaceVariant
                                        }
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = when {
                                        isHeld -> Icons.Default.Check
                                        isNextTarget -> Icons.Default.MenuBook
                                        else -> Icons.Default.Lock
                                    },
                                    contentDescription = "Day $days",
                                    tint = if (isHeld || isNextTarget) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                            Spacer(Modifier.height(6.dp))
                            Text(
                                text = "Day $days",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = if (isNextTarget || isHeld) FontWeight.Bold else FontWeight.Normal,
                                color = if (isNextTarget || isHeld) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                Spacer(Modifier.height(14.dp))

                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .clickable { onStartDueStudy() },
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = if (currentHeldDays >= 90) "✨ Saint Realm Held! Keep backlog at 0 ✨"
                            else "✨ Study ≥90% cards to unlock ${nextTargetRealm.title} ✨",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.weight(1f)
                        )
                        Icon(
                            Icons.Default.ChevronRight,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        // 2-Column Est. Remaining & Reading Pace Cards
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            MetricWaveCard(
                title = "Est. Remaining",
                value = estTimeLabel,
                icon = Icons.Default.BarChart,
                iconBg = WarmLavenderSoft,
                iconTint = WarmLavender,
                waveColor = WarmLavender.copy(alpha = 0.22f),
                modifier = Modifier.weight(1f)
            )
            MetricWaveCard(
                title = "Reading Pace",
                value = "${"%.2f".format(linesPerMin)} /min",
                icon = Icons.Default.Bolt,
                iconBg = WarmPeachSoft,
                iconTint = WarmPeach,
                waveColor = WarmPeach.copy(alpha = 0.25f),
                modifier = Modifier.weight(1f)
            )
        }

        // Subjects Section
        if (subjects.isNotEmpty()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        Icons.Default.Layers,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "Subjects",
                        fontFamily = FontFamily.Serif,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Medium
                    )
                }
                Text(
                    text = "See All →",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.clickable { onBrowseTopics() }
                )
            }

            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                subjects.chunked(2).forEach { rowItems ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        rowItems.forEachIndexed { idx, (subject, subjCards) ->
                            val subjCult = remember(subject, subjCards) {
                                SpacedRepetitionEngine.subjectCultivation(subject, subjCards)
                            }
                            SubjectHomeCard(
                                subject = subject,
                                cardCount = subjCards.size,
                                heldTitle = if (subjCult.heldRealm.minDays > 0) subjCult.heldRealm.title else null,
                                isAltIcon = idx % 2 == 1,
                                onClick = { onOpenSubject(subject) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                        if (rowItems.size == 1) {
                            Spacer(modifier = Modifier.weight(1f))
                        }
                    }
                }
            }
        }

        // Quote Banner (hourly rotating thought + flower)
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(20.dp),
            color = Color.Transparent
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.horizontalGradient(
                            colors = listOf(WarmQuoteStart, WarmQuoteEnd)
                        )
                    )
                    .padding(horizontal = 18.dp, vertical = 14.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        Icons.Default.FormatQuote,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f),
                        modifier = Modifier.size(28.dp)
                    )
                    Spacer(Modifier.width(10.dp))
                    Text(
                        text = hourlyThought,
                        fontFamily = FontFamily.Serif,
                        fontStyle = FontStyle.Italic,
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(Modifier.width(8.dp))
                    Image(
                        painter = painterResource(id = R.drawable.flower_botanical),
                        contentDescription = null,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .size(54.dp)
                            .graphicsLayer { alpha = 0.85f }
                    )
                }
            }
        }
    }
}

@Composable
private fun MetricWaveCard(
    title: String,
    value: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    iconBg: Color,
    iconTint: Color,
    waveColor: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
        shadowElevation = 1.dp
    ) {
        Box(modifier = Modifier.fillMaxWidth()) {
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(24.dp)
                    .align(Alignment.BottomCenter)
            ) {
                val path = Path().apply {
                    moveTo(0f, size.height * 0.65f)
                    cubicTo(
                        size.width * 0.30f, size.height * 0.10f,
                        size.width * 0.70f, size.height * 0.95f,
                        size.width, size.height * 0.35f
                    )
                    lineTo(size.width, size.height)
                    lineTo(0f, size.height)
                    close()
                }
                drawPath(path, color = waveColor)
            }
            Row(
                modifier = Modifier.padding(14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(iconBg),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(icon, contentDescription = null, tint = iconTint, modifier = Modifier.size(20.dp))
                }
                Spacer(Modifier.width(10.dp))
                Column {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = value,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }
    }
}

@Composable
private fun SubjectHomeCard(
    subject: String,
    cardCount: Int,
    heldTitle: String?,
    isAltIcon: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier
            .clip(RoundedCornerShape(20.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
        shadowElevation = 1.dp
    ) {
        Box(modifier = Modifier.fillMaxWidth()) {
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(28.dp)
                    .align(Alignment.BottomCenter)
            ) {
                val path = Path().apply {
                    moveTo(0f, size.height * 0.85f)
                    cubicTo(
                        size.width * 0.45f, size.height * 0.25f,
                        size.width * 0.75f, size.height * 0.75f,
                        size.width, size.height * 0.15f
                    )
                    lineTo(size.width, size.height)
                    lineTo(0f, size.height)
                    close()
                }
                drawPath(path, color = WarmLavenderSoft.copy(alpha = 0.65f))
            }
            Column(modifier = Modifier.padding(14.dp)) {
                Icon(
                    imageVector = if (isAltIcon) Icons.Default.Storage else Icons.Default.Folder,
                    contentDescription = null,
                    tint = WarmLavender,
                    modifier = Modifier.size(22.dp)
                )
                Spacer(Modifier.height(10.dp))
                Text(
                    text = subject,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(Modifier.height(2.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (heldTitle != null) "$cardCount cards · $heldTitle" else "$cardCount cards",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Box(
                        modifier = Modifier
                            .size(26.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.surfaceVariant),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            Icons.Default.ChevronRight,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun StatsOverviewScreen(
    cards: List<Card>,
    gameStats: GameSessionStats,
    onOpenSubject: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val cultivation = remember(cards) { SpacedRepetitionEngine.overallCultivation(cards) }
    val (linesPerMin, isMeasured) = remember(cards) { SpacedRepetitionEngine.calculateLinesPerMinute(cards) }
    val estTimeLabel = SpacedRepetitionEngine.formatMinutesEstimate(
        remember(cards) { SpacedRepetitionEngine.estimateRemainingMinutes(cards) }
    )
    val totalStudyMs = remember(cards) { cards.sumOf { SpacedRepetitionEngine.totalTimeSpentMs(it) } }
    val subjects = remember(cards) { cards.groupBy { it.subject }.entries.sortedByDescending { it.value.size } }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        DashboardStatsBar(cards = cards, gameStats = gameStats)

        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.7f))
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Overall Cultivation",
                    fontFamily = FontFamily.Serif,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = if (cultivation.heldSubjectsCount > 0)
                        "${cultivation.realm.chinese} · ${cultivation.realm.title} ×${cultivation.heldSubjectsCount} subjects"
                    else "Mortal (${cultivation.heldSubjectsCount}/${cultivation.totalSubjectsCount} subjects at ≥90%)",
                    style = MaterialTheme.typography.titleSmall,
                    color = Color(cultivation.realm.colorHex),
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "Est. Remaining: $estTimeLabel · Pace: ${"%.2f".format(linesPerMin)} lines/min${if (isMeasured) "" else " (initial)"} · Studied: ${SpacedRepetitionEngine.formatDuration(totalStudyMs)} · Backlog: ${cultivation.totalBacklogCount}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        subjects.forEach { (subject, subjCards) ->
            val sc = remember(subject, subjCards) { SpacedRepetitionEngine.subjectCultivation(subject, subjCards) }
            val activeCount = subjCards.count { SpacedRepetitionEngine.isCompleted(it) }
            val ratio = if (subjCards.isEmpty()) 0f else activeCount.toFloat() / subjCards.size
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .clickable { onOpenSubject(subject) },
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.7f))
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(subject, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        SmallTag(
                            text = if (sc.heldRealm.minDays > 0) "${sc.heldRealm.title} (${sc.heldCount}/${sc.totalCards})" else "Mortal",
                            color = Color(sc.heldRealm.colorHex)
                        )
                    }
                    Spacer(Modifier.height(6.dp))
                    LinearProgressIndicator(
                        progress = { ratio },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(RoundedCornerShape(3.dp)),
                        color = Color(sc.heldRealm.colorHex)
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = "$activeCount / ${subjCards.size} active · Peak: ${sc.peakRealm.title} (${sc.peakCount}/${sc.totalCards}) · Backlog: ${sc.backlogCount}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
private fun SettingsOverviewScreen(
    profiles: List<Profile>,
    allCards: List<Card>,
    selectedProfileId: String?,
    isDarkTheme: Boolean,
    selectedSubject: String?,
    onSelectProfile: (String?) -> Unit,
    onToggleTheme: () -> Unit,
    onNewCard: () -> Unit,
    onOpenNotesGen: () -> Unit,
    onVerifyDrafts: () -> Unit,
    onImport: (Boolean) -> Unit,
    onExport: (ExportMode, String) -> Unit,
    onDeleteSubject: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(18.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.7f))
        ) {
            Row(
                modifier = Modifier.padding(16.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text("Dark Theme", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    Text("Default is Warm Cream & Lavender", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Switch(checked = isDarkTheme, onCheckedChange = { onToggleTheme() })
            }
        }

        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(18.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.7f))
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Actions & Data", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                OutlinedButton(onClick = onNewCard, modifier = Modifier.fillMaxWidth()) { Text("Create New Card") }
                OutlinedButton(onClick = onOpenNotesGen, modifier = Modifier.fillMaxWidth()) { Text("AI Notes Prompt Generator") }
                OutlinedButton(onClick = onVerifyDrafts, modifier = Modifier.fillMaxWidth()) { Text("Verify All Drafts") }
                OutlinedButton(onClick = { onImport(true) }, modifier = Modifier.fillMaxWidth()) { Text("Import (.json / .zip) — Merge") }
                OutlinedButton(onClick = { onExport(ExportMode.BOTH_ZIP, "revision-bundle.zip") }, modifier = Modifier.fillMaxWidth()) { Text("Export Full Backup (.zip)") }
                selectedSubject?.let { subj ->
                    OutlinedButton(
                        onClick = { onDeleteSubject(subj) },
                        modifier = Modifier.fillMaxWidth(),
                        border = BorderStroke(1.dp, GitHubDanger)
                    ) {
                        Text("Delete Subject \"$subj\"", color = GitHubDanger)
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TopicsAndCardsWorkspace(
    viewModel: RevisionViewModel,
    userScopedCards: List<Card>,
    topicTreeCards: List<Card>,
    filteredCards: List<Card>,
    showSearchBar: Boolean,
    onNavigateToStudy: (List<Card>, Int) -> Unit,
    onNavigateToEditor: (String?) -> Unit,
    onRequestDeleteTopic: (List<String>) -> Unit,
    modifier: Modifier = Modifier
) {
    val filters by viewModel.filters.collectAsState()

    Column(modifier = modifier.fillMaxSize()) {
        AnimatedVisibility(visible = showSearchBar || filters.searchQuery.isNotEmpty()) {
            OutlinedTextField(
                value = filters.searchQuery,
                onValueChange = { q -> viewModel.updateFilters { it.copy(searchQuery = q) } },
                placeholder = { Text("Search title, prompt, answer, notes, #tags...") },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                trailingIcon = {
                    if (filters.searchQuery.isNotEmpty()) {
                        IconButton(onClick = { viewModel.updateFilters { it.copy(searchQuery = "") } }) {
                            Icon(Icons.Default.Clear, contentDescription = "Clear")
                        }
                    }
                },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 4.dp)
            )
        }

        MultiFacetFilterRow(allCards = userScopedCards, viewModel = viewModel)

        if (filters.topicPath.isNotEmpty()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Topic: ${filters.topicPath.joinToString(" / ")}",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.weight(1f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                TextButton(onClick = { viewModel.updateFilters { it.copy(topicPath = emptyList()) } }) {
                    Text("Reset")
                }
            }
        }

        BoxWithConstraints(modifier = Modifier.weight(1f)) {
            val isWide = maxWidth >= 840.dp
            if (isWide) {
                Row(modifier = Modifier.fillMaxSize()) {
                    TopicTree(
                        cards = topicTreeCards,
                        selectedTopicPath = filters.topicPath,
                        onOpenTopicCards = { node ->
                            viewModel.updateFilters { it.copy(topicPath = node.path) }
                        },
                        onDeleteBranch = onRequestDeleteTopic,
                        modifier = Modifier
                            .weight(0.38f)
                            .fillMaxHeight()
                    )
                    CardListPane(
                        cards = filteredCards,
                        onCardClick = { card ->
                            val idx = filteredCards.indexOfFirst { it.id == card.id }.coerceAtLeast(0)
                            onNavigateToStudy(filteredCards, idx)
                        },
                        onEditClick = { card -> onNavigateToEditor(card.id) },
                        onDeleteClick = { card -> viewModel.deleteCard(card.id) },
                        modifier = Modifier
                            .weight(0.62f)
                            .fillMaxHeight()
                    )
                }
            } else {
                val selectedTab by viewModel.topicsTab.collectAsState()
                Column(modifier = Modifier.fillMaxSize()) {
                    SingleChoiceSegmentedButtonRow(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 4.dp)
                    ) {
                        SegmentedButton(
                            selected = selectedTab == 0,
                            onClick = { viewModel.setTopicsTab(0) },
                            shape = SegmentedButtonDefaults.itemShape(0, 2)
                        ) { Text("Topics") }
                        SegmentedButton(
                            selected = selectedTab == 1,
                            onClick = { viewModel.setTopicsTab(1) },
                            shape = SegmentedButtonDefaults.itemShape(1, 2)
                        ) { Text("Notes / Cards (${filteredCards.size})") }
                    }

                    if (selectedTab == 0) {
                        TopicTree(
                            cards = topicTreeCards,
                            selectedTopicPath = filters.topicPath,
                            onOpenTopicCards = { node ->
                                viewModel.updateFilters { it.copy(topicPath = node.path) }
                                viewModel.setTopicsTab(1)
                            },
                            onDeleteBranch = onRequestDeleteTopic,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        CardListPane(
                            cards = filteredCards,
                            onCardClick = { card ->
                                val idx = filteredCards.indexOfFirst { it.id == card.id }.coerceAtLeast(0)
                                onNavigateToStudy(filteredCards, idx)
                            },
                            onEditClick = { card -> onNavigateToEditor(card.id) },
                            onDeleteClick = { card -> viewModel.deleteCard(card.id) },
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DrawerContent(
    profiles: List<Profile>,
    selectedProfileId: String?,
    gameStats: GameSessionStats,
    currentSection: DashboardSection,
    isDarkTheme: Boolean,
    selectedSubject: String?,
    onSelectProfile: (String?) -> Unit,
    onSelectSection: (DashboardSection) -> Unit,
    onNewCard: () -> Unit,
    onOpenNotesGen: () -> Unit,
    onVerifyDrafts: () -> Unit,
    onImport: (merge: Boolean) -> Unit,
    onExport: (ExportMode, String) -> Unit,
    onToggleTheme: () -> Unit,
    onDeleteSubject: (String) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(12.dp)
    ) {
        Text(
            text = "Revision Cards",
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.ExtraBold,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)
        )
        Text(
            text = "Level ${(gameStats.xp / 100) + 1} · ⚡ ${gameStats.xp} XP · 🔥 ${gameStats.streak} Streak",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
        )

        Spacer(Modifier.height(10.dp))
        Text(
            text = "USER PROFILE",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            FilterChip(
                selected = selectedProfileId == null,
                onClick = { onSelectProfile(null) },
                label = { Text("All Users") }
            )
            profiles.forEach { prof ->
                FilterChip(
                    selected = selectedProfileId == prof.id,
                    onClick = { onSelectProfile(prof.id) },
                    label = { Text(prof.name) }
                )
            }
        }

        HorizontalDivider(modifier = Modifier.padding(vertical = 10.dp))

        NavigationDrawerItem(
            label = { Text("Home") },
            selected = currentSection == DashboardSection.HOME,
            onClick = { onSelectSection(DashboardSection.HOME) },
            icon = { Icon(Icons.Default.Home, null) }
        )
        NavigationDrawerItem(
            label = { Text("Topics & Cards") },
            selected = currentSection == DashboardSection.TOPICS_AND_CARDS,
            onClick = { onSelectSection(DashboardSection.TOPICS_AND_CARDS) },
            icon = { Icon(Icons.Default.Folder, null) }
        )
        NavigationDrawerItem(
            label = { Text("AI Notes Generation") },
            selected = false,
            onClick = onOpenNotesGen,
            icon = { Icon(Icons.Default.AutoAwesome, null) }
        )

        HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
        Text(
            text = "TOOLS & ACTIONS",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
        )

        NavigationDrawerItem(
            label = { Text("Verify All Drafts") },
            selected = false,
            onClick = onVerifyDrafts,
            icon = { Icon(Icons.Default.DoneAll, null) }
        )
        NavigationDrawerItem(
            label = { Text("Import (.json / .zip) — Merge") },
            selected = false,
            onClick = { onImport(true) },
            icon = { Icon(Icons.Default.Download, null) }
        )
        NavigationDrawerItem(
            label = { Text("Import (.json / .zip) — Replace") },
            selected = false,
            onClick = { onImport(false) },
            icon = { Icon(Icons.Default.Download, null) }
        )
        NavigationDrawerItem(
            label = { Text("Export JSON only") },
            selected = false,
            onClick = { onExport(ExportMode.JSON_ONLY, "revision-db.json") },
            icon = { Icon(Icons.Default.Upload, null) }
        )
        NavigationDrawerItem(
            label = { Text("Export Audio only (.zip)") },
            selected = false,
            onClick = { onExport(ExportMode.AUDIO_ONLY_ZIP, "revision-audio.zip") },
            icon = { Icon(Icons.Default.Upload, null) }
        )
        NavigationDrawerItem(
            label = { Text("Export Both (.zip)") },
            selected = false,
            onClick = { onExport(ExportMode.BOTH_ZIP, "revision-bundle.zip") },
            icon = { Icon(Icons.Default.Upload, null) }
        )

        selectedSubject?.let { subj ->
            NavigationDrawerItem(
                label = { Text("Delete Subject \"$subj\"", color = GitHubDanger) },
                selected = false,
                onClick = { onDeleteSubject(subj) },
                icon = { Icon(Icons.Default.DeleteOutline, null, tint = GitHubDanger) }
            )
        }

        HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(if (isDarkTheme) Icons.Default.DarkMode else Icons.Default.LightMode, null)
                Spacer(Modifier.width(12.dp))
                Text("Dark Theme")
            }
            Switch(checked = isDarkTheme, onCheckedChange = { onToggleTheme() })
        }
    }
}

@Composable
private fun UserSelectorPill(
    activeLabel: String,
    profiles: List<Profile>,
    allCards: List<Card>,
    selectedProfileId: String?,
    onSelectProfile: (String?) -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    val allProfileIds = remember(profiles, allCards) {
        val byId = profiles.associateBy { it.id }.toMutableMap()
        allCards.map { it.profileId }.distinct().forEach { pid ->
            if (!byId.containsKey(pid)) {
                byId[pid] = Profile(id = pid, name = pid, createdAt = "")
            }
        }
        byId.values.toList()
    }

    Box {
        Surface(
            modifier = Modifier
                .clip(RoundedCornerShape(20.dp))
                .clickable { expanded = true },
            color = MaterialTheme.colorScheme.surfaceVariant,
            shape = RoundedCornerShape(20.dp)
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Default.AccountCircle, null, modifier = Modifier.size(16.dp), tint = GitHubPrimary)
                Spacer(Modifier.width(4.dp))
                Text(
                    text = activeLabel,
                    style = MaterialTheme.typography.labelMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            DropdownMenuItem(
                text = { Text("All Users (${allCards.size})") },
                onClick = {
                    expanded = false
                    onSelectProfile(null)
                }
            )
            allProfileIds.forEach { prof ->
                val count = allCards.count { it.profileId == prof.id }
                DropdownMenuItem(
                    text = {
                        Text(
                            text = "${prof.name} ($count)",
                            fontWeight = if (selectedProfileId == prof.id) FontWeight.Bold else FontWeight.Normal
                        )
                    },
                    onClick = {
                        expanded = false
                        onSelectProfile(prof.id)
                    }
                )
            }
        }
    }
}

@Composable
private fun MultiFacetFilterRow(
    allCards: List<Card>,
    viewModel: RevisionViewModel
) {
    val filters by viewModel.filters.collectAsState()
    val subjects = remember(allCards) { allCards.map { it.subject }.distinct().sorted() }
    val tags = remember(allCards) { allCards.flatMap { it.tags }.distinct().sorted() }
    val examRefs = remember(allCards) { allCards.flatMap { it.examRefs.orEmpty() }.distinct().sorted() }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 12.dp, vertical = 2.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        FilterChip(
            selected = filters.dueOnly,
            onClick = { viewModel.updateFilters { it.copy(dueOnly = !it.dueOnly) } },
            label = { Text("Due Only") }
        )

        DropdownFilterChip(
            label = filters.subject ?: "Subject",
            selected = filters.subject != null,
            options = subjects,
            onSelect = { s -> viewModel.updateFilters { it.copy(subject = s, topicPath = emptyList()) } }
        )

        DropdownFilterChip(
            label = filters.reviewStatus ?: "Review",
            selected = filters.reviewStatus != null,
            options = listOf("draft", "verified", "flagged"),
            onSelect = { r -> viewModel.updateFilters { it.copy(reviewStatus = r) } }
        )

        DropdownFilterChip(
            label = filters.retentionStatus ?: "Mastery",
            selected = filters.retentionStatus != null,
            options = listOf("new", "learning", "familiar", "mastered"),
            onSelect = { m -> viewModel.updateFilters { it.copy(retentionStatus = m) } }
        )

        if (tags.isNotEmpty()) {
            DropdownFilterChip(
                label = filters.tag ?: "#Tag",
                selected = filters.tag != null,
                options = tags,
                onSelect = { t -> viewModel.updateFilters { it.copy(tag = t) } }
            )
        }

        if (examRefs.isNotEmpty()) {
            DropdownFilterChip(
                label = filters.examRef ?: "Exam",
                selected = filters.examRef != null,
                options = examRefs,
                onSelect = { e -> viewModel.updateFilters { it.copy(examRef = e) } }
            )
        }

        if (filters.hasActiveFilters()) {
            TextButton(onClick = { viewModel.clearFilters() }) {
                Text("Clear All")
            }
        }
    }
}

@Composable
private fun DropdownFilterChip(
    label: String,
    selected: Boolean,
    options: List<String>,
    onSelect: (String?) -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        FilterChip(
            selected = selected,
            onClick = { expanded = true },
            label = { Text(label) }
        )
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            DropdownMenuItem(
                text = { Text("All") },
                onClick = {
                    expanded = false
                    onSelect(null)
                }
            )
            options.forEach { opt ->
                DropdownMenuItem(
                    text = { Text(opt) },
                    onClick = {
                        expanded = false
                        onSelect(opt)
                    }
                )
            }
        }
    }
}

@Composable
private fun CardListPane(
    cards: List<Card>,
    onCardClick: (Card) -> Unit,
    onEditClick: (Card) -> Unit,
    onDeleteClick: (Card) -> Unit,
    modifier: Modifier = Modifier
) {
    if (cards.isEmpty()) {
        Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text(
                "No cards match current filters.\nTap + to create a card or Import a database.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        return
    }

    LazyColumn(
        modifier = modifier.padding(horizontal = 12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        items(cards, key = { it.id }) { card ->
            val isDue = SpacedRepetitionEngine.isDue(card)
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onCardClick(card) },
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            SmallTag(card.effectiveTypes().joinToString(" + ").uppercase(), GitHubPrimary)
                            val stColor = when (card.reviewStatus) {
                                "verified" -> GitHubSuccess
                                "flagged" -> GitHubDanger
                                else -> GitHubWarning
                            }
                            SmallTag(card.reviewStatus, stColor)
                            if (isDue) SmallTag("DUE", GitHubDanger)
                            val audioCount = card.audioNotes?.size ?: 0
                            if (audioCount > 0) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Default.Mic, null, modifier = Modifier.size(12.dp), tint = GitHubPrimary)
                                    Text("$audioCount", style = MaterialTheme.typography.labelSmall, color = GitHubPrimary)
                                }
                            }
                        }
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = card.title,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${card.subject} · ${card.effectiveTopicPath().joinToString(" / ")}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    IconButton(onClick = { onEditClick(card) }) {
                        Icon(Icons.Default.Edit, contentDescription = "Edit", modifier = Modifier.size(18.dp))
                    }
                    IconButton(onClick = { onDeleteClick(card) }) {
                        Icon(Icons.Default.DeleteOutline, contentDescription = "Delete", tint = GitHubDanger, modifier = Modifier.size(18.dp))
                    }
                }
            }
        }
        item { Spacer(Modifier.height(72.dp)) }
    }
}

@Composable
private fun SmallTag(text: String, color: Color) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(4.dp))
            .background(color.copy(alpha = 0.15f))
            .padding(horizontal = 6.dp, vertical = 1.dp)
    ) {
        Text(text = text, color = color, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
    }
}
