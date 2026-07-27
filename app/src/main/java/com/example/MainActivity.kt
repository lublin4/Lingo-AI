package com.example

import android.app.Activity
import android.util.Log
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.speech.RecognizerIntent
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.data.*
import com.example.data.api.SessionEvaluationResponse
import com.example.data.api.WordTranslationResponse
import com.example.ui.speech.TutorSpeechHelper
import com.example.ui.speech.TutorSpeechRecognizer
import android.content.pm.PackageManager
import androidx.core.content.ContextCompat
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import com.example.ui.theme.*
import com.example.ui.viewmodel.TutorViewModel
import com.example.ui.viewmodel.TutorViewModelFactory
import java.text.SimpleDateFormat
import java.util.*

enum class TutorTab {
    DASHBOARD, VOCABULARY, MNEMONICS, HISTORY, GOALS
}

class MainActivity : ComponentActivity() {
    private lateinit var speechHelper: TutorSpeechHelper

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        enableEdgeToEdge()

        speechHelper = TutorSpeechHelper(this)

        setContent {
            MyApplicationTheme {
                val app = application as TutorApplication
                val tutorViewModel: TutorViewModel = viewModel(
                    factory = TutorViewModelFactory(app, app.repository)
                )

                val speakText by tutorViewModel.textToSpeak.collectAsStateWithLifecycle()
                val currentGoal by tutorViewModel.goal.collectAsStateWithLifecycle()

                // Trigger Text-To-Speech when AI speaks
                LaunchedEffect(speakText) {
                    val text = speakText
                    if (!text.isNullOrBlank()) {
                        val targetLang = currentGoal?.targetLanguage ?: "Spanish"
                        val cefr = currentGoal?.cefrLevel ?: "B1"
                        speechHelper.speak(text, targetLang, cefr)
                        tutorViewModel.clearSpeechText()
                    }
                }

                MainLayout(viewModel = tutorViewModel, speechHelper = speechHelper)
            }
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        speechHelper.shutdown()
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainLayout(viewModel: TutorViewModel, speechHelper: TutorSpeechHelper) {
    val context = LocalContext.current
    val currentTab = remember { mutableStateOf(TutorTab.DASHBOARD) }
    val vocabularySubTab = remember { mutableStateOf(0) }

    val activeSession by viewModel.activeSession.collectAsStateWithLifecycle()
    val isAiLoading by viewModel.isAiLoading.collectAsStateWithLifecycle()
    val isEndingSession by viewModel.isEndingSession.collectAsStateWithLifecycle()
    val evaluation by viewModel.currentEvaluation.collectAsStateWithLifecycle()

    val currentGoal by viewModel.goal.collectAsStateWithLifecycle()
    val sessions by viewModel.allSessions.collectAsStateWithLifecycle()
    val vocabulary by viewModel.allVocabulary.collectAsStateWithLifecycle()
    val mistakes by viewModel.allMistakes.collectAsStateWithLifecycle()

    val stories by viewModel.allStories.collectAsStateWithLifecycle()
    val isGeneratingStory by viewModel.isGeneratingStory.collectAsStateWithLifecycle()
    val activeStory by viewModel.activeStory.collectAsStateWithLifecycle()
    val wordTranslation by viewModel.wordTranslation.collectAsStateWithLifecycle()
    val isTranslatingWord by viewModel.isTranslatingWord.collectAsStateWithLifecycle()
    val generatedMnemonic by viewModel.generatedMnemonic.collectAsStateWithLifecycle()
    val selectedVoice by viewModel.selectedVoice.collectAsStateWithLifecycle()

    LaunchedEffect(selectedVoice) {
        speechHelper.selectedVoice = selectedVoice
    }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        bottomBar = {
            if (activeSession == null) {
                NavigationBar(
                    containerColor = MaterialTheme.colorScheme.surface,
                    tonalElevation = 8.dp
                ) {
                    NavigationBarItem(
                        selected = currentTab.value == TutorTab.DASHBOARD,
                        onClick = { currentTab.value = TutorTab.DASHBOARD },
                        icon = { Icon(Icons.Default.Home, contentDescription = "Dashboard") },
                        label = { Text("Practice", fontSize = 11.sp, fontWeight = FontWeight.Medium) },
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = LingoPrimary,
                            selectedTextColor = LingoPrimary,
                            indicatorColor = LingoPrimary.copy(alpha = 0.15f)
                        ),
                        modifier = Modifier.testTag("nav_tab_dashboard")
                    )
                    NavigationBarItem(
                        selected = currentTab.value == TutorTab.VOCABULARY,
                        onClick = { currentTab.value = TutorTab.VOCABULARY },
                        icon = { Icon(Icons.Default.Book, contentDescription = "Vocabulary") },
                        label = { Text("Vocabulary", fontSize = 11.sp, fontWeight = FontWeight.Medium) },
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = LingoPrimary,
                            selectedTextColor = LingoPrimary,
                            indicatorColor = LingoPrimary.copy(alpha = 0.15f)
                        ),
                        modifier = Modifier.testTag("nav_tab_vocabulary")
                    )
                    NavigationBarItem(
                        selected = currentTab.value == TutorTab.MNEMONICS,
                        onClick = { currentTab.value = TutorTab.MNEMONICS },
                        icon = { Icon(Icons.Default.Memory, contentDescription = "Mnemotechnika") },
                        label = { Text("Mnemonics", fontSize = 11.sp, fontWeight = FontWeight.Medium) },
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = LingoPrimary,
                            selectedTextColor = LingoPrimary,
                            indicatorColor = LingoPrimary.copy(alpha = 0.15f)
                        ),
                        modifier = Modifier.testTag("nav_tab_mnemonics")
                    )
                    NavigationBarItem(
                        selected = currentTab.value == TutorTab.HISTORY,
                        onClick = { currentTab.value = TutorTab.HISTORY },
                        icon = { Icon(Icons.Default.List, contentDescription = "History") },
                        label = { Text("History", fontSize = 11.sp, fontWeight = FontWeight.Medium) },
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = LingoPrimary,
                            selectedTextColor = LingoPrimary,
                            indicatorColor = LingoPrimary.copy(alpha = 0.15f)
                        ),
                        modifier = Modifier.testTag("nav_tab_history")
                    )
                    NavigationBarItem(
                        selected = currentTab.value == TutorTab.GOALS,
                        onClick = { currentTab.value = TutorTab.GOALS },
                        icon = { Icon(Icons.Default.Settings, contentDescription = "Goals") },
                        label = { Text("Goals", fontSize = 11.sp, fontWeight = FontWeight.Medium) },
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = LingoPrimary,
                            selectedTextColor = LingoPrimary,
                            indicatorColor = LingoPrimary.copy(alpha = 0.15f)
                        ),
                        modifier = Modifier.testTag("nav_tab_goals")
                    )
                }
            }
        }
    ) { innerPadding ->
        val currentEval = evaluation
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
        ) {
            if (activeSession != null) {
                // Interactive Spoken/Text Conversation Screen overlay
                ConversationScreen(
                    session = activeSession!!,
                    viewModel = viewModel,
                    isAiLoading = isAiLoading,
                    speechHelper = speechHelper
                )
            } else {
                // Content Tab Screens
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                ) {
                    when (currentTab.value) {
                        TutorTab.DASHBOARD -> {
                            if (activeStory != null) {
                                StoryReaderTab(
                                    viewModel = viewModel,
                                    stories = stories,
                                    isGeneratingStory = isGeneratingStory,
                                    activeStory = activeStory,
                                    wordTranslation = wordTranslation,
                                    isTranslatingWord = isTranslatingWord,
                                    generatedMnemonic = generatedMnemonic,
                                    goal = currentGoal,
                                    currentTab = currentTab,
                                    speechHelper = speechHelper
                                )
                            } else {
                                DashboardScreen(
                                    goal = currentGoal,
                                    sessions = sessions,
                                    vocabulary = vocabulary,
                                    mistakes = mistakes,
                                    viewModel = viewModel,
                                    currentTab = currentTab,
                                    vocabularySubTab = vocabularySubTab,
                                    speechHelper = speechHelper,
                                    onStartScenario = { key, title, stress -> viewModel.startNewSession(key, title, stress) }
                                )
                            }
                        }
                        TutorTab.VOCABULARY -> VocabularyScreen(
                            vocabulary = vocabulary,
                            mistakes = mistakes,
                            viewModel = viewModel,
                            subTabSelected = vocabularySubTab,
                            speechHelper = speechHelper
                        )
                        TutorTab.MNEMONICS -> MnemonicsScreen(
                            viewModel = viewModel,
                            currentTab = currentTab,
                            speechHelper = speechHelper
                        )
                        TutorTab.HISTORY -> HistoryScreen(
                            sessions = sessions,
                            viewModel = viewModel
                        )
                        TutorTab.GOALS -> GoalsScreen(
                            goal = currentGoal,
                            viewModel = viewModel,
                            speechHelper = speechHelper
                        )
                    }
                }
            }

            if (isEndingSession) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.85f))
                        .clickable(enabled = false) {}, // absorb clicks to prevent background taps
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                        modifier = Modifier.padding(24.dp)
                    ) {
                        CircularProgressIndicator(
                            color = LingoPrimary,
                            strokeWidth = 4.dp,
                            modifier = Modifier.size(56.dp)
                        )
                        Spacer(modifier = Modifier.height(24.dp))
                        Text(
                            text = "Analizuję Twoją lekcję... 🧠",
                            color = Color.White,
                            fontSize = 20.sp,
                            fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.Center
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "Lingo analizuje Twój akcent, słownictwo oraz gramatykę, aby przygotować spersonalizowaną ocenę i plan nauki.",
                            color = Color.White.copy(alpha = 0.7f),
                            fontSize = 14.sp,
                            textAlign = TextAlign.Center,
                            lineHeight = 20.sp
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "To potrwa tylko chwilę...",
                            color = Color.White.copy(alpha = 0.5f),
                            fontSize = 12.sp,
                            fontStyle = FontStyle.Italic,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }
        }
    }
}

// ==========================================
// 1. DASHBOARD SCREEN
// ==========================================
@Composable
fun DashboardScreen(
    goal: UserGoal?,
    sessions: List<Session>,
    vocabulary: List<Vocabulary>,
    mistakes: List<Mistake>,
    viewModel: TutorViewModel,
    currentTab: MutableState<TutorTab>,
    vocabularySubTab: MutableState<Int>,
    speechHelper: TutorSpeechHelper,
    onStartScenario: (String, String, Int) -> Unit
) {
    val userKey by viewModel.apiKey.collectAsStateWithLifecycle()
    val currentEval by viewModel.currentEvaluation.collectAsStateWithLifecycle()
    val showStressLevelDialog = remember { mutableStateOf(false) }
    val selectedKey = remember { mutableStateOf("") }
    val selectedTitle = remember { mutableStateOf("") }
    val selectedCategory = remember { mutableStateOf("story") } // "story", "malaga", "classic", "cities"
    val malagaActiveInfoTab = remember { mutableStateOf("historia") } // "historia", "pogoda", "gospodarka", "kultura", "slang"
    val showVocabAddedToast = remember { mutableStateOf<String?>(null) }

    val stories by viewModel.allStories.collectAsStateWithLifecycle()
    val isGeneratingStory by viewModel.isGeneratingStory.collectAsStateWithLifecycle()
    val activeStory by viewModel.activeStory.collectAsStateWithLifecycle()
    val wordTranslation by viewModel.wordTranslation.collectAsStateWithLifecycle()
    val isTranslatingWord by viewModel.isTranslatingWord.collectAsStateWithLifecycle()
    val generatedMnemonic by viewModel.generatedMnemonic.collectAsStateWithLifecycle()

    if (showStressLevelDialog.value) {
        AlertDialog(
            onDismissRequest = { showStressLevelDialog.value = false },
            title = {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(
                        imageVector = Icons.Default.Warning,
                        contentDescription = "Dynamic Scenario Settings",
                        tint = LingoStreakOrange,
                        modifier = Modifier.size(24.dp)
                    )
                    Text(
                        text = "Poziom stresu i dynamiki",
                        fontWeight = FontWeight.Bold,
                        fontSize = 18.sp,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            },
            text = {
                Column(
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = "Wybierz poziom trudności dla scenariusza:\n'${selectedTitle.value}'",
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f),
                        fontWeight = FontWeight.Medium
                    )

                    // Stress Level 0: Safe Haven
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                onStartScenario(selectedKey.value, selectedTitle.value, 0)
                                showStressLevelDialog.value = false
                            },
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)
                        ),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.2f))
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(CircleShape)
                                    .background(LingoSuccessGreen),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Check,
                                    contentDescription = "Safe Haven",
                                    tint = Color.White,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Oaza Spokoju (Normalny)",
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 14.sp,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = "Cierpliwy, wspierający tutor, spokojne tempo, idealne do nauki i przemyślenia wypowiedzi.",
                                    fontSize = 11.sp,
                                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                                    lineHeight = 14.sp
                                )
                            }
                        }
                    }

                    // Stress Level 1: Moderate Pressure
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                onStartScenario(selectedKey.value, selectedTitle.value, 1)
                                showStressLevelDialog.value = false
                            },
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)
                        ),
                        border = BorderStroke(1.dp, LingoSecondary.copy(alpha = 0.3f))
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(CircleShape)
                                    .background(LingoSecondary),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.PlayArrow,
                                    contentDescription = "Moderate Pressure",
                                    tint = Color.White,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Realistyczna Presja Czasu",
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 14.sp,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = "Tutor odpowiada zwięźlej, mówi szybciej i prosi o szybką reakcję, symulując naturalny pośpiech.",
                                    fontSize = 11.sp,
                                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                                    lineHeight = 14.sp
                                )
                            }
                        }
                    }

                    // Stress Level 2: High Stress
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                onStartScenario(selectedKey.value, selectedTitle.value, 2)
                                showStressLevelDialog.value = false
                            },
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)
                        ),
                        border = BorderStroke(1.dp, LingoStreakOrange.copy(alpha = 0.4f))
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(CircleShape)
                                    .background(LingoStreakOrange),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Warning,
                                    contentDescription = "High Stress",
                                    tint = Color.White,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Ekstremalny Chaos & Gwar",
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 14.sp,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = "Symulacja gwaru w tle, przerywania wypowiedzi, niecierpliwy rozmówca wywierający silną presję.",
                                    fontSize = 11.sp,
                                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                                    lineHeight = 14.sp
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showStressLevelDialog.value = false }) {
                    Text("Anuluj", color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f))
                }
            }
        )
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp)
    ) {
        // App Header: Logo and Version Number
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    // Custom drawn beautiful Lingo Logo Icon
                    Box(
                        modifier = Modifier
                            .size(42.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(
                                Brush.linearGradient(
                                    colors = listOf(LingoSecondary, LingoPrimary)
                                )
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        // Glossy overlay
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(
                                    Brush.verticalGradient(
                                        colors = listOf(Color.White.copy(alpha = 0.2f), Color.Transparent)
                                    )
                                )
                        )
                        // Dynamic glow ring
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .border(1.5.dp, Color.White.copy(alpha = 0.4f), RoundedCornerShape(8.dp))
                        )
                        Text(
                            text = "L",
                            color = Color.White,
                            fontSize = 22.sp,
                            fontWeight = FontWeight.Black
                        )
                    }
                    Column {
                        Text(
                            text = "Lingo AI",
                            fontSize = 20.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Text(
                            text = "Twój osobisty tutor językowy",
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.6f)
                        )
                    }
                }
                
                // Version badge
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.4f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.2f))
                ) {
                    Text(
                        text = "wersja 1.2.0",
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        fontWeight = FontWeight.Bold,
                        fontSize = 11.sp
                    )
                }
            }
        }

        // Latest Coaching Report Inline Card (replaces the annoying full-screen takeover)
        if (currentEval != null) {
            item {
                LatestCoachingReportCard(
                    evaluation = currentEval!!,
                    sessionTitle = sessions.firstOrNull()?.title ?: "Dialogue Practice",
                    onDismiss = { viewModel.dismissFeedback() }
                )
            }
        }

        // Warning Banner if no API Key is configured
        val sysKey = com.example.BuildConfig.GEMINI_API_KEY
        val hasActiveKey = userKey.trim().isNotEmpty() || (sysKey.isNotEmpty() && sysKey != "MY_GEMINI_API_KEY")
        if (!hasActiveKey) {
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.errorContainer
                    ),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.error)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Warning,
                                contentDescription = "Warning",
                                tint = MaterialTheme.colorScheme.onErrorContainer
                            )
                            Text(
                                text = "Brak Klucza API Gemini",
                                fontWeight = FontWeight.Bold,
                                fontSize = 14.sp,
                                color = MaterialTheme.colorScheme.onErrorContainer
                            )
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "Do połączenia z inteligentnym lektorem Lingo wymagany jest prawidłowy klucz API Gemini. Skonfiguruj go teraz w ustawieniach.",
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onErrorContainer.copy(alpha = 0.8f),
                            lineHeight = 16.sp
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        Button(
                            onClick = { currentTab.value = TutorTab.GOALS },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.error,
                                contentColor = MaterialTheme.colorScheme.onError
                            ),
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                            modifier = Modifier.align(Alignment.End)
                        ) {
                            Text(
                                text = "Skonfiguruj Klucz API",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Icon(
                                imageVector = Icons.Default.ArrowForward,
                                contentDescription = null,
                                modifier = Modifier.size(14.dp)
                            )
                        }
                    }
                }
            }
        }

        // Hero Streak & Info Banner
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 4.dp)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            Brush.linearGradient(
                                colors = listOf(LingoSecondary, LingoPrimary)
                            )
                        )
                        .padding(24.dp)
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column {
                                Text(
                                    text = "Lingo AI Tutor",
                                    color = Color.White,
                                    fontSize = 24.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "Speak fluently and naturally",
                                    color = Color.White.copy(alpha = 0.8f),
                                    fontSize = 14.sp
                                )
                            }
                            
                            // Glowing Streak Flame
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(Color.White.copy(alpha = 0.2f))
                                    .padding(horizontal = 12.dp, vertical = 6.dp)
                            ) {
                                Icon(
                                    Icons.Default.Favorite,
                                    contentDescription = "Streak",
                                    tint = LingoStreakOrange,
                                    modifier = Modifier.size(20.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = "${goal?.streak ?: 0} Days",
                                    color = Color.White,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(24.dp))

                        // Target Info chips
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = Color.White.copy(alpha = 0.25f)
                            ) {
                                Text(
                                    text = "Target: ${goal?.targetLanguage ?: "Spanish"}",
                                    color = Color.White,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 12.sp
                                )
                            }
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = Color.White.copy(alpha = 0.25f)
                            ) {
                                Text(
                                    text = "CEFR: ${goal?.cefrLevel ?: "A2"}",
                                    color = Color.White,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 12.sp
                                )
                            }
                        }
                    }
                }
            }
        }

        // Stats Dashboard Card
        item {
            Column {
                Text(
                    text = "Weekly Statistics",
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    StatCard(
                        title = "Learned Words",
                        value = "${vocabulary.size}",
                        icon = Icons.Default.Book,
                        color = LingoPrimaryLight,
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(16.dp))
                            .clickable {
                                vocabularySubTab.value = 0
                                currentTab.value = TutorTab.VOCABULARY
                            }
                    )
                    StatCard(
                        title = "Mistakes Solved",
                        value = "${mistakes.count { it.isResolved }}",
                        icon = Icons.Default.CheckCircle,
                        color = LingoSuccessGreen,
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(16.dp))
                            .clickable {
                                vocabularySubTab.value = 1
                                currentTab.value = TutorTab.VOCABULARY
                            }
                    )
                }
            }
        }

        // Active Learning Path (Scenario-based roleplaying milestones)
        item {
            Column {
                Text(
                    text = "Roleplay Milestones & City Exploration",
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Text(
                    text = "Zanurz się w prawdziwym świecie i trenuj język w konkretnych sytuacjach",
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.6f)
                )
                Spacer(modifier = Modifier.height(14.dp))

                // Custom Notification Banner for added vocabulary
                if (showVocabAddedToast.value != null) {
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 12.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = LingoSuccessGreen.copy(alpha = 0.15f)
                        ),
                        border = BorderStroke(1.dp, LingoSuccessGreen.copy(alpha = 0.5f)),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Default.CheckCircle,
                                contentDescription = "Sukces",
                                tint = LingoSuccessGreen,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(
                                text = showVocabAddedToast.value!!,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(
                                onClick = { showVocabAddedToast.value = null },
                                modifier = Modifier.size(24.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Close,
                                    contentDescription = "Zamknij",
                                    tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f),
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    }
                }

                // Category Selector Row (Tab Chips)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(bottom = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = selectedCategory.value == "story",
                        onClick = { selectedCategory.value = "story" },
                        label = { Text("Czytelnia StoryLearning® 📖", fontWeight = FontWeight.Bold) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = LingoPrimary,
                            selectedLabelColor = Color.White
                        )
                    )
                    FilterChip(
                        selected = selectedCategory.value == "malaga",
                        onClick = { selectedCategory.value = "malaga" },
                        label = { Text("Málaga & Hiszpania 🇪🇸", fontWeight = FontWeight.Bold) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = LingoPrimary,
                            selectedLabelColor = Color.White
                        )
                    )
                    FilterChip(
                        selected = selectedCategory.value == "classic",
                        onClick = { selectedCategory.value = "classic" },
                        label = { Text("Klasyczne Sytuacje 🌍", fontWeight = FontWeight.Bold) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = LingoPrimary,
                            selectedLabelColor = Color.White
                        )
                    )
                    FilterChip(
                        selected = selectedCategory.value == "cities",
                        onClick = { selectedCategory.value = "cities" },
                        label = { Text("Odkryj Inne Miasta 🗺️", fontWeight = FontWeight.Bold) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = LingoPrimary,
                            selectedLabelColor = Color.White
                        )
                    )
                    FilterChip(
                        selected = selectedCategory.value == "shadowing",
                        onClick = { selectedCategory.value = "shadowing" },
                        label = { Text("Shadowing (Wymowa) 🗣️", fontWeight = FontWeight.Bold) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = LingoPrimary,
                            selectedLabelColor = Color.White
                        )
                    )
                }

                // Content render depending on active tab
                when (selectedCategory.value) {
                    "story" -> {
                        StoryReaderTab(
                            viewModel = viewModel,
                            stories = stories,
                            isGeneratingStory = isGeneratingStory,
                            activeStory = activeStory,
                            wordTranslation = wordTranslation,
                            isTranslatingWord = isTranslatingWord,
                            generatedMnemonic = generatedMnemonic,
                            goal = goal,
                            currentTab = currentTab,
                            speechHelper = speechHelper
                        )
                    }
                    "malaga" -> {
                        // Data structures for 6 Malaga concentric modules/lessons
                        val lessons = remember {
                            listOf(
                                mapOf(
                                    "id" to 1,
                                    "number" to "1",
                                    "title" to "Kontekst Kulturowo-historyczny",
                                    "icon" to "🏛️",
                                    "description" to "Odkryj 3000 lat historii metropolii założonej przez Fenicjan (VIII w. p.n.e.). Doświadcz tygla kultur rzymskiej (Teatr) i arabskiej (Alcazaba). Poznaj historię kulinarną, od rzymskiego garum po kultowe espeto i unikalny kod kawowy z 1954 r.",
                                    "scenarios" to listOf(
                                        mapOf(
                                            "title" to "Licytowane owoce morza w El Tintero 🐟",
                                            "subtitle" to "Zanurz się w tradycji chiringuito w El Palo! Tutaj nie ma menu – kelnerzy wykrzykują nazwy dań prosto z tacy, a Ty licytujesz chrupiące boquerones i espetos, poznając fenickie korzenie rybołówstwa.",
                                            "key" to "custom_city_malaga_l1_s1",
                                            "difficulty" to "A1-A2",
                                            "emoji" to "🐟"
                                        ),
                                        mapOf(
                                            "title" to "Tajemnice rzymskiego teatru i Alcazaby 🏰",
                                            "subtitle" to "Zbadaj XI-wieczną arabską twierdzę u stóp rzymskiego teatru z czasów cesarza Augusta. Odkryj sekrety architektury obronnej Al-Andalus w upalny dzień pustynnego wiatru terral.",
                                            "key" to "custom_city_malaga_l1_s2",
                                            "difficulty" to "B1-B2",
                                            "emoji" to "🏰"
                                        ),
                                        mapOf(
                                            "title" to "Bitwa o duszę Soho: Technologia vs Tradycja 💻",
                                            "subtitle" to "Wejdź w rolę architekta lub aktywisty przy street-arcie w Soho. Dyskutuj o transformacji cyfrowej, powstaniu 'Silicon Valley of Southern Europe', gentryfikacji i ochronie andaluzyjskiej duszy.",
                                            "key" to "custom_city_malaga_l1_s3",
                                            "difficulty" to "C1-C2",
                                            "emoji" to "💻"
                                        )
                                    ),
                                    "keyVocab" to listOf(
                                        mapOf("word" to "un nube", "translation" to "słaba kawa z dużą ilością mleka (dosł. chmura)", "context" to "Para mí, un nube templado, por favor."),
                                        mapOf("word" to "espeto", "translation" to "sardynki grillowane na kiju bambusowym na plaży", "context" to "Marchando una ración de espetos de sardinas."),
                                        mapOf("word" to "chiringuito", "translation" to "restauracja / bar gastronomiczny położony bezpośrednio na piasku", "context" to "Vamos a cenar en el chiringuito junto al mar.")
                                    )
                                ),
                                mapOf(
                                    "id" to 2,
                                    "number" to "2",
                                    "title" to "Zwroty ogólne, Rodzina i Relacje",
                                    "icon" to "🏠",
                                    "description" to "Zrozum andaluzyjskie więzi rodzinne i styl życia. Opanuj unikalny slang malajski, rozmawiając z mieszkańcami o relacjach i zmianach życiowych na tętniących życiem bulwarach.",
                                    "scenarios" to listOf(
                                        mapOf(
                                            "title" to "Paseo de Reding: Powrót po latach 🚶",
                                            "subtitle" to "Spaceruj cieniem zabytkowych alei Reding. Wpadnij na dawnego przyjaciela, opowiedz o zmianach życiowych i rodzinie, używając malajskiego slangu.",
                                            "key" to "custom_city_malaga_l2_s1",
                                            "difficulty" to "A1-A2",
                                            "emoji" to "🚶"
                                        ),
                                        mapOf(
                                            "title" to "Niedzielna biesiada w rybackim El Palo 🥘",
                                            "subtitle" to "Dołącz do niedzielnej sobremesy u Abueli Carmen w bielonym domku. Opowiedz o swojej rodzinie i rodzeństwie w pełnej ciepła atmosferze przy lokalnych małżach coquinas.",
                                            "key" to "custom_city_malaga_l2_s2",
                                            "difficulty" to "A2-B1",
                                            "emoji" to "🥘"
                                        ),
                                        mapOf(
                                            "title" to "Zajrzeć za kurtynę Flamenco w Peña 🎶",
                                            "subtitle" to "Rozmawiaj z lokalnym gitarzystą Juanem przed koncertem w peña flamenco. Odkryj andaluzyjskie korzenie tej sztuki, łączącej kulturę arabską, cygańską i żydowską.",
                                            "key" to "custom_city_malaga_l2_s3",
                                            "difficulty" to "B1-B2",
                                            "emoji" to "🎶"
                                        )
                                    ),
                                    "keyVocab" to listOf(
                                        mapOf("word" to "pechá", "translation" to "bardzo dużo / mnóstwo (slang andaluzyjski)", "context" to "Hace una pechá de calor hoy en Málaga."),
                                        mapOf("word" to "perita", "translation" to "fajny, super, doskonały (slang malajski)", "context" to "Ese plan me parece muy perita, me apunto."),
                                        mapOf("word" to "aliquindoi", "translation" to "być czujnym, uważać (slang 'estar aliquindoi')", "context" to "Estate aliquindoi con las mochilas en el bar.")
                                    )
                                ),
                                mapOf(
                                    "id" to 3,
                                    "number" to "3",
                                    "title" to "Podróż i Transport",
                                    "icon" to "🚗",
                                    "description" to "Podróżuj jak rodowity Hiszpan: od ubezpieczeń aut i tras przez spektakularne wąwozy Caminito del Rey, po biletowanie szybkich kolei AVE łączących dawne stolice Maurów.",
                                    "scenarios" to listOf(
                                        mapOf(
                                            "title" to "Rajd na Caminito del Rey i pueblos blancos ⛰️",
                                            "subtitle" to "Wynajmij auto w biurze na lotnisku AGP, wynegocjuj ubezpieczenie i dopytaj o zapierającą dech trasę przez El Chorro i białe andaluzyjskie wioski.",
                                            "key" to "custom_city_malaga_l3_s1",
                                            "difficulty" to "A2-B1",
                                            "emoji" to "🔑"
                                        ),
                                        mapOf(
                                            "title" to "Podróż w czasie na stacji María Zambrano 🚄",
                                            "subtitle" to "Kup bilet na pociąg AVE do Sewilli na stacji nazwanej imieniem wielkiej filozofki. Dowiedz się, jak szybka kolej zmieniła mapę całej Andaluzji.",
                                            "key" to "custom_city_malaga_l3_s2",
                                            "difficulty" to "B1-B2",
                                            "emoji" to "🎫"
                                        ),
                                        mapOf(
                                            "title" to "Pod żaglami przy La Farola z 1817 r. ⛵",
                                            "subtitle" to "Kup bilety na rejs katamaranem w Muelle Uno. Podziwiaj zamek Gibralfaro i jedyną żeńską latarnię morską na hiszpańskim półwyspie.",
                                            "key" to "custom_city_malaga_l3_s3",
                                            "difficulty" to "B1-B2",
                                            "emoji" to "⛵"
                                        )
                                    ),
                                    "keyVocab" to listOf(
                                        mapOf("word" to "alquiler de coches", "translation" to "wynajem samochodów", "context" to "¿Dónde está la oficina de alquiler de coches?"),
                                        mapOf("word" to "billete de ida y vuelta", "translation" to "bilet w dwie strony (tam i z powrotem)", "context" to "Quiero un billete de ida y vuelta para el tren AVE."),
                                        mapOf("word" to "barco de recreo", "translation" to "statek rekreacyjny / turystyczny", "context" to "Daremos un paseo en barco de recreo esta tarde.")
                                    )
                                ),
                                mapOf(
                                    "id" to 4,
                                    "number" to "4",
                                    "title" to "Wakacje, Hotel i Gastronomia",
                                    "icon" to "🏨",
                                    "description" to "Doświadcz kultury hiszpańskiej gościnności. Od zameldowania w artystycznym Soho, po rytuał dzielenia się tapas w słynnej, zabytkowej XVIII-wiecznej winiarni El Pimpi.",
                                    "scenarios" to listOf(
                                        mapOf(
                                            "title" to "Check-in w butikowym 'Sabor Andaluz' 🛎️",
                                            "subtitle" to "Zamelduj się v artystycznym pałacyku w Soho. Zapytaj o pokój z widokiem na Gibralfaro, lokalne murale i historyczne sekrety okolicy.",
                                            "key" to "custom_city_malaga_l4_s1",
                                            "difficulty" to "A1-A2",
                                            "emoji" to "🔑"
                                        ),
                                        mapOf(
                                            "title" to "Poszukiwanie lokum w studenckim Teatinos 🏢",
                                            "subtitle" to "Rozmawiaj z agentem o najmie dla cyfrowych nomadów w Teatinos, poznając kierunki nowoczesnego rozwoju miasta poza murami obronnymi.",
                                            "key" to "custom_city_malaga_l4_s2",
                                            "difficulty" to "B1-B2",
                                            "emoji" to "🏢"
                                        ),
                                        mapOf(
                                            "title" to "Wieczór legend i tapas w El Pimpi 🍷",
                                            "subtitle" to "Zamów słodkie Moscatel i tradycyjne tapas wśród beczek podpisanych przez Picassa. Scenariusz w pełni otwarty i uniwersalny.",
                                            "key" to "custom_city_malaga_l4_s3",
                                            "difficulty" to "A2-B1",
                                            "emoji" to "🍷"
                                        )
                                    ),
                                    "keyVocab" to listOf(
                                        mapOf("word" to "hacer el registro", "translation" to "dokonać zameldowania (check-in)", "context" to "Vengo a hacer el registro de entrada, por favor."),
                                        mapOf("word" to "fianza", "translation" to "kaucja / depozyt przy wynajmie", "context" to "Para alquilar el piso en Teatinos hay que pagar un mes de fianza."),
                                        mapOf("word" to "vino dulce", "translation" to "tradycyjne słodkie wino (typowe dla Málagi)", "context" to "Una copa de vino dulce Moscatel, por favor.")
                                    )
                                ),
                                mapOf(
                                    "id" to 5,
                                    "number" to "5",
                                    "title" to "Kultura, Sport, Pogoda i Czas Wolny",
                                    "icon" to "🌤️",
                                    "description" to "Zanurz się w klimacie i hiszpańskim stylu życia: opanuj słownictwo pogodowe w starciu z ekstremalnymi wiatrami, badaj kubizm Picassa i graj w padla.",
                                    "scenarios" to listOf(
                                        mapOf(
                                            "title" to "Starcie z wiatrem Terral i Levante 🌪️",
                                            "subtitle" to "DEDYKOWANA LEKCJA POGODY: Spotkaj meteorologa Miguela na plaży. Rozmawiaj o suchym wietrze terral, wilgotnym levante i morskiej mgle taró. Poćwicz bogate słownictwo pogodowe!",
                                            "key" to "custom_city_malaga_l5_s1",
                                            "difficulty" to "A2-B1",
                                            "emoji" to "🌪️"
                                        ),
                                        mapOf(
                                            "title" to "W pracowni młodego Picassa 🎨",
                                            "subtitle" to "Kup bilet w renesansowym Palacio de Buenavista i porozmawiaj o wpływie śródziemnomorskiego światła Málagi na kubizm mistrza urodzonego przy Plaza de la Merced.",
                                            "key" to "custom_city_malaga_l5_s2",
                                            "difficulty" to "B1-B2",
                                            "emoji" to "🎨"
                                        ),
                                        mapOf(
                                            "title" to "Lekcja padla na Costa del Sol 🎾",
                                            "subtitle" to "Zarezerwuj kort do padla – sportu zrodzonego w latach 70. na tutejszym wybrzeżu. Wynajmij palas (rakiety), kup piłki i poznaj dynamiczne zasady gry.",
                                            "key" to "custom_city_malaga_l5_s3",
                                            "difficulty" to "B1-B2",
                                            "emoji" to "🎾"
                                        )
                                    ),
                                    "keyVocab" to listOf(
                                        mapOf("word" to "terral", "translation" to "suchy, gorący wiatr lokalny z gór, czyniący z miasta pustynny piec", "context" to "No quiero salir hoy porque sopla el viento terral."),
                                        mapOf("word" to "levante / poniente", "translation" to "wiatry wschodnie (levante - wilgotne i chłodne) i zachodnie (poniente)", "context" to "El viento de levante trae humedad de la costa."),
                                        mapOf("word" to "niebla marina (taró)", "translation" to "gwałtowna, gęsta mgła morska przynosząca nagłe orzeźwienie", "context" to "La playa se cubrió de taró en pocos minutos.")
                                    )
                                ),
                                mapOf(
                                    "id" to 6,
                                    "number" to "6",
                                    "title" to "Zakupy, Praca, Zdrowie, Bank i Poczta",
                                    "icon" to "🛍️",
                                    "description" to "Stań się częścią andaluzyjskiej społeczności. Targuj się na zabytkowym rynku Atarazanas z XIV w., rozmawiaj w aptece lub ubiegaj się o pracę w TechParku (PTA).",
                                    "scenarios" to listOf(
                                        mapOf(
                                            "title" to "Targ Atarazanas: Alchemia smaków z XIV wieku 🦐",
                                            "subtitle" to "Kupuj świeże krewetki czerwone pod monumentalną arabską bramą z czasów Nasrydów. Targuj się o ceny z Pacem i poproś o przepis na lokalne ajoblanco.",
                                            "key" to "custom_city_malaga_l6_s1",
                                            "difficulty" to "A2-B1",
                                            "emoji" to "🦐"
                                        ),
                                        mapOf(
                                            "title" to "Farmaceutyczne SOS na Calle Larios 💊",
                                            "subtitle" to "Opisz farmaceucie w XIX-wiecznej aptece swoje dolegliwości (silne oparzenie słoneczne i ból gardła). Poznaj tradycyjne andaluzyjskie panacea i dawkowanie.",
                                            "key" to "custom_city_malaga_l6_s2",
                                            "difficulty" to "B1-B2",
                                            "emoji" to "💊"
                                        ),
                                        mapOf(
                                            "title" to "Brama do kariery w Malaga TechPark (PTA) 💼",
                                            "subtitle" to "Rozmowa rekrutacyjna z Valerią w andaluzyjskiej Dolinie Krzemowej (PTA, ponad 600 firm). Zaprezentuj swoje talenty i podyskutuj o pracy hybrydowej.",
                                            "key" to "custom_city_malaga_l6_s3",
                                            "difficulty" to "B2-C1",
                                            "emoji" to "💼"
                                        )
                                    ),
                                    "keyVocab" to listOf(
                                        mapOf("word" to "pescado fresco", "translation" to "świeża ryba", "context" to "Este pescado fresco es de la bahía de Málaga."),
                                        mapOf("word" to "quemadura de sol", "translation" to "oparzenie słoneczne", "context" to "Tengo una quemadura de sol muy dolorosa en la espalda."),
                                        mapOf("word" to "entrevista de trabajo", "translation" to "rozmowa kwalifikacyjna / rozmowa o pracę", "context" to "Mañana tengo una entrevista de trabajo en el parque tecnológico.")
                                    )
                                )
                            )
                        }

                        val expandedLessonId = remember { mutableStateOf<Int?>(1) }

                        Column(
                            verticalArrangement = Arrangement.spacedBy(16.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            // Header Introduction
                            Card(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(16.dp),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                            ) {
                                Column(modifier = Modifier.padding(16.dp)) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(44.dp)
                                                .clip(CircleShape)
                                                .background(LingoSecondary.copy(alpha = 0.15f)),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text("🇪🇸", fontSize = 24.sp)
                                        }
                                        Spacer(modifier = Modifier.width(12.dp))
                                        Column {
                                            Text(
                                                text = "Málaga: Interaktywny Model Koncentryczny",
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 16.sp,
                                                color = MaterialTheme.colorScheme.onSurface
                                            )
                                            Text(
                                                text = "6 lekcji tematycznych ze scenariuszami z życia wziętymi",
                                                fontSize = 12.sp,
                                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                                            )
                                        }
                                    }
                                }
                            }

                            // Render 6 sequential lessons
                            lessons.forEach { lesson ->
                                val lessonId = lesson["id"] as Int
                                val lessonNumber = lesson["number"] as String
                                val lessonTitle = lesson["title"] as String
                                val lessonIcon = lesson["icon"] as String
                                val lessonDescription = lesson["description"] as String
                                val scenariosList = lesson["scenarios"] as List<Map<String, String>>
                                val keyVocabList = lesson["keyVocab"] as List<Map<String, String>>

                                val isExpanded = expandedLessonId.value == lessonId
                                Card(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .animateContentSize(),
                                    shape = RoundedCornerShape(16.dp),
                                    colors = CardDefaults.cardColors(
                                        containerColor = if (isExpanded) MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f) else MaterialTheme.colorScheme.surface
                                    ),
                                    border = BorderStroke(
                                        width = 1.dp,
                                        color = if (isExpanded) LingoPrimary.copy(alpha = 0.5f) else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f)
                                    )
                                ) {
                                    Column(modifier = Modifier.fillMaxWidth()) {
                                        // Lesson Header (Toggle Button)
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clickable {
                                                    expandedLessonId.value = if (isExpanded) null else lessonId
                                                }
                                                .padding(16.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                modifier = Modifier.weight(1f)
                                            ) {
                                                Box(
                                                    modifier = Modifier
                                                        .size(36.dp)
                                                        .clip(RoundedCornerShape(8.dp))
                                                        .background(LingoPrimary.copy(alpha = 0.12f)),
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    Text(lessonIcon, fontSize = 20.sp)
                                                }
                                                Spacer(modifier = Modifier.width(12.dp))
                                                Column {
                                                    Text(
                                                        text = "Lekcja $lessonNumber",
                                                        fontSize = 11.sp,
                                                        fontWeight = FontWeight.Bold,
                                                        color = LingoPrimary,
                                                        letterSpacing = 1.sp
                                                    )
                                                    Text(
                                                        text = lessonTitle,
                                                        fontWeight = FontWeight.Bold,
                                                        fontSize = 15.sp,
                                                        color = MaterialTheme.colorScheme.onSurface
                                                    )
                                                }
                                            }
                                            Text(
                                                text = if (isExpanded) "▲" else "▼",
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.4f),
                                                modifier = Modifier.padding(start = 8.dp)
                                            )
                                        }

                                        // Collapsible Content
                                        if (isExpanded) {
                                            Divider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                                            Column(modifier = Modifier.padding(16.dp)) {
                                                // 1. Lesson Description (Compact summary)
                                                Text(
                                                    text = lessonDescription,
                                                    fontSize = 13.sp,
                                                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f),
                                                    lineHeight = 18.sp
                                                )

                                                Spacer(modifier = Modifier.height(14.dp))

                                                // 2. Local Key Vocab Accordion
                                                val vocabExpanded = remember { mutableStateOf(false) }
                                                Card(
                                                    modifier = Modifier.fillMaxWidth(),
                                                    shape = RoundedCornerShape(10.dp),
                                                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.2f))
                                                ) {
                                                    Column {
                                                        Row(
                                                            modifier = Modifier
                                                                .fillMaxWidth()
                                                                .clickable { vocabExpanded.value = !vocabExpanded.value }
                                                                .padding(12.dp),
                                                            horizontalArrangement = Arrangement.SpaceBetween,
                                                            verticalAlignment = Alignment.CenterVertically
                                                        ) {
                                                            Row(verticalAlignment = Alignment.CenterVertically) {
                                                                Icon(Icons.Default.Book, contentDescription = null, tint = LingoSecondary, modifier = Modifier.size(16.dp))
                                                                Spacer(modifier = Modifier.width(8.dp))
                                                                Text("Pokaż lokalne słownictwo (${keyVocabList.size}) 📚", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = LingoSecondary)
                                                            }
                                                            Text(if (vocabExpanded.value) "▲" else "▼", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f))
                                                        }
                                                        
                                                        if (vocabExpanded.value) {
                                                            Column(modifier = Modifier.padding(start = 12.dp, end = 12.dp, bottom = 12.dp)) {
                                                                val contextObj = androidx.compose.ui.platform.LocalContext.current
                                                                keyVocabList.forEach { kv ->
                                                                    val vWord = kv["word"] ?: ""
                                                                    val vTrans = kv["translation"] ?: ""
                                                                    val vCtx = kv["context"] ?: ""

                                                                    Row(
                                                                        modifier = Modifier
                                                                            .fillMaxWidth()
                                                                            .padding(vertical = 6.dp),
                                                                        horizontalArrangement = Arrangement.SpaceBetween,
                                                                        verticalAlignment = Alignment.CenterVertically
                                                                    ) {
                                                                        Column(modifier = Modifier.weight(1f)) {
                                                                            Text(vWord, fontWeight = FontWeight.Bold, fontSize = 13.sp, color = LingoPrimary)
                                                                            Text(vTrans, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurface)
                                                                            Text("\"$vCtx\"", fontSize = 11.sp, fontStyle = FontStyle.Italic, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f))
                                                                        }
                                                                        IconButton(
                                                                            onClick = {
                                                                                viewModel.addCustomVocabulary(vWord, vTrans, vCtx)
                                                                                Toast.makeText(contextObj, "Dodano: $vWord 📚", Toast.LENGTH_SHORT).show()
                                                                            },
                                                                            modifier = Modifier.size(36.dp)
                                                                        ) {
                                                                            Icon(Icons.Default.Add, contentDescription = "Dodaj do SRS", tint = LingoPrimary, modifier = Modifier.size(18.dp))
                                                                        }
                                                                    }
                                                                    Divider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.15f))
                                                                }
                                                            }
                                                        }
                                                    }
                                                }

                                                Spacer(modifier = Modifier.height(16.dp))

                                                // 3. Scenario Header
                                                Text(
                                                    text = "Wybierz scenariusz do odegrania: 🚀",
                                                    fontSize = 12.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.8f),
                                                    modifier = Modifier.padding(bottom = 8.dp)
                                                )

                                                // List of scenarios under this lesson
                                                scenariosList.forEach { sc ->
                                                    val scTitle = sc["title"] ?: ""
                                                    val scSubtitle = sc["subtitle"] ?: ""
                                                    val scKey = sc["key"] ?: ""
                                                    val scDifficulty = sc["difficulty"] ?: ""
                                                    val scEmoji = sc["emoji"] ?: ""

                                                    Card(
                                                        modifier = Modifier
                                                            .fillMaxWidth()
                                                            .padding(vertical = 6.dp),
                                                        shape = RoundedCornerShape(12.dp),
                                                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                                                    ) {
                                                        Column(modifier = Modifier.padding(12.dp)) {
                                                            Row(
                                                                verticalAlignment = Alignment.CenterVertically,
                                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                                modifier = Modifier.fillMaxWidth()
                                                            ) {
                                                                Row(
                                                                    verticalAlignment = Alignment.CenterVertically,
                                                                    modifier = Modifier.weight(1f)
                                                                ) {
                                                                    Box(
                                                                        modifier = Modifier
                                                                            .size(32.dp)
                                                                            .clip(CircleShape)
                                                                            .background(LingoPrimary.copy(alpha = 0.08f)),
                                                                        contentAlignment = Alignment.Center
                                                                    ) {
                                                                        Text(scEmoji, fontSize = 16.sp)
                                                                    }
                                                                    Spacer(modifier = Modifier.width(8.dp))
                                                                    Text(
                                                                        text = scTitle,
                                                                        fontWeight = FontWeight.Bold,
                                                                        fontSize = 13.sp,
                                                                        color = MaterialTheme.colorScheme.onSurface
                                                                    )
                                                                }
                                                                
                                                                // Difficulty badge
                                                                Box(
                                                                    modifier = Modifier
                                                                        .clip(RoundedCornerShape(6.dp))
                                                                        .background(
                                                                            when (scDifficulty) {
                                                                                "A1-A2" -> Color(0xFFE8F5E9)
                                                                                "A2-B1" -> Color(0xFFEFFFDE)
                                                                                "B1-B2" -> Color(0xFFFFFDE7)
                                                                                else -> Color(0xFFFFF3E0)
                                                                            }
                                                                        )
                                                                        .padding(horizontal = 6.dp, vertical = 2.dp)
                                                                ) {
                                                                    Text(
                                                                        text = scDifficulty,
                                                                        fontSize = 10.sp,
                                                                        fontWeight = FontWeight.Bold,
                                                                        color = when (scDifficulty) {
                                                                            "A1-A2" -> Color(0xFF2E7D32)
                                                                            "A2-B1" -> Color(0xFF558B2F)
                                                                            "B1-B2" -> Color(0xFFF57F17)
                                                                            else -> Color(0xFFE65100)
                                                                        }
                                                                    )
                                                                }
                                                            }

                                                            Spacer(modifier = Modifier.height(6.dp))
                                                            Text(
                                                                text = scSubtitle,
                                                                fontSize = 12.sp,
                                                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                                                                lineHeight = 16.sp
                                                            )

                                                            Spacer(modifier = Modifier.height(10.dp))

                                                            Button(
                                                                onClick = {
                                                                    selectedKey.value = scKey
                                                                    selectedTitle.value = scTitle
                                                                    showStressLevelDialog.value = true
                                                                },
                                                                colors = ButtonDefaults.buttonColors(containerColor = LingoPrimary),
                                                                shape = RoundedCornerShape(8.dp),
                                                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                                                modifier = Modifier
                                                                    .align(Alignment.End)
                                                                    .height(32.dp)
                                                            ) {
                                                                Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(14.dp))
                                                                Spacer(modifier = Modifier.width(4.dp))
                                                                Text("Rozpocznij Scenkę", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                                            }
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                    "classic" -> {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            ScenarioCard(
                                title = "General Practice Chat",
                                subtitle = "Have a spontaneous, friendly conversation",
                                iconText = "💬",
                                difficulty = "All Levels",
                                onClick = {
                                    selectedKey.value = "general"
                                    selectedTitle.value = "General Practice Chat"
                                    showStressLevelDialog.value = true
                                },
                                modifier = Modifier.testTag("scenario_general")
                            )
                            ScenarioCard(
                                title = "Dining out in Madrid",
                                subtitle = "Reserve a table, speak to the waiter, order tapas",
                                iconText = "🇪🇸",
                                difficulty = "A1–A2",
                                onClick = {
                                    selectedKey.value = "restaurant"
                                    selectedTitle.value = "Dining out in Madrid"
                                    showStressLevelDialog.value = true
                                },
                                modifier = Modifier.testTag("scenario_restaurant")
                            )
                            ScenarioCard(
                                title = "Airport Luggage Drop",
                                subtitle = "Navigate airport check-in and customs questions",
                                iconText = "✈️",
                                difficulty = "A2–B1",
                                onClick = {
                                    selectedKey.value = "travel"
                                    selectedTitle.value = "Airport Luggage Drop"
                                    showStressLevelDialog.value = true
                                },
                                modifier = Modifier.testTag("scenario_airport")
                            )
                            ScenarioCard(
                                title = "The Dream Job Interview",
                                subtitle = "A dynamic job simulation with professional feedback",
                                iconText = "💼",
                                difficulty = "B2–C1",
                                onClick = {
                                    selectedKey.value = "business"
                                    selectedTitle.value = "The Dream Job Interview"
                                    showStressLevelDialog.value = true
                                },
                                modifier = Modifier.testTag("scenario_interview")
                            )
                            ScenarioCard(
                                title = "Consulting a Doctor",
                                subtitle = "Explain health symptoms and secure prescription guidance",
                                iconText = "🩺",
                                difficulty = "B1–B2",
                                onClick = {
                                    selectedKey.value = "medical"
                                    selectedTitle.value = "Consulting a Doctor"
                                    showStressLevelDialog.value = true
                                }
                            )
                        }
                    }
                    "cities" -> {
                        val contextObj = androidx.compose.ui.platform.LocalContext.current
                        val inputCity = remember { mutableStateOf("") }
                        val inputCountry = remember { mutableStateOf("Hiszpania") }
                        val selectedLevel = remember { mutableStateOf("B2") }

                        val isGenerating = viewModel.isGeneratingCityModule.collectAsStateWithLifecycle().value
                        val generatedModule = viewModel.generatedCityModule.collectAsStateWithLifecycle().value

                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 16.dp),
                            shape = RoundedCornerShape(16.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                        ) {
                            Column(modifier = Modifier.padding(16.dp)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(40.dp)
                                            .clip(CircleShape)
                                            .background(LingoPrimary.copy(alpha = 0.15f)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text("🗺️", fontSize = 20.sp)
                                    }
                                    Spacer(modifier = Modifier.width(12.dp))
                                    Column {
                                        Text(
                                            text = "Odkryj Dowolne Miasto",
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 16.sp,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        Text(
                                            text = "Wpisz miasto, wybierz poziom i stwórz własny moduł!",
                                            fontSize = 12.sp,
                                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                                        )
                                    }
                                }

                                Spacer(modifier = Modifier.height(16.dp))

                                OutlinedTextField(
                                    value = inputCity.value,
                                    onValueChange = { inputCity.value = it },
                                    label = { Text("Miasto (np. Sevilla, Valencia, Granada, Bogotá)") },
                                    modifier = Modifier.fillMaxWidth().testTag("city_input_field"),
                                    singleLine = true,
                                    shape = RoundedCornerShape(12.dp)
                                )

                                Spacer(modifier = Modifier.height(10.dp))

                                OutlinedTextField(
                                    value = inputCountry.value,
                                    onValueChange = { inputCountry.value = it },
                                    label = { Text("Kraj (np. Hiszpania, Kolumbia, Argentyna)") },
                                    modifier = Modifier.fillMaxWidth().testTag("country_input_field"),
                                    singleLine = true,
                                    shape = RoundedCornerShape(12.dp)
                                )

                                Spacer(modifier = Modifier.height(14.dp))

                                Text("Poziom trudności (CEFR):", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    val levels = listOf("A1", "A2", "B1", "B2", "C1", "C2")
                                    levels.forEach { lvl ->
                                        val isSelected = selectedLevel.value == lvl
                                        FilterChip(
                                            selected = isSelected,
                                            onClick = { selectedLevel.value = lvl },
                                            label = { Text(lvl, fontSize = 11.sp) },
                                            colors = FilterChipDefaults.filterChipColors(
                                                selectedContainerColor = LingoPrimary,
                                                selectedLabelColor = Color.White
                                            )
                                        )
                                    }
                                }

                                Spacer(modifier = Modifier.height(16.dp))

                                Button(
                                    onClick = {
                                        if (inputCity.value.isBlank()) {
                                            Toast.makeText(contextObj, "Wpisz nazwę miasta!", Toast.LENGTH_SHORT).show()
                                        } else {
                                            viewModel.generateCityModule(inputCity.value.trim(), inputCountry.value.trim(), selectedLevel.value)
                                        }
                                    },
                                    enabled = !isGenerating,
                                    colors = ButtonDefaults.buttonColors(containerColor = LingoPrimary),
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.fillMaxWidth().height(48.dp).testTag("generate_city_module_button")
                                ) {
                                    if (isGenerating) {
                                        CircularProgressIndicator(color = Color.White, modifier = Modifier.size(20.dp))
                                        Spacer(modifier = Modifier.width(10.dp))
                                        Text("Generowanie modułu...", fontSize = 14.sp)
                                    } else {
                                        Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(20.dp))
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text("Zaprojektuj Immersyjny Moduł ✨", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                                    }
                                }
                            }
                        }

                        if (generatedModule != null) {
                            Card(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(bottom = 16.dp),
                                shape = RoundedCornerShape(16.dp),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f))
                            ) {
                                Column(modifier = Modifier.padding(16.dp)) {
                                    if (isGenerating) {
                                        Box(
                                            modifier = Modifier.fillMaxWidth().padding(vertical = 40.dp),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                                CircularProgressIndicator(color = LingoPrimary)
                                                Spacer(modifier = Modifier.height(16.dp))
                                                Text(
                                                    text = generatedModule,
                                                    fontSize = 12.sp,
                                                    textAlign = TextAlign.Center,
                                                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                                                )
                                            }
                                        }
                                    } else {
                                        MarkdownContent(
                                            text = generatedModule,
                                            onAddVocab = { word, trans, explanation ->
                                                viewModel.addCustomVocabulary(word, trans, explanation)
                                                Toast.makeText(contextObj, "Dodano: $word 📚", Toast.LENGTH_SHORT).show()
                                            }
                                        )

                                        Spacer(modifier = Modifier.height(20.dp))

                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                                        ) {
                                            OutlinedButton(
                                                onClick = { viewModel.clearCityModule() },
                                                shape = RoundedCornerShape(12.dp),
                                                modifier = Modifier.weight(1f)
                                            ) {
                                                Text("Wyczyść 🗑️", fontSize = 13.sp)
                                            }

                                            Button(
                                                onClick = {
                                                    selectedKey.value = "custom_city_" + inputCity.value.trim().lowercase() + "_" + selectedLevel.value.lowercase()
                                                    selectedTitle.value = "${inputCity.value.trim()} (${selectedLevel.value})"
                                                    showStressLevelDialog.value = true
                                                },
                                                colors = ButtonDefaults.buttonColors(containerColor = LingoSecondary),
                                                shape = RoundedCornerShape(12.dp),
                                                modifier = Modifier.weight(1.8f)
                                            ) {
                                                Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                                                Spacer(modifier = Modifier.width(6.dp))
                                                Text("Zagraj tę rolę! 🚀", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                    "shadowing" -> {
                        ShadowingSection(
                            viewModel = viewModel,
                            speechHelper = speechHelper,
                            vocabulary = vocabulary,
                            mistakes = mistakes
                        )
                    }
                }
            }
        }

        // Coaching plan
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)),
                shape = RoundedCornerShape(16.dp)
            ) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    Icon(
                        Icons.Default.Info,
                        contentDescription = "Plan",
                        tint = LingoPrimary,
                        modifier = Modifier.size(24.dp)
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Column {
                        Text(
                            text = "AI Coaching Study Plan",
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = goal?.studyPlan ?: "Start conversation sessions to populate your study guide.",
                            fontSize = 13.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f)
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun StatCard(
    title: String,
    value: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    color: Color,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier,
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = title,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                )
                Icon(icon, contentDescription = null, tint = color, modifier = Modifier.size(18.dp))
            }
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = value,
                fontSize = 24.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

@Composable
fun ScenarioCard(
    title: String,
    subtitle: String,
    iconText: String,
    difficulty: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier
            .fillMaxWidth()
            .clickable { onClick() },
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .background(LingoPrimary.copy(alpha = 0.1f)),
                contentAlignment = Alignment.Center
            ) {
                Text(iconText, fontSize = 22.sp)
            }
            Spacer(modifier = Modifier.width(16.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = subtitle,
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = LingoSecondary.copy(alpha = 0.1f)
            ) {
                Text(
                    text = difficulty,
                    color = LingoSecondary,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                )
            }
        }
    }
}

// ==========================================
// 2. VOCABULARY SCREEN
// ==========================================
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VocabularyScreen(
    vocabulary: List<Vocabulary>,
    mistakes: List<Mistake>,
    viewModel: TutorViewModel,
    subTabSelected: MutableState<Int>,
    speechHelper: TutorSpeechHelper
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val query = remember { mutableStateOf("") }
    val showAddDialog = remember { mutableStateOf(false) }
    val showFlashcardOverlay = remember { mutableStateOf(false) }
    val showSrsSetupDialog = remember { mutableStateOf(false) }
    val activeSrsCards = remember { mutableStateOf<List<SrsCard>>(emptyList()) }
    val goal by viewModel.goal.collectAsStateWithLifecycle()

    val filteredList = vocabulary.filter {
        it.word.contains(query.value, ignoreCase = true) ||
                it.translation.contains(query.value, ignoreCase = true)
    }

    val now = System.currentTimeMillis()
    val dueVocab = vocabulary.filter { it.nextReviewTimestamp <= now }
    val dueMistakes = mistakes.filter { !it.isResolved && it.nextReviewTimestamp <= now }
    val totalDue = dueVocab.size + dueMistakes.size

    Box(
        modifier = Modifier.fillMaxSize()
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(16.dp)
        ) {
            // Header row with title and Add Word button
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "Vocabulary & Mistakes Bank 📚",
                        fontSize = 22.sp,
                        fontWeight = FontWeight.Black,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        text = "Słówka: ${vocabulary.size} | Błędy: ${mistakes.size}",
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.6f)
                    )
                }

                Button(
                    onClick = { showAddDialog.value = true },
                    colors = ButtonDefaults.buttonColors(containerColor = LingoPrimary),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    modifier = Modifier
                        .height(40.dp)
                        .testTag("add_vocab_btn")
                ) {
                    Icon(Icons.Default.Add, contentDescription = "Add Word", modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Add Word", fontSize = 12.sp)
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            // Sub-tab selection chips (Anki Style list controller)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                FilterChip(
                    selected = subTabSelected.value == 0,
                    onClick = { subTabSelected.value = 0 },
                    label = { Text("📖 Moje Słowa (${vocabulary.size})") },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = LingoPrimary.copy(alpha = 0.15f),
                        selectedLabelColor = LingoPrimary
                    )
                )
                FilterChip(
                    selected = subTabSelected.value == 1,
                    onClick = { subTabSelected.value = 1 },
                    label = { Text("⚠️ Moje Błędy (${mistakes.size})") },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = LingoStreakOrange.copy(alpha = 0.15f),
                        selectedLabelColor = LingoStreakOrange
                    )
                )
            }

            // SRS Hero Training Card
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 16.dp),
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(
                    containerColor = if (totalDue > 0) LingoPrimary.copy(alpha = 0.12f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)
                ),
                border = BorderStroke(1.5.dp, if (totalDue > 0) LingoPrimary else MaterialTheme.colorScheme.outline.copy(alpha = 0.2f))
            ) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = "Centrum Powtórek PRO (SRS)",
                                fontWeight = FontWeight.Bold,
                                fontSize = 16.sp,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = LingoSecondary
                            ) {
                                Text(
                                    text = "PRO",
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White,
                                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp)
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = if (totalDue > 0) {
                                "Masz dziś $totalDue zaległych powtórek do zrobienia (słówka: ${dueVocab.size}, błędy: ${dueMistakes.size})."
                            } else {
                                "Świetna robota! Wszystkie fiszki i błędy są powtórzone na dziś. Wracaj jutro!"
                            },
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f),
                            lineHeight = 16.sp
                        )
                    }

                    Spacer(modifier = Modifier.width(12.dp))

                    Button(
                        onClick = { showSrsSetupDialog.value = true },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (totalDue > 0) LingoPrimary else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f)
                        ),
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                        modifier = Modifier.height(40.dp)
                    ) {
                        Icon(
                            imageVector = if (totalDue > 0) Icons.Default.PlayArrow else Icons.Default.Refresh,
                            contentDescription = "Start Review",
                            tint = if (totalDue > 0) Color.White else MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = if (totalDue > 0) "Trenuj" else "Wybierz",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (totalDue > 0) Color.White else MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }

            if (subTabSelected.value == 0) {
                // --- VOCABULARY SUBTAB ---
                // Search bar
                OutlinedTextField(
                    value = query.value,
                    onValueChange = { query.value = it },
                    placeholder = { Text("Search word or translation...") },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("vocab_search_input"),
                    shape = RoundedCornerShape(12.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = LingoPrimary,
                        unfocusedBorderColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)
                    ),
                    singleLine = true
                )

                Spacer(modifier = Modifier.height(16.dp))

                if (filteredList.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier.padding(32.dp)
                        ) {
                            Icon(
                                Icons.Default.Book,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.2f),
                                modifier = Modifier.size(80.dp)
                            )
                            Spacer(modifier = Modifier.height(16.dp))
                            Text(
                                text = "No words here yet",
                                fontWeight = FontWeight.Bold,
                                fontSize = 16.sp,
                                color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.5f)
                            )
                            Text(
                                text = "Words recommended by Lingo during dialogues will be saved here automatically, or you can add your own!",
                                textAlign = TextAlign.Center,
                                fontSize = 13.sp,
                                color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.4f),
                                modifier = Modifier.padding(horizontal = 16.dp)
                            )
                        }
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        items(filteredList, key = { it.id }) { vocab ->
                            VocabItemRow(vocab = vocab, viewModel = viewModel, speechHelper = speechHelper)
                        }
                    }
                }
            } else {
                // --- MISTAKES SUBTAB ---
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    if (mistakes.isEmpty()) {
                        item {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(40.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Text("🎉", fontSize = 48.sp)
                                    Spacer(modifier = Modifier.height(12.dp))
                                    Text(
                                        text = "Brak błędów! Gratulacje!",
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 16.sp,
                                        color = MaterialTheme.colorScheme.onBackground
                                    )
                                    Text(
                                        text = "Wszystkie błędy z sesji z tutorem zostały rozwiązane.",
                                        fontSize = 12.sp,
                                        color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.6f),
                                        textAlign = TextAlign.Center
                                    )
                                }
                            }
                        }
                    } else {
                        items(mistakes.size) { index ->
                            val m = mistakes[index]

                            var translatedText by remember(m.id) { mutableStateOf<String?>(null) }
                            var isTranslating by remember(m.id) { mutableStateOf(false) }

                            Card(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(16.dp),
                                colors = CardDefaults.cardColors(
                                    containerColor = if (m.isResolved) LingoSuccessGreen.copy(alpha = 0.05f) else LingoStreakOrange.copy(alpha = 0.05f)
                                ),
                                border = BorderStroke(
                                    1.dp,
                                    if (m.isResolved) LingoSuccessGreen.copy(alpha = 0.2f) else LingoStreakOrange.copy(alpha = 0.2f)
                                )
                            ) {
                                Column(modifier = Modifier.padding(16.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                            Surface(
                                                shape = RoundedCornerShape(6.dp),
                                                color = LingoStreakOrange.copy(alpha = 0.15f)
                                            ) {
                                                Text(
                                                    text = m.type.uppercase(),
                                                    fontSize = 9.sp,
                                                    fontWeight = FontWeight.Black,
                                                    color = LingoStreakOrange,
                                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                                )
                                            }
                                            Surface(
                                                shape = RoundedCornerShape(6.dp),
                                                color = if (m.isResolved) LingoSuccessGreen.copy(alpha = 0.15f) else Color.Gray.copy(alpha = 0.15f)
                                            ) {
                                                Text(
                                                    text = if (m.isResolved) "ROZWIĄZANE" else "DO NAUKI",
                                                    fontSize = 9.sp,
                                                    fontWeight = FontWeight.Black,
                                                    color = if (m.isResolved) LingoSuccessGreen else Color.Gray,
                                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                                )
                                            }
                                        }

                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            IconButton(
                                                onClick = { viewModel.resolveMistake(m) },
                                                modifier = Modifier.size(24.dp)
                                            ) {
                                                Icon(
                                                    imageVector = if (m.isResolved) Icons.Default.CheckCircle else Icons.Default.Circle,
                                                    contentDescription = "Toggle resolved",
                                                    tint = if (m.isResolved) LingoSuccessGreen else Color.Gray,
                                                    modifier = Modifier.size(20.dp)
                                                )
                                            }

                                            IconButton(
                                                onClick = { viewModel.deleteMistake(m.id) },
                                                modifier = Modifier.size(24.dp)
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Default.Delete,
                                                    contentDescription = "Delete sentence",
                                                    tint = LingoErrorRed.copy(alpha = 0.6f),
                                                    modifier = Modifier.size(20.dp)
                                                )
                                            }
                                        }
                                    }

                                    Spacer(modifier = Modifier.height(12.dp))

                                    // Corrected Sentence (Styled cleanly without crosses or markers as a main sentence)
                                    Text(
                                        text = m.correctedSentence,
                                        fontSize = 16.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )

                                    Spacer(modifier = Modifier.height(10.dp))

                                    // Explanation Row
                                    Text(
                                        text = "Wyjaśnienie:",
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f)
                                    )
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(
                                        text = m.explanation,
                                        fontSize = 12.sp,
                                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.8f)
                                    )

                                    if (translatedText != null) {
                                        Spacer(modifier = Modifier.height(8.dp))
                                        Text(
                                            text = "Wyjaśnienie po polsku (AI):",
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = LingoPrimary
                                        )
                                        Spacer(modifier = Modifier.height(4.dp))
                                        Text(
                                            text = translatedText!!,
                                            fontSize = 12.sp,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            fontStyle = FontStyle.Italic
                                        )
                                    }

                                    Spacer(modifier = Modifier.height(12.dp))

                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = "Kolejna powtórka: ${m.nextReviewTimestamp.let {
                                                val diff = it - System.currentTimeMillis()
                                                if (diff <= 0) "Teraz" else "${(diff / (24 * 60 * 60 * 1000L)) + 1} dni"
                                            }}",
                                            fontSize = 10.sp,
                                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.4f)
                                        )

                                        if (translatedText == null) {
                                            TextButton(
                                                onClick = {
                                                    if (!isTranslating) {
                                                        isTranslating = true
                                                        coroutineScope.launch {
                                                            val trans = com.example.data.api.TutorAiService.translateMistakeToPolish(m.correctedSentence, m.explanation)
                                                            translatedText = trans?.translatedExplanation ?: "Błąd tłumaczenia"
                                                            isTranslating = false
                                                        }
                                                    }
                                                },
                                                contentPadding = PaddingValues(0.dp),
                                                modifier = Modifier.height(24.dp)
                                            ) {
                                                if (isTranslating) {
                                                    CircularProgressIndicator(modifier = Modifier.size(12.dp), strokeWidth = 1.5.dp)
                                                } else {
                                                    Text("Tłumacz na polski 🇵🇱", fontSize = 11.sp, color = LingoPrimary)
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Overlay is inside the parent Box, which overlays on top of the list nicely!
        if (showFlashcardOverlay.value && activeSrsCards.value.isNotEmpty()) {
            FlashcardsOverlay(
                cards = activeSrsCards.value,
                onDismiss = { showFlashcardOverlay.value = false },
                viewModel = viewModel,
                speechHelper = speechHelper
            )
        }
    }

    if (showSrsSetupDialog.value) {
        AlertDialog(
            onDismissRequest = { showSrsSetupDialog.value = false },
            title = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Default.Star,
                        contentDescription = null,
                        tint = LingoPrimary,
                        modifier = Modifier.size(24.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Inteligentne Powtórki PRO", fontWeight = FontWeight.Bold, fontSize = 18.sp)
                }
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        text = "Wybierz tryb treningu Spaced Repetition (SRS), aby utrwalić wiedzę w pamięci długotrwałej.",
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
                    )

                    // Session Option 1: Due Items (Recommended)
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                val cards = mutableListOf<SrsCard>()
                                dueVocab.forEach { v ->
                                    cards.add(SrsCard(v.id, true, v.word, v.translation, "Słówko (${v.language})", v.sentenceContext, v.language, v.masteryLevel, v.nextReviewTimestamp, v))
                                }
                                dueMistakes.forEach { m ->
                                    cards.add(SrsCard(m.id, false, m.originalSentence, m.correctedSentence, "Popraw błąd (${m.type})", m.explanation, goal?.targetLanguage ?: "Spanish", if (m.isResolved) 2 else m.repetitions, m.nextReviewTimestamp, m))
                                }
                                activeSrsCards.value = cards.shuffled()
                                showSrsSetupDialog.value = false
                                showFlashcardOverlay.value = true
                            },
                        colors = CardDefaults.cardColors(
                            containerColor = if (totalDue > 0) LingoPrimary.copy(alpha = 0.08f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f)
                        ),
                        border = BorderStroke(1.dp, if (totalDue > 0) LingoPrimary.copy(alpha = 0.3f) else Color.Transparent)
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(CircleShape)
                                    .background(if (totalDue > 0) LingoPrimary else Color.Gray.copy(alpha = 0.3f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.Default.PlayArrow, contentDescription = null, tint = Color.White, modifier = Modifier.size(20.dp))
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Zaplanowane na dziś (SRS)", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                                Text("Słówka: ${dueVocab.size} | Błędy: ${dueMistakes.size}", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f))
                            }
                            if (totalDue > 0) {
                                Badge(containerColor = LingoPrimary) {
                                    Text("$totalDue", color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 4.dp))
                                }
                            }
                        }
                    }

                    // Session Option 2: All Vocabulary
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(enabled = vocabulary.isNotEmpty()) {
                                val cards = vocabulary.map { v ->
                                    SrsCard(v.id, true, v.word, v.translation, "Słówko (${v.language})", v.sentenceContext, v.language, v.masteryLevel, v.nextReviewTimestamp, v)
                                }.shuffled()
                                activeSrsCards.value = cards
                                showSrsSetupDialog.value = false
                                showFlashcardOverlay.value = true
                            },
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surface
                        ),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.2f))
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(CircleShape)
                                    .background(LingoSecondary.copy(alpha = 0.15f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.Default.Book, contentDescription = null, tint = LingoSecondary, modifier = Modifier.size(18.dp))
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Wszystkie Słówka", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                                Text("Przejrzyj cały swój słownik (${vocabulary.size} słówek)", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f))
                            }
                        }
                    }

                    // Session Option 3: All Mistakes
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(enabled = mistakes.isNotEmpty()) {
                                val cards = mistakes.map { m ->
                                    SrsCard(m.id, false, m.originalSentence, m.correctedSentence, "Popraw błąd (${m.type})", m.explanation, goal?.targetLanguage ?: "Spanish", if (m.isResolved) 2 else m.repetitions, m.nextReviewTimestamp, m)
                                }.shuffled()
                                activeSrsCards.value = cards
                                showSrsSetupDialog.value = false
                                showFlashcardOverlay.value = true
                            },
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surface
                        ),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.2f))
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(CircleShape)
                                    .background(LingoStreakOrange.copy(alpha = 0.15f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.Default.Error, contentDescription = null, tint = LingoStreakOrange, modifier = Modifier.size(18.dp))
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Wszystkie Błędy", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                                Text("Przećwicz wszystkie błędy z sesji (${mistakes.size} błędów)", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f))
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showSrsSetupDialog.value = false }) {
                    Text("Anuluj", color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f))
                }
            }
        )
    }

    // Manual word input dialog
    if (showAddDialog.value) {
        var word by remember { mutableStateOf("") }
        var translation by remember { mutableStateOf("") }
        var sentenceContext by remember { mutableStateOf("") }

        AlertDialog(
            onDismissRequest = { showAddDialog.value = false },
            title = { Text("Add Custom Word", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    OutlinedTextField(
                        value = word,
                        onValueChange = { word = it },
                        label = { Text("Word/Phrase") },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("vocab_word_input"),
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = translation,
                        onValueChange = { translation = it },
                        label = { Text("English Translation") },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("vocab_trans_input"),
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = sentenceContext,
                        onValueChange = { sentenceContext = it },
                        label = { Text("Example Sentence (Context)") },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("vocab_context_input"),
                        maxLines = 2
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (word.isNotBlank() && translation.isNotBlank()) {
                            viewModel.addCustomVocabulary(word, translation, sentenceContext)
                            showAddDialog.value = false
                        } else {
                            Toast.makeText(context, "Please fill in both Word and Translation", Toast.LENGTH_SHORT).show()
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = LingoPrimary),
                    modifier = Modifier.testTag("vocab_save_btn")
                ) {
                    Text("Save")
                }
            },
            dismissButton = {
                TextButton(onClick = { showAddDialog.value = false }) {
                    Text("Cancel")
                }
            }
        )
    }
}

@Composable
fun VocabItemRow(vocab: Vocabulary, viewModel: TutorViewModel, speechHelper: TutorSpeechHelper) {
    var expanded by remember { mutableStateOf(false) }
    val coroutineScope = rememberCoroutineScope()

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { expanded = !expanded },
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        shape = RoundedCornerShape(16.dp),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = vocab.word,
                            fontWeight = FontWeight.Bold,
                            fontSize = 16.sp,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        IconButton(
                            onClick = { speechHelper.speak(vocab.word, vocab.language, "B1") },
                            modifier = Modifier.size(24.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.VolumeUp,
                                contentDescription = "Słuchaj słówka",
                                tint = LingoPrimary,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                    Text(
                        text = vocab.translation,
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                    )
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    // Mastery level badge dot
                    val masteryColor = when (vocab.masteryLevel) {
                        1 -> LingoSecondaryLight // Learning
                        2 -> LingoSuccessGreen // Mastered
                        else -> LingoGold // New
                    }
                    val masteryLabel = when (vocab.masteryLevel) {
                        1 -> "Learning"
                        2 -> "Mastered"
                        else -> "New"
                    }

                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = masteryColor.copy(alpha = 0.15f),
                        modifier = Modifier.clickable { viewModel.toggleVocabMastery(vocab) }
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(6.dp)
                                    .clip(CircleShape)
                                    .background(masteryColor)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = masteryLabel,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                color = masteryColor
                            )
                        }
                    }

                    IconButton(
                        onClick = { viewModel.deleteVocabulary(vocab.id) },
                        modifier = Modifier.size(36.dp)
                    ) {
                        Icon(
                            Icons.Default.Delete,
                            contentDescription = "Delete Word",
                            tint = LingoErrorRed.copy(alpha = 0.6f),
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }

            if (expanded) {
                Spacer(modifier = Modifier.height(10.dp))
                Divider(color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.05f))
                Spacer(modifier = Modifier.height(8.dp))

                // Automatically trigger persistent translation in background if blank
                LaunchedEffect(expanded) {
                    if (expanded) {
                        viewModel.autoTranslateVocabulary(vocab)
                    }
                }

                if (vocab.sentenceContext.isNotBlank()) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Kontekst (Context):",
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f)
                            )
                            Text(
                                text = vocab.sentenceContext,
                                fontSize = 13.sp,
                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.8f)
                            )
                        }
                        IconButton(
                            onClick = { speechHelper.speak(vocab.sentenceContext, vocab.language, "B1") },
                            modifier = Modifier.size(32.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.VolumeUp,
                                contentDescription = "Słuchaj zdania",
                                tint = LingoPrimary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }

                val hasTranslatedWord = vocab.polishWordTranslation.isNotBlank()
                val hasTranslatedCtx = vocab.polishContextTranslation.isNotBlank() || vocab.sentenceContext.isBlank()

                if (hasTranslatedWord && hasTranslatedCtx) {
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = "Tłumaczenie po polsku 🇵🇱:",
                        fontWeight = FontWeight.Bold,
                        fontSize = 11.sp,
                        color = LingoPrimary
                    )
                    if (vocab.polishWordTranslation.isNotBlank()) {
                        Text(
                            text = "Słówko: ${vocab.polishWordTranslation}",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    if (vocab.sentenceContext.isNotBlank() && vocab.polishContextTranslation.isNotBlank()) {
                        Text(
                            text = "Zdanie: \"${vocab.polishContextTranslation}\"",
                            fontSize = 12.sp,
                            fontStyle = FontStyle.Italic,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.8f)
                        )
                    }
                } else {
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(12.dp), strokeWidth = 1.5.dp, color = LingoPrimary)
                        Text("Trwa automatyczne tłumaczenie na polski...", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f))
                    }
                }
            }
        }
    }
}

// Interactive Flashcards game Overlay
@Composable
fun FlashcardsOverlay(
    cards: List<SrsCard>,
    onDismiss: () -> Unit,
    viewModel: TutorViewModel,
    speechHelper: TutorSpeechHelper
) {
    val currentIndex = remember { mutableStateOf(0) }
    val isFlipped = remember(currentIndex.value) { mutableStateOf(false) }
    val mnemonics by viewModel.allMnemonics.collectAsStateWithLifecycle(emptyList())

    if (currentIndex.value >= cards.size) {
        // Game complete
        AlertDialog(
            onDismissRequest = onDismiss,
            title = { Text("Trening zakończony!", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface) },
            text = { Text("Świetna robota! Wszystkie zaplanowane fiszki i błędy zostały powtórzone.", fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.8f)) },
            confirmButton = {
                Button(onClick = onDismiss, colors = ButtonDefaults.buttonColors(containerColor = LingoPrimary)) {
                    Text("Super", color = Color.White)
                }
            }
        )
        return
    }

    val card = cards[currentIndex.value]

    // Asynchronous translation states
    var vocabWordPl by remember(currentIndex.value) { mutableStateOf<String?>(null) }
    var isTranslatingVocabWord by remember(currentIndex.value) { mutableStateOf(false) }

    var contextPl by remember(currentIndex.value) { mutableStateOf<String?>(null) }
    var isTranslatingContext by remember(currentIndex.value) { mutableStateOf(false) }

    var mistakePl by remember(currentIndex.value) { mutableStateOf<com.example.data.api.MistakeTranslationResponse?>(null) }
    var isTranslatingMistake by remember(currentIndex.value) { mutableStateOf(false) }

    // Launch translation eagerly as soon as the card changes
    LaunchedEffect(currentIndex.value) {
        if (card.isVocabulary) {
            val v = card.rawObject as? Vocabulary
            val lang = v?.language ?: "Spanish"

            // 1. Word translation
            if (v != null && v.polishWordTranslation.isNotBlank()) {
                vocabWordPl = v.polishWordTranslation
            } else {
                if (vocabWordPl == null && !isTranslatingVocabWord) {
                    isTranslatingVocabWord = true
                    try {
                        val translated = com.example.data.api.TutorAiService.translateSentenceToPolish(card.front, lang)
                        vocabWordPl = translated
                        v?.let {
                            viewModel.updateVocabulary(it.copy(polishWordTranslation = translated))
                        }
                    } catch (e: Exception) {
                        vocabWordPl = card.back
                    }
                    isTranslatingVocabWord = false
                }
            }

            // 2. Context translation
            if (card.hint.isNotBlank() && contextPl == null && !isTranslatingContext) {
                isTranslatingContext = true
                if (v != null && v.polishContextTranslation.isNotBlank()) {
                    contextPl = v.polishContextTranslation
                } else {
                    try {
                        val translatedCtx = com.example.data.api.TutorAiService.translateSentenceToPolish(card.hint, lang)
                        contextPl = translatedCtx
                        v?.let {
                            viewModel.updateVocabulary(it.copy(polishContextTranslation = translatedCtx))
                        }
                    } catch (e: Exception) {
                        contextPl = "Brak tłumaczenia kontekstu"
                    }
                }
                isTranslatingContext = false
            }
        } else {
            if (mistakePl == null && !isTranslatingMistake) {
                isTranslatingMistake = true
                mistakePl = com.example.data.api.TutorAiService.translateMistakeToPolish(card.back, card.hint)
                isTranslatingMistake = false
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.85f))
            .clickable { /* Block clicks to parent background */ }
            .padding(16.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.95f)
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "Inteligentne Powtórki PRO 🧠",
                        color = Color.White,
                        fontWeight = FontWeight.Black,
                        fontSize = 20.sp,
                        letterSpacing = 0.5.sp
                    )
                    Text(
                        text = "Karta ${currentIndex.value + 1} z ${cards.size}",
                        color = Color.White.copy(alpha = 0.6f),
                        fontSize = 13.sp
                    )
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.1f))
                ) {
                    Icon(Icons.Default.Close, contentDescription = "Close", tint = Color.White)
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            // The Unified Learning Card
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(
                    containerColor = Color(0xFF0F172A) // Sleek midnight slate
                ),
                border = BorderStroke(
                    1.5.dp,
                    if (card.isVocabulary) LingoPrimary.copy(alpha = 0.4f) else LingoStreakOrange.copy(alpha = 0.4f)
                ),
                elevation = CardDefaults.cardElevation(defaultElevation = 8.dp)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(20.dp)
                ) {
                    // Top Row: Type Badge + Quick Delete Button
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = if (card.isVocabulary) LingoPrimary.copy(alpha = 0.15f) else LingoStreakOrange.copy(alpha = 0.15f)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(6.dp)
                                        .clip(CircleShape)
                                        .background(if (card.isVocabulary) LingoPrimary else LingoStreakOrange)
                                )
                                Text(
                                    text = card.title.uppercase(),
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Black,
                                    color = if (card.isVocabulary) LingoPrimaryLight else LingoStreakOrange,
                                    letterSpacing = 0.5.sp
                                )
                            }
                        }

                        // TRASH BUTTON - Allows direct deletion of vocabulary/sentences from the card
                        IconButton(
                            onClick = {
                                if (card.isVocabulary) {
                                    viewModel.deleteVocabulary(card.id)
                                } else {
                                    viewModel.deleteMistake(card.id)
                                }
                                currentIndex.value += 1
                            },
                            modifier = Modifier
                                .size(32.dp)
                                .clip(CircleShape)
                                .background(Color.White.copy(alpha = 0.05f))
                        ) {
                            Icon(
                                imageVector = Icons.Default.Delete,
                                contentDescription = "Usuń z bazy",
                                tint = Color(0xFFEF4444).copy(alpha = 0.8f),
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    if (!isFlipped.value) {
                        // --- AWERS (KREATYWNE TŁUMACZENIE / ACTIVE RECALL CHALLENGE) ---
                        LazyColumn(
                            modifier = Modifier.weight(1f),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(20.dp)
                        ) {
                            item {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Icon(
                                        imageVector = Icons.Default.Language,
                                        contentDescription = null,
                                        tint = LingoPrimaryLight,
                                        modifier = Modifier.size(36.dp)
                                    )
                                    Spacer(modifier = Modifier.height(8.dp))
                                    Text(
                                        text = if (card.isVocabulary) "WYZWANIE SŁOWNICTWA AI" else "WYZWANIE TŁUMACZENIOWE AI",
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = LingoPrimaryLight,
                                        letterSpacing = 1.5.sp
                                    )
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(
                                        text = "Jak poprawnie wypowiedzieć to w języku obcym?",
                                        fontSize = 12.sp,
                                        color = Color.White.copy(alpha = 0.6f),
                                        textAlign = TextAlign.Center
                                    )
                                }
                            }

                            item {
                                Card(
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(16.dp),
                                    colors = CardDefaults.cardColors(containerColor = Color.White.copy(alpha = 0.04f)),
                                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.08f))
                                ) {
                                    Column(
                                        modifier = Modifier.padding(16.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally
                                    ) {
                                        Text(
                                            text = "TŁUMACZENIE (JĘZYK POLSKI)",
                                            fontSize = 9.sp,
                                            fontWeight = FontWeight.Black,
                                            color = Color.White.copy(alpha = 0.4f),
                                            letterSpacing = 1.sp
                                        )
                                        Spacer(modifier = Modifier.height(8.dp))
                                        
                                        if (card.isVocabulary) {
                                            if (isTranslatingVocabWord) {
                                                CircularProgressIndicator(modifier = Modifier.size(20.dp), color = LingoPrimary)
                                            } else {
                                                Text(
                                                    text = vocabWordPl ?: card.back,
                                                    fontSize = 22.sp,
                                                    fontWeight = FontWeight.Black,
                                                    color = Color.White,
                                                    textAlign = TextAlign.Center
                                                )
                                            }
                                        } else {
                                            if (isTranslatingMistake) {
                                                CircularProgressIndicator(modifier = Modifier.size(20.dp), color = LingoPrimary)
                                            } else {
                                                Text(
                                                    text = mistakePl?.translatedSentence ?: "Trwa pobieranie...",
                                                    fontSize = 18.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = Color.White,
                                                    textAlign = TextAlign.Center,
                                                    lineHeight = 24.sp
                                                )
                                            }
                                        }
                                    }
                                }
                            }

                            if (card.isVocabulary && card.hint.isNotBlank()) {
                                item {
                                    Card(
                                        modifier = Modifier.fillMaxWidth(),
                                        shape = RoundedCornerShape(16.dp),
                                        colors = CardDefaults.cardColors(containerColor = Color.White.copy(alpha = 0.02f)),
                                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.05f))
                                    ) {
                                        Column(
                                            modifier = Modifier.padding(16.dp),
                                            horizontalAlignment = Alignment.CenterHorizontally
                                        ) {
                                            Text(
                                                text = "PODPOWIEDŹ KONTEKSTOWA (PL)",
                                                fontSize = 9.sp,
                                                fontWeight = FontWeight.Black,
                                                color = Color.White.copy(alpha = 0.4f),
                                                letterSpacing = 1.sp
                                            )
                                            Spacer(modifier = Modifier.height(6.dp))
                                            if (isTranslatingContext) {
                                                CircularProgressIndicator(modifier = Modifier.size(16.dp), color = LingoPrimary)
                                            } else {
                                                Text(
                                                    text = contextPl ?: "Trwa ładowanie...",
                                                    fontSize = 13.sp,
                                                    fontStyle = FontStyle.Italic,
                                                    color = Color.White.copy(alpha = 0.8f),
                                                    textAlign = TextAlign.Center,
                                                    lineHeight = 18.sp
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    } else {
                        // --- REWERS (POKAZANIE POPRAWNEJ WERSJI I DETALICZNA ANALIZA AI) ---
                        LazyColumn(
                            modifier = Modifier.weight(1f),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(16.dp)
                        ) {
                            item {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Text(
                                        text = "SPRAWDŹ POPRAWNĄ WERSJĘ",
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = LingoSuccessGreen,
                                        letterSpacing = 1.5.sp
                                    )
                                    Spacer(modifier = Modifier.height(6.dp))
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.Center,
                                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp)
                                    ) {
                                        Text(
                                            text = if (card.isVocabulary) card.front else card.back,
                                            fontSize = if (card.isVocabulary) 32.sp else 22.sp,
                                            fontWeight = FontWeight.Black,
                                            color = LingoSuccessGreen,
                                            textAlign = TextAlign.Center,
                                            lineHeight = if (card.isVocabulary) 38.sp else 28.sp,
                                            modifier = Modifier.weight(1f, fill = false).padding(horizontal = 8.dp)
                                        )
                                        IconButton(
                                            onClick = {
                                                val textToSpeak = if (card.isVocabulary) card.front else card.back
                                                val speakLang = if (card.language.isNotBlank()) card.language else "Spanish"
                                                speechHelper.speak(textToSpeak, speakLang, "B1")
                                            },
                                            modifier = Modifier.size(48.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.VolumeUp,
                                                contentDescription = "Odsłuchaj",
                                                tint = LingoSuccessGreen,
                                                modifier = Modifier.size(28.dp)
                                            )
                                        }
                                    }
                                }
                            }

                            if (card.isVocabulary) {
                                if (card.hint.isNotBlank()) {
                                    item {
                                        Card(
                                            modifier = Modifier.fillMaxWidth(),
                                            shape = RoundedCornerShape(16.dp),
                                            colors = CardDefaults.cardColors(containerColor = Color.White.copy(alpha = 0.04f)),
                                            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.08f))
                                        ) {
                                            Column(modifier = Modifier.padding(16.dp)) {
                                                Text(
                                                    text = "UŻYCIE W ZDANIU:",
                                                    fontSize = 9.sp,
                                                    fontWeight = FontWeight.Black,
                                                    color = LingoPrimaryLight,
                                                    letterSpacing = 1.sp
                                                )
                                                Spacer(modifier = Modifier.height(4.dp))
                                                Text(
                                                    text = "\"${card.hint}\"",
                                                    fontSize = 15.sp,
                                                    fontStyle = FontStyle.Italic,
                                                    fontWeight = FontWeight.Medium,
                                                    color = Color.White.copy(alpha = 0.95f)
                                                )
                                                Spacer(modifier = Modifier.height(10.dp))
                                                Text(
                                                    text = "TŁUMACZENIE ZDANIA:",
                                                    fontSize = 9.sp,
                                                    fontWeight = FontWeight.Black,
                                                    color = Color.White.copy(alpha = 0.4f),
                                                    letterSpacing = 1.sp
                                                )
                                                Spacer(modifier = Modifier.height(4.dp))
                                                Text(
                                                    text = contextPl ?: "Brak tłumaczenia",
                                                    fontSize = 13.sp,
                                                    color = Color.White.copy(alpha = 0.7f)
                                                )
                                            }
                                        }
                                    }
                                }
                            } else {
                                item {
                                    Card(
                                        modifier = Modifier.fillMaxWidth(),
                                        shape = RoundedCornerShape(16.dp),
                                        colors = CardDefaults.cardColors(containerColor = Color.White.copy(alpha = 0.04f)),
                                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.08f))
                                    ) {
                                        Column(modifier = Modifier.padding(16.dp)) {
                                            Text(
                                                text = "WYJAŚNIENIE BŁĘDU (AI):",
                                                fontSize = 9.sp,
                                                fontWeight = FontWeight.Black,
                                                color = LingoStreakOrange,
                                                letterSpacing = 1.sp
                                            )
                                            Spacer(modifier = Modifier.height(6.dp))
                                            Text(
                                                text = mistakePl?.translatedExplanation ?: card.hint,
                                                fontSize = 13.sp,
                                                color = Color.White.copy(alpha = 0.9f),
                                                lineHeight = 18.sp
                                            )
                                        }
                                    }
                                }
                            }

                            // Interactive Mnemonic Trigger inside card if vocabulary
                            if (card.isVocabulary) {
                                val v = card.rawObject as? Vocabulary
                                val mnem = v?.let { vocab ->
                                    mnemonics.find { m -> m.wordOrPhrase.equals(vocab.word, ignoreCase = true) }
                                }
                                if (mnem != null) {
                                    item {
                                        Card(
                                            modifier = Modifier.fillMaxWidth(),
                                            shape = RoundedCornerShape(16.dp),
                                            colors = CardDefaults.cardColors(containerColor = Color(0xFFFEF3C7).copy(alpha = 0.08f)),
                                            border = BorderStroke(1.dp, Color(0xFFFCD34D).copy(alpha = 0.2f))
                                        ) {
                                            Column(modifier = Modifier.padding(16.dp)) {
                                                Row(verticalAlignment = Alignment.CenterVertically) {
                                                    Text("🧠", fontSize = 14.sp)
                                                    Spacer(modifier = Modifier.width(6.dp))
                                                    Text(
                                                        text = "JAK TO SZYBKO ZAPAMIĘTAĆ?",
                                                        fontSize = 10.sp,
                                                        fontWeight = FontWeight.Bold,
                                                        color = Color(0xFFFCD34D)
                                                    )
                                                }
                                                Spacer(modifier = Modifier.height(6.dp))
                                                Text(
                                                    text = mnem.association,
                                                    fontSize = 12.sp,
                                                    color = Color.White.copy(alpha = 0.85f),
                                                    lineHeight = 16.sp
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            if (!isFlipped.value) {
                // Bottom Flip Button
                Button(
                    onClick = { isFlipped.value = true },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = LingoPrimary),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Icon(imageVector = Icons.Default.Visibility, contentDescription = null, tint = Color.White)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Pokaż odpowiedź & Analizę AI 👁️", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                }
            } else {
                // Action Rating Panel (SRS) at the bottom
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "Oceń swoją odpowiedź (SRS):",
                        fontSize = 12.sp,
                        color = Color.White.copy(alpha = 0.6f),
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.align(Alignment.CenterHorizontally)
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        // AGAIN BUTTON
                        Button(
                            onClick = {
                                if (card.isVocabulary) {
                                    viewModel.processVocabSrsReview(card.rawObject as Vocabulary, rating = 1)
                                } else {
                                    viewModel.processMistakeSrsReview(card.rawObject as Mistake, rating = 1)
                                }
                                currentIndex.value += 1
                            },
                            modifier = Modifier.weight(1f),
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFEF4444)),
                            shape = RoundedCornerShape(14.dp),
                            contentPadding = PaddingValues(vertical = 12.dp)
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text("Znowu 🔴", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = Color.White)
                                Text("1 dzień", fontSize = 10.sp, color = Color.White.copy(alpha = 0.8f))
                            }
                        }

                        // GOOD BUTTON
                        Button(
                            onClick = {
                                if (card.isVocabulary) {
                                    viewModel.processVocabSrsReview(card.rawObject as Vocabulary, rating = 4)
                                } else {
                                    viewModel.processMistakeSrsReview(card.rawObject as Mistake, rating = 4)
                                }
                                currentIndex.value += 1
                            },
                            modifier = Modifier.weight(1.2f),
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF3B82F6)),
                            shape = RoundedCornerShape(14.dp),
                            contentPadding = PaddingValues(vertical = 12.dp)
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text("Dobrze 🔵", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = Color.White)
                                val nextDays = if (card.masteryLevel == 0) "1 dzień" else if (card.masteryLevel == 1) "3 dni" else "7 dni"
                                Text(nextDays, fontSize = 10.sp, color = Color.White.copy(alpha = 0.8f))
                            }
                        }

                        // EASY BUTTON
                        Button(
                            onClick = {
                                if (card.isVocabulary) {
                                    viewModel.processVocabSrsReview(card.rawObject as Vocabulary, rating = 5)
                                } else {
                                    viewModel.processMistakeSrsReview(card.rawObject as Mistake, rating = 5)
                                }
                                currentIndex.value += 1
                            },
                            modifier = Modifier.weight(1f),
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF10B981)),
                            shape = RoundedCornerShape(14.dp),
                            contentPadding = PaddingValues(vertical = 12.dp)
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text("Łatwe 🟢", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = Color.White)
                                val nextDays = if (card.masteryLevel == 0) "3 dni" else if (card.masteryLevel == 1) "7 dni" else "14 dni"
                                Text(nextDays, fontSize = 10.sp, color = Color.White.copy(alpha = 0.8f))
                            }
                        }
                    }

                    // Hide Answer flip back button
                    OutlinedButton(
                        onClick = { isFlipped.value = false },
                        modifier = Modifier.align(Alignment.CenterHorizontally),
                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.2f)),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text("Ukryj odpowiedź 🙈", color = Color.White.copy(alpha = 0.6f), fontSize = 11.sp)
                    }
                }
            }
        }
    }
}

private fun Modifier.fillOuterHorizontalMaxWidth(): Modifier = this.fillMaxWidth()

// ==========================================
// 3. HISTORY SCREEN
// ==========================================
@Composable
fun HistoryScreen(
    sessions: List<Session>,
    viewModel: TutorViewModel
) {
    val activeCompletedSession = remember { mutableStateOf<Session?>(null) }

    if (activeCompletedSession.value != null) {
        // Show historical report details
        EvaluationScreen(
            evaluation = SessionEvaluationResponse(
                fluencyScore = activeCompletedSession.value!!.fluencyScore,
                strengths = activeCompletedSession.value!!.feedbackStrength,
                improvements = activeCompletedSession.value!!.feedbackImprovement,
                grammarTips = activeCompletedSession.value!!.feedbackGrammar,
                studyPlan = activeCompletedSession.value!!.feedbackStudyPlan
            ),
            viewModel = viewModel,
            sessionTitle = activeCompletedSession.value!!.title,
            onClose = { activeCompletedSession.value = null }
        )
    } else {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(16.dp)
        ) {
            Text(
                text = "Session History",
                fontSize = 22.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onBackground
            )
            Text(
                text = "Review your spoken achievements and study suggestions",
                fontSize = 13.sp,
                color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.6f)
            )

            Spacer(modifier = Modifier.height(16.dp))

            if (sessions.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(
                            Icons.Default.List,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.2f),
                            modifier = Modifier.size(80.dp)
                        )
                        Spacer(modifier = Modifier.height(16.dp))
                        Text(
                            text = "No history available",
                            fontWeight = FontWeight.Bold,
                            fontSize = 16.sp,
                            color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.5f)
                        )
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    items(sessions, key = { it.id }) { session ->
                        HistorySessionCard(
                            session = session,
                            onViewReport = { activeCompletedSession.value = session },
                            onDelete = { viewModel.deleteSession(session.id) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun HistorySessionCard(
    session: Session,
    onViewReport: () -> Unit,
    onDelete: () -> Unit
) {
    val dateText = remember(session.timestamp) {
        SimpleDateFormat("MMM dd, yyyy", Locale.getDefault()).format(Date(session.timestamp))
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = session.title,
                        fontWeight = FontWeight.Bold,
                        fontSize = 16.sp,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "$dateText • ${session.language} (${session.cefrLevel})",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                    )
                }

                IconButton(onClick = onDelete) {
                    Icon(
                        Icons.Default.Delete,
                        contentDescription = "Delete Session",
                        tint = LingoErrorRed.copy(alpha = 0.5f)
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))
            Divider(color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.05f))
            Spacer(modifier = Modifier.height(12.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "Fluency Score: ",
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
                    )
                    Text(
                        text = "${session.fluencyScore}%",
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp,
                        color = if (session.fluencyScore >= 75) LingoSuccessGreen else LingoGold
                    )
                }

                Button(
                    onClick = onViewReport,
                    colors = ButtonDefaults.buttonColors(containerColor = LingoPrimary),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.height(32.dp)
                ) {
                    Text("View Report", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

// ==========================================
// 4. GOALS SCREEN
// ==========================================
@Composable
fun GoalsScreen(
    goal: UserGoal?,
    viewModel: TutorViewModel,
    speechHelper: TutorSpeechHelper
) {
    val context = LocalContext.current
    val targetLanguage = remember { mutableStateOf(goal?.targetLanguage ?: "Spanish") }
    val cefrLevel = remember { mutableStateOf(goal?.cefrLevel ?: "A2") }
    val focusArea = remember { mutableStateOf(goal?.focusArea ?: "General Fluency") }
    val dailyMinutes = remember { mutableStateOf(goal?.dailyGoalMinutes ?: 15) }
    val currentApiKey by viewModel.apiKey.collectAsStateWithLifecycle()
    val apiKeyText = remember { mutableStateOf(currentApiKey) }

    val currentModel by viewModel.selectedModel.collectAsStateWithLifecycle()
    val modelText = remember { mutableStateOf(currentModel) }

    LaunchedEffect(currentApiKey) {
        apiKeyText.value = currentApiKey
    }

    LaunchedEffect(currentModel) {
        modelText.value = currentModel
    }

    val isTesting by viewModel.isTestingConnection.collectAsStateWithLifecycle()
    val testResult by viewModel.testConnectionResult.collectAsStateWithLifecycle()

    // Sync state when goal load changes
    LaunchedEffect(goal) {
        if (goal != null) {
            targetLanguage.value = goal.targetLanguage
            cefrLevel.value = goal.cefrLevel
            focusArea.value = goal.focusArea
            dailyMinutes.value = goal.dailyGoalMinutes
        }
    }

    val languages = listOf("Spanish", "French", "German", "Italian", "Japanese", "Chinese", "Korean", "English")
    val cefrLevels = listOf("A1", "A2", "B1", "B2", "C1", "C2")
    
    // Detailed list of speech focus areas with descriptions and icons
    val focusAreas = listOf(
        Triple("General Fluency", "Płynność i Konwersacja", "Naturalny przepływ rozmowy, budowanie pewności siebie i swobodnej ekspresji."),
        Triple("Professional Speech", "Biznes i Praca", "Słownictwo zawodowe, spotkania biznesowe, negocjacje i terminologia branżowa."),
        Triple("Travel Dialogue", "Podróże i Codzienne Sytuacje", "Komunikacja w hotelu, restauracji, na lotnisku, zakupy i zapytania o drogę."),
        Triple("Grammar Practice", "Poprawność i Gramatyka", "Struktura zdań, właściwy dobór czasów oraz korygowanie nawykowych błędów."),
        Triple("Pronunciation Focus", "Wymowa i Akcent", "Poprawa fonetyki, intonacji, czystości dźwięków i redukcji akcentu."),
        Triple("Slang & Idioms", "Słownictwo i Slang", "Zwroty potoczne, idiomy oraz naturalne wyrażenia używane przez native speakerów.")
    )
    val minuteGoals = listOf(10, 15, 30, 45)

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Text(
                text = "Learning Goals & Preferences",
                fontSize = 22.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onBackground
            )
            Text(
                text = "Customize Lingo's speech parameters and difficulty levels",
                fontSize = 13.sp,
                color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.6f)
            )
        }

        // Language Select
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text("Target Language", fontWeight = FontWeight.Bold, fontSize = 15.sp)
                    Spacer(modifier = Modifier.height(10.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        languages.forEach { lang ->
                            FilterChip(
                                selected = targetLanguage.value == lang,
                                onClick = { targetLanguage.value = lang },
                                label = { Text(lang) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = LingoPrimary,
                                    selectedLabelColor = Color.White
                                )
                            )
                        }
                    }
                }
            }
        }

        // CEFR Select
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text("CEFR Speaking Level (Poziom zaawansowania)", fontWeight = FontWeight.Bold, fontSize = 16.sp)
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        "Wybierz swój poziom CEFR. Dobór słownictwa, gramatyki oraz prędkość mówienia Lingo dostosują się automatycznie do wybranego poziomu.",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                        lineHeight = 16.sp
                    )
                    Spacer(modifier = Modifier.height(14.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        cefrLevels.forEach { lvl ->
                            val cefrLabel = when (lvl) {
                                "A1" -> "A1 (Początkujący)"
                                "A2" -> "A2 (Podstawowy)"
                                "B1" -> "B1 (Średniozaawansowany)"
                                "B2" -> "B2 (Ponadpodstawowy)"
                                "C1" -> "C1 (Zaawansowany)"
                                "C2" -> "C2 (Biegły / Fluent)"
                                else -> lvl
                            }
                            FilterChip(
                                selected = cefrLevel.value == lvl,
                                onClick = { cefrLevel.value = lvl },
                                label = { Text(cefrLabel, fontSize = 11.sp, fontWeight = FontWeight.Medium) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = LingoPrimary,
                                    selectedLabelColor = Color.White
                                )
                            )
                        }
                    }
                }
            }
        }

        // Focus Area Select
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        text = "Speech Focus Area (Obszar koncentracji)",
                        fontWeight = FontWeight.Bold,
                        fontSize = 16.sp,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Wskaż aspekt języka, na który Lingo powinien położyć największy nacisk, udzielając wskazówek i analizując Twój głos.",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                        lineHeight = 16.sp
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        focusAreas.forEach { area ->
                            val isSelected = focusArea.value == area.first
                            val icon = when (area.first) {
                                "General Fluency" -> Icons.Default.Chat
                                "Professional Speech" -> Icons.Default.Work
                                "Travel Dialogue" -> Icons.Default.Flight
                                "Grammar Practice" -> Icons.Default.Class
                                "Pronunciation Focus" -> Icons.Default.Mic
                                "Slang & Idioms" -> Icons.Default.Lightbulb
                                else -> Icons.Default.Chat
                            }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(
                                        if (isSelected) LingoPrimary.copy(alpha = 0.08f)
                                        else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.2f)
                                    )
                                    .border(
                                        width = 1.5.dp,
                                        color = if (isSelected) LingoPrimary else Color.Transparent,
                                        shape = RoundedCornerShape(12.dp)
                                    )
                                    .clickable { focusArea.value = area.first }
                                    .padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(36.dp)
                                        .clip(CircleShape)
                                        .background(
                                            if (isSelected) LingoPrimary.copy(alpha = 0.2f)
                                            else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.05f)
                                        ),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = icon,
                                        contentDescription = null,
                                        tint = if (isSelected) LingoPrimary else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                                
                                Spacer(modifier = Modifier.width(12.dp))
                                
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = area.second,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 14.sp,
                                        color = if (isSelected) LingoPrimary else MaterialTheme.colorScheme.onSurface
                                    )
                                    Spacer(modifier = Modifier.height(2.dp))
                                    Text(
                                        text = area.third,
                                        fontSize = 11.sp,
                                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                                        lineHeight = 15.sp
                                    )
                                }
                                
                                Spacer(modifier = Modifier.width(8.dp))
                                
                                RadioButton(
                                    selected = isSelected,
                                    onClick = { focusArea.value = area.first },
                                    colors = RadioButtonDefaults.colors(
                                        selectedColor = LingoPrimary,
                                        unselectedColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.3f)
                                    )
                                )
                            }
                        }
                    }
                }
            }
        }

        // Daily Minutes Goal Select
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text("Daily Speaking Goal", fontWeight = FontWeight.Bold, fontSize = 15.sp)
                    Spacer(modifier = Modifier.height(10.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        minuteGoals.forEach { mins ->
                            FilterChip(
                                selected = dailyMinutes.value == mins,
                                onClick = { dailyMinutes.value = mins },
                                label = { Text("$mins Mins") },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = LingoPrimary,
                                    selectedLabelColor = Color.White
                                )
                            )
                        }
                    }
                }
            }
        }

        // Voice Selection Section
        item {
            val selectedVoicePref by viewModel.selectedVoice.collectAsStateWithLifecycle()
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Głos Lektora (Voice Profile)",
                            fontWeight = FontWeight.Bold,
                            fontSize = 16.sp,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Icon(
                            imageVector = Icons.Default.RecordVoiceOver,
                            contentDescription = null,
                            tint = LingoPrimary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Wybierz charakter głosu Twojego nauczyciela AI. Dopasuj brzmienie do swoich preferencji nauki.",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                        lineHeight = 16.sp
                    )
                    Spacer(modifier = Modifier.height(16.dp))

                    val voicesList = listOf(
                        Triple("Kore", "Firm / Stabilny", "Wyrazista, uporządkowana dykcja bez przeciągania samogłosek. Doskonała do nauki gramatyki i osłuchania się z poprawną formą."),
                        Triple("Zephyr", "Bright / Jasny", "Energiczne, jasne i niezwykle naturalne brzmienie. Pomaga w wychwytywaniu akcentów i intonacji pytających."),
                        Triple("Despina", "Smooth / Gładki", "Płynny, ciepły i spokojny głos średniotonowy. Bardzo miły dla ucha przy dłuższych sesjach nauki.")
                    )

                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        voicesList.forEach { (name, label, desc) ->
                            val isSelected = selectedVoicePref == name
                            val icon = when (name) {
                                "Kore" -> Icons.Default.Shield
                                "Zephyr" -> Icons.Default.WbSunny
                                "Despina" -> Icons.Default.Favorite
                                else -> Icons.Default.Face
                            }

                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(
                                        if (isSelected) LingoPrimary.copy(alpha = 0.08f)
                                        else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.2f)
                                    )
                                    .border(
                                        width = 1.5.dp,
                                        color = if (isSelected) LingoPrimary else Color.Transparent,
                                        shape = RoundedCornerShape(12.dp)
                                    )
                                    .clickable { viewModel.saveVoice(name) }
                                    .padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(36.dp)
                                        .clip(CircleShape)
                                        .background(
                                            if (isSelected) LingoPrimary.copy(alpha = 0.2f)
                                            else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.05f)
                                        ),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = icon,
                                        contentDescription = null,
                                        tint = if (isSelected) LingoPrimary else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                                        modifier = Modifier.size(18.dp)
                                    )
                                }

                                Spacer(modifier = Modifier.width(12.dp))

                                Column(modifier = Modifier.weight(1f)) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Text(
                                            text = name,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 14.sp,
                                            color = if (isSelected) LingoPrimary else MaterialTheme.colorScheme.onSurface
                                        )
                                        Text(
                                            text = "• $label",
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Medium,
                                            color = if (isSelected) LingoPrimary.copy(alpha = 0.8f) else MaterialTheme.colorScheme.secondary
                                        )
                                        if (name == "Kore") {
                                            Box(
                                                modifier = Modifier
                                                    .background(LingoSecondary.copy(alpha = 0.15f), RoundedCornerShape(4.dp))
                                                    .padding(horizontal = 6.dp, vertical = 2.dp)
                                            ) {
                                                Text(
                                                    text = "Główny",
                                                    fontSize = 10.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = LingoSecondary
                                                )
                                            }
                                        }
                                    }
                                    Spacer(modifier = Modifier.height(2.dp))
                                    Text(
                                        text = desc,
                                        fontSize = 11.sp,
                                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f),
                                        lineHeight = 15.sp
                                    )
                                }

                                Spacer(modifier = Modifier.width(8.dp))

                                // Play preview button
                                IconButton(
                                    onClick = {
                                        speechHelper.stop()
                                        val oldVoice = speechHelper.selectedVoice
                                        speechHelper.selectedVoice = name
                                        val sampleText = when (targetLanguage.value.lowercase()) {
                                            "spanish" -> "Hola, me alegro de verte. Practiquemos el español juntos."
                                            "french" -> "Bonjour, ravi de te rencontrer. Pratiquons le français ensemble."
                                            "german" -> "Hallo, schön dich zu treffen. Lass uns zusammen Deutsch üben."
                                            "italian" -> "Ciao, che bello conoscerti. Pratichiamo l'italiano insieme."
                                            "japanese" -> "こんにちは、お会いできて嬉しいです。一緒に日本語を練習しましょう。"
                                            "chinese" -> "你好，很高兴认识你。我们一起来练习中文吧。"
                                            "korean" -> "안녕하세요, 만나서 반가워요. 우리 같이 한국어를 연습해요."
                                            "english" -> "Hello, nice to meet you. Let's practice English together."
                                            else -> "Hello, glad to see you. Let's practice language today."
                                        }
                                        speechHelper.speak(sampleText, targetLanguage.value, "B2")
                                        speechHelper.selectedVoice = oldVoice
                                    },
                                    modifier = Modifier
                                        .size(36.dp)
                                        .background(MaterialTheme.colorScheme.primaryContainer, CircleShape)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.PlayArrow,
                                        contentDescription = "Słuchaj próbki",
                                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // AI Model Configuration Section
        item {
            val models = listOf(
                "gemini-2.5-flash",
                "gemini-2.0-flash",
                "gemini-1.5-flash",
                "gemini-1.5-pro",
                "gemini-3.5-flash",
                "gemini-3.1-flash-lite-preview",
                "gemini-3.1-pro-preview"
            )
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Wybór Modelu AI",
                            fontWeight = FontWeight.Bold,
                            fontSize = 15.sp,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Icon(
                            imageVector = Icons.Default.Memory,
                            contentDescription = null,
                            tint = LingoPrimary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "Wybierz preferowany model językowy Gemini lub wpisz własną nazwę modelu.",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                        lineHeight = 16.sp
                    )
                    Spacer(modifier = Modifier.height(10.dp))

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.padding(bottom = 12.dp)
                    ) {
                        models.forEach { mdl ->
                            FilterChip(
                                selected = modelText.value == mdl,
                                onClick = { 
                                    modelText.value = mdl 
                                    viewModel.saveModel(mdl)
                                },
                                label = { Text(mdl) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = LingoPrimary,
                                    selectedLabelColor = Color.White
                                )
                            )
                        }
                    }

                    OutlinedTextField(
                        value = modelText.value,
                        onValueChange = { 
                            modelText.value = it 
                            viewModel.saveModel(it)
                        },
                        label = { Text("Wybrany lub własny model") },
                        placeholder = { Text("np. gemini-2.0-flash") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("custom_model_input"),
                        shape = RoundedCornerShape(12.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = LingoPrimary,
                            focusedLabelColor = LingoPrimary,
                            unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant
                        )
                    )
                }
            }
        }

        // API Key Configuration Section
        item {
            val uriHandler = LocalUriHandler.current
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Konfiguracja Klucza API",
                            fontWeight = FontWeight.Bold,
                            fontSize = 15.sp,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Icon(
                            imageVector = Icons.Default.Key,
                            contentDescription = null,
                            tint = LingoPrimary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "Wprowadź swój klucz API Gemini, aby połączyć się z inteligentnym lektorem. Klucz jest przechowywany wyłącznie na Twoim urządzeniu.",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                        lineHeight = 16.sp
                    )
                    Spacer(modifier = Modifier.height(10.dp))

                    // API Key active source message
                    val sysKey = com.example.BuildConfig.GEMINI_API_KEY
                    val hasSysKey = sysKey.isNotEmpty() && sysKey != "MY_GEMINI_API_KEY"
                    val activeKeyInfo = if (apiKeyText.value.trim().isNotEmpty()) {
                        "Używasz klucza użytkownika (wprowadzonego ręcznie)"
                    } else if (hasSysKey) {
                        "Używasz klucza systemowego (AI Studio Secrets)"
                    } else {
                        "⚠️ Brak aktywnego klucza API (wprowadź go poniżej)"
                    }

                    Text(
                        text = activeKeyInfo,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = if (apiKeyText.value.trim().isEmpty() && !hasSysKey) MaterialTheme.colorScheme.error else LingoPrimary,
                        modifier = Modifier.padding(bottom = 8.dp)
                    )

                    OutlinedTextField(
                        value = apiKeyText.value,
                        onValueChange = { 
                            apiKeyText.value = it 
                            viewModel.saveApiKey(it)
                            viewModel.clearTestConnectionResult()
                        },
                        label = { Text("Klucz API Gemini") },
                        placeholder = { Text("AIzaSy...") },
                        singleLine = true,
                        visualTransformation = if (apiKeyText.value.isNotEmpty()) PasswordVisualTransformation() else VisualTransformation.None,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("api_key_input"),
                        shape = RoundedCornerShape(12.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = LingoPrimary,
                            focusedLabelColor = LingoPrimary,
                            unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant
                        )
                    )

                    Spacer(modifier = Modifier.height(12.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        // Get Key Button
                        Button(
                            onClick = { uriHandler.openUri("https://aistudio.google.com/app/apikey") },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.secondaryContainer,
                                contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                            ),
                            modifier = Modifier.weight(1.5f),
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(vertical = 12.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.OpenInNew,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Wygeneruj klucz",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }

                        // Test Connection Button
                        Button(
                            onClick = { viewModel.testConnection(apiKeyText.value) },
                            enabled = !isTesting,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (isTesting) MaterialTheme.colorScheme.surfaceVariant else MaterialTheme.colorScheme.primaryContainer,
                                contentColor = if (isTesting) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onPrimaryContainer
                            ),
                            modifier = Modifier.weight(1.8f),
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(vertical = 12.dp)
                        ) {
                            if (isTesting) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(16.dp),
                                    strokeWidth = 2.dp,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Default.NetworkCheck,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = if (isTesting) "Łączenie..." else "Testuj połączenie",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }

                    // Test Results Display
                    if (testResult != null) {
                        Spacer(modifier = Modifier.height(12.dp))
                        val isSuccess = testResult!!.startsWith("SUCCESS:")
                        val displayMsg = testResult!!.substringAfter("SUCCESS:").substringAfter("ERROR:")

                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            colors = CardDefaults.cardColors(
                                containerColor = if (isSuccess) Color(0xFFE8F5E9) else Color(0xFFFFEBEE)
                            ),
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(
                                1.dp,
                                if (isSuccess) Color(0xFF81C784) else Color(0xFFE57373)
                            )
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = if (isSuccess) Icons.Default.CheckCircle else Icons.Default.Error,
                                    contentDescription = null,
                                    tint = if (isSuccess) Color(0xFF2E7D32) else Color(0xFFC62828),
                                    modifier = Modifier.size(20.dp)
                                )
                                Text(
                                    text = displayMsg,
                                    fontSize = 12.sp,
                                    color = if (isSuccess) Color(0xFF2E7D32) else Color(0xFFC62828),
                                    fontWeight = FontWeight.Medium,
                                    lineHeight = 16.sp,
                                    modifier = Modifier.weight(1f)
                                )
                                IconButton(
                                    onClick = { viewModel.clearTestConnectionResult() },
                                    modifier = Modifier.size(20.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Close,
                                        contentDescription = "Clear",
                                        tint = if (isSuccess) Color(0xFF2E7D32) else Color(0xFFC62828),
                                        modifier = Modifier.size(14.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Save preferences
        item {
            Button(
                onClick = {
                    viewModel.updateGoal(
                        targetLanguage = targetLanguage.value,
                        cefrLevel = cefrLevel.value,
                        focusArea = focusArea.value,
                        dailyMinutes = dailyMinutes.value
                    )
                    viewModel.saveModel(modelText.value)
                    viewModel.saveApiKey(apiKeyText.value)
                    Toast.makeText(context, "Zapisano preferencje, model oraz klucz API!", Toast.LENGTH_SHORT).show()
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("goals_save_btn"),
                colors = ButtonDefaults.buttonColors(containerColor = LingoPrimary),
                shape = RoundedCornerShape(16.dp)
            ) {
                Text("Save Preferences, Model & API Key", fontWeight = FontWeight.Bold, fontSize = 15.sp)
            }
        }

        // App Version, Metadata, and Changelog Section
        item {
            Spacer(modifier = Modifier.height(12.dp))
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f)),
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = "Lingo AI Tutor",
                                fontWeight = FontWeight.Bold,
                                fontSize = 16.sp,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "Wersja aplikacji: v2.4.2 (Malaga Update)",
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                            )
                        }
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(LingoPrimary.copy(alpha = 0.1f))
                                .padding(horizontal = 8.dp, vertical = 4.dp)
                        ) {
                            Text(
                                text = "STABLE BUILD",
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                color = LingoPrimary
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))
                    Divider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                    Spacer(modifier = Modifier.height(14.dp))

                    Text(
                        text = "Co nowego w tej wersji:",
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(modifier = Modifier.height(8.dp))

                    val changelog = listOf(
                        "🇪🇸 **Przewodnik i Hub po Maladze**: Kompleksowy moduł geograficzno-językowy dedykowany stolicy Costa del Sol z interaktywnymi faktami historycznymi, pogodowymi (zjawisko terral), ekonomicznymi i kulturowymi.",
                        "☕ **Slang i Zamawianie Kawy**: Słownik 9 unikalnych lokalnych słówek i zwrotów z Malagi z możliwością natychmiastowego pobrania do bazy słownictwa SRS.",
                        "⚡ **Nowe Scenariusze**: 5 autentycznych symulacji rozmów w Maladze (Alcazaba, plaża Malagueta, park technologiczny PTA, Picasso, zamawianie kawy) oraz 4 scenariusze w Barcelonie i Madrycie.",
                        "🧠 **Optymalizacje AI i UX**: Udoskonalony wybór modeli Gemini, ulepszony dynamiczny panel stresu z opisami po polsku i ulepszony interfejs wyboru celów językowych."
                    )

                    changelog.forEach { item ->
                        Row(
                            modifier = Modifier.padding(vertical = 4.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text("•", fontWeight = FontWeight.Bold, color = LingoPrimary, fontSize = 14.sp)
                            
                            val cleanedText = item.replace("**", "")
                            Text(
                                text = cleanedText,
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f),
                                lineHeight = 15.sp
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FlowRow(
    horizontalArrangement: Arrangement.Horizontal = Arrangement.Start,
    verticalArrangement: Arrangement.Vertical = Arrangement.Top,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    androidx.compose.foundation.layout.FlowRow(
        modifier = modifier,
        horizontalArrangement = horizontalArrangement,
        verticalArrangement = verticalArrangement,
        content = { content() }
    )
}

@Composable
fun ConnectionStatusBanner(status: com.example.data.api.ConnectionStatus) {
    if (status == com.example.data.api.ConnectionStatus.CONNECTED) return

    val (bg, text, icon) = when (status) {
        com.example.data.api.ConnectionStatus.RECONNECTING -> Triple(
            Color(0xFFFFF3CD),
            "Przywracanie połączenia... (Zachowano stan sesji)",
            Icons.Default.Refresh
        )
        com.example.data.api.ConnectionStatus.DISCONNECTED -> Triple(
            Color(0xFFF8D7DA),
            "Brak połączenia z internetem. Twoje wiadomości zostaną wysłane automatycznie.",
            Icons.Default.CloudOff
        )
        else -> Triple(Color.Transparent, "", Icons.Default.Info)
    }

    val textColor = when (status) {
        com.example.data.api.ConnectionStatus.RECONNECTING -> Color(0xFF856404)
        com.example.data.api.ConnectionStatus.DISCONNECTED -> Color(0xFF721C24)
        else -> Color.Black
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .background(bg)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = textColor,
                modifier = Modifier.size(16.dp)
            )
            Text(
                text = text,
                color = textColor,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center
            )
        }
    }
}

// ==========================================
// 5. DIALOGUE CONVERSATION SCREEN (Voice & Text)
// ==========================================
@Composable
fun ConversationScreen(
    session: Session,
    viewModel: TutorViewModel,
    isAiLoading: Boolean,
    speechHelper: TutorSpeechHelper
) {
    val context = LocalContext.current
    val messageText = remember { mutableStateOf("") }
    val isVoiceMode = remember { mutableStateOf(true) } // Defaults to Voice mode for premium voice-first immersion
    val showOnlyCorrections = remember { mutableStateOf(false) }
    val messages by viewModel.activeSessionMessages.collectAsStateWithLifecycle()
    val connectionStatus by viewModel.connectionStatus.collectAsStateWithLifecycle()
    val kbController = LocalSoftwareKeyboardController.current

    val listState = rememberLazyListState()
    val isLiveCallActive = remember { mutableStateOf(false) }
    val isMuted = remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    var isCallShadowingActive by remember { mutableStateOf(false) }
    var callShadowRecognizedText by remember { mutableStateOf<String?>(null) }
    var callShadowErrorText by remember { mutableStateOf<String?>(null) }

    var activeShadowMessageText by remember { mutableStateOf<String?>(null) }
    var activeShadowMessageTranslation by remember { mutableStateOf<String?>(null) }
    var activeShadowRecognizedText by remember { mutableStateOf<String?>(null) }
    var activeShadowRecognizerErrorText by remember { mutableStateOf<String?>(null) }

    var onSpeechErrorRestart by remember { mutableStateOf<(() -> Unit)?>(null) }

    // 1. Build our custom quiet background SpeechRecognizer first in Compose memory
    val speechRecognizer = remember {
        TutorSpeechRecognizer(
            context = context,
            onResults = { spokenText ->
                if (isCallShadowingActive) {
                    callShadowRecognizedText = spokenText
                    callShadowErrorText = null
                } else if (activeShadowMessageText != null) {
                    activeShadowRecognizedText = spokenText
                    activeShadowRecognizerErrorText = null
                } else {
                    if (!spokenText.isNullOrBlank()) {
                        viewModel.submitUserMessage(spokenText)
                    }
                }
            },
            onErrorCallback = { errorMsg, errorCode ->
                Log.d("TutorSpeechRecognizer", "Error callback: $errorMsg ($errorCode)")
                if (isCallShadowingActive) {
                    callShadowErrorText = errorMsg
                } else if (activeShadowMessageText != null) {
                    activeShadowRecognizerErrorText = errorMsg
                } else {
                    // Continuous mode: If we timeout or find no match, we keep the connection alive by restarting if session is still active!
                    if (isLiveCallActive.value && !isMuted.value && !isAiLoading && !speechHelper.isSpeaking) {
                        scope.launch {
                            delay(600) // Small delay to let speech state settle
                            if (isLiveCallActive.value && !isMuted.value && !isAiLoading && !speechHelper.isSpeaking) {
                                onSpeechErrorRestart?.invoke()
                            }
                        }
                    }
                }
            }
        )
    }

    // 2. Dynamic permission request launcher for microphone recording
    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { isGranted ->
        if (isGranted) {
            val languageCode = when (session.language.lowercase()) {
                "spanish" -> "es-ES"
                "french" -> "fr-FR"
                "german" -> "de-DE"
                "italian" -> "it-IT"
                "japanese" -> "ja-JP"
                "chinese" -> "zh-CN"
                "portuguese" -> "pt-PT"
                "korean" -> "ko-KR"
                "english" -> "en-US"
                else -> Locale.getDefault().language
            }
            speechRecognizer.startListening(languageCode)
        } else {
            Toast.makeText(context, "Uprawnienie do mikrofonu jest wymagane do rozmowy na żywo bez okien wyskakujących.", Toast.LENGTH_LONG).show()
        }
    }

    // Shut down speech recognizer cleanly when leaving ConversationScreen
    DisposableEffect(Unit) {
        onDispose {
            speechRecognizer.shutdown()
        }
    }

    fun startVoiceListening() {
        if (isMuted.value) {
            speechRecognizer.stop()
            return
        }
        speechHelper.stop()

        val languageCode = when (session.language.lowercase()) {
            "spanish" -> "es-ES"
            "french" -> "fr-FR"
            "german" -> "de-DE"
            "italian" -> "it-IT"
            "japanese" -> "ja-JP"
            "chinese" -> "zh-CN"
            "portuguese" -> "pt-PT"
            "korean" -> "ko-KR"
            "english" -> "en-US"
            else -> Locale.getDefault().language
        }

        val hasMicPermission = ContextCompat.checkSelfPermission(
            context,
            android.Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED

        if (hasMicPermission) {
            speechRecognizer.startListening(languageCode)
        } else {
            permissionLauncher.launch(android.Manifest.permission.RECORD_AUDIO)
        }
    }

    // Bind the restart action cleanly
    LaunchedEffect(Unit) {
        onSpeechErrorRestart = {
            startVoiceListening()
        }
    }

    // Hands-free voice-to-voice conversation loop
    LaunchedEffect(isLiveCallActive.value, isAiLoading, isMuted.value) {
        val act = context as? Activity
        if (isLiveCallActive.value && !isMuted.value) {
            speechHelper.onSpeechFinished = {
                act?.runOnUiThread {
                    if (isLiveCallActive.value && !isMuted.value && !isAiLoading && !speechHelper.isSpeaking) {
                        startVoiceListening()
                    }
                }
            }
            // Trigger voice recognition immediately when live call starts
            if (!isAiLoading && !speechHelper.isSpeaking && !speechRecognizer.isListening) {
                startVoiceListening()
            }
        } else {
            speechHelper.onSpeechFinished = null
            speechRecognizer.stop()
        }
    }

    // Smooth scroll to bottom when messages or loading status changes
    LaunchedEffect(messages.size, isAiLoading) {
        if (messages.isNotEmpty()) {
            listState.animateScrollToItem(messages.size)
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        if (isVoiceMode.value && isLiveCallActive.value) {
            LiveCallView(
            session = session,
            viewModel = viewModel,
            isAiLoading = isAiLoading,
            messages = messages,
            speechHelper = speechHelper,
            isMicListening = speechRecognizer.isListening,
            rmsLevel = speechRecognizer.rmsLevel,
            isMuted = isMuted,
            isSpeechAvailable = speechRecognizer.isAvailable,
            onCloseCall = { isLiveCallActive.value = false },
            startVoiceListening = { startVoiceListening() },
            isCallShadowingActive = isCallShadowingActive,
            onCallShadowingActiveChange = { isCallShadowingActive = it },
            callShadowRecognizedText = callShadowRecognizedText,
            onCallShadowRecognizedTextChange = { callShadowRecognizedText = it },
            callShadowErrorText = callShadowErrorText,
            onCallShadowErrorTextChange = { callShadowErrorText = it }
        )
    } else {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
            ConnectionStatusBanner(connectionStatus)
            
            // Header Row
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = {
                    speechHelper.stop()
                    speechRecognizer.stop()
                    viewModel.endActiveSession()
                }) {
                    Icon(Icons.Default.ArrowBack, contentDescription = "Back")
                }
                Spacer(modifier = Modifier.width(8.dp))
                Column {
                    Text(
                        text = session.title,
                        fontWeight = FontWeight.Bold,
                        fontSize = 16.sp,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "${session.language} • Level ${session.cefrLevel}",
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.6f)
                        )
                        
                        // Stress Level Badge
                        val (badgeText, badgeBg, badgeTint) = when (session.stressLevel) {
                            1 -> Triple("Real-life ⚡", LingoSecondary.copy(alpha = 0.15f), LingoSecondary)
                            2 -> Triple("Chaos 🔥", LingoStreakOrange.copy(alpha = 0.15f), LingoStreakOrange)
                            else -> Triple("Spokojny 🍃", LingoSuccessGreen.copy(alpha = 0.15f), LingoSuccessGreen)
                        }
                        
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(badgeBg)
                                .padding(horizontal = 6.dp, vertical = 2.dp)
                        ) {
                            Text(
                                text = badgeText,
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Bold,
                                color = badgeTint
                            )
                        }
                    }
                }
            }

            // Finish button
            Button(
                onClick = {
                    speechHelper.stop()
                    speechRecognizer.stop()
                    viewModel.endActiveSession()
                },
                colors = ButtonDefaults.buttonColors(containerColor = LingoErrorRed),
                shape = RoundedCornerShape(12.dp),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                modifier = Modifier.height(36.dp).testTag("end_session_btn")
            ) {
                Text("End Practice", fontSize = 11.sp, fontWeight = FontWeight.Bold)
            }
        }

        Divider(color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.05f))

        // Toggle Modes: Spoken Voice vs Text Chat
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                .padding(4.dp),
            horizontalArrangement = Arrangement.Center
        ) {
            Button(
                onClick = { isVoiceMode.value = true },
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (isVoiceMode.value) LingoPrimary else Color.Transparent,
                    contentColor = if (isVoiceMode.value) Color.White else MaterialTheme.colorScheme.onSurfaceVariant
                ),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.weight(1f).height(38.dp),
                contentPadding = PaddingValues(0.dp)
            ) {
                Icon(Icons.Default.Mic, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Voice Mode", fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }

            Button(
                onClick = { isVoiceMode.value = false },
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (!isVoiceMode.value) LingoPrimary else Color.Transparent,
                    contentColor = if (!isVoiceMode.value) Color.White else MaterialTheme.colorScheme.onSurfaceVariant
                ),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.weight(1f).height(38.dp),
                contentPadding = PaddingValues(0.dp)
            ) {
                Icon(Icons.Default.List, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Text Mode", fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }
        }

        // Styl/Nastrój Rozmowy Selector
        val currentVibe by viewModel.activeSessionVibe.collectAsStateWithLifecycle()
        val vibesList = listOf(
            Triple("normal", "🍃 Standard", "Przyjazny lingo"),
            Triple("gossip", "💬 Plotkowanie", "Ekscytujące plotki"),
            Triple("deeptalk", "🧠 Głęboka", "Filozofia, sny, cele"),
            Triple("humor", "🎭 Humor", "Żarty i droczenie"),
            Triple("survival", "🎒 Survival", "Sytuacje kryzysowe")
        )

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 6.dp)
        ) {
            Text(
                text = "Nastrój rozmowy (Conversation Vibe):",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.7f),
                modifier = Modifier.padding(bottom = 6.dp)
            )
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                items(vibesList) { item ->
                    val vibeKey = item.first
                    val vibeLabel = item.second
                    val vibeDesc = item.third
                    val isSelected = currentVibe == vibeKey
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .background(
                                if (isSelected) LingoPrimary.copy(alpha = 0.15f)
                                else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                            )
                            .border(
                                width = 1.2.dp,
                                color = if (isSelected) LingoPrimary else Color.Transparent,
                                shape = RoundedCornerShape(12.dp)
                            )
                            .clickable {
                                viewModel.changeSessionVibe(vibeKey)
                            }
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                text = vibeLabel,
                                color = if (isSelected) LingoPrimary else MaterialTheme.colorScheme.onSurface,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = vibeDesc,
                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f),
                                fontSize = 8.sp
                            )
                        }
                    }
                }
            }
        }

        // TRYB KOREKTY (CORRECTION MODE) PANEL
        val sessionMistakes = messages.filter { !it.sender.equals("tutor", ignoreCase = true) && it.isCorrected }
        
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 6.dp),
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(
                containerColor = if (showOnlyCorrections.value) LingoGold.copy(alpha = 0.12f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f)
            ),
            border = BorderStroke(
                width = 1.2.dp,
                color = if (showOnlyCorrections.value) LingoGold else Color.Transparent
            )
        ) {
            Column(modifier = Modifier.padding(12.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(32.dp)
                                .clip(CircleShape)
                                .background(if (showOnlyCorrections.value) LingoGold else LingoPrimary.copy(alpha = 0.15f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = if (showOnlyCorrections.value) Icons.Default.Warning else Icons.Default.CheckCircle,
                                contentDescription = null,
                                tint = if (showOnlyCorrections.value) Color.White else LingoPrimary,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(10.dp))
                        Column {
                            Text(
                                text = "Tryb Korekty (Correction Mode)",
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "Tutor jest niezwykle uważny na błędy • Błędy: ${sessionMistakes.size}",
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                            )
                        }
                    }
                    
                    // Filter switch
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = if (showOnlyCorrections.value) "Tylko błędy" else "Pełny czat",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = if (showOnlyCorrections.value) LingoGold else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                            modifier = Modifier.padding(end = 6.dp)
                        )
                        Switch(
                            checked = showOnlyCorrections.value,
                            onCheckedChange = { showOnlyCorrections.value = it },
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = LingoGold,
                                checkedTrackColor = LingoGold.copy(alpha = 0.4f),
                                uncheckedThumbColor = MaterialTheme.colorScheme.outline,
                                uncheckedTrackColor = MaterialTheme.colorScheme.surfaceVariant
                            ),
                            modifier = Modifier.scale(0.8f).testTag("correction_mode_switch")
                        )
                    }
                }
                
                // Show brief educational help when filtered
                if (showOnlyCorrections.value) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "Filtrowanie aktywne: Wyświetlasz teraz tylko swoje wypowiedzi, które zawierały błędy, wraz z poprawioną wersją i wskazówkami językowymi tutora Lingo.",
                        fontSize = 11.sp,
                        fontStyle = FontStyle.Italic,
                        color = LingoGold,
                        lineHeight = 15.sp
                    )
                }
            }
        }

        // Active Modes Content
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
        ) {
            if (isVoiceMode.value) {
                // PREMIUM VOICE ONLY SCREEN
                val latestTutorMessage = messages.lastOrNull { it.sender == "tutor" }
                val showTutorTranslation = remember { mutableStateOf(false) }

                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(16.dp)
                        .verticalScroll(rememberScrollState()),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    // Prompt/Topic guidance
                    Text(
                        text = "Listen to Lingo and tap the microphone orb or the talk button to speak in ${session.language}.",
                        fontSize = 13.sp,
                        textAlign = TextAlign.Center,
                        color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.6f)
                    )

                    // Live Call Invite Card
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = LingoPrimary.copy(alpha = 0.08f)
                        ),
                        border = BorderStroke(1.dp, LingoPrimary.copy(alpha = 0.25f))
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(10.dp)
                                        .clip(CircleShape)
                                        .background(Color(0xFF4CAF50))
                                )
                                Text(
                                    text = "Tryb Rozmowy Na Żywo (Hands-free)",
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 14.sp,
                                    color = LingoPrimary
                                )
                            }
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = "Rozmawiaj płynnie bez klikania! Słuchaj i odpowiadaj jak podczas prawdziwej rozmowy telefonicznej.",
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.75f),
                                textAlign = TextAlign.Center,
                                lineHeight = 16.sp
                            )
                            Spacer(modifier = Modifier.height(12.dp))
                            Button(
                                onClick = { 
                                    isLiveCallActive.value = true 
                                    startVoiceListening()
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = LingoPrimary),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.height(38.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Phone,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp),
                                    tint = Color.White
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Połącz na żywo", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }

                    // Real-Time Speech Correction Card (Voice feedback)
                    val lastUserMessage = messages.lastOrNull { !it.sender.equals("tutor", ignoreCase = true) }
                    if (lastUserMessage != null) {
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(16.dp),
                            colors = CardDefaults.cardColors(
                                containerColor = if (lastUserMessage.isCorrected) LingoGold.copy(alpha = 0.08f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.2f)
                            ),
                            border = if (lastUserMessage.isCorrected) BorderStroke(1.dp, LingoGold.copy(alpha = 0.3f)) else null
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "Powiedziałeś (You said):",
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = if (lastUserMessage.isCorrected) LingoGold else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    if (lastUserMessage.isCorrected) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Icon(
                                                imageVector = Icons.Default.Warning,
                                                contentDescription = null,
                                                tint = LingoGold,
                                                modifier = Modifier.size(12.dp)
                                            )
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text(
                                                text = "Wykryto błąd!",
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = LingoGold
                                            )
                                        }
                                    } else {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Icon(
                                                imageVector = Icons.Default.CheckCircle,
                                                contentDescription = null,
                                                tint = LingoSuccessGreen,
                                                modifier = Modifier.size(12.dp)
                                            )
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text(
                                                text = "Poprawnie!",
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = LingoSuccessGreen
                                            )
                                        }
                                    }
                                }
                                Spacer(modifier = Modifier.height(4.dp))
                                if (lastUserMessage.isCorrected && lastUserMessage.correctedText != null) {
                                    Text(
                                        text = lastUserMessage.originalText,
                                        fontSize = 13.sp,
                                        textDecoration = TextDecoration.LineThrough,
                                        color = LingoErrorRed.copy(alpha = 0.7f)
                                    )
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(
                                        text = lastUserMessage.correctedText,
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = LingoSuccessGreen
                                    )
                                    if (!lastUserMessage.correctionExplanation.isNullOrBlank()) {
                                        Spacer(modifier = Modifier.height(6.dp))
                                        Text(
                                            text = lastUserMessage.correctionExplanation,
                                            fontSize = 11.sp,
                                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.8f),
                                            lineHeight = 15.sp
                                        )
                                    }
                                } else {
                                    Text(
                                        text = lastUserMessage.originalText,
                                        fontSize = 14.sp,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                            }
                        }
                    }

                    // Big glowing orb
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.padding(vertical = 8.dp)
                    ) {
                        VoiceOrbVisualizer(
                            isAiSpeaking = isAiLoading,
                            modifier = Modifier.clickable { startVoiceListening() }
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        Text(
                            text = if (isAiLoading) "Lingo is processing..." else "Lingo is listening",
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            color = LingoPrimaryLight
                        )
                    }

                    // Transcription area
                    if (latestTutorMessage != null) {
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(16.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
                        ) {
                            Column(modifier = Modifier.padding(16.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text("Lingo says:", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = LingoPrimary)
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        TextButton(
                                            onClick = { showTutorTranslation.value = !showTutorTranslation.value },
                                            contentPadding = PaddingValues(0.dp),
                                            modifier = Modifier.height(24.dp)
                                        ) {
                                            Text(if (showTutorTranslation.value) "Hide translation" else "See translation", fontSize = 11.sp)
                                        }
                                        IconButton(
                                            onClick = { speechHelper.speak(latestTutorMessage.originalText, session.language, session.cefrLevel) },
                                            modifier = Modifier.size(24.dp)
                                        ) {
                                            Icon(Icons.Default.PlayArrow, contentDescription = "Play voice", modifier = Modifier.size(16.dp))
                                        }
                                        IconButton(
                                            onClick = {
                                                activeShadowMessageText = latestTutorMessage.originalText
                                                activeShadowMessageTranslation = latestTutorMessage.translatedText
                                            },
                                            modifier = Modifier.size(24.dp)
                                        ) {
                                            Text("🗣️", fontSize = 12.sp)
                                        }
                                    }
                                }
                                Spacer(modifier = Modifier.height(8.dp))
                                Text(
                                    text = latestTutorMessage.originalText,
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                if (showTutorTranslation.value && latestTutorMessage.translatedText != null) {
                                    Spacer(modifier = Modifier.height(6.dp))
                                    Text(
                                        text = latestTutorMessage.translatedText!!,
                                        fontSize = 13.sp,
                                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                                    )
                                }
                            }
                        }
                    }

                    // Trigger Voice input
                    Button(
                        onClick = { startVoiceListening() },
                        colors = ButtonDefaults.buttonColors(containerColor = LingoPrimary),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("voice_mic_tap"),
                        shape = RoundedCornerShape(16.dp)
                    ) {
                        Icon(Icons.Default.Mic, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("TAP TO TALK", fontWeight = FontWeight.Bold, fontSize = 15.sp)
                    }
                }
            } else {
                // TEXT DIALOGUE FEED SCREEN
                Column(modifier = Modifier.fillMaxSize()) {
                    val filteredMessages = if (showOnlyCorrections.value) {
                        messages.filter { !it.sender.equals("tutor", ignoreCase = true) && it.isCorrected }
                    } else {
                        messages
                    }

                    LazyColumn(
                        state = listState,
                        modifier = Modifier
                            .weight(1f)
                            .padding(horizontal = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                        contentPadding = PaddingValues(vertical = 16.dp)
                    ) {
                        if (showOnlyCorrections.value && filteredMessages.isEmpty()) {
                            item {
                                Card(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 24.dp),
                                    shape = RoundedCornerShape(16.dp),
                                    colors = CardDefaults.cardColors(
                                        containerColor = LingoSuccessGreen.copy(alpha = 0.08f)
                                    ),
                                    border = BorderStroke(1.dp, LingoSuccessGreen.copy(alpha = 0.3f))
                                ) {
                                    Column(
                                        modifier = Modifier.padding(20.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(56.dp)
                                                .clip(CircleShape)
                                                .background(LingoSuccessGreen),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.CheckCircle,
                                                contentDescription = null,
                                                tint = Color.White,
                                                modifier = Modifier.size(32.dp)
                                            )
                                        }
                                        Spacer(modifier = Modifier.height(16.dp))
                                        Text(
                                            text = "Brak błędów! Świetna robota!",
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 16.sp,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        Spacer(modifier = Modifier.height(6.dp))
                                        Text(
                                            text = "Tutor Lingo nie wykrył jeszcze żadnych błędów gramatycznych ani leksykalnych w Twojej wypowiedzi w tej sesji. Rozmawiaj dalej!",
                                            fontSize = 12.sp,
                                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f),
                                            textAlign = TextAlign.Center,
                                            lineHeight = 17.sp
                                        )
                                    }
                                }
                            }
                        } else {
                            items(filteredMessages, key = { it.id }) { msg ->
                                ChatBubble(
                                    message = msg,
                                    language = session.language,
                                    speechHelper = speechHelper,
                                    cefrLevel = session.cefrLevel,
                                    stressLevel = session.stressLevel,
                                    onShadowClick = { text, translation ->
                                        activeShadowMessageText = text
                                        activeShadowMessageTranslation = translation
                                    }
                                )
                            }
                        }

                        if (isAiLoading && !showOnlyCorrections.value) {
                            item {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(8.dp),
                                    contentAlignment = Alignment.CenterStart
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                                            .padding(horizontal = 12.dp, vertical = 8.dp)
                                    ) {
                                        CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp, color = LingoPrimary)
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text("Lingo is typing...", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                }
                            }
                        }
                    }

                    // SUGGESTIONS FOR TEXT MODE
                    val suggestions by viewModel.latestSuggestions.collectAsStateWithLifecycle()
                    if (suggestions.isNotEmpty() && !showOnlyCorrections.value) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 4.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = "💡 Sufler AI (Kliknij, aby wstawić do pola):",
                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold
                            )
                            LazyRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                items(suggestions) { sugg ->
                                    val parts = sugg.split(" [")
                                    val original = parts.getOrNull(0) ?: sugg
                                    val polish = parts.getOrNull(1)?.replace("]", "") ?: ""
                                    
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(14.dp))
                                            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.08f))
                                            .border(
                                                width = 1.dp,
                                                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.2f),
                                                shape = RoundedCornerShape(14.dp)
                                            )
                                            .clickable {
                                                messageText.value = original
                                            }
                                            .padding(horizontal = 12.dp, vertical = 8.dp)
                                    ) {
                                        Column {
                                            Text(
                                                text = original,
                                                color = MaterialTheme.colorScheme.primary,
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.Bold
                                            )
                                            if (polish.isNotEmpty()) {
                                                Text(
                                                    text = polish,
                                                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                                                    fontSize = 9.sp
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Input Row
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedTextField(
                            value = messageText.value,
                            onValueChange = { messageText.value = it },
                            placeholder = { Text("Reply in ${session.language}...") },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("chat_text_input"),
                            shape = RoundedCornerShape(24.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = LingoPrimary,
                                unfocusedBorderColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.3f)
                            ),
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                            keyboardActions = KeyboardActions(onSend = {
                                if (messageText.value.isNotBlank()) {
                                    viewModel.submitUserMessage(messageText.value)
                                    messageText.value = ""
                                    kbController?.hide()
                                }
                            }),
                            singleLine = true
                        )

                        Spacer(modifier = Modifier.width(8.dp))

                        IconButton(
                            onClick = {
                                if (messageText.value.isNotBlank()) {
                                    viewModel.submitUserMessage(messageText.value)
                                    messageText.value = ""
                                    kbController?.hide()
                                }
                            },
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(LingoPrimary)
                                .size(48.dp)
                                .testTag("chat_send_btn")
                        ) {
                            Icon(Icons.Default.Send, contentDescription = "Send", tint = Color.White)
                        }
                    }
                }
            }
        }

        // Inline Shadowing Practice Card Overlay
        if (activeShadowMessageText != null) {
            val sentence = activeShadowMessageText!!
            val translation = activeShadowMessageTranslation ?: ""
            val language = session.language
            
            var aiTip by remember { mutableStateOf<String?>(null) }
            var isGeneratingTip by remember { mutableStateOf(false) }

            // Reset AI tips when sentence changes
            LaunchedEffect(sentence) {
                aiTip = null
            }

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.5f))
                    .clickable(enabled = true, onClick = {
                        activeShadowMessageText = null
                        activeShadowMessageTranslation = null
                        activeShadowRecognizedText = null
                        activeShadowRecognizerErrorText = null
                        speechRecognizer.stop()
                    }),
                contentAlignment = Alignment.BottomCenter
            ) {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(enabled = false, onClick = {}) // prevent click-through
                        .padding(16.dp)
                        .navigationBarsPadding(),
                    shape = RoundedCornerShape(24.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    elevation = CardDefaults.cardElevation(defaultElevation = 16.dp)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        // Title and Close
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "SHADOWING PRACTICE (CIEŃ) 🗣️",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = LingoPrimary,
                                letterSpacing = 1.sp
                            )
                            IconButton(
                                onClick = {
                                    activeShadowMessageText = null
                                    activeShadowMessageTranslation = null
                                    activeShadowRecognizedText = null
                                    activeShadowRecognizerErrorText = null
                                    speechRecognizer.stop()
                                },
                                modifier = Modifier.size(28.dp)
                            ) {
                                Icon(Icons.Default.Close, contentDescription = "Close", modifier = Modifier.size(18.dp))
                            }
                        }

                        // The sentence
                        Text(
                            text = sentence,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                            textAlign = TextAlign.Center,
                            lineHeight = 24.sp
                        )

                        // The translation
                        if (translation.isNotEmpty()) {
                            Text(
                                text = translation,
                                fontSize = 13.sp,
                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                                textAlign = TextAlign.Center
                            )
                        }

                        // Speak and AI tips controls
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Button(
                                onClick = {
                                    speechHelper.speak(sentence, language, session.cefrLevel, customSpeechRate = 0.75f)
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = LingoPrimary),
                                shape = RoundedCornerShape(10.dp),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                modifier = Modifier.height(36.dp)
                            ) {
                                Icon(Icons.Default.VolumeUp, contentDescription = null, modifier = Modifier.size(16.dp), tint = Color.White)
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Odsłuchaj", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            }

                            Button(
                                onClick = {
                                    if (!isGeneratingTip) {
                                        isGeneratingTip = true
                                        aiTip = null
                                        scope.launch {
                                            try {
                                                aiTip = viewModel.getPronunciationTip(sentence, language)
                                            } catch (e: Exception) {
                                                aiTip = "Nie udało się pobrać wskazówek."
                                            } finally {
                                                isGeneratingTip = false
                                            }
                                        }
                                    }
                                },
                                enabled = !isGeneratingTip,
                                colors = ButtonDefaults.buttonColors(containerColor = LingoSecondary),
                                shape = RoundedCornerShape(10.dp),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                modifier = Modifier.height(36.dp)
                            ) {
                                if (isGeneratingTip) {
                                    CircularProgressIndicator(modifier = Modifier.size(14.dp), color = Color.White, strokeWidth = 2.dp)
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Analiza...", fontSize = 12.sp)
                                } else {
                                    Icon(Icons.Default.Lightbulb, contentDescription = null, modifier = Modifier.size(16.dp), tint = Color.White)
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Wskazówki AI", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        }

                        // Display AI tip if available
                        aiTip?.let { tip ->
                            Card(
                                colors = CardDefaults.cardColors(containerColor = LingoPrimary.copy(alpha = 0.05f)),
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, LingoPrimary.copy(alpha = 0.15f)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = tip,
                                    fontSize = 12.sp,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.padding(10.dp),
                                    lineHeight = 16.sp
                                )
                            }
                        }

                        Divider(color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f))

                        // Microphone user trial area
                        val isListeningState = speechRecognizer.isListening
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = if (isListeningState) "Słucham... powiedz to zdanie głośno! 🎙️" else "Naciśnij i mów do mikrofonu",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (isListeningState) LingoPrimary else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f)
                            )

                            // 5-bar RMS Waveform
                            if (isListeningState) {
                                val animScale = animateFloatAsState(
                                    targetValue = (speechRecognizer.rmsLevel + 2f).coerceIn(1f, 15f),
                                    animationSpec = spring(stiffness = Spring.StiffnessLow),
                                    label = "shadow_rms"
                                )
                                Row(
                                    modifier = Modifier.height(20.dp),
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    repeat(5) { i ->
                                        val factor = when (i) {
                                            0, 4 -> 0.4f
                                            1, 3 -> 0.7f
                                            else -> 1.0f
                                        }
                                        Box(
                                            modifier = Modifier
                                                .width(3.dp)
                                                .height((animScale.value * 1.5 * factor).dp.coerceAtLeast(3.dp))
                                                .background(LingoPrimary, RoundedCornerShape(1.5.dp))
                                        )
                                    }
                                }
                            }

                            Button(
                                onClick = {
                                    if (isListeningState) {
                                        speechRecognizer.stop()
                                    } else {
                                        activeShadowRecognizedText = null
                                        activeShadowRecognizerErrorText = null
                                        val languageCode = when (language.lowercase()) {
                                            "spanish" -> "es-ES"
                                            "french" -> "fr-FR"
                                            "german" -> "de-DE"
                                            "italian" -> "it-IT"
                                            "japanese" -> "ja-JP"
                                            "chinese" -> "zh-CN"
                                            "portuguese" -> "pt-PT"
                                            "korean" -> "ko-KR"
                                            "english" -> "en-US"
                                            else -> Locale.getDefault().language
                                        }
                                        speechRecognizer.startListening(languageCode)
                                    }
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = if (isListeningState) Color.Red else LingoPrimary),
                                modifier = Modifier.size(56.dp),
                                shape = CircleShape,
                                contentPadding = PaddingValues(0.dp)
                            ) {
                                Icon(
                                    imageVector = if (isListeningState) Icons.Default.Stop else Icons.Default.Mic,
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(28.dp)
                                )
                            }
                        }

                        // Similarity Results
                        activeShadowRecognizedText?.let { heard ->
                            val cleanedHeard = heard.lowercase().replace(Regex("[^a-zA-Z0-9ąęćłńóśźżäöüßñíóúáé]"), "")
                            val cleanedTarget = sentence.lowercase().replace(Regex("[^a-zA-Z0-9ąęćłńóśźżäöüßñíóúáé]"), "")
                            
                            val heardTokens = cleanedHeard.chunked(1).toSet()
                            val targetTokens = cleanedTarget.chunked(1).toSet()
                            val intersection = heardTokens.intersect(targetTokens).size
                            val union = heardTokens.union(targetTokens).size
                            val score = if (union > 0) ((intersection.toFloat() / union.toFloat()) * 100).toInt() else 0

                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = "Usłyszałem: \"$heard\"",
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    textAlign = TextAlign.Center
                                )

                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(8.dp)
                                            .background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(4.dp))
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxHeight()
                                                .fillMaxWidth(fraction = (score / 100f).coerceIn(0f, 1f))
                                                .background(
                                                    if (score >= 80) Color(0xFF4CAF50)
                                                    else if (score >= 50) Color(0xFFFFC107)
                                                    else Color(0xFFF44336),
                                                    RoundedCornerShape(4.dp)
                                                )
                                        )
                                    }
                                    Text(
                                        text = "$score%",
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 12.sp,
                                        color = if (score >= 80) Color(0xFF4CAF50) else if (score >= 50) Color(0xFFFFC107) else Color(0xFFF44336)
                                    )
                                }

                                val statusMsg = when {
                                    score >= 85 -> "Wspaniały shadowing! Twoja wymowa jest idealna! 🌟"
                                    score >= 65 -> "Świetny wynik! Prawie idealnie, próbuj dalej! 👍"
                                    else -> "Dobra próba! Posłuchaj lektora i spróbuj jeszcze raz! 💪"
                                }
                                Text(
                                    text = statusMsg,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (score >= 65) LingoSuccessGreen else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f),
                                    textAlign = TextAlign.Center
                                )
                            }
                        }

                        // Display errors
                        activeShadowRecognizerErrorText?.let { err ->
                            Text(
                                text = "Błąd mikrofonu: $err. Spróbuj ponownie.",
                                color = MaterialTheme.colorScheme.error,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }
            }
        }
    }
}
}
}

// Glowing Pulsating Orb Composable
@Composable
fun VoiceOrbVisualizer(isAiSpeaking: Boolean, modifier: Modifier = Modifier) {
    val infiniteTransition = rememberInfiniteTransition()
    
    val pulseScale1 by infiniteTransition.animateFloat(
        initialValue = 1f,
        targetValue = if (isAiSpeaking) 1.6f else 1.1f,
        animationSpec = infiniteRepeatable(
            animation = tween(1200, easing = LinearOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        )
    )
    
    val pulseScale2 by infiniteTransition.animateFloat(
        initialValue = 1f,
        targetValue = if (isAiSpeaking) 2.2f else 1.3f,
        animationSpec = infiniteRepeatable(
            animation = tween(1800, easing = LinearOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        )
    )

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier.size(180.dp)
    ) {
        // Outer glow layers
        Box(
            modifier = Modifier
                .size(100.dp)
                .scale(pulseScale2)
                .clip(CircleShape)
                .background(LingoPrimaryLight.copy(alpha = 0.15f))
        )
        Box(
            modifier = Modifier
                .size(120.dp)
                .scale(pulseScale1)
                .clip(CircleShape)
                .background(LingoPrimary.copy(alpha = 0.3f))
        )
        // Main Orb core
        Box(
            modifier = Modifier
                .size(80.dp)
                .clip(CircleShape)
                .background(
                    Brush.radialGradient(
                        colors = listOf(LingoPrimaryLight, LingoPrimary, LingoSecondary)
                    )
                )
        ) {
            Icon(
                imageVector = Icons.Default.Mic,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier
                    .size(36.dp)
                    .align(Alignment.Center)
            )
        }
    }
}

// Dialog feedback chat bubbles with Real-time corrections
@Composable
fun ChatBubble(
    message: ChatMessage,
    language: String,
    speechHelper: TutorSpeechHelper,
    cefrLevel: String = "B1",
    stressLevel: Int = 0,
    onShadowClick: ((String, String?) -> Unit)? = null
) {
    val isTutor = message.sender == "tutor"
    val showTranslation = remember { mutableStateOf(false) }
    val showCorrectionDetails = remember { mutableStateOf(false) }

    // Dynamic styles based on stress level:
    // 0 = Oaza Spokoju (greenish, relaxed)
    // 1 = Presja Czasu (warm orange, warning)
    // 2 = Ekstremalny Chaos & Gwar (red/fire, chaotic)
    val cardBg = when (stressLevel) {
        1 -> if (isTutor) Color(0xFFFFFDF5) else LingoSecondary.copy(alpha = 0.15f)
        2 -> if (isTutor) Color(0xFFFFF8F8) else LingoStreakOrange.copy(alpha = 0.15f)
        else -> if (isTutor) Color(0xFFF9FBF9) else LingoPrimary.copy(alpha = 0.10f)
    }
    
    val cardBorder = when (stressLevel) {
        1 -> BorderStroke(1.dp, Color(0xFFFFD54F).copy(alpha = 0.6f))
        2 -> BorderStroke(1.5.dp, Color(0xFFE53935).copy(alpha = 0.7f))
        else -> BorderStroke(1.dp, Color(0xFF81C784).copy(alpha = 0.25f))
    }

    val stressBadgeText = when (stressLevel) {
        1 -> "⚡ Szybka Reakcja"
        2 -> "🔥 Ekstremalny Chaos"
        else -> "🍃 Oaza Spokoju"
    }
    val stressBadgeColor = when (stressLevel) {
        1 -> Color(0xFFFFB300)
        2 -> Color(0xFFD32F2F)
        else -> Color(0xFF4CAF50)
    }

    // Extract ambient/sound interjections so they look like professional overlays and don't ruin reading flow
    val bracketRegex = Regex("\\[(.*?)\\]")
    val parenRegex = Regex("\\((.*?)\\)")
    val ambientEvents = mutableListOf<String>()
    bracketRegex.findAll(message.originalText).forEach { ambientEvents.add(it.groupValues[1]) }
    parenRegex.findAll(message.originalText).forEach { match ->
        val content = match.groupValues[1]
        if (content.length > 3 && (content.first().isUpperCase() || content.contains("gwar") || content.contains("szum") || content.contains("głos"))) {
            ambientEvents.add(content)
        }
    }
    val cleanDialogue = message.originalText
        .replace(bracketRegex, "")
        .replace(parenRegex, "")
        .replace(Regex("\\s+"), " ")
        .trim()
        .ifEmpty { message.originalText }

    Box(
        modifier = Modifier.fillMaxWidth(),
        contentAlignment = if (isTutor) Alignment.CenterStart else Alignment.CenterEnd
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(0.85f),
            horizontalAlignment = if (isTutor) Alignment.Start else Alignment.End
        ) {
            Card(
                shape = RoundedCornerShape(
                    topStart = 16.dp,
                    topEnd = 16.dp,
                    bottomStart = if (isTutor) 4.dp else 16.dp,
                    bottomEnd = if (isTutor) 16.dp else 4.dp
                ),
                colors = CardDefaults.cardColors(containerColor = cardBg),
                border = cardBorder
            ) {
                Column(modifier = Modifier.padding(12.dp)) {
                    // Bubble header toolbar for translation & play sound
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = if (isTutor) "Lingo Tutor" else "You",
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (isTutor) LingoPrimary else LingoSecondary
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            // Small elegant pill representing the stress environment context
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(stressBadgeColor.copy(alpha = 0.12f))
                                    .padding(horizontal = 4.dp, vertical = 1.dp)
                            ) {
                                Text(
                                    text = stressBadgeText,
                                    color = stressBadgeColor,
                                    fontSize = 7.5.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }

                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (isTutor && message.translatedText != null) {
                                TextButton(
                                    onClick = { showTranslation.value = !showTranslation.value },
                                    contentPadding = PaddingValues(0.dp),
                                    modifier = Modifier.height(24.dp)
                                ) {
                                    Text(if (showTranslation.value) "Hide translation" else "Translate", fontSize = 10.sp, color = LingoPrimary)
                                }
                            }
                            if (isTutor) {
                                IconButton(
                                    onClick = { speechHelper.speak(message.originalText, language, cefrLevel, stressLevel = stressLevel) },
                                    modifier = Modifier.size(24.dp)
                                ) {
                                    Icon(Icons.Default.PlayArrow, contentDescription = "Play voice", modifier = Modifier.size(16.dp))
                                }
                                if (onShadowClick != null) {
                                    IconButton(
                                        onClick = { onShadowClick(cleanDialogue, message.translatedText) },
                                        modifier = Modifier.size(24.dp)
                                    ) {
                                        Text("🗣️", fontSize = 11.sp)
                                    }
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(4.dp))

                    // Ambient / Background Noise simulation block
                    if (isTutor && ambientEvents.isNotEmpty()) {
                        ambientEvents.forEach { event ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 3.dp)
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(Color(0xFFFFEBEE))
                                    .border(1.dp, Color(0xFFFFCDD2), RoundedCornerShape(6.dp))
                                    .padding(horizontal = 8.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Warning,
                                    contentDescription = "Gwar",
                                    tint = Color(0xFFD32F2F),
                                    modifier = Modifier.size(11.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "DŹWIĘK W TLE: ${event.uppercase()}",
                                    color = Color(0xFFC62828),
                                    fontSize = 8.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    letterSpacing = 0.5.sp
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                    }

                    // Text Content with highlights if corrected
                    if (!isTutor && message.isCorrected && message.correctedText != null) {
                        Column {
                            // original sentence with strikeout
                            Text(
                                text = cleanDialogue,
                                fontSize = 14.sp,
                                textDecoration = TextDecoration.LineThrough,
                                color = LingoErrorRed.copy(alpha = 0.8f)
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            // corrected sentence in green
                            Text(
                                text = message.correctedText,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold,
                                color = LingoSuccessGreen
                            )
                        }
                    } else {
                        Text(
                            text = cleanDialogue,
                            fontSize = 15.sp,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }

                    if (showTranslation.value && message.translatedText != null) {
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = message.translatedText,
                            fontSize = 13.sp,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                        )
                    }
                }
            }

            // Real-Time grammar/mistake explanation expander
            if (!isTutor && message.isCorrected && !message.correctionExplanation.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(4.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .clickable { showCorrectionDetails.value = !showCorrectionDetails.value }
                        .padding(horizontal = 4.dp)
                ) {
                    Icon(Icons.Default.Warning, contentDescription = null, tint = LingoGold, modifier = Modifier.size(12.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = if (showCorrectionDetails.value) "Hide Correction details" else "See Correction details",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = LingoGold
                    )
                }

                if (showCorrectionDetails.value) {
                    Card(
                        shape = RoundedCornerShape(12.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, LingoGold.copy(alpha = 0.4f)),
                        modifier = Modifier
                            .fillMaxWidth(0.95f)
                            .padding(top = 4.dp)
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Text("COACH CORRECTION TIP", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = LingoGold)
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(text = message.correctionExplanation, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.8f))
                        }
                    }
                }
            }
        }
    }
}

// ==========================================
// 6. POST-SESSION DETAILED FEEDBACK REPORT
// ==========================================
@Composable
fun EvaluationScreen(
    evaluation: SessionEvaluationResponse,
    viewModel: TutorViewModel,
    sessionTitle: String,
    onClose: (() -> Unit)? = null
) {
    Card(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(16.dp),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 8.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(24.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Session Coaching Report",
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    IconButton(onClick = {
                        if (onClose != null) onClose() else viewModel.dismissFeedback()
                    }) {
                        Icon(Icons.Default.Close, contentDescription = "Close Report")
                    }
                }

                Text(
                    text = "Dialogue: $sessionTitle",
                    fontSize = 14.sp,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                )

                Spacer(modifier = Modifier.height(20.dp))

                // Score dial
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(LingoPrimary.copy(alpha = 0.1f))
                        .padding(16.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(60.dp)
                            .clip(CircleShape)
                            .background(
                                Brush.radialGradient(
                                    colors = listOf(LingoPrimaryLight, LingoPrimary)
                                )
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "${evaluation.fluencyScore}",
                            fontWeight = FontWeight.Bold,
                            color = Color.White,
                            fontSize = 20.sp
                        )
                    }

                    Column {
                        Text("Speaking Fluency Score", fontWeight = FontWeight.Bold, fontSize = 15.sp)
                        Text(
                            text = when {
                                evaluation.fluencyScore >= 85 -> "Outstanding dialogue fluidity!"
                                evaluation.fluencyScore >= 70 -> "Great interaction, keep active"
                                else -> "Building solid speech coordination."
                            },
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(20.dp))

                // Scrollable coaching content
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    CoachingSection(
                        title = "Your Strengths",
                        body = evaluation.strengths,
                        icon = Icons.Default.CheckCircle,
                        iconColor = LingoSuccessGreen
                    )

                    CoachingSection(
                        title = "Areas of Improvement",
                        body = evaluation.improvements,
                        icon = Icons.Default.Warning,
                        iconColor = LingoGold
                    )

                    CoachingSection(
                        title = "Grammar Coach Tips",
                        body = evaluation.grammarTips,
                        icon = Icons.Default.Face,
                        iconColor = LingoSecondaryLight
                    )

                    CoachingSection(
                        title = "Personal study Plan",
                        body = evaluation.studyPlan,
                        icon = Icons.Default.Info,
                        iconColor = LingoPrimary
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            Button(
                onClick = {
                    if (onClose != null) onClose() else viewModel.dismissFeedback()
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("feedback_dismiss_btn"),
                colors = ButtonDefaults.buttonColors(containerColor = LingoPrimary),
                shape = RoundedCornerShape(16.dp)
            ) {
                Text("Back to dashboard", fontWeight = FontWeight.Bold, fontSize = 15.sp)
            }
        }
    }
}

@Composable
fun CoachingSection(
    title: String,
    body: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    color: Color = LingoPrimary,
    iconColor: Color = LingoPrimary
) {
    Row(
        verticalAlignment = Alignment.Top,
        modifier = Modifier.fillMaxWidth()
    ) {
        Icon(icon, contentDescription = null, tint = iconColor, modifier = Modifier.size(20.dp))
        Spacer(modifier = Modifier.width(12.dp))
        Column {
            Text(title, fontWeight = FontWeight.Bold, fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurface)
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = body,
                fontSize = 13.sp,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.8f),
                lineHeight = 18.sp
            )
        }
    }
}

@Composable
fun Greeting(name: String, modifier: Modifier = Modifier) {
    Text(text = "Hello $name!", modifier = modifier)
}

@Composable
fun SiriLikeWaveform(
    isSpeaking: Boolean,
    isListening: Boolean,
    rmsLevel: Float = 0f,
    modifier: Modifier = Modifier
) {
    val transition = rememberInfiniteTransition(label = "wave")
    val phase by transition.animateFloat(
        initialValue = 0f,
        targetValue = (2f * Math.PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(1400, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "phase"
    )

    // Map rmsLevel (normally ranges from -2 to 12+) to a beautiful responsive amplitude
    val liveMicAmplitude = if (isListening) {
        val normalizedRms = (rmsLevel + 2f).coerceAtLeast(0f)
        12f + (normalizedRms * 4f).coerceAtMost(35f)
    } else {
        0f
    }

    val maxAmplitude = if (isSpeaking) 24f else if (isListening) liveMicAmplitude else 5f
    val speedMultiplier = if (isSpeaking) 1.8f else if (isListening) (1.2f + (rmsLevel.coerceAtLeast(0f) / 8f)) else 0.5f

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(55.dp)
    ) {
        val width = size.width
        val height = size.height
        val centerY = height / 2

        // Draw EXACTLY 2 overlapping curves with beautiful high-contrast custom colors
        val waves = listOf(
            Triple(Color(0xFF00D2FF), 1.3f, 0.0f),
            Triple(Color(0xFF3A7BD5), 1.8f, (Math.PI / 2f).toFloat())
        )

        waves.forEach { (color, frequency, phaseShift) ->
            val path = androidx.compose.ui.graphics.Path()
            path.moveTo(0f, centerY)

            for (x in 0..width.toInt() step 4) {
                val normalizedX = x.toFloat() / width
                val envelope = kotlin.math.sin(normalizedX * Math.PI.toFloat())
                val y = centerY + envelope * maxAmplitude * kotlin.math.sin(
                    normalizedX * frequency * 2f * Math.PI.toFloat() * speedMultiplier + phase + phaseShift
                )
                path.lineTo(x.toFloat(), y)
            }

            drawPath(
                path = path,
                color = color.copy(alpha = 0.65f),
                style = androidx.compose.ui.graphics.drawscope.Stroke(
                    width = 2.dp.toPx(), 
                    cap = androidx.compose.ui.graphics.StrokeCap.Round
                )
            )
        }
    }
}

@Composable
fun LiveCallView(
    session: Session,
    viewModel: TutorViewModel,
    isAiLoading: Boolean,
    messages: List<ChatMessage>,
    speechHelper: TutorSpeechHelper,
    isMicListening: Boolean,
    rmsLevel: Float,
    isMuted: MutableState<Boolean>,
    isSpeechAvailable: Boolean,
    onCloseCall: () -> Unit,
    startVoiceListening: () -> Unit,
    isCallShadowingActive: Boolean,
    onCallShadowingActiveChange: (Boolean) -> Unit,
    callShadowRecognizedText: String?,
    onCallShadowRecognizedTextChange: (String?) -> Unit,
    callShadowErrorText: String?,
    onCallShadowErrorTextChange: (String?) -> Unit
) {
    val lastUserMessage = messages.lastOrNull { !it.sender.equals("tutor", ignoreCase = true) }
    val isSpeakerOn = remember { mutableStateOf(true) }
    val manualInputText = remember { mutableStateOf("") }
    val coroutineScope = rememberCoroutineScope()
    val connectionStatus by viewModel.connectionStatus.collectAsStateWithLifecycle()

    val bgColors = when (session.stressLevel) {
        1 -> listOf(Color(0xFF1E1B0E), Color(0xFF2C2411), Color(0xFF3B2F16)) // Warm alert / time pressure
        2 -> listOf(Color(0xFF240C0C), Color(0xFF351212), Color(0xFF451919)) // Chaotic red / warning
        else -> listOf(Color(0xFF0F2027), Color(0xFF203A43), Color(0xFF2C5364)) // Standard beautiful gradient
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(colors = bgColors))
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 16.dp, vertical = 6.dp)
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            // 1. COMPACT HEADER ROW
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.padding(top = 4.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "Tutor Lingo",
                        color = Color.White,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "•",
                        color = Color.White.copy(alpha = 0.5f),
                        fontSize = 14.sp
                    )
                    Text(
                        text = "${session.language} (${session.cefrLevel})",
                        color = Color.White.copy(alpha = 0.8f),
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium
                    )

                    Spacer(modifier = Modifier.width(4.dp))

                    // Status Dot Indicator
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color.White.copy(alpha = 0.12f))
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(6.dp)
                                    .clip(CircleShape)
                                    .background(
                                        if (connectionStatus == com.example.data.api.ConnectionStatus.RECONNECTING) Color(0xFFFF9800)
                                        else if (connectionStatus == com.example.data.api.ConnectionStatus.DISCONNECTED) Color(0xFFF44336)
                                        else if (isAiLoading) Color(0xFFFFC107)
                                        else if (speechHelper.isSpeaking) Color(0xFFE52D27)
                                        else if (isMuted.value) Color.Gray
                                        else if (isMicListening) Color(0xFF4CAF50)
                                        else Color.White.copy(alpha = 0.4f)
                                    )
                            )
                            Text(
                                text = if (connectionStatus == com.example.data.api.ConnectionStatus.RECONNECTING) "Reconnecting..."
                                       else if (connectionStatus == com.example.data.api.ConnectionStatus.DISCONNECTED) "Offline"
                                       else if (isAiLoading) "Myśli..." 
                                       else if (speechHelper.isSpeaking) "Mówi..." 
                                       else if (isMuted.value) "Mute"
                                       else if (isMicListening) "Słucha"
                                       else "Czeka",
                                color = Color.White,
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }

                // 1.5 VIBE SELECTOR
                Spacer(modifier = Modifier.height(6.dp))
                val currentVibe by viewModel.activeSessionVibe.collectAsStateWithLifecycle()
                val vibesList = listOf(
                    Triple("normal", "🍃 Standard", "Zrównoważony"),
                    Triple("gossip", "💬 Plotki", "Small talk"),
                    Triple("deeptalk", "🧠 Głęboka", "Filozofia"),
                    Triple("humor", "🎭 Żarty", "Banter"),
                    Triple("survival", "🎒 Survival", "Sytuacje")
                )
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    contentPadding = PaddingValues(horizontal = 4.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    items(vibesList) { item ->
                        val vibeKey = item.first
                        val vibeLabel = item.second
                        val vibeDesc = item.third
                        val isSelected = currentVibe == vibeKey
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .background(
                                    if (isSelected) Color(0xFF00D2FF).copy(alpha = 0.22f)
                                    else Color.White.copy(alpha = 0.06f)
                                )
                                .border(
                                    width = 1.dp,
                                    color = if (isSelected) Color(0xFF00D2FF) else Color.White.copy(alpha = 0.12f),
                                    shape = RoundedCornerShape(10.dp)
                                )
                                .clickable {
                                    viewModel.changeSessionVibe(vibeKey)
                                }
                                .padding(horizontal = 8.dp, vertical = 4.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(
                                    text = vibeLabel,
                                    color = if (isSelected) Color(0xFF00D2FF) else Color.White,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = vibeDesc,
                                    color = Color.White.copy(alpha = 0.5f),
                                    fontSize = 7.sp
                                )
                            }
                        }
                    }
                }
            }
            
            if (connectionStatus != com.example.data.api.ConnectionStatus.CONNECTED) {
                Spacer(modifier = Modifier.height(8.dp))
                Card(
                    colors = CardDefaults.cardColors(
                        containerColor = if (connectionStatus == com.example.data.api.ConnectionStatus.RECONNECTING) 
                            Color(0xFFFFB74D).copy(alpha = 0.2f) 
                        else 
                            Color(0xFFE57373).copy(alpha = 0.2f)
                    ),
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            imageVector = if (connectionStatus == com.example.data.api.ConnectionStatus.RECONNECTING) 
                                Icons.Default.Refresh 
                            else 
                                Icons.Default.CloudOff,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (connectionStatus == com.example.data.api.ConnectionStatus.RECONNECTING) 
                                "Przywracanie połączenia... Zachowano stan." 
                            else 
                                "Brak połączenia. Spróbuj mówić ponownie po przywróceniu sieci.",
                            color = Color.White,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            }

            // 2. GLOWING WAVEFORM (Beautiful, compact, highly visible 60.dp height!)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(60.dp),
                contentAlignment = Alignment.Center
            ) {
                SiriLikeWaveform(
                    isSpeaking = speechHelper.isSpeaking,
                    isListening = !isAiLoading && !speechHelper.isSpeaking && !isMuted.value,
                    rmsLevel = rmsLevel
                )
            }

            // ENVIRONMENTAL SIMULATION STATUS CARD
            val envStatusTitle = when (session.stressLevel) {
                1 -> "⚡ POZIOM STRESU: REALISTYCZNA PRESJA CZASU"
                2 -> "🔥 POZIOM STRESU: EKSTREMALNY CHAOS I GWAR"
                else -> "🍃 POZIOM STRESU: OAZA SPOKOJU"
            }
            val envStatusDesc = when (session.stressLevel) {
                1 -> "Szybkie tempo rozmowy! Odpowiedz krótko i bez zbędnej zwłoki."
                2 -> "Głośne otoczenie i zakłócenia! Skup się i mów głośno, pewnie i wyraźnie."
                else -> "Całkowicie bezstresowy tryb. Spokojne tempo, sprzyjające przemyśleniu zdań."
            }
            val envStatusColor = when (session.stressLevel) {
                1 -> Color(0xFFFFB300)
                2 -> Color(0xFFE53935)
                else -> Color(0xFF4CAF50)
            }
            
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp),
                shape = RoundedCornerShape(10.dp),
                colors = CardDefaults.cardColors(containerColor = envStatusColor.copy(alpha = 0.08f)),
                border = BorderStroke(1.dp, envStatusColor.copy(alpha = 0.25f))
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(6.dp)
                            .clip(CircleShape)
                            .background(envStatusColor)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Column {
                        Text(
                            text = envStatusTitle,
                            color = envStatusColor,
                            fontSize = 9.5.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 0.5.sp
                        )
                        Text(
                            text = envStatusDesc,
                            color = Color.White.copy(alpha = 0.75f),
                            fontSize = 8.5.sp,
                            lineHeight = 11.sp
                        )
                    }
                }
            }

            // MIDDLE SCROLLABLE PANEL (SUBTITLES, ACTIVE COACHING & SUFLER)
            val selectedCoachingTab = remember { mutableStateOf(0) }
            val showTranslation = remember { mutableStateOf(true) }

            DisposableEffect(selectedCoachingTab.value) {
                val isShadowing = selectedCoachingTab.value == 2
                onCallShadowingActiveChange(isShadowing)
                onCallShadowRecognizedTextChange(null)
                onCallShadowErrorTextChange(null)
                onDispose {
                    onCallShadowingActiveChange(false)
                }
            }
            val latestTutorMessage = messages.lastOrNull { it.sender.equals("tutor", ignoreCase = true) }

            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // 2.5 REAL-TIME AI SUBTITLES / TRANSCRIPT CARD
                if (latestTutorMessage != null) {
                    val bracketRegex = Regex("\\[(.*?)\\]")
                    val parenRegex = Regex("\\((.*?)\\)")
                    val ambientEvents = mutableListOf<String>()
                    bracketRegex.findAll(latestTutorMessage.originalText).forEach { ambientEvents.add(it.groupValues[1]) }
                    parenRegex.findAll(latestTutorMessage.originalText).forEach { match ->
                        val content = match.groupValues[1]
                        if (content.length > 3 && (content.first().isUpperCase() || content.contains("gwar") || content.contains("szum") || content.contains("głos"))) {
                            ambientEvents.add(content)
                        }
                    }
                    val cleanDialogue = latestTutorMessage.originalText
                        .replace(bracketRegex, "")
                        .replace(parenRegex, "")
                        .replace(Regex("\\s+"), " ")
                        .trim()
                        .ifEmpty { latestTutorMessage.originalText }

                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp),
                        colors = CardDefaults.cardColors(containerColor = Color.White.copy(alpha = 0.08f)),
                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.15f))
                    ) {
                        Column(modifier = Modifier.padding(10.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        imageVector = if (speechHelper.isSpeaking) Icons.Default.VolumeUp else Icons.Default.VolumeDown,
                                        contentDescription = null,
                                        tint = Color(0xFF00D2FF),
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = if (speechHelper.isSpeaking) "Napisy: Lektor mówi" else "Ostatnia wypowiedź lektora:",
                                        color = Color.White,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 10.sp
                                    )
                                }
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(
                                        text = if (showTranslation.value) "Ukryj tłum." else "Pokaż tłum.",
                                        color = Color(0xFF00D2FF),
                                        fontSize = 9.sp,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.clickable { showTranslation.value = !showTranslation.value }
                                    )
                                    Icon(
                                        imageVector = Icons.Default.PlayArrow,
                                        contentDescription = "Odsłuchaj",
                                        tint = Color.White,
                                        modifier = Modifier
                                            .size(14.dp)
                                            .clickable {
                                                speechHelper.speak(
                                                    latestTutorMessage.originalText,
                                                    session.language,
                                                    session.cefrLevel,
                                                    stressLevel = session.stressLevel
                                                )
                                            }
                                    )
                                }
                            }

                            // Subtitles Ambient event indicators
                            if (ambientEvents.isNotEmpty()) {
                                Spacer(modifier = Modifier.height(4.dp))
                                ambientEvents.forEach { event ->
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(6.dp))
                                            .background(Color(0xFFD32F2F).copy(alpha = 0.15f))
                                            .border(1.dp, Color(0xFFE53935).copy(alpha = 0.3f), RoundedCornerShape(6.dp))
                                            .padding(horizontal = 8.dp, vertical = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Warning,
                                            contentDescription = "Chaos",
                                            tint = Color(0xFFFF5252),
                                            modifier = Modifier.size(11.dp)
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = "ZAKŁÓCENIE W TLE: ${event.uppercase()}",
                                            color = Color(0xFFFF8A80),
                                            fontSize = 8.5.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                            }

                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = cleanDialogue,
                                color = Color.White,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                                lineHeight = 17.sp
                            )
                            if (showTranslation.value && !latestTutorMessage.translatedText.isNullOrBlank()) {
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = latestTutorMessage.translatedText!!,
                                    color = Color.White.copy(alpha = 0.6f),
                                    fontSize = 11.sp,
                                    fontStyle = FontStyle.Italic,
                                    lineHeight = 15.sp
                                )
                            }
                        }
                    }
                } else {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp),
                        colors = CardDefaults.cardColors(containerColor = Color.White.copy(alpha = 0.05f)),
                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.10f))
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "Połączono. Powiedz coś w języku ${session.language}, aby rozpocząć!",
                                color = Color.White.copy(alpha = 0.5f),
                                fontSize = 11.sp,
                                fontStyle = FontStyle.Italic,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }

                // 3.5 SUFLER AI / ADVANCED INTERACTIVE SUGGESTIONS
                val suggestions by viewModel.latestSuggestions.collectAsStateWithLifecycle()
                if (suggestions.isNotEmpty()) {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "💡 Sufler AI (Podpowiedzi):",
                                color = Color.White.copy(alpha = 0.7f),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(start = 4.dp)
                            )
                            Text(
                                text = "Kliknij, aby odpowiedzieć",
                                color = Color(0xFF00D2FF),
                                fontSize = 10.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            items(suggestions) { sugg ->
                                val parts = sugg.split(" [")
                                val original = parts.getOrNull(0) ?: sugg
                                val polish = parts.getOrNull(1)?.replace("]", "") ?: ""
                                
                                val isQuestion = original.trim().endsWith("?")
                                val isShort = original.split(" ").size <= 3
                                val isEmotional = original.contains("!") || original.contains("¡") || original.contains("oh", ignoreCase = true) || original.contains("wow", ignoreCase = true)
                                
                                val (badgeText, badgeColor) = when {
                                    isQuestion -> Pair("❓ Pytanie", Color(0xFF00D2FF))
                                    isEmotional -> Pair("🔥 Reakcja", Color(0xFFFF9800))
                                    isShort -> Pair("🍃 Szybka", Color(0xFF4CAF50))
                                    else -> Pair("💡 Kreatywna", Color(0xFF9C27B0))
                                }

                                Card(
                                    modifier = Modifier
                                        .widthIn(max = 220.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .border(
                                            width = 1.dp,
                                            color = badgeColor.copy(alpha = 0.3f),
                                            shape = RoundedCornerShape(12.dp)
                                        ),
                                    colors = CardDefaults.cardColors(containerColor = Color.White.copy(alpha = 0.08f))
                                ) {
                                    Column(
                                        modifier = Modifier.padding(10.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .clip(RoundedCornerShape(6.dp))
                                                    .background(badgeColor.copy(alpha = 0.15f))
                                                    .padding(horizontal = 6.dp, vertical = 2.dp)
                                            ) {
                                                Text(
                                                    text = badgeText,
                                                    color = badgeColor,
                                                    fontSize = 8.sp,
                                                    fontWeight = FontWeight.Bold
                                                )
                                            }
                                            
                                            Icon(
                                                imageVector = Icons.Default.VolumeUp,
                                                contentDescription = "Odsłuchaj wymowę",
                                                tint = Color.White.copy(alpha = 0.5f),
                                                modifier = Modifier
                                                    .size(15.dp)
                                                    .clickable {
                                                        speechHelper.speak(original, session.language, session.cefrLevel)
                                                    }
                                            )
                                        }
                                        
                                        Spacer(modifier = Modifier.height(4.dp))
                                        
                                        Column(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clickable {
                                                    viewModel.submitUserMessage(original)
                                                }
                                        ) {
                                            Text(
                                                text = original,
                                                color = Color.White,
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.Bold,
                                                lineHeight = 15.sp
                                            )
                                            if (polish.isNotEmpty()) {
                                                Spacer(modifier = Modifier.height(2.dp))
                                                Text(
                                                    text = polish,
                                                    color = Color.White.copy(alpha = 0.6f),
                                                    fontSize = 9.sp,
                                                    fontStyle = FontStyle.Italic,
                                                    lineHeight = 12.sp
                                                )
                                            }
                                            Spacer(modifier = Modifier.height(4.dp))
                                            Text(
                                                text = "Kliknij, aby wysłać ➔",
                                                color = Color(0xFF00D2FF).copy(alpha = 0.8f),
                                                fontSize = 9.sp,
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // 3. ACTIVE COACHING PANEL WITH TABS (🎙️ WYMOWA vs ✍️ GRAMATYKA)
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = Color.White.copy(alpha = 0.06f)),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.15f))
                ) {
                    Column(modifier = Modifier.padding(10.dp)) {
                        // TABS HEADER Row
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(Color.White.copy(alpha = 0.05f), RoundedCornerShape(10.dp))
                                .padding(3.dp),
                            horizontalArrangement = Arrangement.SpaceEvenly
                        ) {
                            val isTab0 = selectedCoachingTab.value == 0
                            val isTab1 = selectedCoachingTab.value == 1
                            val isTab2 = selectedCoachingTab.value == 2
                            
                            // TAB 0: PRONUNCIATION
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(if (isTab0) Color.White.copy(alpha = 0.12f) else Color.Transparent)
                                    .clickable { selectedCoachingTab.value = 0 }
                                    .padding(vertical = 5.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        imageVector = Icons.Default.Mic, 
                                        contentDescription = null, 
                                        tint = if (isTab0) Color(0xFF00D2FF) else Color.White.copy(alpha = 0.6f), 
                                        modifier = Modifier.size(13.dp)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(
                                        text = "🎙️ Wymowa", 
                                        color = if (isTab0) Color.White else Color.White.copy(alpha = 0.6f), 
                                        fontSize = 10.sp, 
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }

                            // TAB 1: GRAMMAR & STYLE
                            val hasCorrection = lastUserMessage != null && lastUserMessage.isCorrected
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(if (isTab1) Color.White.copy(alpha = 0.12f) else Color.Transparent)
                                    .clickable { selectedCoachingTab.value = 1 }
                                    .padding(vertical = 5.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        imageVector = Icons.Default.CheckCircle, 
                                        contentDescription = null, 
                                        tint = if (isTab1) Color(0xFF4CAF50) else Color.White.copy(alpha = 0.6f), 
                                        modifier = Modifier.size(13.dp)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(
                                        text = "✍️ Korekta", 
                                        color = if (isTab1) Color.White else Color.White.copy(alpha = 0.6f), 
                                        fontSize = 10.sp, 
                                        fontWeight = FontWeight.Bold
                                    )
                                    if (hasCorrection) {
                                        Spacer(modifier = Modifier.width(3.dp))
                                        Box(
                                            modifier = Modifier
                                                .size(5.dp)
                                                .clip(CircleShape)
                                                .background(Color(0xFFE52D27))
                                        )
                                    }
                                }
                            }

                            // TAB 2: SHADOWING
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(if (isTab2) Color.White.copy(alpha = 0.12f) else Color.Transparent)
                                    .clickable { selectedCoachingTab.value = 2 }
                                    .padding(vertical = 5.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        imageVector = Icons.Default.VolumeUp, 
                                        contentDescription = null, 
                                        tint = if (isTab2) Color(0xFFFF9800) else Color.White.copy(alpha = 0.6f), 
                                        modifier = Modifier.size(13.dp)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(
                                        text = "🗣️ Shadowing", 
                                        color = if (isTab2) Color.White else Color.White.copy(alpha = 0.6f), 
                                        fontSize = 10.sp, 
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(14.dp))

                        // TAB CONTENT RENDER
                        if (selectedCoachingTab.value == 0) {
                            // TAB 0 CONTENT: PRONUNCIATION ANALYSIS
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        imageVector = Icons.Default.Info,
                                        contentDescription = null,
                                        tint = Color(0xFF00D2FF),
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = "Ocena fonetyczna wypowiedzi",
                                        color = Color.White.copy(alpha = 0.7f),
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                                
                                if (lastUserMessage != null && lastUserMessage.pronunciationScore > 0) {
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(
                                                if (lastUserMessage.pronunciationScore >= 80) Color(0xFF4CAF50).copy(alpha = 0.2f)
                                                else Color(0xFFFFC107).copy(alpha = 0.2f)
                                            )
                                            .padding(horizontal = 8.dp, vertical = 4.dp)
                                    ) {
                                        Text(
                                            text = "${lastUserMessage.pronunciationScore}% poprawności",
                                            color = if (lastUserMessage.pronunciationScore >= 80) Color(0xFF81C784) else Color(0xFFFFD54F),
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                            }

                            Spacer(modifier = Modifier.height(10.dp))

                            if (lastUserMessage != null) {
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Text(
                                        text = "\"${lastUserMessage.originalText}\"",
                                        color = Color.White.copy(alpha = 0.9f),
                                        fontStyle = FontStyle.Italic,
                                        fontSize = 13.sp,
                                        lineHeight = 16.sp
                                    )

                                    if (!lastUserMessage.phoneticGuide.isNullOrBlank()) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Text(
                                                text = "Zapis fonetyczny:",
                                                color = Color.White.copy(alpha = 0.5f),
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.SemiBold
                                            )
                                            Text(
                                                text = lastUserMessage.phoneticGuide!!,
                                                color = Color(0xFF00D2FF),
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.Bold,
                                                fontFamily = FontFamily.Monospace
                                            )
                                        }
                                    }

                                    if (!lastUserMessage.pronunciationFeedback.isNullOrBlank()) {
                                        Text(
                                            text = lastUserMessage.pronunciationFeedback!!,
                                            color = Color.White.copy(alpha = 0.8f),
                                            fontSize = 12.sp,
                                            lineHeight = 17.sp
                                        )
                                    } else {
                                        Text(
                                            text = "Świetna próba! Kontynuuj mówienie w języku obcym. Lektor na bieżąco analizuje akcent, intonację i budowę zgłosek.",
                                            color = Color.White.copy(alpha = 0.6f),
                                            fontSize = 12.sp,
                                            lineHeight = 17.sp
                                        )
                                    }
                                }
                            } else {
                                Text(
                                    text = "Powiedz coś w języku ${session.language}. Twój lektor przeanalizuje akcent, ułożenie języka/ust oraz przedstawi uproszczoną transkrypcję fonetyczną.",
                                    color = Color.White.copy(alpha = 0.6f),
                                    fontSize = 12.sp,
                                    lineHeight = 17.sp
                                )
                            }

                            Spacer(modifier = Modifier.height(14.dp))

                            // INTERACTIVE MICROPHONE (Directly inside Tab 0 - always visible!)
                            val pulseTransition = rememberInfiniteTransition(label = "mic_pulse")
                            val micScale by pulseTransition.animateFloat(
                                initialValue = 1f,
                                targetValue = if (isMicListening) 1.08f else 1.03f,
                                animationSpec = infiniteRepeatable(
                                    animation = tween(1000, easing = FastOutSlowInEasing),
                                    repeatMode = RepeatMode.Reverse
                                ),
                                label = "scale"
                            )
                            val micGlowAlpha by pulseTransition.animateFloat(
                                initialValue = 0.2f,
                                targetValue = if (isMicListening) 0.6f else 0.3f,
                                animationSpec = infiniteRepeatable(
                                    animation = tween(1000, easing = FastOutSlowInEasing),
                                    repeatMode = RepeatMode.Reverse
                                ),
                                label = "glow"
                            )

                            val micBgColor = when {
                                isMuted.value -> Color.Gray
                                isAiLoading -> Color(0xFFFFC107) // Lingo thinking
                                speechHelper.isSpeaking -> Color(0xFF3A7BD5) // Lingo speaking
                                isMicListening -> Color(0xFF4CAF50) // Listening
                                else -> Color(0xFF00D2FF) // Ready to talk
                            }

                            val micStatusText = when {
                                isMuted.value -> "Wyciszony • Dotknij, aby włączyć"
                                isAiLoading -> "Lingo myśli... 🧠"
                                speechHelper.isSpeaking -> "Lingo mówi... 🗣️"
                                isMicListening -> "Słucham Cię! Mów śmiało 🎙️"
                                else -> "Dotknij i mów 🎙️"
                            }

                            val showManualInput = remember { mutableStateOf(false) }

                            Card(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 8.dp),
                                shape = RoundedCornerShape(16.dp),
                                colors = CardDefaults.cardColors(containerColor = Color.White.copy(alpha = 0.08f)),
                                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.2f))
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(14.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.Center
                                ) {
                                    Text(
                                        text = "INTERAKTYWNY MIKROFON",
                                        color = Color.White.copy(alpha = 0.5f),
                                        fontSize = 9.sp,
                                        fontWeight = FontWeight.Bold,
                                        letterSpacing = 1.sp
                                    )
                                    Spacer(modifier = Modifier.height(10.dp))

                                    if (isSpeechAvailable) {
                                        // Real Speech Mode layout
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.Center,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Box(
                                                contentAlignment = Alignment.Center,
                                                modifier = Modifier
                                                    .scale(micScale)
                                                    .size(54.dp)
                                                    .clip(CircleShape)
                                                    .background(micBgColor.copy(alpha = micGlowAlpha))
                                                    .clickable {
                                                        if (isMuted.value) {
                                                            isMuted.value = false
                                                        }
                                                        startVoiceListening()
                                                    }
                                            ) {
                                                Box(
                                                    contentAlignment = Alignment.Center,
                                                    modifier = Modifier
                                                        .size(42.dp)
                                                        .clip(CircleShape)
                                                        .background(micBgColor)
                                                ) {
                                                    Icon(
                                                        imageVector = if (isMuted.value) Icons.Default.MicOff else Icons.Default.Mic,
                                                        contentDescription = "Mikrofon",
                                                        tint = Color.White,
                                                        modifier = Modifier.size(22.dp)
                                                    )
                                                }
                                            }
                                            Spacer(modifier = Modifier.width(16.dp))
                                            Column {
                                                Text(
                                                    text = micStatusText,
                                                    color = Color.White,
                                                    fontSize = 12.sp,
                                                    fontWeight = FontWeight.Bold
                                                )
                                                Text(
                                                    text = "Dotknij koła po lewej, aby mówić",
                                                    color = Color.White.copy(alpha = 0.5f),
                                                    fontSize = 10.sp
                                                )
                                            }
                                        }

                                        Spacer(modifier = Modifier.height(8.dp))

                                        // Option to type text as fallback
                                        Text(
                                            text = if (showManualInput.value) "❌ Ukryj klawiaturę" else "⌨️ Napisz zamiast mówić",
                                            color = Color(0xFF00D2FF),
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold,
                                            modifier = Modifier
                                                .clickable { showManualInput.value = !showManualInput.value }
                                                .padding(vertical = 4.dp)
                                        )
                                    } else {
                                        // Speech Not Available fallback layout (for emulator!)
                                        Column(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalAlignment = Alignment.CenterHorizontally
                                        ) {
                                            Box(
                                                contentAlignment = Alignment.Center,
                                                modifier = Modifier
                                                    .size(44.dp)
                                                    .clip(CircleShape)
                                                    .background(Color.White.copy(alpha = 0.1f))
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Default.Keyboard,
                                                    contentDescription = "Keyboard",
                                                    tint = Color(0xFF00D2FF),
                                                    modifier = Modifier.size(20.dp)
                                                )
                                            }
                                            Spacer(modifier = Modifier.height(6.dp))
                                            Text(
                                                text = "Mikrofon systemowy niedostępny w emulatorze",
                                                color = Color(0xFFFFC107),
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.Bold,
                                                textAlign = TextAlign.Center
                                            )
                                            Text(
                                                text = "Użyj klawiatury poniżej, aby napisać wypowiedź. Lektor Lingo odpowie na głos!",
                                                color = Color.White.copy(alpha = 0.6f),
                                                fontSize = 10.sp,
                                                textAlign = TextAlign.Center,
                                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 2.dp),
                                                lineHeight = 14.sp
                                            )
                                        }
                                        // Always show typing for emulator fallback
                                        showManualInput.value = true
                                    }

                                    if (showManualInput.value) {
                                        Spacer(modifier = Modifier.height(10.dp))
                                        OutlinedTextField(
                                            value = manualInputText.value,
                                            onValueChange = { manualInputText.value = it },
                                            placeholder = { Text("Wpisz swoją wypowiedź po ${session.language}...", color = Color.White.copy(alpha = 0.5f), fontSize = 11.sp) },
                                            modifier = Modifier.fillMaxWidth(),
                                            shape = RoundedCornerShape(12.dp),
                                            textStyle = androidx.compose.ui.text.TextStyle(color = Color.White, fontSize = 12.sp),
                                            colors = OutlinedTextFieldDefaults.colors(
                                                focusedBorderColor = Color(0xFF00D2FF),
                                                unfocusedBorderColor = Color.White.copy(alpha = 0.2f),
                                                focusedContainerColor = Color.Black.copy(alpha = 0.2f),
                                                unfocusedContainerColor = Color.Black.copy(alpha = 0.1f)
                                            ),
                                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                                            keyboardActions = KeyboardActions(onSend = {
                                                if (manualInputText.value.isNotBlank()) {
                                                    viewModel.submitUserMessage(manualInputText.value)
                                                    manualInputText.value = ""
                                                }
                                            }),
                                            trailingIcon = {
                                                if (manualInputText.value.isNotBlank()) {
                                                    IconButton(onClick = {
                                                        viewModel.submitUserMessage(manualInputText.value)
                                                        manualInputText.value = ""
                                                    }) {
                                                        Icon(Icons.Default.Send, contentDescription = "Wyślij", tint = Color(0xFF00D2FF), modifier = Modifier.size(16.dp))
                                                    }
                                                }
                                            }
                                        )
                                    }
                                }
                            }

                        } else if (selectedCoachingTab.value == 1) {
                            // TAB 1 CONTENT: GRAMMAR & SYSTEM COACHING CORRECTION
                            if (lastUserMessage != null) {
                                if (lastUserMessage.isCorrected && !lastUserMessage.correctedText.isNullOrBlank()) {
                                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                        // Comparison layout
                                        Column(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .background(Color(0xFFE52D27).copy(alpha = 0.1f), RoundedCornerShape(12.dp))
                                                .border(1.dp, Color(0xFFE52D27).copy(alpha = 0.25f), RoundedCornerShape(12.dp))
                                                .padding(10.dp)
                                        ) {
                                            Text(
                                                text = "❌ Twoja wersja:",
                                                color = Color(0xFFEF5350),
                                                fontSize = 10.sp,
                                                fontWeight = FontWeight.Bold
                                            )
                                            Spacer(modifier = Modifier.height(2.dp))
                                            Text(
                                                text = lastUserMessage.originalText,
                                                color = Color.White.copy(alpha = 0.8f),
                                                fontSize = 12.sp,
                                                lineHeight = 16.sp
                                            )
                                        }

                                        Column(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .background(Color(0xFF4CAF50).copy(alpha = 0.1f), RoundedCornerShape(12.dp))
                                                .border(1.dp, Color(0xFF4CAF50).copy(alpha = 0.25f), RoundedCornerShape(12.dp))
                                                .padding(10.dp)
                                        ) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                                            ) {
                                                Text(
                                                    text = "✨ Rekomendowana korekta:",
                                                    color = Color(0xFF81C784),
                                                    fontSize = 10.sp,
                                                    fontWeight = FontWeight.Bold
                                                )
                                                Icon(
                                                    imageVector = Icons.Default.VolumeUp,
                                                    contentDescription = "Odsłuchaj poprawną wersję",
                                                    tint = Color(0xFF81C784),
                                                    modifier = Modifier
                                                        .size(14.dp)
                                                        .clickable {
                                                            speechHelper.speak(
                                                                lastUserMessage.correctedText!!,
                                                                session.language,
                                                                session.cefrLevel
                                                            )
                                                        }
                                                )
                                            }
                                            Spacer(modifier = Modifier.height(2.dp))
                                            Text(
                                                text = lastUserMessage.correctedText!!,
                                                color = Color.White,
                                                fontSize = 13.sp,
                                                fontWeight = FontWeight.Bold,
                                                lineHeight = 17.sp
                                            )
                                        }

                                        if (!lastUserMessage.correctionExplanation.isNullOrBlank()) {
                                            Column(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .background(Color.White.copy(alpha = 0.04f), RoundedCornerShape(12.dp))
                                                    .padding(10.dp)
                                            ) {
                                                Text(
                                                    text = "💡 Wyjaśnienie lektora:",
                                                    color = Color(0xFF00D2FF),
                                                    fontSize = 10.sp,
                                                    fontWeight = FontWeight.Bold
                                                )
                                                Spacer(modifier = Modifier.height(4.dp))
                                                Text(
                                                    text = lastUserMessage.correctionExplanation!!,
                                                    color = Color.White.copy(alpha = 0.9f),
                                                    fontSize = 12.sp,
                                                    lineHeight = 16.sp
                                                )
                                            }
                                        }
                                    }
                                } else {
                                    // Perfect grammar success display
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .background(Color(0xFF4CAF50).copy(alpha = 0.08f), RoundedCornerShape(14.dp))
                                            .border(1.dp, Color(0xFF4CAF50).copy(alpha = 0.2f), RoundedCornerShape(14.dp))
                                            .padding(14.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.CheckCircle,
                                            contentDescription = null,
                                            tint = Color(0xFF81C784),
                                            modifier = Modifier.size(36.dp)
                                        )
                                        Text(
                                            text = "Gramatyka 100% Poprawna!",
                                            color = Color.White,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 14.sp
                                        )
                                        Text(
                                            text = "Świetna robota! Twoje ostatnie zdanie nie zawierało żadnych błędów gramatycznych ani stylistycznych.",
                                            color = Color.White.copy(alpha = 0.7f),
                                            fontSize = 11.sp,
                                            textAlign = TextAlign.Center,
                                            lineHeight = 15.sp
                                        )
                                    }
                                }
                            } else {
                                Text(
                                    text = "Powiedz coś w języku ${session.language}. Lektor natychmiast wychwyci błędy gramatyczne, złą odmianę czasowników czy literówki i wyświetli poprawioną wersję.",
                                    color = Color.White.copy(alpha = 0.6f),
                                    fontSize = 12.sp,
                                    lineHeight = 17.sp
                                )
                            }
                        } else {
                            // TAB 2 CONTENT: ACTIVE SHADOWING COACHING
                            if (latestTutorMessage != null) {
                                val sentence = latestTutorMessage.originalText
                                val translation = latestTutorMessage.translatedText ?: ""
                                val language = session.language

                                var isGeneratingTip by remember { mutableStateOf(false) }
                                var aiTip by remember { mutableStateOf<String?>(null) }

                                Column(
                                    verticalArrangement = Arrangement.spacedBy(10.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    // Headline
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(
                                            imageVector = Icons.Default.AutoAwesome,
                                            contentDescription = null,
                                            tint = Color(0xFFFF9800),
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text(
                                            text = "Metoda Cienia (Shadowing)",
                                            color = Color.White.copy(alpha = 0.9f),
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }

                                    Text(
                                        text = "Słuchaj uważnie lektora, a następnie powtórz to zdanie jak najdokładniej naśladując akcent i intonację.",
                                        color = Color.White.copy(alpha = 0.6f),
                                        fontSize = 11.sp,
                                        lineHeight = 15.sp
                                    )

                                    // Target Sentence Display card
                                    Card(
                                        colors = CardDefaults.cardColors(containerColor = Color.White.copy(alpha = 0.05f)),
                                        shape = RoundedCornerShape(12.dp),
                                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.1f)),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Column(modifier = Modifier.padding(12.dp)) {
                                            Text(
                                                text = sentence,
                                                color = Color.White,
                                                fontSize = 15.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                lineHeight = 20.sp,
                                                textAlign = TextAlign.Center,
                                                modifier = Modifier.fillMaxWidth()
                                            )
                                            if (translation.isNotEmpty()) {
                                                Spacer(modifier = Modifier.height(6.dp))
                                                Text(
                                                    text = translation,
                                                    color = Color.White.copy(alpha = 0.6f),
                                                    fontSize = 12.sp,
                                                    textAlign = TextAlign.Center,
                                                    modifier = Modifier.fillMaxWidth()
                                                )
                                            }
                                        }
                                    }

                                    // Actions: Play audio lektora, AI tips
                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Button(
                                            onClick = {
                                                speechHelper.speak(sentence, language, session.cefrLevel)
                                            },
                                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF00D2FF)),
                                            shape = RoundedCornerShape(8.dp),
                                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                            modifier = Modifier.height(32.dp).weight(1f)
                                        ) {
                                            Icon(Icons.Default.VolumeUp, contentDescription = null, modifier = Modifier.size(14.dp), tint = Color.Black)
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text("Odsłuchaj", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color.Black)
                                        }

                                        Button(
                                            onClick = {
                                                if (!isGeneratingTip) {
                                                    isGeneratingTip = true
                                                    aiTip = null
                                                    coroutineScope.launch {
                                                        try {
                                                            aiTip = viewModel.getPronunciationTip(sentence, language)
                                                        } catch (e: Exception) {
                                                            aiTip = "Nie udało się pobrać wskazówek."
                                                        } finally {
                                                            isGeneratingTip = false
                                                        }
                                                    }
                                                }
                                            },
                                            enabled = !isGeneratingTip,
                                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFFF9800)),
                                            shape = RoundedCornerShape(8.dp),
                                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                            modifier = Modifier.height(32.dp).weight(1f)
                                        ) {
                                            if (isGeneratingTip) {
                                                CircularProgressIndicator(modifier = Modifier.size(12.dp), color = Color.Black, strokeWidth = 2.dp)
                                            } else {
                                                Icon(Icons.Default.Lightbulb, contentDescription = null, modifier = Modifier.size(14.dp), tint = Color.Black)
                                                Spacer(modifier = Modifier.width(4.dp))
                                                Text("Wskazówki AI", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color.Black)
                                            }
                                        }
                                    }

                                    // Display AI Tip
                                    aiTip?.let { tip ->
                                        Card(
                                            colors = CardDefaults.cardColors(containerColor = Color(0xFFFF9800).copy(alpha = 0.1f)),
                                            shape = RoundedCornerShape(10.dp),
                                            border = BorderStroke(1.dp, Color(0xFFFF9800).copy(alpha = 0.2f)),
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Text(
                                                text = tip,
                                                fontSize = 11.sp,
                                                color = Color.White,
                                                modifier = Modifier.padding(8.dp),
                                                lineHeight = 15.sp
                                            )
                                        }
                                    }

                                    Divider(color = Color.White.copy(alpha = 0.1f))

                                    // Shadowing Micro & Waveform
                                    Column(
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        val isListening = isMicListening

                                        Text(
                                            text = if (isListening) "Słucham... Powtórz teraz głośno! 🎙️" else "Dotknij mikrofonu poniżej i powiedz zdanie",
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = if (isListening) Color(0xFFFF9800) else Color.White.copy(alpha = 0.5f)
                                        )

                                        if (isListening) {
                                            val animScale = animateFloatAsState(
                                                targetValue = (rmsLevel + 2f).coerceIn(1f, 15f),
                                                animationSpec = spring(stiffness = Spring.StiffnessLow),
                                                label = "shadow_live_rms"
                                            )
                                            Row(
                                                modifier = Modifier.height(16.dp),
                                                horizontalArrangement = Arrangement.spacedBy(3.dp),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                repeat(5) { i ->
                                                    val factor = when (i) {
                                                        0, 4 -> 0.4f
                                                        1, 3 -> 0.7f
                                                        else -> 1.0f
                                                    }
                                                    Box(
                                                        modifier = Modifier
                                                            .width(2.5.dp)
                                                            .height((animScale.value * 1.2 * factor).dp.coerceAtLeast(3.dp))
                                                            .background(Color(0xFFFF9800), RoundedCornerShape(1.dp))
                                                    )
                                                }
                                            }
                                        }

                                        // The big mic button specifically for shadowing practice repetition
                                        Button(
                                            onClick = {
                                                if (isListening) {
                                                    // Toggle off
                                                    startVoiceListening()
                                                } else {
                                                    onCallShadowRecognizedTextChange(null)
                                                    onCallShadowErrorTextChange(null)
                                                    startVoiceListening()
                                                }
                                            },
                                            colors = ButtonDefaults.buttonColors(containerColor = if (isListening) Color.Red else Color(0xFFFF9800)),
                                            modifier = Modifier.size(44.dp),
                                            shape = CircleShape,
                                            contentPadding = PaddingValues(0.dp)
                                        ) {
                                            Icon(
                                                imageVector = if (isListening) Icons.Default.Stop else Icons.Default.Mic,
                                                contentDescription = null,
                                                tint = Color.White,
                                                modifier = Modifier.size(20.dp)
                                            )
                                        }
                                    }

                                    // Similarity & Score Results
                                    callShadowRecognizedText?.let { heard ->
                                        val cleanedHeard = heard.lowercase().replace(Regex("[^a-zA-Z0-9ąęćłńóśźżäöüßñíóúáé]"), "")
                                        val cleanedTarget = sentence.lowercase().replace(Regex("[^a-zA-Z0-9ąęćłńóśźżäöüßñíóúáé]"), "")

                                        val heardTokens = cleanedHeard.chunked(1).toSet()
                                        val targetTokens = cleanedTarget.chunked(1).toSet()
                                        val intersection = heardTokens.intersect(targetTokens).size
                                        val union = heardTokens.union(targetTokens).size
                                        val score = if (union > 0) ((intersection.toFloat() / union.toFloat()) * 100).toInt() else 0

                                        Column(
                                            modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                                            horizontalAlignment = Alignment.CenterHorizontally,
                                            verticalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            Text(
                                                text = "Usłyszałem: \"$heard\"",
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.Medium,
                                                color = Color.White,
                                                textAlign = TextAlign.Center
                                            )

                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                                modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp)
                                            ) {
                                                Box(
                                                    modifier = Modifier
                                                        .weight(1f)
                                                        .height(6.dp)
                                                        .background(Color.White.copy(alpha = 0.1f), RoundedCornerShape(3.dp))
                                                ) {
                                                    Box(
                                                        modifier = Modifier
                                                            .fillMaxHeight()
                                                            .fillMaxWidth(fraction = (score / 100f).coerceIn(0f, 1f))
                                                            .background(
                                                                if (score >= 80) Color(0xFF4CAF50)
                                                                else if (score >= 50) Color(0xFFFFC107)
                                                                else Color(0xFFF44336),
                                                                RoundedCornerShape(3.dp)
                                                            )
                                                    )
                                                }
                                                Text(
                                                    text = "$score%",
                                                    fontWeight = FontWeight.Bold,
                                                    fontSize = 11.sp,
                                                    color = if (score >= 80) Color(0xFF4CAF50) else if (score >= 50) Color(0xFFFFC107) else Color(0xFFF44336)
                                                )
                                            }

                                            val statusMsg = when {
                                                score >= 85 -> "Idealna wymowa shadowing! Gratulacje! 🌟"
                                                score >= 65 -> "Dobry wynik! Ćwicz dalej, a osiągniesz perfekcję! 👍"
                                                else -> "Spróbuj ponownie głośno i wyraźnie! 💪"
                                            }
                                            Text(
                                                text = statusMsg,
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = if (score >= 65) Color(0xFF81C784) else Color.White.copy(alpha = 0.7f),
                                                textAlign = TextAlign.Center
                                            )
                                        }
                                    }

                                    // Errors
                                    callShadowErrorText?.let { err ->
                                        Text(
                                            text = "Błąd: $err",
                                            color = Color(0xFFFF5252),
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold,
                                            textAlign = TextAlign.Center,
                                            modifier = Modifier.fillMaxWidth()
                                        )
                                    }
                                }
                            } else {
                                Text(
                                    text = "Zacznij rozmowę z Lingo Tutor, aby powtarzać po nim wypowiedzi metodą Shadowing.",
                                    color = Color.White.copy(alpha = 0.6f),
                                    fontSize = 12.sp,
                                    lineHeight = 17.sp,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp)
                                )
                            }
                        }
                    }
                }


            }

            // 4. CALL BUTTONS PANEL
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 24.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = { isMuted.value = !isMuted.value },
                    modifier = Modifier
                        .size(56.dp)
                        .clip(CircleShape)
                        .background(if (isMuted.value) Color.White.copy(alpha = 0.25f) else Color.White.copy(alpha = 0.1f))
                ) {
                    Icon(
                        imageVector = if (isMuted.value) Icons.Default.MicOff else Icons.Default.Mic,
                        contentDescription = "Mute Microphone",
                        tint = Color.White,
                        modifier = Modifier.size(24.dp)
                    )
                }

                IconButton(
                    onClick = { 
                        speechHelper.stop()
                        onCloseCall() 
                    },
                    modifier = Modifier
                        .size(72.dp)
                        .clip(CircleShape)
                        .background(Color(0xFFE52D27))
                ) {
                    Icon(
                        imageVector = Icons.Default.Phone,
                        contentDescription = "End Call",
                        tint = Color.White,
                        modifier = Modifier.size(32.dp)
                    )
                }

                IconButton(
                    onClick = { 
                        isSpeakerOn.value = !isSpeakerOn.value
                        if (!isSpeakerOn.value) speechHelper.stop()
                    },
                    modifier = Modifier
                        .size(56.dp)
                        .clip(CircleShape)
                        .background(if (isSpeakerOn.value) Color.White.copy(alpha = 0.25f) else Color.White.copy(alpha = 0.1f))
                ) {
                    Icon(
                        imageVector = if (isSpeakerOn.value) Icons.Default.VolumeUp else Icons.Default.VolumeMute,
                        contentDescription = "Toggle Speaker",
                        tint = Color.White,
                        modifier = Modifier.size(24.dp)
                    )
                }
            }
        }
    }
}

// ==========================================
// LATEST COACHING REPORT (INLINE & COLLAPSIBLE)
// ==========================================
@Composable
fun LatestCoachingReportCard(
    evaluation: SessionEvaluationResponse,
    sessionTitle: String,
    onDismiss: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.25f)),
        border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.2f))
    ) {
        Column(
            modifier = Modifier.padding(20.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.CheckCircle,
                        contentDescription = "Success",
                        tint = LingoPrimary
                    )
                    Text(
                        text = "Twój Najnowszy Raport",
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                }
                IconButton(onClick = onDismiss) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "Dismiss",
                        tint = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.6f)
                    )
                }
            }
            
            Text(
                text = "Sesja: $sessionTitle",
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.7f)
            )
            
            Spacer(modifier = Modifier.height(14.dp))
            
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                // Score indicator
                Box(
                    modifier = Modifier
                        .size(60.dp)
                        .clip(CircleShape)
                        .background(LingoPrimary.copy(alpha = 0.15f)),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "${evaluation.fluencyScore}%",
                        color = LingoPrimary,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Black
                    )
                }
                
                Column {
                    Text(
                        text = "Wynik płynności wypowiedzi",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                    Text(
                        text = "Świetny wynik! AI przeanalizowało Twój akcent oraz gramatykę.",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f)
                    )
                }
            }
            
            Spacer(modifier = Modifier.height(16.dp))
            
            // Collapsible accordion for full details
            val isExpanded = remember { mutableStateOf(false) }
            
            Button(
                onClick = { isExpanded.value = !isExpanded.value },
                colors = ButtonDefaults.buttonColors(
                    containerColor = LingoPrimary,
                    contentColor = Color.White
                ),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(if (isExpanded.value) "Ukryj analizę coachingową ▲" else "Zobacz pełną analizę coachingową ▼")
            }
            
            if (isExpanded.value) {
                Spacer(modifier = Modifier.height(12.dp))
                Column(
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    CoachingSection(
                        title = "Mocne strony (Strengths)",
                        body = evaluation.strengths,
                        icon = Icons.Default.CheckCircle,
                        iconColor = LingoSuccessGreen
                    )
                    CoachingSection(
                        title = "Obszary do poprawy (Improvements)",
                        body = evaluation.improvements,
                        icon = Icons.Default.Warning,
                        iconColor = LingoGold
                    )
                    CoachingSection(
                        title = "Wskazówki gramatyczne (Grammar)",
                        body = evaluation.grammarTips,
                        icon = Icons.Default.Face,
                        iconColor = LingoSecondary
                    )
                    CoachingSection(
                        title = "Plan nauki (Study Plan)",
                        body = evaluation.studyPlan,
                        icon = Icons.Default.Info,
                        iconColor = LingoPrimary
                    )
                }
            }
        }
    }
}

// ==========================================
// MNEMONICS SCREEN (MNEMOTECHNIKA SKOJARZENIOWA)
// ==========================================
@Composable
fun MnemonicsScreen(
    viewModel: TutorViewModel,
    currentTab: MutableState<TutorTab>,
    speechHelper: TutorSpeechHelper
) {
    val mnemonics by viewModel.allMnemonics.collectAsStateWithLifecycle()
    val isGeneratingMnemonic by viewModel.isGeneratingMnemonic.collectAsStateWithLifecycle()
    val generatedMnemonic by viewModel.generatedMnemonic.collectAsStateWithLifecycle()
    val goal by viewModel.goal.collectAsStateWithLifecycle()

    val subTabSelected = remember { mutableStateOf(0) } // Defaults to 0 (Talia Mnemofiszek)

    Column(modifier = Modifier.fillMaxSize()) {
        // Sticky Header / Tab selector
        TabRow(
            selectedTabIndex = subTabSelected.value,
            containerColor = MaterialTheme.colorScheme.surface,
            contentColor = LingoPrimary
        ) {
            Tab(
                selected = subTabSelected.value == 0,
                onClick = { subTabSelected.value = 0 },
                text = { Text("🎨 Talia Mnemofiszek (SRS)", fontWeight = FontWeight.Bold, fontSize = 11.sp) }
            )
            Tab(
                selected = subTabSelected.value == 1,
                onClick = { subTabSelected.value = 1 },
                text = { Text("🧠 Generator Mnemotechnik", fontWeight = FontWeight.Bold, fontSize = 11.sp) }
            )
        }

        when (subTabSelected.value) {
            0 -> {
                // --- Redesigned Interactive Talia Mnemofiszek ---
                MnemoCardsTab(viewModel = viewModel, speechHelper = speechHelper)
            }
            1 -> {
                // --- Mnemonic Generator Screen ---
                MnemonicGeneratorTab(
                    viewModel = viewModel,
                    mnemonics = mnemonics,
                    isGenerating = isGeneratingMnemonic,
                    generatedResult = generatedMnemonic,
                    goal = goal
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun StoryReaderTab(
    viewModel: TutorViewModel,
    stories: List<Story>,
    isGeneratingStory: Boolean,
    activeStory: Story?,
    wordTranslation: WordTranslationResponse?,
    isTranslatingWord: Boolean,
    generatedMnemonic: String?,
    goal: UserGoal?,
    currentTab: MutableState<TutorTab>,
    speechHelper: TutorSpeechHelper
) {
    val context = LocalContext.current
    val showFullTranslation = remember { mutableStateOf(false) }
    val clickedWord = remember { mutableStateOf("") }
    val clickedSentence = remember { mutableStateOf("") }
    
    val selectedParagraphIndex = remember { mutableStateOf<Int?>(null) }
    val selectedWordIndices = remember { mutableStateOf<List<Int>>(emptyList()) }
    val coroutineScope = rememberCoroutineScope()

    val moshi = remember {
        com.squareup.moshi.Moshi.Builder()
            .addLast(com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory())
            .build()
    }

    val vocabList = remember(activeStory?.keyVocabulary) {
        if (activeStory == null || activeStory.keyVocabulary.isBlank()) {
            emptyList<com.example.data.api.StoryVocabularyItem>()
        } else {
            try {
                val type = com.squareup.moshi.Types.newParameterizedType(List::class.java, com.example.data.api.StoryVocabularyItem::class.java)
                val adapter = moshi.adapter<List<com.example.data.api.StoryVocabularyItem>>(type)
                val rawList = adapter.fromJson(activeStory.keyVocabulary) ?: emptyList()
                
                // ZASADA UNIKALNOŚCI: Filtrujemy, aby nie powtarzać tych samych zdań przykładowych dla słów
                val uniqueSentences = mutableSetOf<String>()
                val filteredList = mutableListOf<com.example.data.api.StoryVocabularyItem>()
                for (item in rawList) {
                    val cleanSentence = item.contextSentence.trim().lowercase()
                    if (cleanSentence.isNotEmpty()) {
                        if (!uniqueSentences.contains(cleanSentence)) {
                            uniqueSentences.add(cleanSentence)
                            filteredList.add(item)
                        }
                    } else {
                        filteredList.add(item)
                    }
                }
                filteredList
            } catch (e: Exception) {
                emptyList()
            }
        }
    }

    val translationParagraphs = remember(activeStory?.translation) {
        if (activeStory == null || activeStory.translation.isBlank()) {
            emptyList<String>()
        } else {
            activeStory.translation.split("\n\n").map { it.trim() }.filter { it.isNotEmpty() }
        }
    }

    val questionsList = remember(activeStory?.comprehensionQuestions) {
        if (activeStory == null || activeStory.comprehensionQuestions.isBlank()) {
            emptyList<com.example.data.api.StoryComprehensionQuestion>()
        } else {
            try {
                val type = com.squareup.moshi.Types.newParameterizedType(List::class.java, com.example.data.api.StoryComprehensionQuestion::class.java)
                val adapter = moshi.adapter<List<com.example.data.api.StoryComprehensionQuestion>>(type)
                adapter.fromJson(activeStory.comprehensionQuestions) ?: emptyList()
            } catch (e: Exception) {
                emptyList()
            }
        }
    }

    val scenariosList: List<com.example.data.api.StoryScenario> = remember(activeStory?.scenariosJson) {
        if (activeStory == null || activeStory.scenariosJson.isNullOrBlank()) {
            emptyList()
        } else {
            try {
                val type = com.squareup.moshi.Types.newParameterizedType(List::class.java, com.example.data.api.StoryScenario::class.java)
                val adapter = moshi.adapter<List<com.example.data.api.StoryScenario>>(type)
                adapter.fromJson(activeStory.scenariosJson) ?: emptyList()
            } catch (e: Exception) {
                emptyList()
            }
        }
    }

    val activeStoryStep = remember { mutableStateOf(0) }
    val currentQuestionIndex = remember { mutableStateOf(0) }
    val selectedOptionIndex = remember { mutableStateOf<Int?>(null) }
    val isAnswerSubmitted = remember { mutableStateOf(false) }
    val score = remember { mutableStateOf(0) }

    LaunchedEffect(activeStory) {
        activeStoryStep.value = 0
        currentQuestionIndex.value = 0
        selectedOptionIndex.value = null
        isAnswerSubmitted.value = false
        score.value = 0
    }

    if (activeStory == null) {
        // --- Library Mode ---
        val topicInput = remember { mutableStateOf("") }
        val selectedDifficulty = remember { mutableStateOf(goal?.cefrLevel ?: "B1") }
        val selectedLang = remember { mutableStateOf(goal?.targetLanguage ?: "Spanish") }

        val difficultyLevels = listOf("A1", "A2", "B1", "B2", "C1", "C2")
        val languages = listOf("English", "Spanish", "German", "French", "Italian", "Polish")

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Header Banner
            Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = LingoPrimary.copy(alpha = 0.08f))
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Default.Book,
                                contentDescription = null,
                                tint = LingoPrimary,
                                modifier = Modifier.size(28.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Czytelnia AI (StoryLearning®)",
                                fontSize = 18.sp,
                                fontWeight = FontWeight.Bold,
                                color = LingoPrimary
                            )
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "Wygeneruj unikalne opowiadania w pełni realizujące naukową metodologię StoryLearning® Olly'ego Richardsa! Ucz się języka naturalnie poprzez wciągające historie, interaktywny słownik kontekstowy, gramatykę bez regułek, konwersacje AI i quizy utrwalające.",
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f),
                            lineHeight = 16.sp
                        )
                    }
                }

                // Generation Form Card
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text(
                            text = "Nowe Opowiadanie StoryLearning®",
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(modifier = Modifier.height(12.dp))

                        OutlinedTextField(
                            value = topicInput.value,
                            onValueChange = { topicInput.value = it },
                            label = { Text("O czym ma być opowiadanie?") },
                            placeholder = { Text("np. Przygoda w kawiarni, lot balonem...") },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("story_topic_input"),
                            shape = RoundedCornerShape(12.dp),
                            singleLine = true
                        )

                        Spacer(modifier = Modifier.height(12.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            // Language Dropdown
                            Box(modifier = Modifier.weight(1f)) {
                                val expandedLang = remember { mutableStateOf(false) }
                                OutlinedButton(
                                    onClick = { expandedLang.value = true },
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(12.dp)
                                ) {
                                    Text("Język: ${selectedLang.value}", fontSize = 12.sp)
                                }
                                DropdownMenu(
                                    expanded = expandedLang.value,
                                    onDismissRequest = { expandedLang.value = false }
                                ) {
                                    languages.forEach { lang ->
                                        DropdownMenuItem(
                                            text = { Text(lang) },
                                            onClick = {
                                                selectedLang.value = lang
                                                expandedLang.value = false
                                            }
                                        )
                                    }
                                }
                            }

                            // Difficulty Dropdown
                            Box(modifier = Modifier.weight(1f)) {
                                val expandedDiff = remember { mutableStateOf(false) }
                                OutlinedButton(
                                    onClick = { expandedDiff.value = true },
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(12.dp)
                                ) {
                                    Text("Poziom: ${selectedDifficulty.value}", fontSize = 12.sp)
                                }
                                DropdownMenu(
                                    expanded = expandedDiff.value,
                                    onDismissRequest = { expandedDiff.value = false }
                                ) {
                                    difficultyLevels.forEach { lvl ->
                                        DropdownMenuItem(
                                            text = { Text(lvl) },
                                            onClick = {
                                                selectedDifficulty.value = lvl
                                                expandedDiff.value = false
                                            }
                                        )
                                    }
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(16.dp))

                        Button(
                            onClick = {
                                if (topicInput.value.isBlank()) {
                                    android.widget.Toast.makeText(context, "Podaj temat opowiadania!", android.widget.Toast.LENGTH_SHORT).show()
                                } else {
                                    viewModel.generateReadingStory(topicInput.value, selectedLang.value, selectedDifficulty.value)
                                }
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("generate_story_button"),
                            colors = ButtonDefaults.buttonColors(containerColor = LingoPrimary),
                            shape = RoundedCornerShape(12.dp),
                            enabled = !isGeneratingStory
                        ) {
                            if (isGeneratingStory) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    color = Color.White,
                                    strokeWidth = 2.dp
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("AI pisze Twoje opowiadanie...", fontSize = 13.sp)
                            } else {
                                Text("Wygeneruj Opowiadanie 📝", fontSize = 14.sp)
                            }
                        }
                    }
                }

                // Stories List Header
                Text(
                    text = "Moja Biblioteka Opowiadań (${stories.size})",
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onBackground
                )

            if (stories.isEmpty()) {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f))
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "📚 Brak wygenerowanych tekstów",
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = "Wpisz ciekawy temat u góry, a lektor AI napisze dla Ciebie dedykowaną historię!",
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center
                        )
                    }
                }
            } else {
                stories.forEach { story ->
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { viewModel.selectStory(story) },
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = story.title,
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Spacer(modifier = Modifier.height(6.dp))
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Surface(
                                        shape = RoundedCornerShape(6.dp),
                                        color = LingoPrimary.copy(alpha = 0.12f)
                                    ) {
                                        Text(
                                            text = story.language,
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = LingoPrimary,
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                        )
                                    }
                                    Surface(
                                        shape = RoundedCornerShape(6.dp),
                                        color = LingoSecondary.copy(alpha = 0.12f)
                                    ) {
                                        Text(
                                            text = story.difficulty,
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = LingoSecondary,
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                        )
                                    }
                                }
                            }
                            IconButton(
                                onClick = { viewModel.deleteStory(story.id) },
                                modifier = Modifier.size(36.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Delete,
                                    contentDescription = "Usuń",
                                    tint = MaterialTheme.colorScheme.error.copy(alpha = 0.8f)
                                )
                            }
                        }
                    }
                }
            }
        }
    } else {
        // --- Story Active Reader Mode ---
        Box(modifier = Modifier.fillMaxSize()) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(16.dp)
            ) {
                // Reader Top Navigation
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedButton(
                        onClick = { viewModel.selectStory(null) },
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)
                    ) {
                        Icon(imageVector = Icons.Default.ArrowBack, contentDescription = "Powrót", modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Biblioteka", fontSize = 12.sp)
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = LingoPrimary.copy(alpha = 0.12f)
                        ) {
                            Text(
                                text = activeStory.language,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                color = LingoPrimary,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = LingoSecondary.copy(alpha = 0.12f)
                        ) {
                            Text(
                                text = activeStory.difficulty,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                color = LingoSecondary,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                // Scrollable 5-Stage StoryLearning TabRow
                ScrollableTabRow(
                    selectedTabIndex = activeStoryStep.value,
                    containerColor = Color.Transparent,
                    contentColor = LingoPrimary,
                    edgePadding = 0.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Tab(
                        selected = activeStoryStep.value == 0,
                        onClick = { activeStoryStep.value = 0 },
                        text = { Text("📖 1. Odkrycie", fontSize = 11.sp, fontWeight = FontWeight.Bold) }
                    )
                    Tab(
                        selected = activeStoryStep.value == 1,
                        onClick = { activeStoryStep.value = 1 },
                        text = { Text("🔑 2. Słownictwo", fontSize = 11.sp, fontWeight = FontWeight.Bold) }
                    )
                    Tab(
                        selected = activeStoryStep.value == 2,
                        onClick = { activeStoryStep.value = 2 },
                        text = { Text("🎓 3. Gramatyka", fontSize = 11.sp, fontWeight = FontWeight.Bold) }
                    )
                    Tab(
                        selected = activeStoryStep.value == 3,
                        onClick = { activeStoryStep.value = 3 },
                        text = { Text("💬 4. Praktyka", fontSize = 11.sp, fontWeight = FontWeight.Bold) }
                    )
                    Tab(
                        selected = activeStoryStep.value == 4,
                        onClick = { activeStoryStep.value = 4 },
                        text = { Text("🏆 5. Konsolidacja", fontSize = 11.sp, fontWeight = FontWeight.Bold) }
                    )
                }

                Spacer(modifier = Modifier.height(16.dp))

                if (activeStoryStep.value == 0) {
                    // --- STAGE 1: ODKRYCIE (THE STORY) ---
                    LazyColumn(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        // Story Title
                        item {
                            Text(
                                text = activeStory.title,
                                fontSize = 22.sp,
                                fontWeight = FontWeight.Black,
                                color = MaterialTheme.colorScheme.onBackground,
                                lineHeight = 28.sp
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = LingoSuccessGreen.copy(alpha = 0.1f),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Lightbulb,
                                            contentDescription = null,
                                            tint = LingoSuccessGreen,
                                            modifier = Modifier.size(14.dp)
                                        )
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text(
                                            text = "Dotknij słowa, by przetłumaczyć. Dotknij drugiego, by zaznaczyć całą frazę!",
                                            fontSize = 11.sp,
                                            color = LingoSuccessGreen,
                                            fontWeight = FontWeight.Medium
                                        )
                                    }
                                }
                                
                                Spacer(modifier = Modifier.width(8.dp))

                                val isSpeakingActive = remember { mutableStateOf(false) }
                                FilledTonalButton(
                                    onClick = {
                                        if (isSpeakingActive.value) {
                                            speechHelper.stop()
                                            isSpeakingActive.value = false
                                        } else {
                                            isSpeakingActive.value = true
                                            speechHelper.speak(activeStory.content, activeStory.language, activeStory.difficulty)
                                        }
                                    },
                                    shape = RoundedCornerShape(8.dp),
                                    colors = ButtonDefaults.filledTonalButtonColors(containerColor = LingoPrimary.copy(alpha = 0.1f), contentColor = LingoPrimary),
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                                ) {
                                    Icon(
                                        imageVector = if (isSpeakingActive.value) Icons.Default.VolumeOff else Icons.Default.VolumeUp,
                                        contentDescription = "Audio lektora",
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(if (isSpeakingActive.value) "Stop" else "Czytaj", fontSize = 10.sp)
                                }
                            }
                        }

                        // Clickable Interactive Paragraphs
                        val paragraphs = activeStory.content.split("\n\n")
                        items(paragraphs.size) { pIndex ->
                            val paragraphText = paragraphs[pIndex]
                            if (paragraphText.isNotBlank()) {
                                Card(
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(14.dp),
                                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f))
                                ) {
                                    Column {
                                        // Header with Paragraph index and Speaker Button for immediate playback
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 14.dp, vertical = 8.dp),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                text = "Akapit ${pIndex + 1}",
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = LingoPrimary.copy(alpha = 0.7f)
                                            )
                                            val isParagraphSpeaking = remember { mutableStateOf(false) }
                                            IconButton(
                                                onClick = {
                                                    if (isParagraphSpeaking.value) {
                                                        speechHelper.stop()
                                                        isParagraphSpeaking.value = false
                                                    } else {
                                                        isParagraphSpeaking.value = true
                                                        speechHelper.speak(paragraphText, activeStory.language, activeStory.difficulty)
                                                    }
                                                },
                                                modifier = Modifier.size(28.dp)
                                            ) {
                                                Icon(
                                                    imageVector = if (isParagraphSpeaking.value) Icons.Default.VolumeOff else Icons.Default.VolumeUp,
                                                    contentDescription = "Odsłuchaj akapit",
                                                    tint = LingoPrimary,
                                                    modifier = Modifier.size(16.dp)
                                                )
                                            }
                                        }
                                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f))
                                        
                                                                                 Column(modifier = Modifier.padding(14.dp)) {
                                             val words = paragraphText.split(Regex("\\s+"))
                                             val wordBounds = remember { mutableStateMapOf<Int, Rect>() }
                                             var parentLayoutCoordinates by remember { mutableStateOf<LayoutCoordinates?>(null) }

                                             fun findWordIndexAtOffset(offset: Offset): Int? {
                                                 if (wordBounds.isEmpty()) return null
                                                 for ((index, rect) in wordBounds) {
                                                     if (rect.contains(offset)) {
                                                         return index
                                                     }
                                                 }
                                                 val wordsInSameRow = wordBounds.filter { (_, rect) ->
                                                     offset.y >= rect.top - 16f && offset.y <= rect.bottom + 16f
                                                 }
                                                 if (wordsInSameRow.isNotEmpty()) {
                                                     return wordsInSameRow.minByOrNull { (_, rect) ->
                                                         if (offset.x < rect.left) rect.left - offset.x
                                                         else if (offset.x > rect.right) offset.x - rect.right
                                                         else 0f
                                                     }?.key
                                                 }
                                                 return wordBounds.minByOrNull { (_, rect) ->
                                                     val centerX = rect.left + rect.width / 2
                                                     val centerY = rect.top + rect.height / 2
                                                     val dx = offset.x - centerX
                                                     val dy = offset.y - centerY
                                                     dx * dx + dy * dy
                                                 }?.key
                                             }

                                             androidx.compose.foundation.layout.FlowRow(
                                                 modifier = Modifier
                                                     .fillMaxWidth()
                                                     .onGloballyPositioned { coords ->
                                                         parentLayoutCoordinates = coords
                                                     }
                                                     .pointerInput(paragraphText) {
                                                         awaitEachGesture {
                                                             val down = awaitFirstDown()
                                                             var dragStartIdx = findWordIndexAtOffset(down.position)
                                                             var currentDragIdx = dragStartIdx
                                                             var isDrag = false
                                                             var change = down
                                                             
                                                             while (true) {
                                                                 val event = awaitPointerEvent()
                                                                 val anyPressed = event.changes.any { it.pressed }
                                                                 if (!anyPressed) {
                                                                     if (isDrag) {
                                                                         val start = dragStartIdx
                                                                         val end = currentDragIdx
                                                                         if (start != null && end != null) {
                                                                             val min = minOf(start, end)
                                                                             val max = maxOf(start, end)
                                                                             val range = (min..max).toList()
                                                                             val phrase = range.map { words[it] }.joinToString(" ")
                                                                             val cleanPhrase = phrase.replace(Regex("[.,!?;:\"'()\\-\\[\\]]"), "").trim()
                                                                             if (cleanPhrase.isNotBlank()) {
                                                                                 selectedParagraphIndex.value = pIndex
                                                                                 selectedWordIndices.value = range
                                                                                 clickedWord.value = cleanPhrase
                                                                                 clickedSentence.value = paragraphText
                                                                                 viewModel.translateWordFromStory(cleanPhrase, paragraphText, activeStory.language)
                                                                             }
                                                                         }
                                                                     } else {
                                                                         val clickedIdx = findWordIndexAtOffset(change.position)
                                                                         if (clickedIdx != null) {
                                                                             selectedParagraphIndex.value = pIndex
                                                                             selectedWordIndices.value = listOf(clickedIdx)
                                                                             val cleanWord = words[clickedIdx].replace(Regex("[.,!?;:\"'()\\-\\[\\]]"), "").trim()
                                                                             clickedWord.value = cleanWord
                                                                             clickedSentence.value = paragraphText
                                                                             viewModel.translateWordFromStory(cleanWord, paragraphText, activeStory.language)
                                                                         }
                                                                     }
                                                                     break
                                                                 }
                                                                 
                                                                 val moveChange = event.changes.firstOrNull() ?: break
                                                                 if (moveChange.position != moveChange.previousPosition) {
                                                                     val distance = (moveChange.position - down.position).getDistance()
                                                                     if (distance > viewConfiguration.touchSlop || isDrag) {
                                                                         isDrag = true
                                                                         moveChange.consume()
                                                                         val currentOffset = moveChange.position
                                                                         val currentIdx = findWordIndexAtOffset(currentOffset)
                                                                         if (dragStartIdx != null && currentIdx != null) {
                                                                             currentDragIdx = currentIdx
                                                                             val min = minOf(dragStartIdx!!, currentIdx)
                                                                             val max = maxOf(dragStartIdx!!, currentIdx)
                                                                             selectedParagraphIndex.value = pIndex
                                                                             selectedWordIndices.value = (min..max).toList()
                                                                         }
                                                                     }
                                                                     change = moveChange
                                                                 }
                                                             }
                                                         }
                                                     },
                                                 horizontalArrangement = Arrangement.Start,
                                                 verticalArrangement = Arrangement.Top
                                             ) {
                                                 words.forEachIndexed { wIndex, rawWord ->
                                                     if (rawWord.isNotBlank()) {
                                                         val isSelected = selectedParagraphIndex.value == pIndex &&
                                                                 selectedWordIndices.value.contains(wIndex)
                                                         
                                                         Text(
                                                             text = rawWord + " ",
                                                             fontSize = 16.sp,
                                                             lineHeight = 24.sp,
                                                             fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                                             color = if (isSelected) LingoPrimary else MaterialTheme.colorScheme.onSurface,
                                                             modifier = Modifier
                                                                 .clip(RoundedCornerShape(4.dp))
                                                                 .background(if (isSelected) LingoPrimary.copy(alpha = 0.15f) else Color.Transparent)
                                                                 .onGloballyPositioned { coords ->
                                                                     parentLayoutCoordinates?.let { parent ->
                                                                         wordBounds[wIndex] = parent.localBoundingBoxOf(coords)
                                                                     }
                                                                 }
                                                                 .padding(horizontal = 2.dp)
                                                         )
                                                     }
                                                 }
                                             }
                                         }
                                        // Wyświetlanie pełnego tłumaczenia na język polski bezpośrednio po akapicie
                                        val pTranslation = translationParagraphs.getOrNull(pIndex) ?: ""
                                        if (pTranslation.isNotBlank()) {
                                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.2f))
                                            Column(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.04f))
                                                    .padding(14.dp)
                                            ) {
                                                Row(
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Default.Language,
                                                        contentDescription = null,
                                                        tint = LingoPrimary,
                                                        modifier = Modifier.size(14.dp)
                                                    )
                                                    Text(
                                                        text = "Tłumaczenie akapitu:",
                                                        fontSize = 11.sp,
                                                        fontWeight = FontWeight.Bold,
                                                        color = LingoPrimary
                                                    )
                                                }
                                                Spacer(modifier = Modifier.height(4.dp))
                                                Text(
                                                    text = pTranslation,
                                                    fontSize = 13.5.sp,
                                                    lineHeight = 19.sp,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    fontStyle = androidx.compose.ui.text.font.FontStyle.Italic
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        // Polish Translation Toggle Section
                        item {
                            Column {
                                OutlinedButton(
                                    onClick = { showFullTranslation.value = !showFullTranslation.value },
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(12.dp)
                                ) {
                                    Text(if (showFullTranslation.value) "🙈 Ukryj Tłumaczenie PL" else "👁️ Pokaż Pełne Tłumaczenie PL")
                                }

                                if (showFullTranslation.value) {
                                    Spacer(modifier = Modifier.height(10.dp))
                                    Card(
                                        modifier = Modifier.fillMaxWidth(),
                                        shape = RoundedCornerShape(14.dp),
                                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f))
                                    ) {
                                        Text(
                                            text = activeStory.translation,
                                            fontSize = 14.sp,
                                            lineHeight = 20.sp,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.padding(14.dp)
                                        )
                                    }
                                }
                            }
                        }

                        item {
                            Spacer(modifier = Modifier.height(60.dp))
                        }
                    }
                } else if (activeStoryStep.value == 1) {
                    // --- STAGE 2: SŁOWNICTWO (VOCABULARY) ---
                    if (vocabList.isEmpty()) {
                        LazyColumn(
                            modifier = Modifier.weight(1f).fillMaxWidth(),
                            verticalArrangement = Arrangement.Center,
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            item {
                                Card(
                                    modifier = Modifier.fillMaxWidth().padding(16.dp),
                                    shape = RoundedCornerShape(16.dp)
                                ) {
                                    Column(
                                        modifier = Modifier.padding(24.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        Text("✨ Metodologia StoryLearning®", fontWeight = FontWeight.Bold, fontSize = 16.sp)
                                        Text(
                                            "To opowiadanie nie ma jeszcze zaimportowanych materiałów StoryLearning® (Słownictwa, Gramatyki i Quizów). Pozwól AI przeanalizować tekst!",
                                            fontSize = 13.sp,
                                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f),
                                            textAlign = TextAlign.Center
                                        )
                                        Button(
                                            onClick = { viewModel.upgradeStoryToStoryLearning(activeStory) },
                                            colors = ButtonDefaults.buttonColors(containerColor = LingoPrimary)
                                        ) {
                                            Text("Upgrade do StoryLearning® 🚀")
                                        }
                                    }
                                }
                            }
                        }
                    } else {
                        LazyColumn(
                            modifier = Modifier.weight(1f).fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            item {
                                Text(
                                    text = "🔑 Kluczowe słownictwo w kontekście",
                                    fontSize = 16.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onBackground
                                )
                                Text(
                                    text = "Dedykowana baza zwrotów wyodrębniona z opowiadania. Kliknij głośnik, aby usłyszeć wymowę lub dodaj do słownika i wygeneruj skojarzenie mnemotechniczne.",
                                    fontSize = 12.sp,
                                    color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.6f)
                                )
                            }

                            items(vocabList.size) { index ->
                                val item = vocabList[index]
                                Card(
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(14.dp),
                                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                    border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant)
                                ) {
                                    Column(modifier = Modifier.padding(14.dp)) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Column {
                                                Text(text = item.word, fontSize = 16.sp, fontWeight = FontWeight.Bold, color = LingoPrimary)
                                                Text(text = "${item.partOfSpeech} • ${item.translation}", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f))
                                            }
                                            IconButton(
                                                onClick = { speechHelper.speak(item.word, activeStory.language, activeStory.difficulty) },
                                                modifier = Modifier.size(36.dp)
                                            ) {
                                                Icon(imageVector = Icons.Default.VolumeUp, contentDescription = "Głos", tint = LingoPrimary)
                                            }
                                        }
                                        Spacer(modifier = Modifier.height(8.dp))
                                        Surface(
                                            shape = RoundedCornerShape(10.dp),
                                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Column(modifier = Modifier.padding(10.dp)) {
                                                Row(
                                                    modifier = Modifier.fillMaxWidth(),
                                                    horizontalArrangement = Arrangement.SpaceBetween,
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    Text(
                                                        text = item.contextSentence,
                                                        fontSize = 13.sp,
                                                        fontStyle = FontStyle.Italic,
                                                        fontWeight = FontWeight.Medium,
                                                        color = MaterialTheme.colorScheme.onSurface,
                                                        modifier = Modifier.weight(1f)
                                                    )
                                                    IconButton(
                                                        onClick = { speechHelper.speak(item.contextSentence, activeStory.language, activeStory.difficulty) },
                                                        modifier = Modifier.size(28.dp)
                                                    ) {
                                                        Icon(
                                                            imageVector = Icons.Default.VolumeUp,
                                                            contentDescription = "Odsłuchaj zdanie",
                                                            tint = LingoPrimary,
                                                            modifier = Modifier.size(16.dp)
                                                        )
                                                    }
                                                }
                                                
                                                val sentenceTranslation = item.contextSentenceTranslation
                                                if (!sentenceTranslation.isNullOrBlank()) {
                                                    Spacer(modifier = Modifier.height(6.dp))
                                                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                                                    Spacer(modifier = Modifier.height(6.dp))
                                                    Text(
                                                        text = "Polskie tłumaczenie: $sentenceTranslation",
                                                        fontSize = 11.sp,
                                                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                                                    )
                                                } else {
                                                    // In case of old stories without translation, we allow translating the sentence on the fly using Gemini!
                                                    val isTranslatingSentence = remember { mutableStateOf(false) }
                                                    val loadedTranslation = remember { mutableStateOf("") }
                                                    
                                                    if (loadedTranslation.value.isNotBlank()) {
                                                        Spacer(modifier = Modifier.height(6.dp))
                                                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                                                        Spacer(modifier = Modifier.height(6.dp))
                                                        Text(
                                                            text = "Tłumaczenie PL: ${loadedTranslation.value}",
                                                            fontSize = 11.sp,
                                                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                                                        )
                                                    } else {
                                                        Spacer(modifier = Modifier.height(4.dp))
                                                        TextButton(
                                                            onClick = {
                                                                isTranslatingSentence.value = true
                                                                coroutineScope.launch {
                                                                    try {
                                                                        val result = com.example.data.api.TutorAiService.translateSingleWord(
                                                                            item.contextSentence,
                                                                            item.contextSentence,
                                                                            activeStory.language
                                                                        )
                                                                        loadedTranslation.value = result.translation
                                                                    } catch (e: Exception) {
                                                                        loadedTranslation.value = "Nie udało się przetłumaczyć."
                                                                    } finally {
                                                                        isTranslatingSentence.value = false
                                                                    }
                                                                }
                                                            },
                                                            modifier = Modifier.align(Alignment.End),
                                                            contentPadding = PaddingValues(0.dp)
                                                        ) {
                                                            if (isTranslatingSentence.value) {
                                                                CircularProgressIndicator(modifier = Modifier.size(12.dp), strokeWidth = 1.dp)
                                                            } else {
                                                                Text("Tłumacz zdanie 🌐", fontSize = 10.sp)
                                                            }
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                        Spacer(modifier = Modifier.height(10.dp))
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            val isAdded = remember { mutableStateOf(false) }
                                            OutlinedButton(
                                                onClick = {
                                                    viewModel.saveStoryWordToVocabulary(item.word, item.translation, activeStory.language, item.contextSentence)
                                                    isAdded.value = true
                                                    Toast.makeText(context, "Słówko zapisane w słowniku!", Toast.LENGTH_SHORT).show()
                                                },
                                                modifier = Modifier.weight(1f),
                                                shape = RoundedCornerShape(8.dp),
                                                enabled = !isAdded.value,
                                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                                            ) {
                                                Icon(imageVector = if (isAdded.value) Icons.Default.Check else Icons.Default.Add, contentDescription = null, modifier = Modifier.size(14.dp))
                                                Spacer(modifier = Modifier.width(4.dp))
                                                Text(if (isAdded.value) "Zapisano" else "Słownik", fontSize = 11.sp)
                                            }

                                            Button(
                                                onClick = {
                                                    viewModel.generateAndSaveMnemonic(item.word, activeStory.language)
                                                    Toast.makeText(context, "Generowanie mnemotechniki przez AI...", Toast.LENGTH_SHORT).show()
                                                },
                                                modifier = Modifier.weight(1f),
                                                colors = ButtonDefaults.buttonColors(containerColor = LingoSecondary),
                                                shape = RoundedCornerShape(8.dp),
                                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                                            ) {
                                                Text("🧠 Skojarzenie AI", fontSize = 11.sp)
                                            }
                                        }
                                    }
                                }
                            }

                            item {
                                Spacer(modifier = Modifier.height(60.dp))
                            }
                        }
                    }
                } else if (activeStoryStep.value == 2) {
                    // --- STAGE 3: GRAMATYKA (GRAMMAR IN CONTEXT) ---
                    if (activeStory.grammarExplanation.isBlank() || activeStory.grammarExplanation == "Gramatyka w kontekście uczy się bezpośrednio z tekstu.") {
                        LazyColumn(
                            modifier = Modifier.weight(1f).fillMaxWidth(),
                            verticalArrangement = Arrangement.Center,
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            item {
                                Card(
                                    modifier = Modifier.fillMaxWidth().padding(16.dp),
                                    shape = RoundedCornerShape(16.dp)
                                ) {
                                    Column(
                                        modifier = Modifier.padding(24.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        Text("✨ Metodologia StoryLearning®", fontWeight = FontWeight.Bold, fontSize = 16.sp)
                                        Text(
                                            "To opowiadanie nie ma jeszcze zaimportowanych lekcji gramatyki w kontekście. Pozwól AI przeanalizować tekst i wyciągnąć kluczowe zasady!",
                                            fontSize = 13.sp,
                                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f),
                                            textAlign = TextAlign.Center
                                        )
                                        Button(
                                            onClick = { viewModel.upgradeStoryToStoryLearning(activeStory) },
                                            colors = ButtonDefaults.buttonColors(containerColor = LingoPrimary)
                                        ) {
                                            Text("Wygeneruj Lekcję Gramatyki 🚀")
                                        }
                                    }
                                }
                            }
                        }
                    } else {
                        LazyColumn(
                            modifier = Modifier.weight(1f).fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(16.dp)
                        ) {
                            item {
                                Text(
                                    text = "🎓 3. Gramatyka w Kontekście",
                                    fontSize = 16.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onBackground
                                )
                                Text(
                                    text = "StoryLearning® uczy gramatyki intuicyjnie na przykładach z przeczytanej historii. Oto analiza struktur z tego opowiadania:",
                                    fontSize = 12.sp,
                                    color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.6f)
                                )
                            }

                            item {
                                Card(
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(16.dp),
                                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f))
                                ) {
                                    Column(modifier = Modifier.padding(18.dp)) {
                                        Text(
                                            text = "Jak to działa w tym opowiadaniu:",
                                            fontSize = 15.sp,
                                            fontWeight = FontWeight.Black,
                                            color = LingoPrimary
                                        )
                                        Spacer(modifier = Modifier.height(12.dp))
                                        
                                        // Use the beautiful, structured grammar renderer
                                        val paragraphs = activeStory.grammarExplanation.split("\n")
                                        Column(
                                            modifier = Modifier.fillMaxWidth(),
                                            verticalArrangement = Arrangement.spacedBy(14.dp)
                                        ) {
                                            paragraphs.forEach { line ->
                                                val trimmed = line.trim()
                                                if (trimmed.isNotBlank()) {
                                                    when {
                                                        trimmed.startsWith("###") || trimmed.startsWith("##") || trimmed.startsWith("#") -> {
                                                             val headerText = trimmed.replace(Regex("^#+\\s*"), "").replace("**", "")
                                                             Spacer(modifier = Modifier.height(12.dp))
                                                             Text(
                                                                 text = headerText,
                                                                 fontSize = 18.sp,
                                                                 fontWeight = FontWeight.ExtraBold,
                                                                 color = LingoPrimary,
                                                                 modifier = Modifier.padding(bottom = 4.dp)
                                                             )
                                                        }
                                                        trimmed.startsWith("**") && trimmed.endsWith("**") -> {
                                                             val subText = trimmed.replace("**", "")
                                                             Text(
                                                                 text = subText,
                                                                 fontSize = 15.sp,
                                                                 fontWeight = FontWeight.Bold,
                                                                 color = MaterialTheme.colorScheme.secondary,
                                                                 modifier = Modifier.padding(top = 6.dp, bottom = 2.dp)
                                                             )
                                                        }
                                                        trimmed.startsWith("-") || trimmed.startsWith("*") || (trimmed.contains(".") && trimmed.substringBefore(".").toIntOrNull() != null) -> {
                                                             val isNumbered = trimmed.substringBefore(".").toIntOrNull() != null
                                                             val cleanText = if (isNumbered) {
                                                                 trimmed
                                                             } else {
                                                                 trimmed.replace(Regex("^[-*]\\s*"), "")
                                                             }
                                                             
                                                             Card(
                                                                 modifier = Modifier.fillMaxWidth(),
                                                                 shape = RoundedCornerShape(12.dp),
                                                                 colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)),
                                                                 border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f))
                                                             ) {
                                                                 Row(
                                                                     modifier = Modifier.padding(14.dp),
                                                                     verticalAlignment = Alignment.Top
                                                                 ) {
                                                                     Icon(
                                                                         imageVector = if (isNumbered) Icons.Default.CheckCircle else Icons.Default.Star,
                                                                         contentDescription = null,
                                                                         tint = LingoSecondary,
                                                                         modifier = Modifier.size(18.dp).padding(top = 2.dp)
                                                                     )
                                                                     Spacer(modifier = Modifier.width(10.dp))
                                                                     Text(
                                                                         text = cleanText,
                                                                         fontSize = 14.sp,
                                                                         lineHeight = 20.sp,
                                                                         color = MaterialTheme.colorScheme.onSurface
                                                                     )
                                                                 }
                                                             }
                                                        }
                                                        trimmed.contains("\"") || trimmed.contains("„") || trimmed.contains("“") -> {
                                                             Row(
                                                                 modifier = Modifier
                                                                     .fillMaxWidth()
                                                                     .background(MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.25f), RoundedCornerShape(8.dp))
                                                                     .padding(horizontal = 12.dp, vertical = 8.dp),
                                                                 verticalAlignment = Alignment.CenterVertically
                                                             ) {
                                                                 Box(
                                                                     modifier = Modifier
                                                                         .width(4.dp)
                                                                         .height(32.dp)
                                                                         .background(LingoSecondary, RoundedCornerShape(2.dp))
                                                                 )
                                                                 Spacer(modifier = Modifier.width(12.dp))
                                                                 Text(
                                                                     text = trimmed,
                                                                     fontSize = 14.sp,
                                                                     fontStyle = FontStyle.Italic,
                                                                     lineHeight = 20.sp,
                                                                     color = MaterialTheme.colorScheme.onSurfaceVariant
                                                                 )
                                                             }
                                                        }
                                                        else -> {
                                                             Text(
                                                                 text = trimmed,
                                                                 fontSize = 14.sp,
                                                                 lineHeight = 22.sp,
                                                                 color = MaterialTheme.colorScheme.onSurface
                                                             )
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }

                            item {
                                Spacer(modifier = Modifier.height(60.dp))
                            }
                        }
                    }
                } else if (activeStoryStep.value == 3) {
                    // --- STAGE 4: PRAKTYKA (CONVERSATION) ---
                    LazyColumn(
                        modifier = Modifier.weight(1f).fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        item {
                            Spacer(modifier = Modifier.height(10.dp))
                            Text(
                                text = "💬 4. Aktywna Konwersacja & Imersyjne Scenariusze",
                                fontSize = 18.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onBackground
                            )
                        }

                        item {
                            Card(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(16.dp),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f))
                            ) {
                                Column(
                                    modifier = Modifier.padding(18.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Chat,
                                        contentDescription = null,
                                        tint = LingoPrimary,
                                        modifier = Modifier.size(48.dp)
                                    )
                                    Spacer(modifier = Modifier.height(12.dp))
                                    Text(
                                        text = "Rozmawiaj o Opowiadaniu z AI Lektorem",
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 14.sp,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Spacer(modifier = Modifier.height(8.dp))
                                    Text(
                                        text = "Rozpocznij naturalną, niezwykle angażującą dyskusję osadzoną w fabule opowiadania. Wybierz jeden z unikalnych scenariuszy ról lub dylematów moralnych generowanych w realiach historii, aby sprawdzić swoje siły!",
                                        fontSize = 12.sp,
                                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f),
                                        textAlign = TextAlign.Center,
                                        lineHeight = 16.sp
                                    )
                                }
                            }
                        }

                        if (scenariosList.isNotEmpty()) {
                            item {
                                Card(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            viewModel.generateDynamicScenariosAndQuestions(activeStory)
                                            Toast.makeText(context, "AI generuje dodatkowe, losowe scenariusze i wyzwania gramatyczne...", Toast.LENGTH_SHORT).show()
                                        }
                                        .testTag("generate_additional_scenarios_button"),
                                    shape = RoundedCornerShape(16.dp),
                                    colors = CardDefaults.cardColors(containerColor = LingoPrimary.copy(alpha = 0.08f)),
                                    border = BorderStroke(1.dp, LingoPrimary.copy(alpha = 0.3f))
                                ) {
                                    Row(
                                        modifier = Modifier.padding(16.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Refresh,
                                            contentDescription = null,
                                            tint = LingoPrimary,
                                            modifier = Modifier.size(36.dp)
                                        )
                                        Spacer(modifier = Modifier.width(16.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = "Generator Wyzwań AI: Losuj Nowe Scenariusze 🪄",
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 14.sp,
                                                color = LingoPrimary
                                            )
                                            Spacer(modifier = Modifier.height(4.dp))
                                            Text(
                                                text = "AI wygeneruje kolejny zestaw unikalnych ról, dylematów i symulacji w realiach opowiadania, aby przetestować Twoją gramatykę w nowych kontekstach!",
                                                fontSize = 11.sp,
                                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f),
                                                lineHeight = 15.sp
                                            )
                                        }
                                    }
                                }
                            }

                            item {
                                Text(
                                    text = "Wybierz immersyjny scenariusz oparty o realia opowiadania:",
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onBackground,
                                    modifier = Modifier.padding(top = 8.dp)
                                )
                            }

                            itemsIndexed(scenariosList) { index, sc ->
                                Card(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            viewModel.startNewSession("story_${activeStory.id}_sc_${index}", sc.title, stressLevel = 0)
                                            currentTab.value = TutorTab.DASHBOARD
                                            Toast.makeText(context, "Rozpoczynanie lekcji: ${sc.title}", Toast.LENGTH_SHORT).show()
                                        }
                                        .testTag("story_scenario_card_$index"),
                                    shape = RoundedCornerShape(16.dp),
                                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                    border = BorderStroke(1.dp, LingoPrimary.copy(alpha = 0.25f))
                                ) {
                                    Row(
                                        modifier = Modifier.padding(16.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(
                                            imageVector = when (index % 3) {
                                                0 -> Icons.Default.Lightbulb
                                                1 -> Icons.Default.Person
                                                else -> Icons.Default.Star
                                            },
                                            contentDescription = null,
                                            tint = LingoPrimary,
                                            modifier = Modifier.size(36.dp)
                                        )
                                        Spacer(modifier = Modifier.width(16.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = sc.title,
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 14.sp,
                                                color = MaterialTheme.colorScheme.onSurface
                                            )
                                            Spacer(modifier = Modifier.height(4.dp))
                                            Text(
                                                text = sc.description,
                                                fontSize = 12.sp,
                                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f),
                                                lineHeight = 16.sp
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        // Default main conversation card
                        item {
                            Card(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        viewModel.startNewSession("story_${activeStory.id}", activeStory.title, stressLevel = 0)
                                        currentTab.value = TutorTab.DASHBOARD
                                        Toast.makeText(context, "Rozpoczynanie ogólnej lekcji konwersacyjnej!", Toast.LENGTH_SHORT).show()
                                    }
                                    .testTag("start_story_chat_button"),
                                shape = RoundedCornerShape(16.dp),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f))
                            ) {
                                Row(
                                    modifier = Modifier.padding(16.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Book,
                                        contentDescription = null,
                                        tint = LingoSecondary,
                                        modifier = Modifier.size(36.dp)
                                    )
                                    Spacer(modifier = Modifier.width(16.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "Scenariusz Główny: Rozmowa Ogólna",
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 14.sp,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        Spacer(modifier = Modifier.height(4.dp))
                                        Text(
                                            text = "Omawiaj fabułę i słownictwo bezpośrednio z lektorem Lingo bez dodatkowego kontekstu ról czy dylematów.",
                                            fontSize = 12.sp,
                                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f),
                                            lineHeight = 16.sp
                                        )
                                    }
                                }
                            }
                        }

                        if (scenariosList.isEmpty()) {
                            item {
                                Card(
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(16.dp),
                                    colors = CardDefaults.cardColors(containerColor = LingoPrimary.copy(alpha = 0.05f)),
                                    border = BorderStroke(1.dp, LingoPrimary.copy(alpha = 0.15f))
                                ) {
                                    Column(
                                        modifier = Modifier.padding(16.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally
                                    ) {
                                        Text(
                                            text = "Chcesz więcej wyzwań? 🚀",
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 14.sp,
                                            color = LingoPrimary
                                        )
                                        Spacer(modifier = Modifier.height(6.dp))
                                        Text(
                                            text = "Ulepsz to opowiadanie do pełnej wersji StoryLearning® (metodologia nowej generacji), aby odblokować unikalne scenariusze ról i dylematów moralnych!",
                                            fontSize = 12.sp,
                                            textAlign = TextAlign.Center,
                                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.8f),
                                            lineHeight = 16.sp
                                        )
                                        Spacer(modifier = Modifier.height(12.dp))
                                        Button(
                                            onClick = { viewModel.upgradeStoryToStoryLearning(activeStory) },
                                            colors = ButtonDefaults.buttonColors(containerColor = LingoPrimary)
                                        ) {
                                            Text("Ulepsz opowiadanie 🤖")
                                        }
                                    }
                                }
                            }
                        }
                    }
                } else if (activeStoryStep.value == 4) {
                    // --- STAGE 5: KONSOLIDACJA (QUIZ) ---
                    if (questionsList.isEmpty()) {
                        LazyColumn(
                            modifier = Modifier.weight(1f).fillMaxWidth(),
                            verticalArrangement = Arrangement.Center,
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            item {
                                Card(
                                    modifier = Modifier.fillMaxWidth().padding(16.dp),
                                    shape = RoundedCornerShape(16.dp)
                                ) {
                                    Column(
                                        modifier = Modifier.padding(24.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        Text("✨ Metodologia StoryLearning®", fontWeight = FontWeight.Bold, fontSize = 16.sp)
                                        Text(
                                            "To opowiadanie nie ma jeszcze pytań utrwalających. Pozwól AI przeanalizować historię i stworzyć dla Ciebie quiz!",
                                            fontSize = 13.sp,
                                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f),
                                            textAlign = TextAlign.Center
                                        )
                                        Button(
                                            onClick = { viewModel.upgradeStoryToStoryLearning(activeStory) },
                                            colors = ButtonDefaults.buttonColors(containerColor = LingoPrimary)
                                        ) {
                                            Text("Wygeneruj Quiz 🚀")
                                        }
                                    }
                                }
                            }
                        }
                    } else {
                        LazyColumn(
                            modifier = Modifier.weight(1f).fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(16.dp)
                        ) {
                            item {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "🏆 5. Konsolidacja wiedzy",
                                            fontSize = 16.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.onBackground
                                        )
                                        Text(
                                            text = "Zweryfikuj swoje zrozumienie tekstu. Każda odpowiedź zawiera pełne wyjaśnienie gramatyczno-leksykalne.",
                                            fontSize = 12.sp,
                                            color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.6f)
                                        )
                                    }
                                    
                                    Button(
                                        onClick = {
                                            viewModel.generateDynamicScenariosAndQuestions(activeStory)
                                            Toast.makeText(context, "Generowanie dodatkowych pytań weryfikacyjnych...", Toast.LENGTH_SHORT).show()
                                        },
                                        colors = ButtonDefaults.buttonColors(containerColor = LingoPrimary.copy(alpha = 0.1f), contentColor = LingoPrimary),
                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                        modifier = Modifier.testTag("generate_more_questions_btn")
                                    ) {
                                        Icon(imageVector = Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("Więcej pytań 🪄", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                    }
                                }
                            }

                            if (currentQuestionIndex.value < questionsList.size) {
                                val questionItem = questionsList[currentQuestionIndex.value]
                                item {
                                    Card(
                                        modifier = Modifier.fillMaxWidth(),
                                        shape = RoundedCornerShape(16.dp),
                                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f))
                                    ) {
                                        Column(modifier = Modifier.padding(16.dp)) {
                                            Text(
                                                text = "Pytanie ${currentQuestionIndex.value + 1} z ${questionsList.size}",
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = LingoPrimary
                                            )
                                            Spacer(modifier = Modifier.height(6.dp))
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Text(
                                                    text = questionItem.question,
                                                    fontSize = 15.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = MaterialTheme.colorScheme.onSurface,
                                                    modifier = Modifier.weight(1f)
                                                )
                                                IconButton(
                                                    onClick = { speechHelper.speak(questionItem.question, activeStory.language, activeStory.difficulty) },
                                                    modifier = Modifier.size(36.dp)
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Default.VolumeUp,
                                                        contentDescription = "Odsłuchaj pytanie",
                                                        tint = LingoPrimary,
                                                        modifier = Modifier.size(20.dp)
                                                    )
                                                }
                                            }
                                            Spacer(modifier = Modifier.height(16.dp))

                                            questionItem.options.forEachIndexed { optIndex, option ->
                                                val isSelected = selectedOptionIndex.value == optIndex
                                                val optionColor = if (isAnswerSubmitted.value) {
                                                    if (optIndex == questionItem.answerIndex) {
                                                        LingoSuccessGreen.copy(alpha = 0.15f)
                                                    } else if (isSelected) {
                                                        MaterialTheme.colorScheme.error.copy(alpha = 0.15f)
                                                    } else {
                                                        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)
                                                    }
                                                } else {
                                                    if (isSelected) LingoPrimary.copy(alpha = 0.1f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)
                                                }

                                                val optionBorderColor = if (isAnswerSubmitted.value) {
                                                    if (optIndex == questionItem.answerIndex) LingoSuccessGreen else if (isSelected) MaterialTheme.colorScheme.error else Color.Transparent
                                                } else {
                                                    if (isSelected) LingoPrimary else Color.Transparent
                                                }

                                                Card(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .padding(vertical = 4.dp)
                                                        .clickable(enabled = !isAnswerSubmitted.value) { selectedOptionIndex.value = optIndex },
                                                    shape = RoundedCornerShape(10.dp),
                                                    colors = CardDefaults.cardColors(containerColor = optionColor),
                                                    border = BorderStroke(1.dp, optionBorderColor)
                                                ) {
                                                    Row(
                                                        modifier = Modifier.padding(14.dp),
                                                        verticalAlignment = Alignment.CenterVertically
                                                    ) {
                                                        RadioButton(
                                                            selected = isSelected,
                                                            onClick = { if (!isAnswerSubmitted.value) selectedOptionIndex.value = optIndex },
                                                            enabled = !isAnswerSubmitted.value,
                                                            colors = RadioButtonDefaults.colors(selectedColor = LingoPrimary)
                                                        )
                                                        Spacer(modifier = Modifier.width(8.dp))
                                                        Text(text = option, fontSize = 14.sp)
                                                    }
                                                }
                                            }

                                            if (isAnswerSubmitted.value) {
                                                Spacer(modifier = Modifier.height(12.dp))
                                                Surface(
                                                    shape = RoundedCornerShape(10.dp),
                                                    color = LingoPrimary.copy(alpha = 0.05f),
                                                    modifier = Modifier.fillMaxWidth()
                                                ) {
                                                    Column(modifier = Modifier.padding(10.dp)) {
                                                        Text("Wyjasnienie PL:", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = LingoPrimary)
                                                        Spacer(modifier = Modifier.height(4.dp))
                                                        Text(text = questionItem.explanation, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurface)
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }

                                item {
                                    if (!isAnswerSubmitted.value) {
                                        Button(
                                            onClick = {
                                                if (selectedOptionIndex.value != null) {
                                                    isAnswerSubmitted.value = true
                                                    if (selectedOptionIndex.value == questionItem.answerIndex) {
                                                        score.value += 1
                                                    }
                                                }
                                            },
                                            modifier = Modifier.fillMaxWidth(),
                                            enabled = selectedOptionIndex.value != null,
                                            colors = ButtonDefaults.buttonColors(containerColor = LingoPrimary),
                                            shape = RoundedCornerShape(12.dp)
                                        ) {
                                            Text("Zatwierdź odpowiedź")
                                        }
                                    } else {
                                        Button(
                                            onClick = {
                                                currentQuestionIndex.value += 1
                                                selectedOptionIndex.value = null
                                                isAnswerSubmitted.value = false
                                            },
                                            modifier = Modifier.fillMaxWidth(),
                                            colors = ButtonDefaults.buttonColors(containerColor = LingoPrimary),
                                            shape = RoundedCornerShape(12.dp)
                                        ) {
                                            Text(if (currentQuestionIndex.value == questionsList.size - 1) "Zakończ quiz" else "Następne pytanie")
                                        }
                                    }
                                }
                            } else {
                                // Quiz Finished Results Card
                                item {
                                    Card(
                                        modifier = Modifier.fillMaxWidth(),
                                        shape = RoundedCornerShape(16.dp),
                                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f))
                                    ) {
                                        Column(
                                            modifier = Modifier.padding(24.dp),
                                            horizontalAlignment = Alignment.CenterHorizontally,
                                            verticalArrangement = Arrangement.spacedBy(12.dp)
                                        ) {
                                            Text("🎉 Quiz Zakończony!", fontWeight = FontWeight.Bold, fontSize = 18.sp, color = LingoPrimary)
                                            Text(
                                                text = "Twój Wynik: ${score.value} / ${questionsList.size}",
                                                fontWeight = FontWeight.Black,
                                                fontSize = 24.sp,
                                                color = MaterialTheme.colorScheme.onSurface
                                            )
                                            Text(
                                                text = when {
                                                    score.value == questionsList.size -> "Genialnie! W pełni rozumiesz tekst i gramatykę tego opowiadania!"
                                                    score.value >= questionsList.size / 2 -> "Bardzo dobrze! Masz dobre wyczucie tekstu."
                                                    else -> "Dobry początek. Przeczytaj opowiadanie jeszcze raz (Krok 1) i przeanalizuj słówka (Krok 2)!"
                                                },
                                                fontSize = 13.sp,
                                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f),
                                                textAlign = TextAlign.Center
                                            )

                                            Button(
                                                onClick = {
                                                    currentQuestionIndex.value = 0
                                                    selectedOptionIndex.value = null
                                                    isAnswerSubmitted.value = false
                                                    score.value = 0
                                                },
                                                colors = ButtonDefaults.buttonColors(containerColor = LingoPrimary),
                                                shape = RoundedCornerShape(12.dp)
                                            ) {
                                                Text("Spróbuj ponownie 🔄")
                                            }
                                        }
                                    }
                                }
                            }

                            item {
                                Spacer(modifier = Modifier.height(60.dp))
                            }
                        }
                    }
                }
            }

            if (isGeneratingStory) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.4f))
                        .clickable(enabled = false) { /* stop propagation */ },
                    contentAlignment = Alignment.Center
                ) {
                    Card(
                        modifier = Modifier.padding(24.dp),
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        elevation = CardDefaults.cardElevation(defaultElevation = 8.dp)
                    ) {
                        Column(
                            modifier = Modifier.padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(16.dp)
                        ) {
                            CircularProgressIndicator(
                                color = LingoPrimary,
                                modifier = Modifier.size(48.dp)
                            )
                            Text(
                                text = "Lingo AI pracuje... 🪄",
                                fontWeight = FontWeight.Bold,
                                fontSize = 16.sp,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "Trwa dynamiczne generowanie oraz konsolidacja nowych pytań gramatycznych i immersyjnych scenariuszy ról osadzonych w realiach opowiadania. Zaraz rozpoczniemy!",
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f),
                                textAlign = TextAlign.Center,
                                lineHeight = 16.sp
                            )
                        }
                    }
                }
            }
        }
    }

    // --- Floating Translator Panel overlay ---
    if (isTranslatingWord || wordTranslation != null) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.3f))
                .clickable { viewModel.clearWordTranslation() }
        ) {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .fillMaxHeight(0.85f)
                    .align(Alignment.BottomCenter)
                    .clickable(enabled = false) { /* stop propagation */ }
                    .padding(16.dp),
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 8.dp)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(20.dp)
                ) {
                    // Panel Header
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Default.Book,
                                contentDescription = null,
                                tint = LingoPrimary,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Tłumacz kontekstowy AI",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = LingoPrimary
                            )
                        }
                        IconButton(
                            onClick = { viewModel.clearWordTranslation() },
                            modifier = Modifier.size(28.dp)
                        ) {
                            Icon(imageVector = Icons.Default.Close, contentDescription = "Zamknij", modifier = Modifier.size(18.dp))
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    if (isTranslatingWord) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 20.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            CircularProgressIndicator(color = LingoPrimary, modifier = Modifier.size(32.dp))
                            Spacer(modifier = Modifier.height(12.dp))
                            Text("AI analizuje słowo w zdaniu...", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f))
                        }
                    } else if (wordTranslation != null) {
                        Column {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = clickedWord.value,
                                    fontSize = 18.sp,
                                    fontWeight = FontWeight.Black,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = MaterialTheme.colorScheme.secondaryContainer
                                ) {
                                    Text(
                                        text = wordTranslation.partOfSpeech,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.height(8.dp))

                            // Main translation
                            Text(
                                text = wordTranslation.translation,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold,
                                color = LingoPrimary
                            )

                            Spacer(modifier = Modifier.height(6.dp))

                            // Context explanation
                            Text(
                                text = wordTranslation.polishExplanation,
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.8f),
                                lineHeight = 16.sp
                            )

                            if (!wordTranslation.contextUsageExplanation.isNullOrBlank()) {
                                Spacer(modifier = Modifier.height(12.dp))
                                Card(
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(12.dp),
                                    colors = CardDefaults.cardColors(containerColor = LingoPrimary.copy(alpha = 0.05f)),
                                    border = BorderStroke(1.dp, LingoPrimary.copy(alpha = 0.15f))
                                ) {
                                    Column(modifier = Modifier.padding(12.dp)) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Icon(
                                                imageVector = Icons.Default.School,
                                                contentDescription = null,
                                                tint = LingoPrimary,
                                                modifier = Modifier.size(16.dp)
                                            )
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text(
                                                text = "Dlaczego użyto w tym kontekście?",
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.ExtraBold,
                                                color = LingoPrimary
                                            )
                                        }
                                        Spacer(modifier = Modifier.height(6.dp))
                                        Text(
                                            text = wordTranslation.contextUsageExplanation,
                                            fontSize = 11.sp,
                                            lineHeight = 15.sp,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                    }
                                }
                            }

                            if (wordTranslation.alternativeMeanings.isNotEmpty()) {
                                Spacer(modifier = Modifier.height(10.dp))
                                Text(
                                    text = "Alternatywne znaczenia:",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f)
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                androidx.compose.foundation.layout.FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    wordTranslation.alternativeMeanings.forEach { alt ->
                                        Surface(
                                            shape = RoundedCornerShape(6.dp),
                                            color = MaterialTheme.colorScheme.surfaceVariant,
                                            border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant)
                                        ) {
                                            Text(
                                                text = alt,
                                                fontSize = 10.sp,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                            )
                                        }
                                    }
                                }
                            }

                            Spacer(modifier = Modifier.height(16.dp))

                            // Buttons: Save to Vocabulary and Generate Mnemonic
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                // Save to Vocabulary button
                                val isSaved = remember { mutableStateOf(false) }
                                OutlinedButton(
                                    onClick = {
                                        viewModel.saveStoryWordToVocabulary(
                                            clickedWord.value,
                                            wordTranslation.translation,
                                            activeStory?.language ?: "",
                                            clickedSentence.value
                                        )
                                        isSaved.value = true
                                        android.widget.Toast.makeText(context, "Słówko zapisane w Twoim słowniku!", android.widget.Toast.LENGTH_SHORT).show()
                                    },
                                    modifier = Modifier.weight(1f),
                                    shape = RoundedCornerShape(12.dp),
                                    enabled = !isSaved.value
                                ) {
                                    Icon(
                                        imageVector = if (isSaved.value) Icons.Default.Check else Icons.Default.Add,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(if (isSaved.value) "Zapisano" else "Do Słownika", fontSize = 11.sp)
                                }

                                // Mnemonic button
                                Button(
                                    onClick = {
                                        viewModel.generateAndSaveMnemonic(clickedWord.value, activeStory?.language ?: "")
                                        android.widget.Toast.makeText(context, "Generowanie mnemotechniki przez AI...", android.widget.Toast.LENGTH_SHORT).show()
                                    },
                                    modifier = Modifier.weight(1.2f),
                                    colors = ButtonDefaults.buttonColors(containerColor = LingoPrimary),
                                    shape = RoundedCornerShape(12.dp)
                                ) {
                                    Text("🧠 Skojarzenie AI", fontSize = 11.sp)
                                }
                            }

                            // Show Mnemonic if generated during translation session!
                            if (generatedMnemonic != null) {
                                Spacer(modifier = Modifier.height(12.dp))
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = LingoSecondary.copy(alpha = 0.08f),
                                    border = BorderStroke(1.dp, LingoSecondary.copy(alpha = 0.15f))
                                ) {
                                    Column(modifier = Modifier.padding(10.dp)) {
                                        Text(
                                            text = "Mnemotechnika dla słówka:",
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = LingoSecondary
                                        )
                                        Spacer(modifier = Modifier.height(4.dp))
                                        Text(
                                            text = generatedMnemonic,
                                            fontSize = 11.sp,
                                            lineHeight = 15.sp,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun MnemonicGeneratorTab(
    viewModel: TutorViewModel,
    mnemonics: List<Mnemonic>,
    isGenerating: Boolean,
    generatedResult: String?,
    goal: UserGoal?
) {
    val context = LocalContext.current
    val wordInput = remember { mutableStateOf("") }
    val selectedLang = remember { mutableStateOf(goal?.targetLanguage ?: "Spanish") }
    val languages = listOf("English", "Spanish", "German", "French", "Italian", "Polish")

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Title banner
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(LingoSecondary.copy(alpha = 0.15f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.Memory,
                        contentDescription = null,
                        tint = LingoSecondary,
                        modifier = Modifier.size(24.dp)
                    )
                }
                Column {
                    Text(
                        text = "Generator Mnemotechnik",
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        text = "Zapamiętuj trudne słówka za pomocą skojarzeń i zabawnych historii",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.6f)
                    )
                }
            }
        }

        // Mnemonic Creator Form
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        text = "Stwórz nowe skojarzenie przez AI",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    
                    Spacer(modifier = Modifier.height(12.dp))

                    OutlinedTextField(
                        value = wordInput.value,
                        onValueChange = { wordInput.value = it },
                        label = { Text("Wpisz słówko lub całe zdanie") },
                        placeholder = { Text("np. embarrassed lub embarazada") },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("mnemonic_word_input"),
                        shape = RoundedCornerShape(12.dp),
                        singleLine = true
                    )

                    Spacer(modifier = Modifier.height(12.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(modifier = Modifier.weight(1f)) {
                            val expanded = remember { mutableStateOf(false) }
                            OutlinedButton(
                                onClick = { expanded.value = true },
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Text("Język: ${selectedLang.value}", fontSize = 12.sp)
                            }
                            DropdownMenu(
                                expanded = expanded.value,
                                onDismissRequest = { expanded.value = false }
                            ) {
                                languages.forEach { lang ->
                                    DropdownMenuItem(
                                        text = { Text(lang) },
                                        onClick = {
                                            selectedLang.value = lang
                                            expanded.value = false
                                        }
                                    )
                                }
                            }
                        }

                        Button(
                            onClick = {
                                if (wordInput.value.isBlank()) {
                                    android.widget.Toast.makeText(context, "Najpierw wpisz słówko lub zdanie!", android.widget.Toast.LENGTH_SHORT).show()
                                } else {
                                    viewModel.generateAndSaveMnemonic(wordInput.value, selectedLang.value)
                                }
                            },
                            modifier = Modifier
                                .weight(1.2f)
                                .testTag("generate_mnemonic_button"),
                            colors = ButtonDefaults.buttonColors(containerColor = LingoPrimary),
                            shape = RoundedCornerShape(12.dp),
                            enabled = !isGenerating
                        ) {
                            if (isGenerating) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    color = Color.White,
                                    strokeWidth = 2.dp
                                )
                            } else {
                                Text("Wygeneruj 🧠", fontSize = 12.sp)
                            }
                        }
                    }

                    if (generatedResult != null) {
                        Spacer(modifier = Modifier.height(16.dp))
                        
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.25f),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.15f))
                        ) {
                            Column(modifier = Modifier.padding(14.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "Wygenerowane Skojarzenie:",
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                    IconButton(
                                        onClick = { viewModel.clearGeneratedMnemonic() },
                                        modifier = Modifier.size(24.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Close,
                                            contentDescription = "Clear",
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.height(8.dp))
                                Text(
                                    text = generatedResult,
                                    fontSize = 13.sp,
                                    lineHeight = 18.sp,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }
                }
            }
        }

        // Saved Mnemonics List Header
        item {
            Text(
                text = "Twój Słownik Skojarzeń (${mnemonics.size})",
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onBackground
            )
        }

        if (mnemonics.isEmpty()) {
            item {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 10.dp),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f))
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "💡 Brak zapisanych skojarzeń",
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = "Wpisz trudne słówko u góry i kliknij Wygeneruj, aby AI stworzyło dla Ciebie genialną mnemotechnikę!",
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                            lineHeight = 16.sp
                        )
                    }
                }
            }
        } else {
            items(mnemonics.size) { index ->
                val mnemonic = mnemonics[index]
                MnemonicItemCard(
                    mnemonic = mnemonic,
                    onDelete = { viewModel.deleteMnemonic(mnemonic.id) }
                )
            }
        }
    }
}

@Composable
fun MnemonicItemCard(
    mnemonic: Mnemonic,
    onDelete: () -> Unit
) {
    val isExpanded = remember { mutableStateOf(false) }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("mnemonic_card_${mnemonic.id}"),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = mnemonic.wordOrPhrase,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold,
                            color = LingoPrimary
                        )
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = MaterialTheme.colorScheme.secondaryContainer
                        ) {
                            Box(modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)) {
                                Text(
                                    text = mnemonic.language,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer
                                )
                            }
                        }
                    }
                }
                
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    IconButton(onClick = { isExpanded.value = !isExpanded.value }) {
                        Text(
                            text = if (isExpanded.value) "▲" else "▼",
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    IconButton(onClick = onDelete) {
                        Icon(
                            imageVector = Icons.Default.Delete,
                            contentDescription = "Usuń skojarzenie",
                            tint = MaterialTheme.colorScheme.error.copy(alpha = 0.8f)
                        )
                    }
                }
            }

            if (isExpanded.value) {
                Spacer(modifier = Modifier.height(8.dp))
                Spacer(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(1.dp)
                        .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f))
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = mnemonic.association,
                    fontSize = 13.sp,
                    lineHeight = 18.sp,
                    color = MaterialTheme.colorScheme.onSurface
                )
            } else {
                // Short preview of the association
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = mnemonic.association.take(120) + if (mnemonic.association.length > 120) "..." else "",
                    fontSize = 12.sp,
                    lineHeight = 16.sp,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                )
            }
        }
    }
}

// ==========================================
// INTERACTIVE TALIA MNEMOFISZEK COMPONENTS
// ==========================================

@Composable
fun MnemoCardsTab(viewModel: TutorViewModel, speechHelper: TutorSpeechHelper) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    
    val vocabulary by viewModel.allVocabulary.collectAsStateWithLifecycle(emptyList())
    val mnemonics by viewModel.allMnemonics.collectAsStateWithLifecycle(emptyList())
    val isGeneratingMnemonic by viewModel.isGeneratingMnemonic.collectAsStateWithLifecycle()
    
    var filterSelected by remember { mutableStateOf(0) } // 0 = Wszystkie, 1 = Posiada Mnemofiszkę, 2 = Brak Mnemofiszki
    var searchQuery by remember { mutableStateOf("") }
    
    // Memory Science Tips for loading state
    val memoryTips = listOf(
        "Mózg zapamiętuje absurdalne, dziwne i śmieszne obrazy o 400% szybciej niż suche fakty!",
        "Fiszki z kontekstem sytuacyjnym uczą Cię, kiedy użyć słowa, a nie tylko jak je przetłumaczyć.",
        "Aktywne przypominanie sobie odpowiedzi (Recall) zmusza mózg do budowania silniejszych ścieżek neuronowych.",
        "Metoda powtórek rozłożonych w czasie (SRS) podaje słowa tuż przed tym, jak zaczniesz je zapominać.",
        "Skojarzenia brzmieniowe (np. awkward -> 'A, kocur!') tworzą hak pamięciowy ułatwiający natychmiastowe odnalezienie słowa."
    )
    val activeMemoryTipIndex = remember { mutableStateOf(0) }
    
    LaunchedEffect(isGeneratingMnemonic) {
        if (isGeneratingMnemonic) {
            // Pick a random tip when generation starts
            activeMemoryTipIndex.value = (memoryTips.indices).random()
        }
    }
    
    // Filtered vocabulary list
    val filteredVocabulary = remember(vocabulary, mnemonics, filterSelected, searchQuery) {
        vocabulary.filter { vocab ->
            val hasMnemonic = mnemonics.any { m -> m.wordOrPhrase.equals(vocab.word, ignoreCase = true) }
            val matchesFilter = when (filterSelected) {
                1 -> hasMnemonic
                2 -> !hasMnemonic
                else -> true
            }
            val matchesSearch = vocab.word.contains(searchQuery, ignoreCase = true) || 
                                vocab.translation.contains(searchQuery, ignoreCase = true)
            matchesFilter && matchesSearch
        }
    }
    
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        contentPadding = PaddingValues(bottom = 120.dp, top = 16.dp)
    ) {
        // --- Header Banner ---
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = LingoPrimary.copy(alpha = 0.08f)),
                border = BorderStroke(1.dp, LingoPrimary.copy(alpha = 0.15f))
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.School,
                            contentDescription = null,
                            tint = LingoPrimary,
                            modifier = Modifier.size(24.dp)
                        )
                        Text(
                            text = "Interaktywna Talia Mnemofiszek (SRS)",
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold,
                            color = LingoPrimary
                        )
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "Suche tłumaczenia szybko uciekają z pamięci. Nasze Mnemofiszki łączą słowo z barwną, śmieszną sceną (Mnemobrazkiem), kontekstem sytuacyjnym i systemem inteligentnych powtórek rozłożonych w czasie.",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.8f),
                        lineHeight = 16.sp
                    )
                }
            }
        }
        
        if (vocabulary.isEmpty()) {
            // --- Onboarding / Empty State ---
            item {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 12.dp),
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                ) {
                    Column(
                        modifier = Modifier
                            .padding(24.dp)
                            .fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        Text("👋 Witaj w świecie efektywnej nauki!", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = LingoPrimary, textAlign = TextAlign.Center)
                        
                        Text(
                            text = "Nie ucz się na pamięć nudnych słówek jak „awkward = niezręczny”. Zobacz, dlaczego nasza metoda działa:",
                            fontSize = 13.sp,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f),
                            textAlign = TextAlign.Center
                        )
                        
                        Column(
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text("🧠", fontSize = 18.sp)
                                Text("Kontekst sytuacyjny — poznasz całe zdanie i prawdziwe użycie słowa.", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurface)
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text("🤪", fontSize = 18.sp)
                                Text("Skojarzenie — dziwne, absurdalne lub zabawne, idealnie dopasowane do polskiego brzmienia.", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurface)
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text("🖼️", fontSize = 18.sp)
                                Text("Mnemobrazki — kolorowe ikony ułatwiające natychmiastowe przywołanie słowa z głowy.", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurface)
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text("🔄", fontSize = 18.sp)
                                Text("Aktywne przypominanie i algorytm SRS — powtórki dopasowane do Twojej krzywej zapominania.", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurface)
                            }
                        }
                        
                        Spacer(modifier = Modifier.height(8.dp))
                        
                        Button(
                            onClick = {
                                viewModel.populateLegendarySamples()
                                Toast.makeText(context, "Załadowano 5 legendarnych mnemofiszek! 🎉", Toast.LENGTH_LONG).show()
                            },
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = LingoPrimary)
                        ) {
                            Icon(imageVector = Icons.Default.Add, contentDescription = null)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Załaduj 5 Legendarnych Mnemofiszek")
                        }
                    }
                }
            }
        } else {
            // --- Deck Stats & Filters ---
            item {
                val wordsWithMnemonicCount = vocabulary.count { v -> 
                    mnemonics.any { m -> m.wordOrPhrase.equals(v.word, ignoreCase = true) } 
                }
                
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.2f))
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text("Postęp Twojej Talii", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(
                                text = "$wordsWithMnemonicCount z ${vocabulary.size} słówek posiada Mnemofiszkę AI",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        
                        // Small circular progress indicator
                        Box(contentAlignment = Alignment.Center, modifier = Modifier.size(40.dp)) {
                            CircularProgressIndicator(
                                progress = if (vocabulary.isNotEmpty()) wordsWithMnemonicCount.toFloat() / vocabulary.size else 0f,
                                modifier = Modifier.fillMaxSize(),
                                color = LingoSuccessGreen,
                                strokeWidth = 4.dp,
                                trackColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f)
                            )
                            Text(
                                text = "${if (vocabulary.isNotEmpty()) (wordsWithMnemonicCount * 100 / vocabulary.size) else 0}%",
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
            }
            
            // Filters row
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    // Search box
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        modifier = Modifier.fillMaxWidth(),
                        placeholder = { Text("Szukaj słówka w słowniku...", fontSize = 13.sp) },
                        leadingIcon = { Icon(imageVector = Icons.Default.Search, contentDescription = null, modifier = Modifier.size(18.dp)) },
                        singleLine = true,
                        shape = RoundedCornerShape(10.dp),
                        textStyle = LocalTextStyle.current.copy(fontSize = 13.sp),
                        trailingIcon = {
                            if (searchQuery.isNotEmpty()) {
                                IconButton(onClick = { searchQuery = "" }, modifier = Modifier.size(24.dp)) {
                                    Icon(imageVector = Icons.Default.Close, contentDescription = null, modifier = Modifier.size(16.dp))
                                }
                            }
                        }
                    )
                    
                    // Filter Chips Row
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        listOf(
                            "Wszystkie" to 0,
                            "Z Mnemofiszką" to 1,
                            "Do zrobienia" to 2
                        ).forEach { (label, index) ->
                            val isSelected = filterSelected == index
                            Surface(
                                modifier = Modifier
                                    .weight(1f)
                                    .clickable { filterSelected = index },
                                shape = RoundedCornerShape(10.dp),
                                color = if (isSelected) LingoPrimary else MaterialTheme.colorScheme.surface,
                                border = BorderStroke(
                                    width = 1.dp,
                                    color = if (isSelected) LingoPrimary else MaterialTheme.colorScheme.outlineVariant
                                )
                            ) {
                                Text(
                                    text = label,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (isSelected) Color.White else MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.padding(vertical = 8.dp),
                                    textAlign = TextAlign.Center
                                )
                            }
                        }
                    }
                }
            }
            
            // Check if filtered list is empty
            if (filteredVocabulary.isEmpty()) {
                item {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 32.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text("🔍", fontSize = 32.sp)
                        Text(
                            text = "Brak słówek spełniających kryteria.",
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f)
                        )
                    }
                }
            } else {
                // Render vocabulary cards
                items(
                    count = filteredVocabulary.size,
                    key = { index -> filteredVocabulary[index].id }
                ) { index ->
                    val vocab = filteredVocabulary[index]
                    val mnem = mnemonics.find { it.wordOrPhrase.equals(vocab.word, ignoreCase = true) }
                    val richMnemonic = mnem?.let { parseMnemonic(it.association) }
                    
                    InteractiveMnemonicCard(
                        vocab = vocab,
                        mnemonic = mnem,
                        richMnemonic = richMnemonic,
                        viewModel = viewModel,
                        isGeneratingMnemonicGlobal = isGeneratingMnemonic,
                        memoryTip = memoryTips[activeMemoryTipIndex.value],
                        speechHelper = speechHelper
                    )
                }
            }
        }
    }
}

fun parseMnemonic(associationStr: String): com.example.data.api.RichMnemonicResponse? {
    if (!associationStr.trim().startsWith("{")) return null
    return try {
        val moshi = com.squareup.moshi.Moshi.Builder()
            .addLast(com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory())
            .build()
        val adapter = moshi.adapter(com.example.data.api.RichMnemonicResponse::class.java)
        adapter.fromJson(associationStr)
    } catch (e: Exception) {
        null
    }
}

@Composable
fun InteractiveMnemonicCard(
    vocab: Vocabulary,
    mnemonic: Mnemonic?,
    richMnemonic: com.example.data.api.RichMnemonicResponse?,
    viewModel: TutorViewModel,
    isGeneratingMnemonicGlobal: Boolean,
    memoryTip: String,
    speechHelper: TutorSpeechHelper
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    var isFlipped by remember { mutableStateOf(false) }
    var isGeneratingLocal by remember { mutableStateOf(false) }
    
    // Auto reset flip if mnemonic becomes available
    LaunchedEffect(mnemonic) {
        if (mnemonic != null) {
            isGeneratingLocal = false
        }
    }
    
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("mnemonic_card_${vocab.word.lowercase().replace(" ", "_")}"),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (isFlipped) MaterialTheme.colorScheme.surface else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f)
        ),
        border = BorderStroke(
            width = if (isFlipped) 2.dp else 1.dp,
            color = if (isFlipped) LingoPrimary.copy(alpha = 0.6f) else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = if (isFlipped) 6.dp else 1.dp)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            // Card Header (Tags & Meta)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    val flag = when (vocab.language.lowercase()) {
                        "english", "angielski" -> "🇬🇧"
                        "spanish", "hiszpański" -> "🇪🇸"
                        "german", "niemiecki" -> "🇩🇪"
                        "french", "francuski" -> "🇫🇷"
                        "italian", "włoski" -> "🇮🇹"
                        "polish", "polski" -> "🇵🇱"
                        else -> "🌍"
                    }
                    Text(text = flag, fontSize = 16.sp)
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = LingoSecondary.copy(alpha = 0.12f)
                    ) {
                        Text(
                            text = vocab.language.uppercase(),
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold,
                            color = LingoSecondary,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                    
                    // Mastery Level Indicator
                    val levelLabel = when (vocab.masteryLevel) {
                        0 -> "Nowy 🌱"
                        1 -> "W nauce 📈"
                        else -> "Opanowany 🏆"
                    }
                    val levelColor = when (vocab.masteryLevel) {
                        0 -> Color.Gray
                        1 -> LingoSecondary
                        else -> LingoSuccessGreen
                    }
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = levelColor.copy(alpha = 0.12f)
                    ) {
                        Text(
                            text = levelLabel,
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold,
                            color = levelColor,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }
                
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // Show rating warning if review is overdue
                    val isOverdue = vocab.nextReviewTimestamp <= System.currentTimeMillis()
                    if (isOverdue && mnemonic != null) {
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = Color.Red.copy(alpha = 0.1f)
                        ) {
                            Text(
                                text = "POWTÓRKA ⏳",
                                fontSize = 8.sp,
                                fontWeight = FontWeight.Black,
                                color = Color.Red,
                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
                            )
                        }
                    }
                    
                    // QUICK TRASH CAN BUTTON
                    IconButton(
                        onClick = {
                            viewModel.deleteVocabulary(vocab.id)
                            Toast.makeText(context, "Słówko trwale usunięte z bazy", Toast.LENGTH_SHORT).show()
                        },
                        modifier = Modifier.size(28.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Delete,
                            contentDescription = "Trwale usuń",
                            tint = Color.Red.copy(alpha = 0.7f),
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
            
            Spacer(modifier = Modifier.height(12.dp))
            
            if (isGeneratingMnemonicGlobal && isGeneratingLocal) {
                // --- LOADING STATE WITH SCIENTIFIC TIP ---
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    CircularProgressIndicator(color = LingoPrimary, modifier = Modifier.size(36.dp))
                    Text(
                        text = "AI tworzy Mnemobrazek...",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        color = LingoPrimary
                    )
                    
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(10.dp),
                        color = LingoPrimary.copy(alpha = 0.05f),
                        border = BorderStroke(1.dp, LingoPrimary.copy(alpha = 0.1f))
                    ) {
                        Column(modifier = Modifier.padding(10.dp)) {
                            Text(
                                text = "💡 FAKT NAUKOWY O PAMIĘCI:",
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Bold,
                                color = LingoPrimary
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = memoryTip,
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.8f),
                                lineHeight = 15.sp
                            )
                        }
                    }
                }
            } else if (mnemonic == null) {
                // --- NO MNEMONIC STATE ("Dry Word") ---
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = vocab.word,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Black,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    
                    Text(
                        text = "Suche tłumaczenie: ${vocab.translation}",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                    )
                    
                    // Context (if any)
                    if (vocab.sentenceContext.isNotBlank()) {
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(8.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                        ) {
                            Text(
                                text = "Context: ${vocab.sentenceContext}",
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(8.dp)
                            )
                        }
                    }
                    
                    Spacer(modifier = Modifier.height(4.dp))
                    
                    // Prompt advice block
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(10.dp),
                        color = Color(0xFFFEF3C7), // Light yellow warning card
                        border = BorderStroke(1.dp, Color(0xFFFCD34D))
                    ) {
                        Row(
                            modifier = Modifier.padding(10.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text("⚠️", fontSize = 16.sp)
                            Column {
                                Text(
                                    text = "Uczysz się suchego słówka! Mózg nie wie:",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color(0xFF92400E)
                                )
                                Text(
                                    text = "• Kiedy słowa użyć ani w jakiej sytuacji się pojawia.\n• Jak odnaleźć je w pamięci bez silnego skojarzenia.",
                                    fontSize = 10.sp,
                                    color = Color(0xFFB45309)
                                )
                            }
                        }
                    }
                    
                    Spacer(modifier = Modifier.height(6.dp))
                    
                    // Generate button
                    Button(
                        onClick = {
                            isGeneratingLocal = true
                            viewModel.generateAndSaveRichMnemonic(vocab.word, vocab.language) { success ->
                                if (!success) {
                                    isGeneratingLocal = false
                                    Toast.makeText(context, "Generowanie nie powiodło się. Sprawdź klucz API w Secrets.", Toast.LENGTH_LONG).show()
                                }
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = LingoPrimary)
                    ) {
                        Icon(imageVector = Icons.Default.Lightbulb, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Generuj Mnemobrazek AI (PRO)", fontSize = 12.sp)
                    }
                }
            } else {
                // --- MNEMONIC EXISTS STATE ---
                if (!isFlipped) {
                    // --- CARD FRONT (ACTIVE RECALL TESTING) ---
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "Recall Challenge!",
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = LingoSecondary
                        )
                        
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = vocab.word,
                                fontSize = 24.sp,
                                fontWeight = FontWeight.Black,
                                color = LingoPrimary,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.weight(1f, fill = false)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            IconButton(
                                onClick = { speechHelper.speak(vocab.word, vocab.language, "B1") },
                                modifier = Modifier.size(36.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.VolumeUp,
                                    contentDescription = "Odsłuchaj",
                                    tint = LingoPrimary,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                        
                        // Active testing Cloze sentence context!
                        val clozeSentence = remember(vocab.sentenceContext, vocab.word) {
                            if (vocab.sentenceContext.isBlank()) "Brak kontekstu"
                            else {
                                // Replace vocab.word (case-insensitive) with a blank slot [ ______ ]
                                val regex = "(?i)\\b${Regex.escape(vocab.word)}\\b".toRegex()
                                if (vocab.sentenceContext.contains(regex)) {
                                    vocab.sentenceContext.replace(regex, "[ ______ ]")
                                } else {
                                    // Fallback replacement of any occurrence
                                    vocab.sentenceContext.replace(vocab.word, "[ ______ ]", ignoreCase = true)
                                }
                            }
                        }
                        
                        if (clozeSentence != "Brak kontekstu") {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                                    Text(
                                        text = "Uzupełnij lukę w zdaniu:",
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
                                    )
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(
                                        text = clozeSentence,
                                        fontSize = 13.sp,
                                        fontStyle = FontStyle.Italic,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        textAlign = TextAlign.Center,
                                        lineHeight = 18.sp
                                    )
                                }
                            }
                        }
                        
                        // Show visual scene hints (emojis) if available to trigger recall!
                        val hintEmojis = richMnemonic?.emojis ?: "🧠"
                        Text(
                            text = "Wizualny impuls: $hintEmojis",
                            fontSize = 14.sp,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f)
                        )
                        
                        Spacer(modifier = Modifier.height(4.dp))
                        
                        Button(
                            onClick = { isFlipped = true },
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(10.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = LingoPrimary)
                        ) {
                            Icon(imageVector = Icons.Default.Visibility, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Pokaż odpowiedź & Mnemobrazek", fontSize = 12.sp)
                        }
                    }
                } else {
                    // --- CARD BACK (REVEALED DETAILED MNEMO-CARD) ---
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        // Word and translation header
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Text(
                                        text = vocab.word,
                                        fontSize = 22.sp,
                                        fontWeight = FontWeight.Black,
                                        color = LingoPrimary,
                                        modifier = Modifier.weight(1f, fill = false)
                                    )
                                    IconButton(
                                        onClick = { speechHelper.speak(vocab.word, vocab.language, "B1") },
                                        modifier = Modifier.size(32.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.VolumeUp,
                                            contentDescription = "Odsłuchaj",
                                            tint = LingoPrimary,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                                Text(
                                    text = "🇵🇱 ${vocab.translation}",
                                    fontSize = 16.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = LingoSuccessGreen
                                )
                            }
                            
                            IconButton(onClick = { isFlipped = false }, modifier = Modifier.size(28.dp)) {
                                Icon(imageVector = Icons.Default.Close, contentDescription = "Zwiń", tint = Color.Gray)
                            }
                        }
                        
                        Divider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                        
                        if (richMnemonic != null) {
                            // --- PARSED RICH AI MNEMONIC LAYOUT ---
                            
                            // 1. Mnemobrazek (Large emojis + descriptive image prompt text)
                            Card(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(12.dp),
                                colors = CardDefaults.cardColors(containerColor = LingoPrimary.copy(alpha = 0.05f)),
                                border = BorderStroke(1.dp, LingoPrimary.copy(alpha = 0.12f))
                            ) {
                                Column(
                                    modifier = Modifier.padding(12.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    // Huge emojis block
                                    Text(
                                        text = richMnemonic.emojis,
                                        fontSize = 32.sp,
                                        letterSpacing = 8.sp,
                                        modifier = Modifier.padding(bottom = 6.dp)
                                    )
                                    
                                    Text(
                                        text = "👁️ WYOBRAŹ SOBIE TEN OBRAZ:",
                                        fontSize = 9.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = LingoPrimary
                                    )
                                    Spacer(modifier = Modifier.height(2.dp))
                                    Text(
                                        text = richMnemonic.visualScene,
                                        fontSize = 11.sp,
                                        fontStyle = FontStyle.Italic,
                                        textAlign = TextAlign.Center,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        lineHeight = 15.sp
                                    )
                                }
                            }
                            
                            // 2. Association Box (Skojarzenie)
                            Card(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(12.dp),
                                colors = CardDefaults.cardColors(containerColor = Color(0xFFFEF3C7)), // Light amber
                                border = BorderStroke(1.dp, Color(0xFFFCD34D))
                            ) {
                                Column(modifier = Modifier.padding(12.dp)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text("🧠", fontSize = 14.sp)
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = "JAK TO SZYBKO ZAPAMIĘTAĆ?",
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = Color(0xFF92400E)
                                        )
                                    }
                                    Spacer(modifier = Modifier.height(6.dp))
                                    Text(
                                        text = richMnemonic.association,
                                        fontSize = 12.sp,
                                        color = Color(0xFF78350F),
                                        lineHeight = 16.sp
                                    )
                                }
                            }
                            
                            // 3. Context Sentence & Situation
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(
                                    text = "💡 KIEDY TEGO SŁOWA UŻYĆ?",
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f)
                                )
                                Text(
                                    text = richMnemonic.situation,
                                    fontSize = 11.sp,
                                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.8f),
                                    lineHeight = 15.sp
                                )
                                
                                Spacer(modifier = Modifier.height(4.dp))
                                
                                Text(
                                    text = "💬 PRAWDZIWY JĘZYK (KONTEKST):",
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f)
                                )
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(modifier = Modifier.padding(8.dp)) {
                                        Text(
                                            text = richMnemonic.contextSentence,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        Spacer(modifier = Modifier.height(2.dp))
                                        Text(
                                            text = "🇵🇱 ${richMnemonic.contextTranslation}",
                                            fontSize = 11.sp,
                                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                                        )
                                    }
                                }
                            }
                            
                        } else {
                            // --- FALLBACK FOR SIMPLE / LEGACY TEXT MNEMONICS ---
                            Card(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(12.dp),
                                colors = CardDefaults.cardColors(containerColor = Color(0xFFFEF3C7)),
                                border = BorderStroke(1.dp, Color(0xFFFCD34D))
                            ) {
                                Column(modifier = Modifier.padding(12.dp)) {
                                    Text(
                                        text = "🧠 SKOJARZENIE MNEMOTECHNICZNE:",
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = Color(0xFF92400E)
                                    )
                                    Spacer(modifier = Modifier.height(6.dp))
                                    Text(
                                        text = mnemonic.association,
                                        fontSize = 12.sp,
                                        color = Color(0xFF78350F),
                                        lineHeight = 16.sp
                                    )
                                }
                            }
                            
                            if (vocab.sentenceContext.isNotBlank()) {
                                Text(
                                    text = "💬 CONTEXT SENTENCE:",
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = vocab.sentenceContext,
                                    fontSize = 12.sp,
                                    fontStyle = FontStyle.Italic,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                            
                            Spacer(modifier = Modifier.height(4.dp))
                            
                            // Upgrade option
                            Button(
                                onClick = {
                                    isGeneratingLocal = true
                                    viewModel.generateAndSaveRichMnemonic(vocab.word, vocab.language) { success ->
                                        if (!success) {
                                            isGeneratingLocal = false
                                            Toast.makeText(context, "Ulepszanie nie powiodło się", Toast.LENGTH_SHORT).show()
                                        }
                                    }
                                },
                                shape = RoundedCornerShape(8.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = LingoSecondary),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Icon(imageVector = Icons.Default.Lightbulb, contentDescription = null, modifier = Modifier.size(14.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Ulepsz do mnemofiszki PRO AI ✨", fontSize = 10.sp)
                            }
                        }
                        
                        Divider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                        
                        // 4. SRS Rating Buttons
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = "🧠 CZY PAMIĘTASZ TO SŁÓWKO?",
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Bold,
                                color = LingoPrimary,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.fillMaxWidth()
                            )
                            
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                // Again
                                Surface(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clickable {
                                            viewModel.processVocabSrsReview(vocab, 1)
                                            isFlipped = false
                                            Toast.makeText(context, "Zaplanowano powtórkę wkrótce! 🔴", Toast.LENGTH_SHORT).show()
                                        },
                                    shape = RoundedCornerShape(8.dp),
                                    color = Color(0xFFFEE2E2),
                                    border = BorderStroke(1.dp, Color(0xFFFCA5A5))
                                ) {
                                    Column(
                                        modifier = Modifier.padding(vertical = 8.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally
                                    ) {
                                        Text("🔴", fontSize = 12.sp)
                                        Text("Znowu", fontSize = 9.sp, fontWeight = FontWeight.Bold, color = Color(0xFF991B1B))
                                    }
                                }
                                
                                // Hard
                                Surface(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clickable {
                                            viewModel.processVocabSrsReview(vocab, 3)
                                            isFlipped = false
                                            Toast.makeText(context, "Dodano do trudniejszych powtórek! 🟡", Toast.LENGTH_SHORT).show()
                                        },
                                    shape = RoundedCornerShape(8.dp),
                                    color = Color(0xFFFEF3C7),
                                    border = BorderStroke(1.dp, Color(0xFFFCD34D))
                                ) {
                                    Column(
                                        modifier = Modifier.padding(vertical = 8.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally
                                    ) {
                                        Text("🟡", fontSize = 12.sp)
                                        Text("Trudno", fontSize = 9.sp, fontWeight = FontWeight.Bold, color = Color(0xFF92400E))
                                    }
                                }
                                
                                // Good
                                Surface(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clickable {
                                            viewModel.processVocabSrsReview(vocab, 4)
                                            isFlipped = false
                                            Toast.makeText(context, "Wiedza utrwalona pomyślnie! 🟢", Toast.LENGTH_SHORT).show()
                                        },
                                    shape = RoundedCornerShape(8.dp),
                                    color = Color(0xFFD1FAE5),
                                    border = BorderStroke(1.dp, Color(0xFF6EE7B7))
                                ) {
                                    Column(
                                        modifier = Modifier.padding(vertical = 8.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally
                                    ) {
                                        Text("🟢", fontSize = 12.sp)
                                        Text("Dobrze", fontSize = 9.sp, fontWeight = FontWeight.Bold, color = Color(0xFF065F46))
                                    }
                                }
                                
                                // Easy
                                Surface(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clickable {
                                            viewModel.processVocabSrsReview(vocab, 5)
                                            isFlipped = false
                                            Toast.makeText(context, "Super! Opanowane na dłużej! 🔵", Toast.LENGTH_SHORT).show()
                                        },
                                    shape = RoundedCornerShape(8.dp),
                                    color = Color(0xFFDBEAFE),
                                    border = BorderStroke(1.dp, Color(0xFF93C5FD))
                                ) {
                                    Column(
                                        modifier = Modifier.padding(vertical = 8.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally
                                    ) {
                                        Text("🔵", fontSize = 12.sp)
                                        Text("Łatwo", fontSize = 9.sp, fontWeight = FontWeight.Bold, color = Color(0xFF1E40AF))
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

sealed class MarkdownElement {
    data class Header(val level: Int, val text: String) : MarkdownElement()
    data class Paragraph(val text: String) : MarkdownElement()
    data class Quote(val text: String) : MarkdownElement()
    data class ListItem(val text: String) : MarkdownElement()
    data class Table(val rows: List<List<String>>) : MarkdownElement()
}

@Composable
fun MarkdownContent(
    text: String,
    modifier: Modifier = Modifier,
    onAddVocab: ((String, String, String) -> Unit)? = null
) {
    val lines = text.split("\n")
    val elements = remember(text) {
        val parsedElements = mutableListOf<MarkdownElement>()
        var currentTableRows = mutableListOf<List<String>>()
        var inTable = false

        for (line in lines) {
            val trimmed = line.trim()
            if (trimmed.startsWith("|")) {
                inTable = true
                val cells = trimmed.split("|").map { it.trim() }.filterIndexed { index, _ ->
                    index > 0 && index < trimmed.split("|").lastIndex
                }
                if (cells.isNotEmpty() && !cells.any { it.contains("---") }) {
                    currentTableRows.add(cells)
                }
            } else {
                if (inTable) {
                    if (currentTableRows.isNotEmpty()) {
                        parsedElements.add(MarkdownElement.Table(currentTableRows.toList()))
                        currentTableRows = mutableListOf()
                    }
                    inTable = false
                }
                if (trimmed.isEmpty()) continue
                if (trimmed.startsWith("## ")) {
                    parsedElements.add(MarkdownElement.Header(2, trimmed.removePrefix("## ")))
                } else if (trimmed.startsWith("### ")) {
                    parsedElements.add(MarkdownElement.Header(3, trimmed.removePrefix("### ")))
                } else if (trimmed.startsWith("- ") || trimmed.startsWith("* ")) {
                    parsedElements.add(MarkdownElement.ListItem(trimmed.substring(2)))
                } else if (trimmed.startsWith(">")) {
                    parsedElements.add(MarkdownElement.Quote(trimmed.removePrefix(">").trim()))
                } else {
                    parsedElements.add(MarkdownElement.Paragraph(trimmed))
                }
            }
        }
        if (inTable && currentTableRows.isNotEmpty()) {
            parsedElements.add(MarkdownElement.Table(currentTableRows.toList()))
        }
        parsedElements
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        elements.forEach { element ->
            when (element) {
                is MarkdownElement.Header -> {
                    if (element.level == 2) {
                        Spacer(modifier = Modifier.height(12.dp))
                        Text(
                            text = element.text,
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = LingoPrimary,
                            fontSize = 18.sp
                        )
                        Divider(color = LingoPrimary.copy(alpha = 0.3f), modifier = Modifier.padding(top = 4.dp, bottom = 8.dp))
                    } else {
                        Spacer(modifier = Modifier.height(8.dp))
                        val indicatorEmoji = when {
                            element.text.contains("Tło") || element.text.contains("Kontekst") -> "🏰"
                            element.text.contains("Cel") -> "🎯"
                            element.text.contains("Sytuacja") || element.text.contains("Tekst") -> "📖"
                            element.text.contains("Słownict") || element.text.contains("Analiz") -> "✍️"
                            element.text.contains("Zadani") -> "🧩"
                            else -> "⚡"
                        }
                        Text(
                            text = "$indicatorEmoji ${element.text}",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = LingoSecondary,
                            fontSize = 15.sp
                        )
                    }
                }
                is MarkdownElement.Paragraph -> {
                    Text(
                        text = element.text,
                        fontSize = 13.sp,
                        lineHeight = 18.sp,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.8f)
                    )
                }
                is MarkdownElement.Quote -> {
                    Card(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.2f)),
                        border = BorderStroke(1.dp, LingoPrimary.copy(alpha = 0.2f))
                    ) {
                        Text(
                            text = element.text,
                            fontSize = 13.sp,
                            fontStyle = FontStyle.Italic,
                            lineHeight = 18.sp,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                }
                is MarkdownElement.ListItem -> {
                    Row(
                        modifier = Modifier.padding(start = 8.dp, top = 2.dp, bottom = 2.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        Text("• ", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = LingoPrimary)
                        Text(
                            text = element.text,
                            fontSize = 13.sp,
                            lineHeight = 18.sp,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.85f)
                        )
                    }
                }
                is MarkdownElement.Table -> {
                    Card(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                    ) {
                        Column {
                            element.rows.forEachIndexed { rowIndex, cells ->
                                val isHeader = rowIndex == 0
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .background(
                                            if (isHeader) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.4f)
                                            else if (rowIndex % 2 == 0) MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.1f)
                                            else Color.Transparent
                                        )
                                        .padding(8.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    cells.forEachIndexed { cellIndex, cell ->
                                        val cellText = cell.trim()
                                        val weight = when (cellIndex) {
                                            0 -> 0.22f
                                            1 -> 0.22f
                                            2 -> 0.22f
                                            else -> 0.34f
                                        }
                                        Box(
                                            modifier = Modifier.weight(weight).padding(horizontal = 4.dp)
                                        ) {
                                            Text(
                                                text = cellText,
                                                fontWeight = if (isHeader) FontWeight.Bold else if (cellIndex == 0) FontWeight.Bold else FontWeight.Normal,
                                                fontSize = if (isHeader) 11.sp else 12.sp,
                                                color = if (cellIndex == 0 && !isHeader) LingoPrimary else MaterialTheme.colorScheme.onSurface
                                            )
                                        }
                                    }
                                }
                                if (rowIndex < element.rows.size - 1) {
                                    Divider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                                }
                            }
                        }
                    }
                    if (onAddVocab != null && element.rows.size > 1) {
                        Spacer(modifier = Modifier.height(4.dp))
                        Button(
                            onClick = {
                                element.rows.drop(1).forEach { cells ->
                                    if (cells.size >= 2) {
                                        val word = cells[0].trim().replace("`", "").replace("**", "")
                                        val trans = cells[1].trim()
                                        val expl = if (cells.size >= 4) cells[3].trim() else ""
                                        if (word.isNotBlank() && trans.isNotBlank() && !word.startsWith("-")) {
                                            onAddVocab(word, trans, expl)
                                        }
                                    }
                                }
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = LingoSecondary),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Default.Book, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Pobierz słownictwo z tabeli do bazy 📚", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun ShadowingSection(
    viewModel: TutorViewModel,
    speechHelper: TutorSpeechHelper,
    vocabulary: List<Vocabulary>,
    mistakes: List<Mistake>
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    
    // Select state: vocabulary or mistakes
    var mode by remember { mutableStateOf("vocab") } // "vocab" or "mistakes"
    
    // Currently active/practicing card item
    var activeSentence by remember { mutableStateOf<String?>(null) }
    var activeTranslation by remember { mutableStateOf("") }
    var activeLanguage by remember { mutableStateOf("") }
    
    // AI tips state
    var aiTip by remember { mutableStateOf<String?>(null) }
    var isGeneratingTip by remember { mutableStateOf(false) }
    
    // Speech recognizer state
    var recognizedText by remember { mutableStateOf<String?>(null) }
    var speechRecognizerError by remember { mutableStateOf<String?>(null) }
    
    // We instantiate speech recognizer
    val speechRecognizer = remember {
        TutorSpeechRecognizer(
            context = context,
            onResults = { result ->
                recognizedText = result
                speechRecognizerError = null
            },
            onErrorCallback = { errorMsg, _ ->
                speechRecognizerError = errorMsg
            }
        )
    }
    
    DisposableEffect(Unit) {
        onDispose {
            speechRecognizer.shutdown()
        }
    }
    
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        if (activeSentence == null) {
            // Mode selector (Słówka / Moje Błędy)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = { mode = "vocab" },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (mode == "vocab") LingoPrimary else MaterialTheme.colorScheme.surfaceVariant,
                        contentColor = if (mode == "vocab") Color.White else MaterialTheme.colorScheme.onSurfaceVariant
                    ),
                    modifier = Modifier.weight(1f).height(48.dp),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Icon(Icons.Default.Book, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Moje Słówka 📚", fontWeight = FontWeight.Bold)
                }
                
                Button(
                    onClick = { mode = "mistakes" },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (mode == "mistakes") LingoPrimary else MaterialTheme.colorScheme.surfaceVariant,
                        contentColor = if (mode == "mistakes") Color.White else MaterialTheme.colorScheme.onSurfaceVariant
                    ),
                    modifier = Modifier.weight(1f).height(48.dp),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Icon(Icons.Default.Error, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Moje Błędy ⚠️", fontWeight = FontWeight.Bold)
                }
            }
            
            // List of items
            if (mode == "vocab") {
                val vocabList = vocabulary.filter { it.word.isNotBlank() }
                if (vocabList.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 40.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text("📚", fontSize = 48.sp)
                            Text(
                                "Brak słówek w bazie.",
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                            )
                            Text(
                                "Rozmawiaj na czacie lub dodaj słówka ręcznie, aby poćwiczyć ich wymowę!",
                                fontSize = 12.sp,
                                textAlign = TextAlign.Center,
                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f)
                            )
                        }
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 400.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(vocabList.size) { index ->
                            val vocab = vocabList[index]
                            val textToShadow = if (vocab.sentenceContext.isNotBlank()) vocab.sentenceContext else vocab.word
                            val translationToShadow = if (vocab.polishContextTranslation.isNotBlank()) vocab.polishContextTranslation else vocab.translation
                            
                            Card(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        activeSentence = textToShadow
                                        activeTranslation = translationToShadow
                                        activeLanguage = vocab.language
                                        aiTip = null
                                        recognizedText = null
                                        speechRecognizerError = null
                                    },
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(16.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = textToShadow,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 15.sp,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        Spacer(modifier = Modifier.height(4.dp))
                                        Text(
                                            text = translationToShadow,
                                            fontSize = 13.sp,
                                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                                        )
                                    }
                                    
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        IconButton(
                                            onClick = { viewModel.deleteVocabulary(vocab.id) }
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.Delete,
                                                contentDescription = "Usuń słówko",
                                                tint = MaterialTheme.colorScheme.error.copy(alpha = 0.7f)
                                            )
                                        }
                                        Icon(
                                            imageVector = Icons.Default.PlayArrow,
                                            contentDescription = "Trenuj",
                                            tint = LingoPrimary,
                                            modifier = Modifier.size(24.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            } else {
                // Mistakes mode
                // Focus ONLY on the correctedSentence, as required by the rules.
                val mistakesList = mistakes.filter { it.correctedSentence.isNotBlank() }
                if (mistakesList.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 40.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text("✨", fontSize = 48.sp)
                            Text(
                                "Brak błędów do przećwiczenia!",
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                            )
                            Text(
                                "Kiedy popełnisz błąd w rozmowie, poprawna wersja trafi tutaj automatycznie.",
                                fontSize = 12.sp,
                                textAlign = TextAlign.Center,
                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f)
                            )
                        }
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 400.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(mistakesList.size) { index ->
                            val mistake = mistakesList[index]
                            
                            Card(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        activeSentence = mistake.correctedSentence
                                        activeTranslation = mistake.explanation
                                        activeLanguage = viewModel.goal.value?.targetLanguage ?: "Spanish"
                                        aiTip = null
                                        recognizedText = null
                                        speechRecognizerError = null
                                    },
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(16.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = mistake.correctedSentence,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 15.sp,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        Spacer(modifier = Modifier.height(4.dp))
                                        Text(
                                            text = mistake.explanation,
                                            fontSize = 13.sp,
                                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        IconButton(
                                            onClick = { viewModel.deleteMistake(mistake.id) }
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.Delete,
                                                contentDescription = "Usuń błąd",
                                                tint = MaterialTheme.colorScheme.error.copy(alpha = 0.7f)
                                            )
                                        }
                                        Icon(
                                            imageVector = Icons.Default.PlayArrow,
                                            contentDescription = "Trenuj",
                                            tint = LingoPrimary,
                                            modifier = Modifier.size(24.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        } else {
            // Shadowing Practice Card view
            val sentence = activeSentence!!
            val translation = activeTranslation
            val language = activeLanguage
            
            // Back button
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = {
                        activeSentence = null
                        aiTip = null
                        recognizedText = null
                        speechRecognizerError = null
                        speechRecognizer.stop()
                    }
                ) {
                    Icon(Icons.Default.ArrowBack, contentDescription = "Wróć")
                }
                Text("Wróć do listy", fontWeight = FontWeight.Bold, fontSize = 16.sp)
            }
            
            // Active sentence practice card
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f)),
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    Text(
                        "POĆWICZ WYMOWĘ (SHADOWING) 🗣️",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = LingoPrimary,
                        letterSpacing = 1.2.sp
                    )
                    
                    // Foreign Sentence
                    Text(
                        text = sentence,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center,
                        color = MaterialTheme.colorScheme.onSurface,
                        lineHeight = 26.sp
                    )
                    
                    // Translation
                    Text(
                        text = translation,
                        fontSize = 14.sp,
                        textAlign = TextAlign.Center,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f),
                        lineHeight = 18.sp
                    )
                    
                    // Controls Row (Odsłuchaj / Porada AI)
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Button(
                            onClick = {
                                speechHelper.speak(sentence, language, "B2", customSpeechRate = 0.75f)
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = LingoPrimary),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(Icons.Default.VolumeUp, contentDescription = "Słuchaj", modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Odsłuchaj 🔊", fontSize = 13.sp, fontWeight = FontWeight.Bold)
                        }
                        
                        Button(
                            onClick = {
                                if (!isGeneratingTip) {
                                    isGeneratingTip = true
                                    aiTip = null
                                    coroutineScope.launch {
                                        try {
                                            val tip = viewModel.getPronunciationTip(sentence, language)
                                            aiTip = tip
                                        } catch (e: Exception) {
                                            aiTip = "Nie udało się pobrać wskazówek."
                                        } finally {
                                            isGeneratingTip = false
                                        }
                                    }
                                }
                            },
                            enabled = !isGeneratingTip,
                            colors = ButtonDefaults.buttonColors(containerColor = LingoSecondary),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            if (isGeneratingTip) {
                                CircularProgressIndicator(modifier = Modifier.size(16.dp), color = Color.White, strokeWidth = 2.dp)
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Analiza...", fontSize = 13.sp)
                            } else {
                                Icon(Icons.Default.Lightbulb, contentDescription = "Wskazówki", modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Wskazówki AI ✨", fontSize = 13.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                    
                    // Display AI tips if generated
                    aiTip?.let { tip ->
                        Card(
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.15f)),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Text(
                                    "Porada od trenera wymowy:",
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 12.sp,
                                    color = LingoPrimary
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = tip,
                                    fontSize = 13.sp,
                                    lineHeight = 18.sp,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }
                }
            }
            
            // Microphone Practice Card
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    Text(
                        "TWOJA PRÓBA 🎤",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                        letterSpacing = 1.2.sp
                    )
                    
                    // State feedback / RMS wave
                    if (speechRecognizer.isListening) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text("Słucham... powtórz zdanie powyżej!", fontSize = 13.sp, fontStyle = FontStyle.Italic, color = LingoPrimary)
                            
                            val rmsValue = speechRecognizer.rmsLevel
                            val animScale = animateFloatAsState(
                                targetValue = (rmsValue + 2f).coerceIn(1f, 15f),
                                animationSpec = spring(stiffness = Spring.StiffnessLow),
                                label = "rms"
                            )
                            
                            Row(
                                modifier = Modifier.height(30.dp),
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                repeat(5) { i ->
                                    val heightFactor = when (i) {
                                        0, 4 -> 0.4f
                                        1, 3 -> 0.7f
                                        else -> 1.0f
                                    }
                                    Box(
                                        modifier = Modifier
                                            .width(4.dp)
                                            .height((animScale.value * 2 * heightFactor).dp.coerceAtLeast(4.dp))
                                            .background(LingoPrimary, RoundedCornerShape(2.dp))
                                    )
                                }
                            }
                        }
                    } else {
                        Text(
                            text = "Naciśnij przycisk poniżej, aby zacząć mówić.",
                            fontSize = 12.sp,
                            textAlign = TextAlign.Center,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f)
                        )
                    }
                    
                    // Big Recording Button
                    val isListeningState = speechRecognizer.isListening
                    Button(
                        onClick = {
                            if (isListeningState) {
                                speechRecognizer.stop()
                            } else {
                                recognizedText = null
                                speechRecognizerError = null
                                val code = when (language.lowercase()) {
                                    "spanish", "hiszpański" -> "es-ES"
                                    "german", "niemiecki" -> "de-DE"
                                    "french", "francuski" -> "fr-FR"
                                    "malaga" -> "es-ES"
                                    else -> "es-ES"
                                }
                                speechRecognizer.startListening(code)
                            }
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (isListeningState) Color.Red else LingoPrimary
                        ),
                        modifier = Modifier.size(72.dp),
                        shape = CircleShape,
                        contentPadding = PaddingValues(0.dp)
                    ) {
                        Icon(
                            imageVector = if (isListeningState) Icons.Default.Stop else Icons.Default.Mic,
                            contentDescription = if (isListeningState) "Zatrzymaj" else "Nagraj",
                            tint = Color.White,
                            modifier = Modifier.size(36.dp)
                        )
                    }
                    
                    // Display Recognized Text and Similarity Analysis
                    recognizedText?.let { heard ->
                        Divider(modifier = Modifier.padding(vertical = 8.dp))
                        
                        val cleanedHeard = heard.lowercase().replace(Regex("[^a-zA-Z0-9ąęćłńóśźżäöüßñíóúáé]"), "")
                        val cleanedTarget = sentence.lowercase().replace(Regex("[^a-zA-Z0-9ąęćłńóśźżäöüßñíóúáé]"), "")
                        
                        val heardTokens = cleanedHeard.chunked(1).toSet()
                        val targetTokens = cleanedTarget.chunked(1).toSet()
                        val intersection = heardTokens.intersect(targetTokens).size
                        val union = heardTokens.union(targetTokens).size
                        val score = if (union > 0) ((intersection.toFloat() / union.toFloat()) * 100).toInt() else 0
                        
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                "USŁYSZAŁEM:",
                                fontWeight = FontWeight.Bold,
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f)
                            )
                            Text(
                                text = heard,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface,
                                textAlign = TextAlign.Center
                            )
                            
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(10.dp)
                                        .background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(5.dp))
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxHeight()
                                            .fillMaxWidth(fraction = (score / 100f).coerceIn(0f, 1f))
                                            .background(
                                                if (score >= 80) Color(0xFF4CAF50)
                                                else if (score >= 50) Color(0xFFFFC107)
                                                else Color(0xFFF44336),
                                                RoundedCornerShape(5.dp)
                                            )
                                    )
                                }
                                Text(
                                    text = "$score%",
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 14.sp,
                                    color = if (score >= 80) Color(0xFF4CAF50) else if (score >= 50) Color(0xFFFFC107) else Color(0xFFF44336)
                                )
                            }
                            
                            val statusMsg = when {
                                score >= 85 -> "Fantastycznie! Twoja wymowa jest idealna! 🌟"
                                score >= 65 -> "Bardzo dobrze! Jesteś bardzo blisko, ćwicz dalej! 👍"
                                else -> "Dobra próba! Odsłuchaj poprawną wersję i spróbuj jeszcze raz! 💪"
                            }
                            Text(
                                text = statusMsg,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Medium,
                                textAlign = TextAlign.Center,
                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.8f)
                            )
                        }
                    }
                    
                    speechRecognizerError?.let { err ->
                        Text(
                            text = "Błąd: $err. Spróbuj nagrać ponownie.",
                            color = MaterialTheme.colorScheme.error,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }
        }
    }
}

