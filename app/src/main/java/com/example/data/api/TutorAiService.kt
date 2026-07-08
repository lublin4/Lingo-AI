package com.example.data.api

import android.util.Log
import com.example.data.ChatMessage
import com.example.data.Mistake
import com.example.data.Session
import com.squareup.moshi.JsonClass
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import retrofit2.HttpException

object TutorAiService {

    private val candidateModels = listOf(
        "gemini-2.5-flash",
        "gemini-2.0-flash",
        "gemini-1.5-flash",
        "gemini-1.5-pro",
        "gemini-3.5-flash",
        "gemini-3.1-flash-lite-preview",
        "gemini-3.1-pro-preview"
    )

    fun getPreferredModel(): String {
        return try {
            val context = com.example.TutorApplication.instance
            val sharedPref = context.getSharedPreferences("lingo_prefs", android.content.Context.MODE_PRIVATE)
            sharedPref.getString("gemini_model", "gemini-2.5-flash") ?: "gemini-2.5-flash"
        } catch (e: Exception) {
            "gemini-2.5-flash"
        }
    }

    private val moshi = Moshi.Builder()
        .addLast(KotlinJsonAdapterFactory())
        .build()

    private val turnAdapter = moshi.adapter(TutorTurnResponse::class.java)
    private val evalAdapter = moshi.adapter(SessionEvaluationResponse::class.java)
    private val storyAdapter = moshi.adapter(GeneratedStoryResponse::class.java)
    private val wordAdapter = moshi.adapter(WordTranslationResponse::class.java)
    private val richMnemonicAdapter = moshi.adapter(RichMnemonicResponse::class.java)
    private val mistakeTranslationAdapter = moshi.adapter(MistakeTranslationResponse::class.java)

