package com.example.ui.viewmodel

import android.app.Application
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.TutorApplication
import com.example.data.*
import com.example.data.api.SessionEvaluationResponse
import com.example.data.api.WordTranslationResponse
import com.example.data.api.TutorAiService
import com.example.data.api.TutorTurnResponse
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class TutorViewModel(
    application: Application,
    private val repository: TutorRepository
) : AndroidViewModel(application) {

    // --- State Observables ---
    val goal = repository.goal.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = null
    )

    val allSessions = repository.allSessions.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList()
    )

    val allVocabulary = repository.allVocabulary.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList()
    )

    val allMistakes = repository.allMistakes.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList()
    )

    val allMnemonics = repository.allMnemonics.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList()
    )

    val allStories = repository.allStories.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList()
    )

    private val _isGeneratingStory = MutableStateFlow(false)
    val isGeneratingStory: StateFlow<Boolean> = _isGeneratingStory.asStateFlow()

    private val _activeStory = MutableStateFlow<Story?>(null)
    val activeStory: StateFlow<Story?> = _activeStory.asStateFlow()

    private val _wordTranslation = MutableStateFlow<WordTranslationResponse?>(null)
    val wordTranslation: StateFlow<WordTranslationResponse?> = _wordTranslation.asStateFlow()

    private val _isTranslatingWord = MutableStateFlow(false)
    val isTranslatingWord: StateFlow<Boolean> = _isTranslatingWord.asStateFlow()

    private val _isGeneratingMnemonic = MutableStateFlow(false)
    val isGeneratingMnemonic: StateFlow<Boolean> = _isGeneratingMnemonic.asStateFlow()

    private val _generatedMnemonic = MutableStateFlow<String?>(null)
    val generatedMnemonic: StateFlow<String?> = _generatedMnemonic.asStateFlow()

    // --- Active Session States ---
    private val _activeSession = MutableStateFlow<Session?>(null)
    val activeSession: StateFlow<Session?> = _activeSession.asStateFlow()

    private val _isAiLoading = MutableStateFlow(false)
    val isAiLoading: StateFlow<Boolean> = _isAiLoading.asStateFlow()

    private val _isEndingSession = MutableStateFlow(false)
    val isEndingSession: StateFlow<Boolean> = _isEndingSession.asStateFlow()

    private val _currentEvaluation = MutableStateFlow<SessionEvaluationResponse?>(null)
    val currentEvaluation: StateFlow<SessionEvaluationResponse?> = _currentEvaluation.asStateFlow()

    private val _textToSpeak = MutableStateFlow<String?>(null)
    val textToSpeak: StateFlow<String?> = _textToSpeak.asStateFlow()

    private val _activeSessionVibe = MutableStateFlow("normal")
    val activeSessionVibe: StateFlow<String> = _activeSessionVibe.asStateFlow()

    private val _latestSuggestions = MutableStateFlow<List<String>>(emptyList())
    val latestSuggestions: StateFlow<List<String>> = _latestSuggestions.asStateFlow()

    // --- City Exploration Module States ---
    private val _isGeneratingCityModule = MutableStateFlow(false)
    val isGeneratingCityModule: StateFlow<Boolean> = _isGeneratingCityModule.asStateFlow()

    private val _generatedCityModule = MutableStateFlow<String?>(null)
    val generatedCityModule: StateFlow<String?> = _generatedCityModule.asStateFlow()

    fun changeSessionVibe(vibe: String) {
        _activeSessionVibe.value = vibe
    }

    // --- Key Connection Test States ---
    private val _testConnectionResult = MutableStateFlow<String?>(null)
    val testConnectionResult: StateFlow<String?> = _testConnectionResult.asStateFlow()

    private val _isTestingConnection = MutableStateFlow(false)
    val isTestingConnection: StateFlow<Boolean> = _isTestingConnection.asStateFlow()

    private val _apiKey = MutableStateFlow("")
    val apiKey: StateFlow<String> = _apiKey.asStateFlow()

    private val _selectedModel = MutableStateFlow("gemini-2.5-flash")
    val selectedModel: StateFlow<String> = _selectedModel.asStateFlow()

    private val _selectedVoice = MutableStateFlow("Kore")
    val selectedVoice: StateFlow<String> = _selectedVoice.asStateFlow()

    val connectionStatus: StateFlow<com.example.data.api.ConnectionStatus> = com.example.data.api.NetworkMonitor.status

    fun testConnection(tempKey: String) {
        viewModelScope.launch {
            _isTestingConnection.value = true
            _testConnectionResult.value = "Testowanie połączenia..."
            val trimmedKey = tempKey.trim()
            val keyToUse = if (trimmedKey.isNotEmpty()) trimmedKey else getSavedApiKey()
            
            // Auto-save key to make it instantly active when testing
            if (trimmedKey.isNotEmpty()) {
                saveApiKey(trimmedKey)
            }
            
            val result = TutorAiService.testApiConnection(keyToUse)
            _isTestingConnection.value = false
            if (result.isSuccess) {
                _testConnectionResult.value = "SUCCESS:Połączenie udane! Twój klucz API został zapisany i jest aktywny."
            } else {
                _testConnectionResult.value = "ERROR:${result.exceptionOrNull()?.message ?: "Nieznany błąd."}"
            }
        }
    }

    fun clearTestConnectionResult() {
        _testConnectionResult.value = null
    }

    // Observe active session chat messages reactively
    val activeSessionMessages: StateFlow<List<ChatMessage>> = _activeSession
        .flatMapLatest { session ->
            if (session != null) {
                repository.getMessagesForSession(session.id)
            } else {
                flowOf(emptyList())
            }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

    init {
        ensureGoalInitialized()
        val savedKey = getSavedApiKey()
        _apiKey.value = savedKey
        com.example.data.api.GeminiClient.dynamicApiKey = savedKey
        _selectedModel.value = getSavedModel()
        _selectedVoice.value = getSavedVoice()
    }

    fun getSavedApiKey(): String {
        val sharedPref = getApplication<Application>().getSharedPreferences("lingo_prefs", android.content.Context.MODE_PRIVATE)
        return sharedPref.getString("gemini_api_key", "") ?: ""
    }

    fun saveApiKey(key: String) {
        val sharedPref = getApplication<Application>().getSharedPreferences("lingo_prefs", android.content.Context.MODE_PRIVATE)
        sharedPref.edit().putString("gemini_api_key", key.trim()).apply()
        _apiKey.value = key.trim()
        com.example.data.api.GeminiClient.dynamicApiKey = key.trim()
    }

    fun getSavedModel(): String {
        val sharedPref = getApplication<Application>().getSharedPreferences("lingo_prefs", android.content.Context.MODE_PRIVATE)
        return sharedPref.getString("gemini_model", "gemini-2.5-flash") ?: "gemini-2.5-flash"
    }

    fun saveModel(model: String) {
        val sharedPref = getApplication<Application>().getSharedPreferences("lingo_prefs", android.content.Context.MODE_PRIVATE)
        sharedPref.edit().putString("gemini_model", model.trim()).apply()
        _selectedModel.value = model.trim()
    }

    fun getSavedVoice(): String {
        val sharedPref = getApplication<Application>().getSharedPreferences("lingo_prefs", android.content.Context.MODE_PRIVATE)
        return sharedPref.getString("selected_voice", "Kore") ?: "Kore"
    }

    fun saveVoice(voice: String) {
        val sharedPref = getApplication<Application>().getSharedPreferences("lingo_prefs", android.content.Context.MODE_PRIVATE)
        sharedPref.edit().putString("selected_voice", voice.trim()).apply()
        _selectedVoice.value = voice.trim()
    }

    private fun ensureGoalInitialized() {
        viewModelScope.launch(Dispatchers.IO) {
            val existing = repository.getGoalSync()
            if (existing == null) {
                repository.insertGoal(UserGoal())
            }
        }
    }

    fun updateGoal(
        targetLanguage: String,
        cefrLevel: String,
        focusArea: String,
        dailyMinutes: Int
    ) {
        viewModelScope.launch(Dispatchers.IO) {
            val current = repository.getGoalSync() ?: UserGoal()
            val newPlan = when (cefrLevel) {
                "A1", "A2" -> "Focus on primary expressions, travel vocabulary, and build simple active dialogues. Practice 10-15 mins daily."
                "B1", "B2" -> "Transition into conversational structures, focus on compound tenses and storytelling flow. Practice 15 mins daily."
                "C1", "C2" -> "Engage in open discussions, expand idioms, professional context vocabulary, and syntax logic. Practice 20 mins daily."
                else -> current.studyPlan
            }
            repository.insertGoal(
                current.copy(
                    targetLanguage = targetLanguage,
                    cefrLevel = cefrLevel,
                    focusArea = focusArea,
                    dailyGoalMinutes = dailyMinutes,
                    studyPlan = newPlan
                )
            )
        }
    }

    // --- Session Operations ---

    private suspend fun buildStudentLongTermProfile(targetLanguage: String): String {
        return withContext(Dispatchers.IO) {
            val sb = java.lang.StringBuilder()
            
            // 1. Fetch recent completed sessions (for context)
            val recentSessions = repository.getRecentSessionsSync().filter { it.language.equals(targetLanguage, ignoreCase = true) }
            if (recentSessions.isNotEmpty()) {
                sb.append("- Topics previously practiced in $targetLanguage:\n")
                recentSessions.take(5).forEach { session ->
                    sb.append("  * '${session.title}' (Fluency Score: ${session.fluencyScore}%)\n")
                }
            } else {
                sb.append("- No previous sessions recorded yet. This is your first interaction on this topic.\n")
            }
            
            // 2. Fetch unresolved mistakes / recent mistakes (for vigilance and personalized review)
            val recentMistakes = repository.getRecentMistakesSync()
            if (recentMistakes.isNotEmpty()) {
                sb.append("- Common mistakes previously made by the user in $targetLanguage (Crucial to reference or subtly test again to see if they resolved them!):\n")
                recentMistakes.take(8).forEach { mistake ->
                    sb.append("  * Mistake Type: ${mistake.type}\n")
                    sb.append("    Original wrong sentence: \"${mistake.originalSentence}\"\n")
                    sb.append("    Corrected sentence: \"${mistake.correctedSentence}\"\n")
                    sb.append("    Explanation: ${mistake.explanation}\n")
                }
            }
            
            // 3. Fetch active vocabulary (to check what words they know or are learning)
            val recentVocab = repository.getRecentVocabularySync().filter { it.language.equals(targetLanguage, ignoreCase = true) }
            if (recentVocab.isNotEmpty()) {
                sb.append("- Vocabulary the student is learning or has recently saved (Use these words or praise their usage!):\n")
                recentVocab.take(10).forEach { vocab ->
                    val status = when (vocab.masteryLevel) {
                        0 -> "New"
                        1 -> "Learning"
                        else -> "Mastered"
                    }
                    sb.append("  * \"${vocab.word}\" (Translation: \"${vocab.translation}\", Status: $status)\n")
                }
            }
            
            sb.toString()
        }
    }

    fun startNewSession(scenarioKey: String, scenarioTitle: String, stressLevel: Int = 0) {
        viewModelScope.launch(Dispatchers.IO) {
            _isAiLoading.value = true
            _currentEvaluation.value = null
            _activeSessionVibe.value = "normal"
            _latestSuggestions.value = emptyList()
            
            val currentGoal = repository.getGoalSync() ?: UserGoal()
            val newSession = Session(
                title = scenarioTitle,
                scenarioKey = scenarioKey,
                language = currentGoal.targetLanguage,
                cefrLevel = currentGoal.cefrLevel,
                stressLevel = stressLevel
            )
            
            val sessionId = repository.insertSession(newSession)
            _activeSession.value = newSession.copy(id = sessionId)

            var profile = buildStudentLongTermProfile(currentGoal.targetLanguage)
            val activeStoryVal = _activeStory.value
            if (scenarioKey.startsWith("story_") && activeStoryVal != null) {
                profile = "$profile\n\nACTIVE STORY INFORMATION:\n" +
                        "Story Title: ${activeStoryVal.title}\n" +
                        "Story Content:\n${activeStoryVal.content}\n" +
                        "Story Key Vocabulary JSON:\n${activeStoryVal.keyVocabulary}\n" +
                        "Story Translation:\n${activeStoryVal.translation}\n"
            }

            // Prompt Gemini to generate a realistic greeting / context setting dialogue turn
            val initialPrompt = if (scenarioKey.startsWith("story_") && activeStoryVal != null) {
                var customInstruction = ""
                if (scenarioKey.contains("_sc_")) {
                    try {
                        val parts = scenarioKey.split("_sc_")
                        if (parts.size > 1) {
                            val scIdx = parts[1].toIntOrNull()
                            if (scIdx != null) {
                                val moshi = com.squareup.moshi.Moshi.Builder()
                                    .addLast(com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory())
                                    .build()
                                val scenariosAdapter = moshi.adapter<List<com.example.data.api.StoryScenario>>(
                                    com.squareup.moshi.Types.newParameterizedType(List::class.java, com.example.data.api.StoryScenario::class.java)
                                )
                                val scenarios = scenariosAdapter.fromJson(activeStoryVal.scenariosJson)
                                if (scenarios != null && scIdx in scenarios.indices) {
                                    customInstruction = scenarios[scIdx].initialPromptInstruction
                                }
                            }
                        }
                    } catch (e: Exception) {
                        Log.e("TutorViewModel", "Error parsing custom story scenario", e)
                    }
                }
                
                if (customInstruction.isNotBlank()) {
                    "Greet me as a native language tutor starting a specialized discussion about the short story: '${activeStoryVal.title}'. " +
                    "Welcome me warmly and start the conversation based on this scenario instruction: '$customInstruction'. " +
                    "The conversation must flow naturally in ${currentGoal.targetLanguage} specifically tailored for my level (${currentGoal.cefrLevel})."
                } else {
                    "Greet me as a native language tutor starting to discuss the short story: '$scenarioTitle'. " +
                    "Welcome me warmly and ask an open-ended question in ${currentGoal.targetLanguage} specifically about the beginning of the story " +
                    "to get me talking. Also, mention that we will focus on using the story's vocabulary, and invite me to share my first impression of the characters or plot."
                }
            } else {
                "Greet me as a native language tutor starting the scenario: '$scenarioTitle'. " +
                "Welcome me warmly, adopt your roleplay character if applicable, and ask an open-ended question " +
                "to get me talking in ${currentGoal.targetLanguage}. Keep your greeting at the CEFR level ${currentGoal.cefrLevel}. " +
                "IMPORTANT: Review my profile, and if I have previous sessions or mistakes, welcome me back and refer to my previous topic or previous mistake in a friendly, natural tutor voice!"
            }

            try {
                val turnResponse = TutorAiService.getTutorResponse(
                    language = currentGoal.targetLanguage,
                    cefrLevel = currentGoal.cefrLevel,
                    scenarioKey = scenarioKey,
                    scenarioTitle = scenarioTitle,
                    history = emptyList(),
                    newUserMessage = initialPrompt,
                    studentProfile = profile,
                    stressLevel = stressLevel,
                    vibe = "normal"
                )

                val greetingMessage = ChatMessage(
                    sessionId = sessionId,
                    sender = "tutor",
                    originalText = turnResponse.reply,
                    translatedText = turnResponse.translation
                )
                repository.insertMessage(greetingMessage)
                
                // Save suggestions
                _latestSuggestions.value = turnResponse.suggestions ?: emptyList()
                
                // Save vocabulary recommendations
                val addedInBatch = mutableSetOf<String>()
                turnResponse.vocabulary?.distinctBy { it.word.trim().lowercase() }?.forEach { item ->
                    val cleanWord = item.word.trim().lowercase()
                    if (!isVocabularyDuplicate(item.word, currentGoal.targetLanguage) && !addedInBatch.contains(cleanWord)) {
                        addedInBatch.add(cleanWord)
                        repository.insertVocabulary(
                            Vocabulary(
                                word = item.word,
                                translation = item.translation,
                                language = currentGoal.targetLanguage,
                                sentenceContext = item.sentenceContext,
                                masteryLevel = 0
                            )
                        )
                    }
                }

                // Trigger Text-to-Speech playback of the greeting
                _textToSpeak.value = turnResponse.reply

            } catch (e: Exception) {
                val greetingMessage = ChatMessage(
                    sessionId = sessionId,
                    sender = "tutor",
                    originalText = "Hello! Let's start practicing speaking ${currentGoal.targetLanguage}! How are you feeling today?"
                )
                repository.insertMessage(greetingMessage)
            } finally {
                _isAiLoading.value = false
            }
        }
    }

    fun submitUserMessage(userText: String) {
        val session = _activeSession.value ?: return
        if (userText.isBlank()) return

        viewModelScope.launch(Dispatchers.IO) {
            _isAiLoading.value = true

            // 1. Log the user's message locally
            val userMsg = ChatMessage(
                sessionId = session.id,
                sender = "user",
                originalText = userText
            )
            val insertedId = repository.insertMessage(userMsg)

            // 2. Fetch history for context
            val currentHistory = repository.getMessagesForSessionSync(session.id)

            // 3. Call Tutor AI service
            try {
                val currentGoal = repository.getGoalSync() ?: UserGoal()
                var profile = buildStudentLongTermProfile(session.language)
                val activeStoryVal = _activeStory.value
                if (session.scenarioKey.startsWith("story_") && activeStoryVal != null) {
                    profile = "$profile\n\nACTIVE STORY INFORMATION:\n" +
                            "Story Title: ${activeStoryVal.title}\n" +
                            "Story Content:\n${activeStoryVal.content}\n" +
                            "Story Key Vocabulary JSON:\n${activeStoryVal.keyVocabulary}\n" +
                            "Story Translation:\n${activeStoryVal.translation}\n"
                }
                val turnResponse = TutorAiService.getTutorResponse(
                    language = session.language,
                    cefrLevel = session.cefrLevel,
                    scenarioKey = session.scenarioKey,
                    scenarioTitle = session.title,
                    history = currentHistory.dropLast(1), // Exclude the message we just added since it's sent separately
                    newUserMessage = userText,
                    studentProfile = profile,
                    stressLevel = session.stressLevel,
                    vibe = _activeSessionVibe.value
                )

                // 4. Update user's message locally with grammar corrections and pronunciation feedback
                val correction = turnResponse.correction
                if (correction != null) {
                    val isRealCorrection = correction.isCorrected && 
                        !correction.correctedText.isNullOrBlank() && 
                        !isOnlyPunctuationOrQuestionMarkDifference(userText, correction.correctedText)

                    val updatedUserMsg = userMsg.copy(
                        id = insertedId,
                        isCorrected = isRealCorrection,
                        correctedText = if (isRealCorrection) correction.correctedText else null,
                        correctionExplanation = if (isRealCorrection) correction.explanation else null,
                        pronunciationScore = correction.pronunciationScore ?: 100,
                        pronunciationFeedback = correction.pronunciationFeedback,
                        phoneticGuide = correction.phoneticGuide
                    )
                    repository.insertMessage(updatedUserMsg)

                    if (isRealCorrection) {
                        val correctedText = correction.correctedText!!
                        if (!isMistakeDuplicate(userText, correctedText)) {
                            // Store historical mistake for statistical tracking
                            repository.insertMistake(
                                Mistake(
                                    sessionId = session.id,
                                    originalSentence = userText,
                                    correctedSentence = correctedText,
                                    explanation = correction.explanation ?: "Grammatical adjustment.",
                                    type = correction.mistakeType ?: "Grammar"
                                )
                            )
                        }
                    }
                }

                // Update latest suggestions
                _latestSuggestions.value = turnResponse.suggestions ?: emptyList()

                // 5. Store tutor's response
                val tutorMsg = ChatMessage(
                    sessionId = session.id,
                    sender = "tutor",
                    originalText = turnResponse.reply,
                    translatedText = turnResponse.translation
                )
                repository.insertMessage(tutorMsg)

                // 6. Save recommended vocabulary items dynamically
                val addedInBatchDyn = mutableSetOf<String>()
                turnResponse.vocabulary?.distinctBy { item -> item.word.trim().lowercase() }?.forEach { item ->
                    val cleanWord = item.word.trim().lowercase()
                    if (!isVocabularyDuplicate(item.word, session.language) && !addedInBatchDyn.contains(cleanWord)) {
                        addedInBatchDyn.add(cleanWord)
                        repository.insertVocabulary(
                            Vocabulary(
                                word = item.word,
                                translation = item.translation,
                                language = session.language,
                                sentenceContext = item.sentenceContext,
                                masteryLevel = 0
                            )
                        )
                    }
                }

                // 7. Request speech synthesis in UI layer
                _textToSpeak.value = turnResponse.reply

            } catch (e: Exception) {
                Log.e("TutorViewModel", "Error in submitUserMessage after retries", e)
                val isNetworkError = e is java.io.IOException || e.message?.contains("połączenia") == true || e.message?.contains("network") == true || e.message?.contains("failed to connect") == true
                val errorMessage = if (isNetworkError) {
                    "⚠️ [Błąd połączenia] Straciłem połączenie z internetem. Twoja ostatnia wiadomość została bezpiecznie zapisana. Połączenie zostanie wznowione automatycznie."
                } else {
                    "Ups! Napotkałem problem z połączeniem: ${e.localizedMessage}. Twoja wiadomość została zachowana, spróbuj wysłać ponownie."
                }
                val tutorMsg = ChatMessage(
                    sessionId = session.id,
                    sender = "tutor",
                    originalText = errorMessage
                )
                repository.insertMessage(tutorMsg)
            } finally {
                _isAiLoading.value = false
            }
        }
    }

    fun clearSpeechText() {
        _textToSpeak.value = null
    }

    fun endActiveSession() {
        val session = _activeSession.value ?: return
        viewModelScope.launch(Dispatchers.IO) {
            _isEndingSession.value = true
            _isAiLoading.value = true
            try {
                val messages = repository.getMessagesForSessionSync(session.id)
                val evaluation = TutorAiService.evaluateSession(session, messages)

                // Save feedback details in the DB Session record
                val updatedSession = session.copy(
                    isCompleted = true,
                    fluencyScore = evaluation.fluencyScore,
                    feedbackStrength = evaluation.strengths,
                    feedbackImprovement = evaluation.improvements,
                    feedbackGrammar = evaluation.grammarTips,
                    feedbackStudyPlan = evaluation.studyPlan
                )
                repository.updateSession(updatedSession)

                // Update user streak and last active timestamp
                val goalProfile = repository.getGoalSync() ?: UserGoal()
                val now = System.currentTimeMillis()
                val dayMillis = 24 * 60 * 60 * 1000L
                val isNextDay = now - goalProfile.lastActiveTimestamp in dayMillis..(dayMillis * 2)
                val isSameDay = now - goalProfile.lastActiveTimestamp < dayMillis
                val newStreak = when {
                    goalProfile.lastActiveTimestamp == 0L -> 1
                    isNextDay -> goalProfile.streak + 1
                    isSameDay -> goalProfile.streak
                    else -> 1 // Broken streak reset
                }

                repository.insertGoal(
                    goalProfile.copy(
                        streak = newStreak,
                        lastActiveTimestamp = now,
                        studyPlan = evaluation.studyPlan
                    )
                )

                // Transition states to display feedback
                _currentEvaluation.value = evaluation
                _activeSession.value = null
            } catch (e: Exception) {
                Log.e("TutorViewModel", "Error ending session and evaluating: ${e.message}", e)
                // Even on error, we should exit the active session state so the user isn't stuck
                _activeSession.value = null
            } finally {
                _isAiLoading.value = false
                _isEndingSession.value = false
            }
        }
    }

    fun dismissFeedback() {
        _currentEvaluation.value = null
    }

    fun deleteSession(sessionId: Long) {
        viewModelScope.launch(Dispatchers.IO) {
            repository.deleteSessionById(sessionId)
        }
    }

    // --- Helper for Duplicates and Punctuation filtering ---

    private fun isVocabularyDuplicate(word: String, language: String): Boolean {
        val cleanWord = word.trim().lowercase()
        return allVocabulary.value.any {
            it.word.trim().lowercase() == cleanWord &&
            it.language.equals(language, ignoreCase = true)
        }
    }

    private fun isMistakeDuplicate(original: String, corrected: String): Boolean {
        val cleanOrig = original.trim().lowercase()
        val cleanCorr = corrected.trim().lowercase()
        return allMistakes.value.any {
            it.originalSentence.trim().lowercase() == cleanOrig &&
            it.correctedSentence.trim().lowercase() == cleanCorr
        }
    }

    private fun isOnlyPunctuationOrQuestionMarkDifference(original: String, corrected: String): Boolean {
        val cleanOriginal = original.replace(Regex("[?.,!'\"\\s]"), "").lowercase()
        val cleanCorrected = corrected.replace(Regex("[?.,!'\"\\s]"), "").lowercase()
        return cleanOriginal == cleanCorrected
    }

    // --- Vocabulary Management ---

    fun toggleVocabMastery(vocab: Vocabulary) {
        viewModelScope.launch(Dispatchers.IO) {
            val newLevel = if (vocab.masteryLevel >= 2) 0 else vocab.masteryLevel + 1
            repository.updateVocabulary(vocab.copy(masteryLevel = newLevel))
        }
    }

    fun processVocabSrsReview(vocab: Vocabulary, rating: Int) { // 1 = Again, 4 = Good, 5 = Easy
        viewModelScope.launch(Dispatchers.IO) {
            val wasCorrect = rating >= 4
            
            val newRepetitions: Int
            val newIntervalDays: Int
            val newEaseFactor: Double
            
            if (wasCorrect) {
                newRepetitions = vocab.repetitions + if (rating == 5) 2 else 1
                newIntervalDays = when (newRepetitions) {
                    1 -> 1
                    2 -> 3
                    3 -> 7
                    else -> {
                        val multiplier = if (rating == 5) 1.5 else 1.0
                        Math.max(1, Math.round(vocab.intervalDays * vocab.easeFactor * multiplier).toInt())
                    }
                }
                val efChange = if (rating == 5) 0.15 else 0.0
                newEaseFactor = Math.max(1.3, vocab.easeFactor + efChange)
            } else {
                newRepetitions = 0
                newIntervalDays = 1
                newEaseFactor = Math.max(1.3, vocab.easeFactor - 0.2)
            }
            
            val updatedNextReview = System.currentTimeMillis() + (newIntervalDays * 24 * 60 * 60 * 1000L)
            
            val updatedVocab = vocab.copy(
                repetitions = newRepetitions,
                intervalDays = newIntervalDays,
                easeFactor = newEaseFactor,
                nextReviewTimestamp = updatedNextReview,
                masteryLevel = if (wasCorrect) {
                    if (rating == 5) 2 else Math.min(2, vocab.masteryLevel + 1)
                } else {
                    0
                }
            )
            repository.updateVocabulary(updatedVocab)
        }
    }

    fun deleteVocabulary(id: Long) {
        viewModelScope.launch(Dispatchers.IO) {
            repository.deleteVocabularyById(id)
        }
    }

    fun updateVocabulary(vocab: Vocabulary) {
        viewModelScope.launch(Dispatchers.IO) {
            repository.updateVocabulary(vocab)
        }
    }

    fun addCustomVocabulary(word: String, translation: String, context: String) {
        viewModelScope.launch(Dispatchers.IO) {
            val currentGoal = repository.getGoalSync() ?: UserGoal()
            if (isVocabularyDuplicate(word, currentGoal.targetLanguage)) {
                return@launch
            }
            
            // Asynchronously pre-fetch Polish translations to avoid waiting later
            var polishWord = ""
            var polishCtx = ""
            try {
                polishWord = TutorAiService.translateSentenceToPolish(word, currentGoal.targetLanguage)
                if (context.isNotBlank()) {
                    polishCtx = TutorAiService.translateSentenceToPolish(context, currentGoal.targetLanguage)
                }
            } catch (e: Exception) {
                Log.e("TutorViewModel", "addCustomVocabulary background translation failed", e)
            }

            repository.insertVocabulary(
                Vocabulary(
                    word = word,
                    translation = translation,
                    language = currentGoal.targetLanguage,
                    sentenceContext = context,
                    polishWordTranslation = polishWord,
                    polishContextTranslation = polishCtx
                )
            )
        }
    }

    fun autoTranslateVocabulary(vocab: Vocabulary) {
        viewModelScope.launch(Dispatchers.IO) {
            if (vocab.polishWordTranslation.isBlank() || (vocab.sentenceContext.isNotBlank() && vocab.polishContextTranslation.isBlank())) {
                try {
                    val translatedWord = if (vocab.polishWordTranslation.isBlank()) {
                        TutorAiService.translateSentenceToPolish(vocab.word, vocab.language)
                    } else {
                        vocab.polishWordTranslation
                    }
                    val translatedCtx = if (vocab.sentenceContext.isNotBlank() && vocab.polishContextTranslation.isBlank()) {
                        TutorAiService.translateSentenceToPolish(vocab.sentenceContext, vocab.language)
                    } else {
                        vocab.polishContextTranslation
                    }
                    
                    val updatedVocab = vocab.copy(
                        polishWordTranslation = translatedWord,
                        polishContextTranslation = translatedCtx
                    )
                    repository.updateVocabulary(updatedVocab)
                } catch (e: Exception) {
                    Log.e("TutorViewModel", "autoTranslateVocabulary failed for word: ${vocab.word}", e)
                }
            }
        }
    }

    // --- Mistakes Resolution ---

    fun resolveMistake(mistake: Mistake) {
        viewModelScope.launch(Dispatchers.IO) {
            repository.updateMistake(mistake.copy(isResolved = !mistake.isResolved))
        }
    }

    fun deleteMistake(id: Long) {
        viewModelScope.launch(Dispatchers.IO) {
            repository.deleteMistakeById(id)
        }
    }

    fun processMistakeSrsReview(mistake: Mistake, rating: Int) { // 1 = Again, 4 = Good, 5 = Easy
        viewModelScope.launch(Dispatchers.IO) {
            val wasCorrect = rating >= 4
            
            val newRepetitions: Int
            val newIntervalDays: Int
            val newEaseFactor: Double
            
            if (wasCorrect) {
                newRepetitions = mistake.repetitions + if (rating == 5) 2 else 1
                newIntervalDays = when (newRepetitions) {
                    1 -> 1
                    2 -> 3
                    3 -> 7
                    else -> {
                        val multiplier = if (rating == 5) 1.5 else 1.0
                        Math.max(1, Math.round(mistake.intervalDays * mistake.easeFactor * multiplier).toInt())
                    }
                }
                val efChange = if (rating == 5) 0.15 else 0.0
                newEaseFactor = Math.max(1.3, mistake.easeFactor + efChange)
            } else {
                newRepetitions = 0
                newIntervalDays = 1
                newEaseFactor = Math.max(1.3, mistake.easeFactor - 0.2)
            }
            
            val updatedNextReview = System.currentTimeMillis() + (newIntervalDays * 24 * 60 * 60 * 1000L)
            
            val updatedMistake = mistake.copy(
                repetitions = newRepetitions,
                intervalDays = newIntervalDays,
                easeFactor = newEaseFactor,
                nextReviewTimestamp = updatedNextReview,
                isResolved = wasCorrect
            )
            repository.updateMistake(updatedMistake)
        }
    }

    fun generateAndSaveMnemonic(wordOrPhrase: String, language: String) {
        viewModelScope.launch {
            if (wordOrPhrase.isBlank()) return@launch
            _isGeneratingMnemonic.value = true
            _generatedMnemonic.value = "Generowanie mnemotechniki przez AI..."
            val association = TutorAiService.generateMnemonic(wordOrPhrase, language)
            _isGeneratingMnemonic.value = false
            _generatedMnemonic.value = association

            // If success (not containing error indicator) we save it to database
            if (!association.contains("Błąd") && !association.contains("Wystąpił błąd")) {
                repository.insertMnemonic(
                    Mnemonic(
                        wordOrPhrase = wordOrPhrase.trim(),
                        association = association,
                        language = language
                    )
                )
            }
        }
    }

    fun deleteMnemonic(id: Long) {
        viewModelScope.launch(Dispatchers.IO) {
            repository.deleteMnemonicById(id)
        }
    }

    fun clearGeneratedMnemonic() {
        _generatedMnemonic.value = null
    }

    fun generateAndSaveRichMnemonic(wordOrPhrase: String, language: String, onComplete: (Boolean) -> Unit = {}) {
        viewModelScope.launch {
            if (wordOrPhrase.isBlank()) {
                onComplete(false)
                return@launch
            }
            _isGeneratingMnemonic.value = true
            val richMnemonic = com.example.data.api.TutorAiService.generateRichMnemonic(wordOrPhrase, language)
            _isGeneratingMnemonic.value = false
            if (richMnemonic != null) {
                val moshi = com.squareup.moshi.Moshi.Builder()
                    .addLast(com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory())
                    .build()
                val adapter = moshi.adapter(com.example.data.api.RichMnemonicResponse::class.java)
                val jsonStr = adapter.toJson(richMnemonic)
                
                repository.insertMnemonic(
                    Mnemonic(
                        wordOrPhrase = wordOrPhrase.trim(),
                        association = jsonStr,
                        language = language
                    )
                )
                onComplete(true)
            } else {
                onComplete(false)
            }
        }
    }

    // --- AI Story Reader and Translation Methods ---

    fun generateReadingStory(topic: String, language: String, difficulty: String) {
        viewModelScope.launch {
            if (topic.isBlank()) return@launch
            _isGeneratingStory.value = true
            val storyResp = TutorAiService.generateReadingStory(topic, language, difficulty)
            _isGeneratingStory.value = false
            
            val moshi = com.squareup.moshi.Moshi.Builder()
                .addLast(com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory())
                .build()
            
            val vocabAdapter = moshi.adapter<List<com.example.data.api.StoryVocabularyItem>>(
                com.squareup.moshi.Types.newParameterizedType(List::class.java, com.example.data.api.StoryVocabularyItem::class.java)
            )
            val questionsAdapter = moshi.adapter<List<com.example.data.api.StoryComprehensionQuestion>>(
                com.squareup.moshi.Types.newParameterizedType(List::class.java, com.example.data.api.StoryComprehensionQuestion::class.java)
            )
            val scenariosAdapter = moshi.adapter<List<com.example.data.api.StoryScenario>>(
                com.squareup.moshi.Types.newParameterizedType(List::class.java, com.example.data.api.StoryScenario::class.java)
            )
            
            val vocabJson = storyResp.keyVocabularyList?.let { vocabAdapter.toJson(it) } ?: "[]"
            val questionsJson = storyResp.comprehensionQuestionsList?.let { questionsAdapter.toJson(it) } ?: "[]"
            val scenariosJson = storyResp.scenariosList?.let { scenariosAdapter.toJson(it) } ?: "[]"

            val newStory = Story(
                title = storyResp.title,
                content = storyResp.content,
                translation = storyResp.translation,
                language = language,
                difficulty = difficulty,
                keyVocabulary = vocabJson,
                grammarExplanation = storyResp.grammarExplanation ?: "Gramatyka w kontekście uczy się bezpośrednio z tekstu.",
                comprehensionQuestions = questionsJson,
                scenariosJson = scenariosJson
            )
            val id = repository.insertStory(newStory)
            _activeStory.value = newStory.copy(id = id)
        }
    }

    fun upgradeStoryToStoryLearning(story: Story) {
        viewModelScope.launch {
            _isGeneratingStory.value = true
            try {
                val storyResp = TutorAiService.analyzeStoryForStoryLearning(story.title, story.content, story.language)
                
                val moshi = com.squareup.moshi.Moshi.Builder()
                    .addLast(com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory())
                    .build()
                
                val vocabAdapter = moshi.adapter<List<com.example.data.api.StoryVocabularyItem>>(
                    com.squareup.moshi.Types.newParameterizedType(List::class.java, com.example.data.api.StoryVocabularyItem::class.java)
                )
                val questionsAdapter = moshi.adapter<List<com.example.data.api.StoryComprehensionQuestion>>(
                    com.squareup.moshi.Types.newParameterizedType(List::class.java, com.example.data.api.StoryComprehensionQuestion::class.java)
                )
                val scenariosAdapter = moshi.adapter<List<com.example.data.api.StoryScenario>>(
                    com.squareup.moshi.Types.newParameterizedType(List::class.java, com.example.data.api.StoryScenario::class.java)
                )
                
                val vocabJson = storyResp.keyVocabularyList?.let { vocabAdapter.toJson(it) } ?: "[]"
                val questionsJson = storyResp.comprehensionQuestionsList?.let { questionsAdapter.toJson(it) } ?: "[]"
                val scenariosJson = storyResp.scenariosList?.let { scenariosAdapter.toJson(it) } ?: "[]"

                val updatedStory = story.copy(
                    keyVocabulary = vocabJson,
                    grammarExplanation = storyResp.grammarExplanation ?: "Gramatyka w kontekście uczy się bezpośrednio z tekstu.",
                    comprehensionQuestions = questionsJson,
                    scenariosJson = scenariosJson
                )
                repository.insertStory(updatedStory)
                _activeStory.value = updatedStory
            } catch (e: Exception) {
                Log.e("TutorViewModel", "Error upgrading story", e)
            } finally {
                _isGeneratingStory.value = false
            }
        }
    }

    fun generateDynamicScenariosAndQuestions(story: Story) {
        viewModelScope.launch {
            _isGeneratingStory.value = true
            try {
                val storyResp = TutorAiService.generateMoreQuestionsAndScenarios(
                    title = story.title,
                    content = story.content,
                    grammarExplanation = story.grammarExplanation,
                    language = story.language,
                    difficulty = story.difficulty
                )
                
                val moshi = com.squareup.moshi.Moshi.Builder()
                    .addLast(com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory())
                    .build()
                
                val questionsAdapter = moshi.adapter<List<com.example.data.api.StoryComprehensionQuestion>>(
                    com.squareup.moshi.Types.newParameterizedType(List::class.java, com.example.data.api.StoryComprehensionQuestion::class.java)
                )
                val scenariosAdapter = moshi.adapter<List<com.example.data.api.StoryScenario>>(
                    com.squareup.moshi.Types.newParameterizedType(List::class.java, com.example.data.api.StoryScenario::class.java)
                )
                
                val existingQuestions = try {
                    questionsAdapter.fromJson(story.comprehensionQuestions) ?: emptyList()
                } catch (e: Exception) {
                    emptyList()
                }
                val existingScenarios = try {
                    scenariosAdapter.fromJson(story.scenariosJson) ?: emptyList()
                } catch (e: Exception) {
                    emptyList()
                }

                val newQuestions = storyResp.comprehensionQuestionsList ?: emptyList()
                val newScenarios = storyResp.scenariosList ?: emptyList()

                val mergedQuestions = (existingQuestions + newQuestions).distinctBy { it.question }
                val mergedScenarios = (existingScenarios + newScenarios).distinctBy { it.title }

                val questionsJson = questionsAdapter.toJson(mergedQuestions)
                val scenariosJson = scenariosAdapter.toJson(mergedScenarios)

                val updatedStory = story.copy(
                    comprehensionQuestions = questionsJson,
                    scenariosJson = scenariosJson
                )
                repository.insertStory(updatedStory)
                _activeStory.value = updatedStory
            } catch (e: Exception) {
                Log.e("TutorViewModel", "Error generating dynamic scenarios/questions", e)
            } finally {
                _isGeneratingStory.value = false
            }
        }
    }

    // --- City Exploration Module Methods ---

    fun generateCityModule(city: String, country: String, cefrLevel: String) {
        viewModelScope.launch {
            if (city.isBlank() || country.isBlank()) return@launch
            _isGeneratingCityModule.value = true
            _generatedCityModule.value = "Generowanie Twojego immersyjnego modułu kulturowo-językowego dla miasta $city ($country)... Może to zająć do 30 sekund."
            try {
                val result = TutorAiService.generateCityModule(city, country, cefrLevel)
                _generatedCityModule.value = result
            } catch (e: Exception) {
                Log.e("TutorViewModel", "Error generating city module", e)
                _generatedCityModule.value = "Błąd podczas generowania: ${e.localizedMessage}"
            } finally {
                _isGeneratingCityModule.value = false
            }
        }
    }

    fun clearCityModule() {
        _generatedCityModule.value = null
    }

    suspend fun getPronunciationTip(sentence: String, language: String): String {
        return try {
            TutorAiService.getPronunciationTip(sentence, language)
        } catch (e: Exception) {
            Log.e("TutorViewModel", "Error getting pronunciation tip", e)
            "Błąd połączenia z serwerem AI."
        }
    }

    fun selectStory(story: Story?) {
        _activeStory.value = story
        _wordTranslation.value = null
    }

    fun deleteStory(id: Long) {
        viewModelScope.launch(Dispatchers.IO) {
            repository.deleteStoryById(id)
            if (_activeStory.value?.id == id) {
                _activeStory.value = null
            }
        }
    }

    private val _translationCache = mutableMapOf<String, WordTranslationResponse>()

    fun translateWordFromStory(word: String, sentenceContext: String, language: String) {
        val cacheKey = "${language.lowercase()}_${word.trim().lowercase()}"
        val cached = _translationCache[cacheKey]
        if (cached != null) {
            _wordTranslation.value = cached
            return
        }
        viewModelScope.launch {
            if (word.isBlank()) return@launch
            _isTranslatingWord.value = true
            val result = TutorAiService.translateSingleWord(word, sentenceContext, language)
            if (result.translation != "Błąd" && result.translation != "Brak klucza API" && result.translation != "Błąd parsowania") {
                _translationCache[cacheKey] = result
            }
            _wordTranslation.value = result
            _isTranslatingWord.value = false
        }
    }

    fun clearWordTranslation() {
        _wordTranslation.value = null
    }

    fun saveStoryWordToVocabulary(word: String, translation: String, language: String, sentenceContext: String) {
        viewModelScope.launch(Dispatchers.IO) {
            if (isVocabularyDuplicate(word, language)) {
                return@launch
            }
            var polishWord = ""
            var polishCtx = ""
            try {
                polishWord = TutorAiService.translateSentenceToPolish(word.trim(), language)
                if (sentenceContext.isNotBlank()) {
                    polishCtx = TutorAiService.translateSentenceToPolish(sentenceContext.trim(), language)
                }
            } catch (e: Exception) {
                Log.e("TutorViewModel", "saveStoryWordToVocabulary background translation failed", e)
            }

            val vocab = Vocabulary(
                word = word.trim(),
                translation = translation.trim(),
                language = language,
                sentenceContext = sentenceContext.trim(),
                polishWordTranslation = polishWord,
                polishContextTranslation = polishCtx
            )
            repository.insertVocabulary(vocab)
        }
    }

    fun saveCustomMnemonic(word: String, association: String, language: String) {
        viewModelScope.launch(Dispatchers.IO) {
            repository.insertMnemonic(
                Mnemonic(
                    wordOrPhrase = word.trim(),
                    association = association.trim(),
                    language = language
                )
            )
        }
    }

    fun populateLegendarySamples() {
        viewModelScope.launch(Dispatchers.IO) {
            val currentGoal = repository.getGoalSync() ?: UserGoal(targetLanguage = "English")
            val targetLang = if (currentGoal.targetLanguage.isNotBlank()) currentGoal.targetLanguage else "English"

            // 1. awkward
            val awkJson = """{"word":"awkward","translation":"niezręczny","contextSentence":"He gave an awkward smile during the photo shoot.","contextTranslation":"Posłał niezręczny uśmiech podczas sesji zdjęciowej.","situation":"Używamy tego słowa, gdy sytuacja jest krępująca, społecznie niewygodna lub gdy czujemy się zakłopotani.","association":"Awkward brzmi trochę jak 'A, Kocur!'. Wyobraź sobie, że na eleganckim weselu nagle na stół wskakuje wielki, gruby kocur i zrzuca tort. Nastaje niesamowicie 'awkward' (niezręczna) cisza, a goście posyłają sobie zakłopotane spojrzenia!","emojis":"🐈🎂😬🤵","visualScene":"Wielki, puszysty kocur siedzący na środku rozbitego tortu weselnego, podczas gdy panna młoda patrzy na niego z otwartą buzią."}"""

            // 2. throw under the bus
            val busJson = """{"word":"throw under the bus","translation":"poświęcić kogoś dla własnej korzyści","contextSentence":"My colleague threw me under the bus in front of the boss.","contextTranslation":"Mój kolega z pracy poświęcił mnie (rzucił pod autobus) przed szefem.","situation":"Używane, gdy ktoś zrzuca winę na inną osobę lub zdradza jej zaufanie, aby samemu uniknąć kłopotów lub zyskać aprobatę.","association":"Dosłownie 'rzucić kogoś pod autobus'. Wyobraź sobie, jak w biurze szef pyta kto zepsuł ekspres do kawy, a Twój kolega nagle otwiera okno i dosłownie rzuca Cię pod pędzący żółty autobus miejski, żeby samemu wyjść na niewiniątko!","emojis":"🚌🏢☕🤫","visualScene":"Żółty autobus szkolny zatrzymujący się gwałtownie przed biurowcem, z którego wylatuje zszokowany pracownik z kubkiem kawy."}"""

            // 3. make out
            val makeJson = """{"word":"make out","translation":"dostrzec / usłyszeć coś z trudem","contextSentence":"I could barely make out the shapes in the heavy fog.","contextTranslation":"Ledwo mogłem dostrzec kształty w gęstej mgle.","situation":"Gdy próbujemy coś zobaczyć lub usłyszeć w trudnych warunkach (np. we mgle, w hałasie, z daleka).","association":"Make out kojarzy się z 'Makijaż out' (makijaż spłynął). Wyobraź sobie, że dziewczyna stoi w gęstej mgle, a deszcz zmył jej cały makijaż. Jej chłopak mruży oczy i z wielkim trudem próbuje 'make out' (dostrzec) jej prawdziwą twarz bez makijażu!","emojis":"🌫️🌧️💄👁️","visualScene":"Postać z rozmazanym czarnym tuszem pod oczami, wyłaniająca się z gęstej, szarej mgły pełnej kropli deszczu."}"""

            // 4. hang out
            val hangJson = """{"word":"hang out","translation":"spędzać wspólnie czas / relaksować się","contextSentence":"We should hang out sometime after work.","contextTranslation":"Powinniśmy kiedyś spędzić razem czas po pracy.","situation":"Używane w nieformalnych sytuacjach, gdy chcemy spędzić czas ze znajomymi bez konkretnego, poważnego celu - po prostu odpocząć razem.","association":"Hang out dosłownie oznacza 'wisieć na zewnątrz'. Wyobraź sobie, że Ty i Twoi przyjaciele po ciężkim dniu w pracy nie idziecie do pubu, tylko wieszacie się na wieszakach na pranie na tarasie i rozmawiacie, pijąc kawę na świeżym powietrzu!","emojis":"🧺👕🛋️🍻","visualScene":"Grupa roześmianych przyjaciół w garniturach, wiszących beztrosko na wielkim sznurze do prania z kubkami piwa w dłoniach."}"""

            // 5. espeto
            val espJson = """{"word":"espeto","translation":"grillowana sardynka na kiju plażowym","contextSentence":"We ate a delicious traditional espeto at the beach chiringuito.","contextTranslation":"Zjedliśmy pyszną tradycyjną sardynkę z grilla w plażowej knajpce.","situation":"Tradycyjne danie z Malagi (Andaluzja), gdzie świeże ryby nadziewa się na trzcinowe kije i grilluje na piasku nad żarem z drewna oliwnego.","association":"Espeto kojarzy się ze 'szpadą' lub 'szpitem'. Wyobraź sobie, że kelner w Maladze zamiast talerza przynosi Ci wielką piracką szpadę (espeto), na którą nadziane są srebrzyste ryby, i musisz je zjeść prosto z tego ostrza!","emojis":"🍢🐟⚔️🔥🏖️","visualScene":"Płonący grill w starej drewnianej łodzi rybackiej na plaży, a nad nim wbite w piasek kije z pieczącymi się rybami."}"""

            val samples = listOf(
                Pair(Vocabulary(word = "awkward", translation = "niezręczny", language = targetLang, sentenceContext = "He gave an awkward smile during the photo shoot."), awkJson),
                Pair(Vocabulary(word = "throw under the bus", translation = "poświęcić kogoś dla własnej korzyści", language = targetLang, sentenceContext = "My colleague threw me under the bus in front of the boss."), busJson),
                Pair(Vocabulary(word = "make out", translation = "dostrzec / usłyszeć coś z trudem", language = targetLang, sentenceContext = "I could barely make out the shapes in the heavy fog."), makeJson),
                Pair(Vocabulary(word = "hang out", translation = "spędzać wspólnie czas / relaksować się", language = targetLang, sentenceContext = "We should hang out sometime after work."), hangJson),
                Pair(Vocabulary(word = "espeto", translation = "grillowana sardynka na kiju plażowym", language = "Spanish", sentenceContext = "We ate a delicious traditional espeto at the beach chiringuito."), espJson)
            )

            samples.forEach { (vocab, json) ->
                val vocabExists = repository.getRecentVocabularySync().any { it.word.equals(vocab.word, ignoreCase = true) }
                if (!vocabExists) {
                    repository.insertVocabulary(vocab)
                }
                val mnemExists = allMnemonics.value.any { it.wordOrPhrase.equals(vocab.word, ignoreCase = true) }
                if (!mnemExists) {
                    repository.insertMnemonic(
                        Mnemonic(
                            wordOrPhrase = vocab.word,
                            association = json,
                            language = vocab.language
                        )
                    )
                }
            }
        }
    }
}

class TutorViewModelFactory(
    private val application: Application,
    private val repository: TutorRepository
) : ViewModelProvider.Factory {
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        if (modelClass.isAssignableFrom(TutorViewModel::class.java)) {
            @Suppress("UNCHECKED_CAST")
            return TutorViewModel(application, repository) as T
        }
        throw IllegalArgumentException("Unknown ViewModel class")
    }
}