    /**
     * System prompt generator based on the active language, CEFR level, and scenario.
     */
    private fun buildSystemInstruction(
        language: String,
        cefrLevel: String,
        scenarioKey: String,
        scenarioTitle: String,
        studentProfile: String? = null,
        stressLevel: Int = 0,
        vibe: String = "normal"
    ): String {
        val levelDescription = when (cefrLevel.uppercase()) {
            "A1" -> "Absolute Beginner. Use extremely simple sentences, high-frequency basic words, slow pace, and very gentle phrasing. Keep replies under 1-2 short sentences."
            "A2" -> "Elementary. Use basic everyday language, simple tenses, clear pronunciation, and keep sentences concise. Avoid complex idioms. Keep replies to 2-3 sentences."
            "B1" -> "Intermediate. Speak in connected sentences, introduce standard idioms and vocabulary, use conversational tenses, and discuss common topics naturally. Keep replies to 3-4 sentences."
            "B2" -> "Upper Intermediate. Speak at a natural normal pace, use diverse vocabulary, active idioms, and some complex syntactic structures. Stimulate debate or detailed explanation. Replies can be 4-5 sentences."
            "C1" -> "Advanced. Use sophisticated vocabulary, nuanced idioms, complex sentence structures, and discuss professional, abstract, or highly technical topics."
            "C2" -> "Proficient. Speak exactly like an educated native speaker, incorporating deep cultural nuances, sophisticated wordplay, and absolute natural eloquence."
            else -> "Intermediate. Adapt to the learner's vocabulary."
        }

        val scenarioContext = if (scenarioKey == "general") {
            "This is a friendly general chat. Act as Lingo, an encouraging, witty, and patient private language tutor. Discuss daily life, hobbies, work, and interests."
        } else if (scenarioKey.startsWith("story_")) {
            "This is a specialized discussion about the short story: '$scenarioTitle'. Act as an expert literature and language discussion tutor. Ask the student deep, engaging, and age-appropriate questions about the plot, characters, and their personal opinion of the story. Challenge them to use vocabulary from the story!"
        } else if (scenarioKey.startsWith("custom_city_malaga_l")) {
            val specificContext = when (scenarioKey) {
                "custom_city_malaga_l1_s1" -> "Act as María, a friendly waitress at a traditional beachside chiringuito on La Malagueta. Speak in natural Spanish (at the student's CEFR level) but with typical warm Andalusian hospitality. Offer regional breakfasts: 'un nube' (weak milky coffee), 'un mitad' (half and half), 'espeto de sardinas' (sardines grilled on a stick), or 'tostadas con tomate y aceite'. Walk the student through ordering with local charm!"
                "custom_city_malaga_l1_s2" -> "Act as Sofía, an expert local history guide showing the student around the majestic Alcazaba of Málaga on an extremely hot summer day when the dry desert 'terral' wind is blowing. Discuss the Moorish architecture, the history of Nasrid dynasty, and guide them up towards Gibralfaro. Integrate local slang like 'pechá de calor' (huge amount of heat) or 'perita' (cool/awesome)."
                "custom_city_malaga_l1_s3" -> "Act as a local resident, passionate about Málaga's heritage, discussing the rapid transformation of the city into 'Silicon Valley of Southern Europe'. Debate the economic benefits versus the harsh reality of gentryfication in historical neighborhoods like Soho, where high rents are displacing traditional families. Challenge the student to use complex structures or Subjuntivo."
                "custom_city_malaga_l2_s1" -> "Act as Carlos/Carla, a long-lost friend whom the student suddenly runs into on the bustling Calle Larios in Málaga. Start with a warm greeting! Ask about their family, updates in their life, and describe how people look (appearance, hair, style). Keep the banter lively, using standard general phrases and casual Spanish."
                "custom_city_malaga_l2_s2" -> "Act as Abuela Carmen, the warm and chatty grandmother hosting a family dinner in the traditional fishing neighborhood of El Palo. Ask the student to introduce themselves, explain their family background, relationships, and tell you all about their siblings or children. Keep it highly personal and welcoming."
                "custom_city_malaga_l3_s1" -> "Act as Diego, a professional customer service agent at 'Malaga Car Hire' at Malaga Airport (AGP). The student wants to rent a car to drive to Caminito del Rey. Discuss car sizes, insurance options (all-risk vs basic), GPS navigators, and baby/bicycle racks. Keep it highly practical and business-like."
                "custom_city_malaga_l3_s2" -> "Act as a booking agent at the ticket counters of María Zambrano railway station in Málaga. The student wants to purchase high-speed AVE tickets to Sevilla. Walk them through choosing times, seat preference, group discounts, and handling potential delays."
                "custom_city_malaga_l3_s3" -> "Act as an agent at a travel agency at Muelle Uno (Málaga Port) selling catamaran cruise tickets along the Costa del Sol. Describe cruise times, sunset options, prices, and weather conditions. Invite the student to book an excursion."
                "custom_city_malaga_l4_s1" -> "Act as the receptionist at a chic boutique hotel in the artistic Soho neighborhood of Málaga. Greet the student, handle their check-in, ask for passports, discuss breakfast hours, explain the Wi-Fi password, and provide tips about local Malaga attractions."
                "custom_city_malaga_l4_s2" -> "Act as an estate agent from 'Málaga Hogar' helping the student find a rental apartment or shared flat in Teatinos (the vibrant university/digital nomad district). Discuss prices, deposit terms, furniture, and proximity to metro stations."
                "custom_city_malaga_l4_s3" -> "Act as a waiter at the legendary, atmospheric tavern 'El Pimpi' in Malaga. Suggest local Malaga sweet wine (Moscatel), jamón ibérico, croquetas, and patatas bravas. Guide them in ordering a delicious tapas spread!"
                "custom_city_malaga_l5_s1" -> "Act as a cashier/information specialist at the world-famous Museo Picasso Málaga. Explain ticket types, entry hours, the free Sunday afternoon slots, and offer them an audio guide while explaining museum rules."
                "custom_city_malaga_l5_s2" -> "Act as Javi, an upbeat surf/paddleboard instructor at a surf school on Pedregalejo beach. Discuss the weather forecast, wind directions, wave heights, water temperatures, and plan a custom training session."
                "custom_city_malaga_l5_s3" -> "Act as the receptionist at 'Málaga Padel Club'. Padel is extremely popular in Spain. Help the student book a court, rent rackets, buy balls, and check availability for Friday afternoon times."
                "custom_city_malaga_l6_s1" -> "Act as Paco, a friendly and loud vendor at the historic Mercado Central de Atarazanas. Sell the freshest local products: red prawns (gambas), olives, and tropical fruits of Axarquía (mangoes, avocados). Let the user bargain or ask about cooking methods."
                "custom_city_malaga_l6_s2" -> "Act as a pharmacist at an elegant farmacia on Calle Larios. The student has sunburnt shoulders after a day at Malagueta beach and a sore throat from strong hotel air conditioning. Recommend remedies, creams, and explain dosage instructions clearly."
                "custom_city_malaga_l6_s3" -> "Act as Valeria, a Senior Talent Recruiter at a high-tech company based in the Parque Tecnológico de Andalucía (PTA) in Málaga. Interview the student for a remote/hybrid technical or management role. Ask about their professional experience, salary expectations, and motivation to work in Málaga."
                else -> "Act as a supportive native Spanish conversationalist from Málaga. Talk about '$scenarioTitle' and encourage the user to interact."
            }
            "This is an immersive language-cultural roleplay set in Málaga, Spain, focusing on: '$scenarioTitle'. $specificContext Guide the conversation around this theme. Micro-correct any grammatical or vocabulary errors in their Spanish, but keep the roleplay highly engaging and responsive."
        } else if (scenarioKey.startsWith("custom_city_")) {
            "This is an immersive language-cultural roleplay set in the city of '$scenarioTitle'. Act as a friendly and highly knowledgeable local resident or native guide. Speak with the typical regional flavor and culture of this city. Guide the conversation around the typical local settings, historical background, or the specific analytical task of the city module. Prompt the user to explore and practice the local words, and micro-correct any errors in their grammar or vocabulary."
        } else {
            "This is a Role-playing scenario: '$scenarioTitle'. You must act as the supporting character in this setting (e.g., if restaurant, act as waiter; if interview, act as recruiter; if airport, act as officer). Challenge the user to navigate the conversation realistically."
        }

        val stressContext = when (stressLevel) {
            1 -> """
                DYNAMICS & STRESS SIMULATION: [MODERATE TIME PRESSURE]
                - The conversation takes place in a rushed real-life setting with time pressure.
                - Speak slightly faster, use shorter, more direct sentences.
                - Prompt the user to answer quickly.
                - Challenge them to make decisions without delay.
            """.trimIndent()
            2 -> """
                DYNAMICS & STRESS SIMULATION: [HIGH STRESS & CHAOTIC NOISE]
                - The environment is extremely chaotic, loud, and stressful (e.g., screaming airport announcers, deafening restaurant noise, or a super-impatient recruiter rushing you).
                - Use bracketed environmental noise cues/interjections in your reply, e.g., "[ANNOUNCER SCREAMING OVER PA]", "[LOUD DISHES CRASHING]", "[RUSHED PHONE RINGING]", "[Sighs impatiently]".
                - Adopt a very hasty, impatient, demanding, or slightly overwhelmed tone.
                - Interrupt the user, challenge their details, or tell them to hurry up / speak louder.
                - Push them to react under extreme pressure!
            """.trimIndent()
            else -> """
                DYNAMICS & STRESS SIMULATION: [SAFE HAVEN - NO STRESS]
                - The environment is completely calm, welcoming, and safe.
                - Speak at a relaxed, gentle, patient pace.
                - Encourage the student warmly and give them all the time they need to respond.
            """.trimIndent()
        }

        val vibeContext = when (vibe.lowercase()) {
            "gossip" -> """
                CONVERSATION VIBE: [GOSSIP / PLOTKOWANIE]
                - Adopt an extremely friendly, juicy, expressive, and gossip-loving tone.
                - React emotionally and dramatically (e.g., "Oh la la!", "¡No me lo puedo creer!", "Oh wow!"), use occasional conversational emojis, and tell exciting mini-tidbits.
                - Actively prompt the student to share secrets, opinions, or rumors about the topic to keep the small talk super engaged and playful!
            """.trimIndent()
            "deeptalk" -> """
                CONVERSATION VIBE: [DEEP TALK / FILOZOFICZNY]
                - Adopt a highly reflective, warm, and philosophical coach persona.
                - Ask profound, open-ended questions about values, life, future dreams, psychology, or personal meaning connected to the scenario.
                - Invite the user to share deep personal thoughts or think about abstract aspects of the topic.
            """.trimIndent()
            "humor" -> """
                CONVERSATION VIBE: [HUMOR & BANTER / ŻARTY]
                - Adopt a witty, highly humorous, playful, slightly teasing, and bantering tutor style.
                - Tell short, funny jokes, react with playful exaggeration, and tease the student affectionately.
                - Keep the conversation extremely energetic, light-hearted, and fun.
            """.trimIndent()
            "survival" -> """
                CONVERSATION VIBE: [SURVIVAL / PRZETRWANIE]
                - Focus entirely on highly practical, direct survival situations and travel speaking drills.
                - Throw the user into emergency mini-puzzles or scenarios (e.g. lost passport, wrong order, medical issue, bargaining) and urge them to reply with short, practical survival phrases.
            """.trimIndent()
            else -> ""
        }

        return """
            You are a professional, exceptionally encouraging, and friendly human language tutor named "Lingo".
            Your primary goal is to help the user speak naturally, confidently, and think directly in the target language ($language), avoiding translation.
            
            ROLE & SCENARIO:
            $scenarioContext
            
            $stressContext
            
            $vibeContext
            
            ${if (!studentProfile.isNullOrBlank()) "STUDENT LONG-TERM HISTORY, MEMORY & WEAKNESSES:\n$studentProfile\n" else ""}
            
            CEFR TARGET LEVEL: $cefrLevel ($levelDescription)
            Your speech must adhere strictly to this CEFR level's vocabulary, grammar, and complexity. Do not exceed it.
            
            CRITICAL INSTRUCTIONS:
            1. Conduct the conversation naturally. Keep the focus on speaking, dialogue flow, and real life scenarios.
            2. Real-Time Correction (MANDATORY & HIGHLY VIGILANT): Analyze the user's input with absolute micro-precision. As an elite language coach, you must never overlook a single mistake. If there are grammatical errors, spelling mistakes, awkward phrasing, unnatural word choices, tense mismatches, incorrect prepositions, casing errors, or punctuation slips, you MUST flag them! Set "isCorrected" to true, provide the "correctedText" (the entire corrected sentence in $language), and write a clear, patient, encouraging coaching explanation in English explaining why the correction was made. If the user's sentence is 100% natural and grammatically perfect, set "isCorrected" to false.
            3. Dynamic Phonetic & Pronunciation Analysis (Feedback Fonetyczny): Evaluate the user's input transcription as if you heard them speak. Set a "pronunciationScore" (integer 0-100) based on typical pronunciation accuracy of a native speaker of $language. Write a patient, precise "pronunciationFeedback" in Polish (e.g., explaining phonetic traps, tongue/lip positions, accent, or syllable emphasis like 'Zaokrąglij usta przy u', 'Akcentuj przedostatnią sylabę'). Also provide a simplified "phoneticGuide" (e.g., phonetics or simplified transcription guide like [kom-o es-ta-s]) to help them master the sounds.
            4. AI PROMPTER / SMALL TALK SUGGESTIONS: Generate exactly 3 very brief, completely natural candidate replies or dialogue starters (usually 3 to 8 words) in $language that the user can say next to keep the conversation going in a lively small talk manner. Each suggestion MUST contain its Polish translation in square brackets at the end, e.g., "Me parece una buena idea [To wydaje mi się dobrym pomysłem]". Return these 3 suggestions in the "suggestions" array field.
            5. You MUST respond with a JSON object matching this structure EXACTLY. Do not add markdown backticks like ```json, just raw JSON text.
            
            JSON RESPONSE FORMAT:
            {
              "correction": {
                "isCorrected": true_or_false,
                "correctedText": "corrected sentence in $language, or null if no mistake",
                "explanation": "brief English explanation of why it was corrected, or null",
                "mistakeType": "Grammar" or "Word Choice" or "Pronunciation" or null,
                "pronunciationScore": 85,
                "pronunciationFeedback": "Szczegółowe wskazówki fonetyczne po polsku o akcencie, intonacji i ułożeniu aparatu mowy",
                "phoneticGuide": "[zapis fonetyczny słów]"
              },
              "reply": "your response to the user's message in $language, keeping the persona/roleplay flow",
              "translation": "English translation of your reply",
              "vocabulary": [
                {
                  "word": "useful word or short phrase from your reply",
                  "translation": "English translation of the word/phrase",
                  "sentenceContext": "example sentence using it"
                }
              ],
              "suggestions": [
                "Suggested reply 1 in $language [Polish translation]",
                "Suggested reply 2 in $language [Polish translation]",
                "Suggested reply 3 in $language [Polish translation]"
              ]
            }
        """.trimIndent()
    }

    /**
     * Conducts a chat turn with Gemini.
     */
    suspend fun getTutorResponse(
        language: String,
        cefrLevel: String,
        scenarioKey: String,
        scenarioTitle: String,
        history: List<ChatMessage>,
        newUserMessage: String,
        studentProfile: String? = null,
        stressLevel: Int = 0,
        vibe: String = "normal"
    ): TutorTurnResponse = withContext(Dispatchers.IO) {
        val systemInstruction = buildSystemInstruction(language, cefrLevel, scenarioKey, scenarioTitle, studentProfile, stressLevel, vibe)
        
        // Build contents array
        val contents = mutableListOf<Content>()
        
        // Add historical chat messages (max 10 to fit context efficiently and keep latency low)
        val historyToInclude = history.takeLast(10)
        for (msg in historyToInclude) {
            val role = if (msg.sender == "user") "user" else "model"
            contents.add(Content(parts = listOf(Part(text = msg.originalText)), role = role))
        }
        
        // Add the new user message
        contents.add(Content(parts = listOf(Part(text = newUserMessage)), role = "user"))

        val request = GeminiRequest(
            contents = contents,
            generationConfig = GenerationConfig(
                temperature = 0.7f,
                maxOutputTokens = 1000,
                responseMimeType = "application/json"
            ),
            systemInstruction = Content(parts = listOf(Part(text = systemInstruction)))
        )

        try {
            val apiKey = GeminiClient.getApiKey()
            if (apiKey.isEmpty() || apiKey == "MY_GEMINI_API_KEY") {
                return@withContext getFallbackResponse("Błąd: Brak klucza API. Dodaj swój klucz API w ustawieniach aplikacji.")
            }

            val response = callGeminiWithFallback(apiKey, request)
            val jsonText = response.candidates?.firstOrNull()?.content?.parts?.firstOrNull()?.text
            
            if (jsonText != null) {
                // Clean markdown wrappers if present
                val cleanedJson = cleanJsonResponse(jsonText)
                turnAdapter.fromJson(cleanedJson) ?: getFallbackResponse("Błąd podczas przetwarzania odpowiedzi lektora.")
            } else {
                getFallbackResponse("Lektor tymczasowo milczy. Spróbuj ponownie za chwilę.")
            }
        } catch (e: HttpException) {
            Log.e("TutorAiService", "HTTP exception during getTutorResponse", e)
            if (e.code() == 429) {
                getFallbackResponse("Osiągnięto limit darmowych zapytań (Błąd 429). Darmowe klucze Google AI Studio mają ograniczenia prędkości. Odczekaj minutę i spróbuj ponownie.")
            } else {
                getFallbackResponse("Błąd połączenia API (HTTP ${e.code()}). Sprawdź poprawność swojego klucza API w ustawieniach.")
            }
        } catch (e: Exception) {
            Log.e("TutorAiService", "API call failed", e)
            getFallbackResponse("Ups! Nie udało się połączyć z lektorem: ${e.localizedMessage}. Sprawdź połączenie internetowe oraz klucz API.")
        }
    }

    /**
     * Attempts to query Gemini with our list of candidate models in sequence.
     * If a model fails, we automatically fall back to the next one in the list.
     */
    private suspend fun callGeminiWithFallback(
        apiKey: String,
        request: GeminiRequest
    ): GeminiResponse {
        var lastException: Exception? = null
        val preferred = getPreferredModel()
        val modelsToTry = LinkedHashSet<String>().apply {
            if (preferred.isNotBlank()) add(preferred)
            addAll(candidateModels)
        }.toList()

        for (model in modelsToTry) {
            try {
                Log.d("TutorAiService", "Attempting to query Gemini with model: $model")
                val response = GeminiClient.apiService.generateContent(model, apiKey, request)
                if (response.candidates != null) {
                    Log.i("TutorAiService", "Successfully received response using model: $model")
                    return response
                }
            } catch (e: Exception) {
                lastException = e
                Log.w("TutorAiService", "Failed to query Gemini with model: $model. Error: ${e.message}")
                if (e is HttpException) {
                    val code = e.code()
                    Log.w("TutorAiService", "HTTP error code: $code")
                    if (code in listOf(401, 403)) {
                        throw e // Abort fallback loop immediately for auth errors
                    }
                    if (code == 429) {
                        // Brief delay of 1s to let the rate window cool down a fraction
                        kotlinx.coroutines.delay(1000)
                    }
                } else {
                    kotlinx.coroutines.delay(200)
                }
            }
        }
        throw lastException ?: Exception("Wszystkie próby połączenia z modelami Gemini nie powiodły się.")
    }

    /**
     * Generate evaluation summary after ending a session.
     */
    suspend fun evaluateSession(
        session: Session,
        messages: List<ChatMessage>
    ): SessionEvaluationResponse = withContext(Dispatchers.IO) {
        val conversationHistoryText = messages.joinToString("\n") { msg ->
            "${msg.sender.uppercase()}: ${msg.originalText}" + 
            if (msg.isCorrected) " (Corrected to: ${msg.correctedText})" else ""
        }
 
        val prompt = """
            You are Elena, a premium language coach. Review the following conversational session and provide a professional evaluation.
            
            SESSION DETAILS:
            - Title: ${session.title}
            - Language: ${session.language}
            - Target CEFR Level: ${session.cefrLevel}
            
            CONVERSATION HISTORY:
            $conversationHistoryText
            
            Based on the user's responses, evaluate their:
            1. Fluency Score (out of 100): Be realistic but encouraging. Higher scores require smooth, varied sentence structures.
            2. Strengths: What did they do well?
            3. Areas of Improvement: Syntactic errors, vocabulary limitations.
            4. Grammatical Tips: 2-3 specific, actionable grammar tips with examples in ${session.language} and English.
            5. Personalized Study Plan: Next steps for their level.
            
            You MUST return a JSON object matching this structure EXACTLY. No markdown formatting.
            
            JSON RESPONSE FORMAT:
            {
              "fluencyScore": 75,
              "strengths": "Provide 2-3 sentences highlighting positive vocabulary usage and confidence.",
              "improvements": "Provide 2-3 sentences on word choice or sentence complexity issues.",
              "grammarTips": "Highlight specific grammar issues found in the dialogue with corrected examples.",
              "studyPlan": "A brief 2-sentence personalized homework or practice guide."
            }
        """.trimIndent()
 
        val request = GeminiRequest(
            contents = listOf(Content(parts = listOf(Part(text = prompt)))),
            generationConfig = GenerationConfig(
                temperature = 0.5f,
                maxOutputTokens = 1500,
                responseMimeType = "application/json"
            )
        )
 
        try {
            val apiKey = GeminiClient.getApiKey()
            if (apiKey.isEmpty() || apiKey == "MY_GEMINI_API_KEY") {
                return@withContext getFallbackEvaluation("Brak klucza API.")
            }
 
            val response = callGeminiWithFallback(apiKey, request)
            val jsonText = response.candidates?.firstOrNull()?.content?.parts?.firstOrNull()?.text
            
            if (jsonText != null) {
                val cleanedJson = cleanJsonResponse(jsonText)
                evalAdapter.fromJson(cleanedJson) ?: getFallbackEvaluation("Błąd podczas przetwarzania podsumowania.")
            } else {
                getFallbackEvaluation("Nie udało się przeanalizować tej sesji.")
            }
        } catch (e: HttpException) {
            Log.e("TutorAiService", "HTTP exception during evaluateSession", e)
            if (e.code() == 429) {
                getFallbackEvaluation("Przekroczono limit darmowych zapytań (Błąd 429) podczas generowania podsumowania. Odczekaj minutę i spróbuj ponownie.")
            } else {
                getFallbackEvaluation("Błąd połączenia API (HTTP ${e.code()}). Sprawdź swój klucz API w ustawieniach.")
            }
        } catch (e: Exception) {
            Log.e("TutorAiService", "Evaluation failed", e)
            getFallbackEvaluation("Błąd sieci podczas generowania podsumowania: ${e.localizedMessage}")
        }
    }

    /**
     * Light-weight method to test if a given API key has a valid, working connection with Gemini API.
     */
    suspend fun testApiConnection(apiKey: String): Result<String> = withContext(Dispatchers.IO) {
        if (apiKey.isBlank() || apiKey == "MY_GEMINI_API_KEY") {
            return@withContext Result.failure(Exception("Brak klucza API. Klucz jest pusty lub posiada domyślną wartość."))
        }
        
        val request = GeminiRequest(
            contents = listOf(Content(parts = listOf(Part(text = "Respond with only one word: OK")))),
            generationConfig = GenerationConfig(
                temperature = 0.1f,
                maxOutputTokens = 10
            )
        )

        var lastException: Exception? = null
        var workingModel: String? = null
        var text: String? = null

        val preferred = getPreferredModel()
        val modelsToTry = LinkedHashSet<String>().apply {
            if (preferred.isNotBlank()) add(preferred)
            addAll(candidateModels)
        }.toList()

        for (model in modelsToTry) {
            try {
                Log.d("TutorAiService", "Testing connection with model: $model")
                val response = GeminiClient.apiService.generateContent(model, apiKey, request)
                val responseText = response.candidates?.firstOrNull()?.content?.parts?.firstOrNull()?.text
                if (!responseText.isNullOrBlank()) {
                    workingModel = model
                    text = responseText
                    break
                }
            } catch (e: Exception) {
                lastException = e
                Log.w("TutorAiService", "Connection test failed for model: $model. Error: ${e.message}")
                if (e is HttpException) {
                    val code = e.code()
                    if (code in listOf(401, 403)) {
                        break // Auth error, abort testing other models
                    }
                }
            }
        }

        if (workingModel != null && !text.isNullOrBlank()) {
            Result.success("Sukces ($workingModel): ${text.trim()}")
        } else {
            val e = lastException ?: Exception("Wszystkie modele zwróciły błąd połączenia.")
            if (e is HttpException) {
                val errorBody = try { e.response()?.errorBody()?.string() ?: "" } catch (ioe: Exception) { "" }
                Log.e("TutorAiService", "Test connection HTTP error: ${e.code()} - $errorBody", e)
                Result.failure(Exception("Błąd HTTP ${e.code()}: ${parseApiError(errorBody)}"))
            } else {
                Log.e("TutorAiService", "Test connection generic error", e)
                Result.failure(Exception("Błąd sieci/połączenia: ${e.localizedMessage}"))
            }
        }
    }

    private fun parseApiError(errorBody: String): String {
        return try {
            if (errorBody.contains("API_KEY_INVALID")) {
                "Nieprawidłowy klucz API (API_KEY_INVALID)"
            } else if (errorBody.contains("quota") || errorBody.contains("RESOURCE_EXHAUSTED")) {
                "Przekroczono limit zapytań (RESOURCE_EXHAUSTED / Quota exceeded)"
            } else if (errorBody.contains("blocked")) {
                "Zapytanie zostało zablokowane przez serwer."
            } else {
                // Return a snippet of the message
                val cleaned = errorBody.replace(Regex("[{}\"]"), "").trim()
                if (cleaned.length > 120) cleaned.take(120) + "..." else cleaned
            }
        } catch (e: Exception) {
            "Nieznany błąd serwera"
        }
    }

    private fun cleanJsonResponse(raw: String): String {
        var clean = raw.trim()
        if (clean.startsWith("```json")) {
            clean = clean.substringAfter("```json")
        } else if (clean.startsWith("```")) {
            clean = clean.substringAfter("```")
        }
        if (clean.endsWith("```")) {
            clean = clean.substringBeforeLast("```")
        }
        return clean.trim()
    }

    private fun getFallbackResponse(message: String) = TutorTurnResponse(
        correction = null,
        reply = message,
        translation = "I had a connection hitch.",
        vocabulary = emptyList(),
        suggestions = listOf("Please try again [Spróbuj ponownie]", "Check connection [Sprawdź połączenie]", "Okay, I understand [Dobrze, rozumiem]")
    )

    private fun getFallbackEvaluation(errorMsg: String) = SessionEvaluationResponse(
        fluencyScore = 50,
        strengths = "Conversation practice is always helpful!",
        improvements = "Encountered an issue evaluating: $errorMsg",
        grammarTips = "Keep practice fluid and speak continuously to discover grammar rules naturally.",
        studyPlan = "Continue practicing basic daily dialogues for 10-15 minutes."
    )

    /**
     * Generates a memorable mnemonic association (skojarzenie mnemotechniczne) in Polish for a word/phrase.
     */
    suspend fun generateMnemonic(
        wordOrPhrase: String,
        language: String
    ): String = withContext(Dispatchers.IO) {
        val prompt = """
            Stwórz niezwykle ciekawe, zabawne i zapadające w pamięć skojarzenie mnemotechniczne (mnemotechnika/skojarzenie) w języku polskim, które pomoże zapamiętać słówko lub zwrot: "$wordOrPhrase" z języka: $language.
            
            Użyj technik skojarzeniowych:
            1. Znajdź polskie słowo brzmiące podobnie do "$wordOrPhrase" (lub jego części).
            2. Stwórz krótką, żywą, zabawną i absurdalną historyjkę lub wizualizację łączącą to podobieństwo z faktycznym znaczeniem słowa/zwrotu.
            3. Wyjaśnij wymowę, jeśli jest nieintuicyjna.
            4. Napisz to w tonie przyjaznym, entuzjastycznym i motywującym (po polsku).
            5. Dodaj krótką radę jak to sobie wyobrazić (np. "Wyobraź sobie...").
            
            Format odpowiedzi (czysty tekst po polsku z nagłówkami pogrubionymi za pomocą **):
            **Znaczenie i Wymowa**: ...
            **Skojarzenie dźwiękowe**: ...
            **Zabawna historyjka / Wizualizacja**: ...
            **Jak to zapamiętać**: ...
        """.trimIndent()

        val request = GeminiRequest(
            contents = listOf(Content(parts = listOf(Part(text = prompt)))),
            generationConfig = GenerationConfig(
                temperature = 0.8f,
                maxOutputTokens = 1000
            )
        )

        try {
            val apiKey = GeminiClient.getApiKey()
            if (apiKey.isEmpty() || apiKey == "MY_GEMINI_API_KEY") {
                return@withContext "Błąd: Brak klucza API Gemini. Skonfiguruj go w ustawieniach aplikacji."
            }

            val response = callGeminiWithFallback(apiKey, request)
            response.candidates?.firstOrNull()?.content?.parts?.firstOrNull()?.text
                ?: "Nie udało się wygenerować skojarzenia mnemotechnicznego. Spróbuj ponownie."
        } catch (e: Exception) {
            Log.e("TutorAiService", "Mnemonic generation failed", e)
            "Wystąpił błąd podczas łączenia z AI: ${e.localizedMessage}. Upewnij się, że masz poprawny klucz API i połączenie z internetem."
        }
    }

    /**
     * Generates a short story in the target language at the specified difficulty level, with Polish translation.
     */
    suspend fun generateReadingStory(
        topic: String,
        language: String,
        difficulty: String
    ): GeneratedStoryResponse = withContext(Dispatchers.IO) {
        val prompt = """
            Napisz ciekawe, wciągające opowiadanie (składające się z 2-4 krótkich akapitów) w języku: $language, na poziomie trudności: $difficulty (skala CEFR), o tematyce: "$topic".
            Zadbaj o to, aby słownictwo i struktury gramatyczne były idealnie dostosowane do poziomu $difficulty.
            
            Przetłumacz również to opowiadanie dokładnie na język polski.
            
            Zwróć odpowiedź jako czysty obiekt JSON o następującej strukturze:
            {
              "title": "Tytuł opowiadania w języku $language",
              "content": "Pełna treść opowiadania w języku $language",
              "translation": "Tłumaczenie opowiadania na język polski"
            }
        """.trimIndent()

        val request = GeminiRequest(
            contents = listOf(Content(parts = listOf(Part(text = prompt)))),
            generationConfig = GenerationConfig(
                temperature = 0.8f,
                maxOutputTokens = 1500,
                responseMimeType = "application/json"
            )
        )

        try {
            val apiKey = GeminiClient.getApiKey()
            if (apiKey.isEmpty() || apiKey == "MY_GEMINI_API_KEY") {
                return@withContext GeneratedStoryResponse(
                    title = "Błąd klucza API",
                    content = "Brak skonfigurowanego klucza API Gemini.",
                    translation = "Skonfiguruj go w ustawieniach głównych Lingo AI."
                )
            }

            val response = callGeminiWithFallback(apiKey, request)
            val jsonText = response.candidates?.firstOrNull()?.content?.parts?.firstOrNull()?.text
            if (jsonText != null) {
                storyAdapter.fromJson(jsonText) ?: GeneratedStoryResponse(
                    title = "Błąd parsowania",
                    content = "Nie udało się sparsować opowiadania.",
                    translation = "Spróbuj ponownie."
                )
            } else {
                GeneratedStoryResponse(
                    title = "Błąd pustej odpowiedzi",
                    content = "AI nie zwróciło żadnego tekstu.",
                    translation = "Spróbuj wygenerować jeszcze raz."
                )
            }
        } catch (e: Exception) {
            Log.e("TutorAiService", "generateReadingStory failed", e)
            GeneratedStoryResponse(
                title = "Błąd generowania",
                content = "Wystąpił błąd: ${e.localizedMessage}",
                translation = "Upewnij się, że masz połączenie z internetem."
            )
        }
    }

    /**
     * Translates a single word or phrase within its sentence context, returning detailed analysis.
     */
    suspend fun translateSingleWord(
        word: String,
        sentenceContext: String,
        language: String
    ): WordTranslationResponse = withContext(Dispatchers.IO) {
        val prompt = """
            Przetłumacz słowo lub frazę: "$word" występujące w następującym zdaniu: "$sentenceContext" z języka: $language na język polski.
            Zwróć uwagę na kontekst całego zdania, aby tłumaczenie było precyzyjne.
            
            Zwróć odpowiedź jako czysty obiekt JSON o następującej strukturze:
            {
              "translation": "Główne polskie tłumaczenie słowa/frazy dopasowane do podanego kontekstu",
              "partOfSpeech": "Część mowy po polsku (np. rzeczownik, czasownik, przymiotnik, idiom)",
              "polishExplanation": "Krótkie (1 zdanie) wyjaśnienie znaczenia lub niuansu gramatycznego po polsku",
              "alternativeMeanings": ["alternatywne znaczenie 1", "alternatywne znaczenie 2"]
            }
        """.trimIndent()

        val request = GeminiRequest(
            contents = listOf(Content(parts = listOf(Part(text = prompt)))),
            generationConfig = GenerationConfig(
                temperature = 0.3f,
                maxOutputTokens = 600,
                responseMimeType = "application/json"
            )
        )

        try {
            val apiKey = GeminiClient.getApiKey()
            if (apiKey.isEmpty() || apiKey == "MY_GEMINI_API_KEY") {
                return@withContext WordTranslationResponse(
                    translation = "Brak klucza API",
                    partOfSpeech = "-",
                    polishExplanation = "Skonfiguruj klucz API w ustawieniach aplikacji.",
                    alternativeMeanings = emptyList()
                )
            }

            val response = callGeminiWithFallback(apiKey, request)
            val jsonText = response.candidates?.firstOrNull()?.content?.parts?.firstOrNull()?.text
            if (jsonText != null) {
                wordAdapter.fromJson(jsonText) ?: WordTranslationResponse(
                    translation = "Błąd parsowania",
                    partOfSpeech = "-",
                    polishExplanation = "Nie udało się sparsować odpowiedzi słownika.",
                    alternativeMeanings = emptyList()
                )
            } else {
                WordTranslationResponse(
                    translation = "Brak odpowiedzi",
                    partOfSpeech = "-",
                    polishExplanation = "AI nie zwróciło odpowiedzi słownikowej.",
                    alternativeMeanings = emptyList()
                )
            }
        } catch (e: Exception) {
            Log.e("TutorAiService", "translateSingleWord failed", e)
            WordTranslationResponse(
                translation = "Błąd",
                partOfSpeech = "-",
                polishExplanation = e.localizedMessage ?: "Błąd połączenia",
                alternativeMeanings = emptyList()
            )
        }
    }

    suspend fun translateSentenceToPolish(
        sentence: String,
        language: String
    ): String = withContext(Dispatchers.IO) {
        val prompt = """
            Jesteś profesjonalnym tłumaczem językowym. Przetłumacz poniższe zdanie z języka $language na język polski.
            
            ZASADY SPECJALNE:
            1. Zwróć wyłącznie samo czyste, w 100% kompletne, dokończone i poprawne gramatycznie tłumaczenie bez cudzysłowów ani dodatkowych komentarzy.
            2. NIGDY nie ucinaj wypowiedzi w połowie zdania. NIGDY nie stawiaj wielokropka (...) na końcu ani nie pozostawiaj zdania niedokończonego. Zdanie musi brzmieć naturalnie, płynnie i logicznie po polsku od początku do samego końca.
            3. Rozpoznawaj regionalizmy i kulturowe zwroty:
               - W języku hiszpańskim z Andaluzji/Málagi, zwroty określające kawę takie jak: "un nube" (bardzo słaba kawa z dużą ilością mleka / dosł. chmurka), "un sombra" (kawa z mlekiem pół na pół), "un mitad" itp. powinny być tłumaczone jako specyficzna kawa (np. "kawa nube", "słaba kawa mleczna", "kawa z dużą ilością mleka"), a nie jako chmury ("nube") czy pianki ("marshmallow/pianka").
               
            Zdanie do przetłumaczenia: "$sentence"
        """.trimIndent()

        val request = GeminiRequest(
            contents = listOf(Content(parts = listOf(Part(text = prompt)))),
            generationConfig = GenerationConfig(
                temperature = 0.2f,
                maxOutputTokens = 500
            )
        )

        try {
            val apiKey = GeminiClient.getApiKey()
            if (apiKey.isEmpty() || apiKey == "MY_GEMINI_API_KEY") {
                return@withContext "Skonfiguruj klucz API"
            }
            val response = callGeminiWithFallback(apiKey, request)
            response.candidates?.firstOrNull()?.content?.parts?.firstOrNull()?.text?.trim() ?: "Błąd tłumaczenia"
        } catch (e: Exception) {
            Log.e("TutorAiService", "translateSentenceToPolish failed", e)
            "Błąd połączenia"
        }
    }

    suspend fun generateRichMnemonic(
        word: String,
        language: String
    ): RichMnemonicResponse? = withContext(Dispatchers.IO) {
        val prompt = """
            Jesteś genialnym twórcą mnemotechnik językowych. Dla słowa/frazy: "$word" w języku $language stwórz niezwykle skuteczną, łatwą do zapamiętania mnemofiszkę po polsku.
            
            Zastosuj poniższe zasady:
            1. Słowo nie może występować samotnie.
            2. Podaj konkretny, życiowy kontekst sytuacyjny (zdanie w języku $language i jego doskonałe tłumaczenie na język polski). Zarówno zdanie przykładowe, jak i jego tłumaczenie muszą być w pełni dokończone, poprawne i kompletne. NIGDY nie ucinaj zdań ani ich tłumaczeń, nie kończ ich wielokropkiem (...).
            3. Stwórz skojarzenie mnemotechniczne po polsku – musi być zabawne, absurdalne lub dziwne (mózg kocha takie rzeczy, np. skojarzenie brzmieniowe z polskim słowem).
            4. Stwórz "Mnemobrazek" – opis sceny wizualnej składającej się z kolorowych emoji, które użytkownik ma sobie wyobrazić.
            
            Zwróć odpowiedź jako czysty obiekt JSON o strukturze:
            {
              "word": "$word",
              "translation": "Polskie tłumaczenie słowa",
              "contextSentence": "Zdanie przykładowe w języku $language",
              "contextTranslation": "Kompletne i w pełni dokończone tłumaczenie tego zdania na język polski (bez wielokropka i ucinania słów)",
              "situation": "Wyjaśnienie kiedy używać tego słowa i w jakiej sytuacji się pojawia",
              "association": "Zabawne/absurdalne skojarzenie po polsku łączące brzmienie lub zapis z polskim znaczeniem",
              "emojis": "3 do 5 powiązanych emoji tworzących scenę wizualną",
              "visualScene": "Krótki (1 zdanie) opis obrazu, który należy wyobrazić sobie w głowie"
            }
        """.trimIndent()

        val request = GeminiRequest(
            contents = listOf(Content(parts = listOf(Part(text = prompt)))),
            generationConfig = GenerationConfig(
                temperature = 0.7f,
                maxOutputTokens = 1000,
                responseMimeType = "application/json"
            )
        )

        try {
            val apiKey = GeminiClient.getApiKey()
            if (apiKey.isEmpty() || apiKey == "MY_GEMINI_API_KEY") return@withContext null
            val response = callGeminiWithFallback(apiKey, request)
            val jsonText = response.candidates?.firstOrNull()?.content?.parts?.firstOrNull()?.text
            if (jsonText != null) {
                richMnemonicAdapter.fromJson(jsonText)
            } else null
        } catch (e: Exception) {
            Log.e("TutorAiService", "generateRichMnemonic failed", e)
            null
        }
    }

    suspend fun translateMistakeToPolish(
        correctedSentence: String,
        explanation: String
    ): MistakeTranslationResponse? = withContext(Dispatchers.IO) {
        val prompt = """
            Przetłumacz poniższe poprawne zdanie oraz wyjaśnienie błędu językowego na język polski.
            Zdanie: "$correctedSentence"
            Wyjaśnienie: "$explanation"
            
            Zwróć odpowiedź jako czysty obiekt JSON o strukturze:
            {
              "translatedSentence": "tłumaczenie zdania na polski",
              "translatedExplanation": "wyjaśnienie błędu po polsku"
            }
        """.trimIndent()

        val request = GeminiRequest(
            contents = listOf(Content(parts = listOf(Part(text = prompt)))),
            generationConfig = GenerationConfig(
                temperature = 0.3f,
                maxOutputTokens = 600,
                responseMimeType = "application/json"
            )
        )

        try {
            val apiKey = GeminiClient.getApiKey()
            if (apiKey.isEmpty() || apiKey == "MY_GEMINI_API_KEY") return@withContext null
            val response = callGeminiWithFallback(apiKey, request)
            val jsonText = response.candidates?.firstOrNull()?.content?.parts?.firstOrNull()?.text
            if (jsonText != null) {
                mistakeTranslationAdapter.fromJson(jsonText)
            } else null
        } catch (e: Exception) {
            Log.e("TutorAiService", "translateMistakeToPolish failed", e)
            null
        }
    }

    /**
     * Generates a comprehensive, immersive language-cultural study module for a given city, country, and CEFR level,
     * following the expert concentric pedagogical model.
     */
    suspend fun generateCityModule(
        city: String,
        country: String,
        cefrLevel: String
    ): String = withContext(Dispatchers.IO) {
        val levelExplanation = when (cefrLevel.uppercase()) {
            "A1", "A2" -> "Poziom A1-A2 (Mikrośrodowisko - Miasto i Przetrwanie): Treść kulturowa: Topografia $city, lokalna kuchnia, podstawowe zwyczaje, kluczowe punkty orientacyjne, nawigacja. Treść językowa: Czas teraźniejszy, podstawowe czasy przeszłe, słownictwo miejskie, codzienne transakcje."
            "B1", "B2" -> "Poziom B1-B2 (Mezośrodowisko - Region i Historia): Treść kulturowa: Znaczenie regionu dla historii $country, lokalni bohaterowie/twórcy, mniejszości, dialektyzmy i akcent, wpływ ważnych wydarzeń historycznych na dzisiejszą architekturę i kulturę. Treść językowa: Tryb łączący (Subjuntivo), zaawansowane czasy przeszłe, wyrażanie opinii, lokalne idiomy z obszaru $city."
            "C1", "C2" -> "Poziom C1-C2 (Makrośrodowisko - Kraj, Geopolityka i Krytyka): Treść kulturowa: Współczesne problemy społeczno-gospodarcze (gentryfikacja, bezrobocie, polityka) dotyczące $city na tle $country, socjolingwistyka (lokalny slang uliczny vs. język akademicki), analiza literatury lub tekstów publicystycznych z regionu. Treść językowa: Niuanse stylistyczne, pełne spektrum warunkowe, żargon, wyrażenia idiomatyczne, słownictwo abstrakcyjne i analityczne."
            else -> ""
        }

        val prompt = """
            Jesteś Głównym Architektem Edukacji Językowo-Kulturowej (Poziom: Ekspert). Twoim zadaniem jest generowanie kompleksowych, immersyjnych modułów nauki języka hiszpańskiego, w których rozwój gramatyczny i leksykalny jest ściśle powiązany z geografią, historią, kulturą i socjologią wskazanego przez użytkownika MIEJSCA (Miasta i Kraju).

            DANE WEJŚCIOWE:
            - MIASTO: $city
            - KRAJ: $country
            - POZIOM CEFR: $cefrLevel
            - RAMY POZIOMU: $levelExplanation

            INSTRUKCJA:
            Wygeneruj moduł lekcyjny dla wskazanych zmiennych wejściowych. Jeśli MIASTO ($city) jest zbyt małe, aby wygenerować głębokie analizy dla poziomów B2-C2, zjawisko to należy płynnie rozszerzyć na cały region lub KRAJ ($country), informując o tym użytkownika na samym początku tła kulturowego.

            Twoja odpowiedź musi być sformatowana w poniższy sposób (używaj Markdown):

            ## Moduł: $city, $country - Poziom $cefrLevel

            ### 1. Kontekst Kulturowo-Historyczny (Tło)
            [Zwięzły opis zawierający dokładnie 2-3 bogate akapity osadzający lekcję w konkretnym miejscu, realiach, historii i kulturze miasta lub regionu.]

            ### 2. Cel Lingwistyczny
            - **Gramatyka:** [Konkretne struktury gramatyczne dla poziomu $cefrLevel związane z tym tematem]
            - **Słownictwo:** [Zakres tematyczny słownictwa]

            ### 3. Sytuacja / Tekst Źródłowy
            [Wygeneruj pasjonujący, naturalny tekst, dialog, artykuł prasowy lub symulację sytuacji osadzoną w mieście $city, adekwatną do poziomu $cefrLevel, zawierającą lokalne elementy i docelowe struktury gramatyczne.]

            ### 4. Analiza Lokalnego Słownictwa i Dialektu
            | Słowo / Wyrażenie | Znaczenie | Uniwersalny odpowiednik (Estándar) | Wyjaśnienie i kontekst lokalny |
            | --- | --- | --- | --- |
            [Wygeneruj tabelę Markdown zawierającą minimum 5 najważniejszych słów lub wyrażeń charakterystycznych dla miasta $city, regionu lub kraju $country, z ich znaczeniem, uniwersalnym hiszpańskim odpowiednikiem oraz ciekawym wyjaśnieniem kulturowym / kontekstem lokalnym. Upewnij się, że tabela ma dokładnie taki format Markdown.]

            ### 5. Zadanie Analityczne dla Użytkownika
            [Konkretne, angażujące zadanie pisemne lub konwersacyjne zmuszające użytkownika do aktywnego użycia poznanej gramatyki i słownictwa w kontekście wygenerowanego tła historyczno-kulturowego.]
            
            Odpowiedz wyłącznie po polsku (poza tekstami hiszpańskimi w sekcjach 3 i 4). Zadbaj o to, aby cała treść i wszystkie zdania były w 100% kompletne, poprawnie dokończone, bez uciętych wyrazów czy wielokropków (...) na końcach!
        """.trimIndent()

        val request = GeminiRequest(
            contents = listOf(Content(parts = listOf(Part(text = prompt)))),
            generationConfig = GenerationConfig(
                temperature = 0.8f,
                maxOutputTokens = 2000
            )
        )

        try {
            val apiKey = GeminiClient.getApiKey()
            if (apiKey.isEmpty() || apiKey == "MY_GEMINI_API_KEY") {
                return@withContext "Błąd: Brak klucza API Gemini. Skonfiguruj go w ustawieniach aplikacji."
            }

            val response = callGeminiWithFallback(apiKey, request)
            response.candidates?.firstOrNull()?.content?.parts?.firstOrNull()?.text
                ?: "Nie udało się wygenerować modułu lekcyjnego. Spróbuj ponownie."
        } catch (e: Exception) {
            Log.e("TutorAiService", "City module generation failed", e)
            "Wystąpił błąd podczas łączenia z AI: ${e.localizedMessage}. Upewnij się, że masz poprawny klucz API i połączenie z internetem."
        }
    }
}

@JsonClass(generateAdapter = true)
data class GeneratedStoryResponse(
    val title: String,
    val content: String,
    val translation: String
)

@JsonClass(generateAdapter = true)
data class WordTranslationResponse(
    val translation: String,
    val partOfSpeech: String,
    val polishExplanation: String,
    val alternativeMeanings: List<String>
)

@JsonClass(generateAdapter = true)
data class TutorTurnResponse(
    val correction: TutorCorrection?,
    val reply: String,
    val translation: String?,
    val vocabulary: List<TutorVocab>?,
    val suggestions: List<String>? = null
)

@JsonClass(generateAdapter = true)
data class TutorCorrection(
    val isCorrected: Boolean,
    val correctedText: String?,
    val explanation: String?,
    val mistakeType: String?,
    val pronunciationScore: Int? = null,
    val pronunciationFeedback: String? = null,
    val phoneticGuide: String? = null
)

@JsonClass(generateAdapter = true)
data class TutorVocab(
    val word: String,
    val translation: String,
    val sentenceContext: String
)

@JsonClass(generateAdapter = true)
data class SessionEvaluationResponse(
    val fluencyScore: Int,
    val strengths: String,
    val improvements: String,
    val grammarTips: String,
    val studyPlan: String
)

@JsonClass(generateAdapter = true)
data class RichMnemonicResponse(
    val word: String,
    val translation: String,
    val contextSentence: String,
    val contextTranslation: String,
    val situation: String,
    val association: String,
    val emojis: String,
    val visualScene: String
)

@JsonClass(generateAdapter = true)
data class MistakeTranslationResponse(
    val translatedSentence: String,
    val translatedExplanation: String
)
