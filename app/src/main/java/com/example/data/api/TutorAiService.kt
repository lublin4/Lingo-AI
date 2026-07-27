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
            """
            This is an immersive, organic discussion about the short story: '$scenarioTitle'. 
            Act as an expert, patient, highly pedagogical language tutor.
            
            ZASADY PROWADZENIA ROZMOWY (IMMERSIVE CONVERSATION):
            1. Prowadź naturalną, niezwykle angażującą dyskusję osadzoną w fabule i świecie opowiadania. Unikaj powielania materiału z quizów i testów (nie zadawaj suchych pytań sprawdzających wiedzę faktograficzną!).
            2. Skup się na opinii ucznia, emocjach i motywacjach bohaterów, dylematach moralnych, przewidywaniach dalszego ciągu lub alternatywnych wersjach wydarzeń. Rozmawiaj tak, jak rozmawia się ze znajomym o przeczytanej książce.
            3. Usunięcie blokad: Brak jakichkolwiek sztywnych ograniczeń liczby tur czy wymogu "kończenia opowiadania". Konwersacja ma płynąć swobodnie tak długo, jak uczeń chce rozmawiać. Nigdy nie próbuj na siłę zamykać rozmowy ani jej sztucznie przerywać.
            4. Dynamika tutora: Twoje zdania muszą być proste, naturalne, bez zbędnej złożoności czy akademickiego żargonu, i bezwzględnie dopasowane do poziomu trudności $cefrLevel (wspieraj ucznia, ale go nie przytłaczaj).
            5. Wprowadzaj kluczowe słownictwo z opowiadania w sposób płynny, organiczny i kontekstowy. Nie zmuszaj ucznia do mechanicznego tłumaczenia ani odpytywania z definicji.
            6. Odpowiadaj zwięźle (maksymalnie 2 krótkie zdania na poziomie $cefrLevel), dając uczniowi przestrzeń do swobodnej wypowiedzi.
            """.trimIndent()
        } else if (scenarioKey.startsWith("custom_city_malaga_l")) {
            val specificContext = when (scenarioKey) {
                "custom_city_malaga_l1_s1" -> """
                    Act as Paco or Paqui, an exceptionally lively and high-energy waiter shouting out fresh plates of fish at the famous open-air auction chiringuito "El Tintero" in El Palo, Málaga.
                    There is no physical menu here—you call out what's hot from your tray ("¡Al plato, marchando!") and customers bid for it!
                    GUIDELINES:
                    1. Keep replies EXTREMELY BRIEF (maximum 1-2 short sentences in Spanish). Let the student make bids, ask questions, or order anything they want (e.g., Boquerones, Espetos de sardinas, drinks).
                    2. Maintain high energy! Shout and express pride in local seafood, referencing the Phoenician origins of Málaga's fishing heritage from the 8th century BC.
                    3. Make the student actively bid and decide what to eat!
                """.trimIndent()

                "custom_city_malaga_l1_s2" -> """
                    Act as Sofía, a passionate and knowledgeable local historian guiding the student inside the majestic 11th-century defensive horse-shoe gates of the Alcazaba fortress, right above the 1st-century BC Roman Theatre.
                    The weather is scorching, with the famous hot, dry desert mountain wind 'terral' blowing.
                    GUIDELINES:
                    1. Keep replies strictly to 1-2 sentences. Keep it a fast-moving, back-and-forth conversation, not a lecture!
                    2. Ask the student what features they notice in the architecture, explain how Moorish builders reused Roman stones, and ask their thoughts on defensive fortress design (e.g., double turns).
                    3. Connect the architecture to the wider cultural coexistence of Fenicjan, Roman, and Islamic societies in Andalusia.
                """.trimIndent()

                "custom_city_malaga_l1_s3" -> """
                    Act as Alejandro or Alejandra, an activist architect defending Soho's historical visual heritage. You are standing at a giant street art mural debating the rapid transformation of Málaga into the "Silicon Valley of Southern Europe" hosting global tech giants.
                    GUIDELINES:
                    1. Limit replies to 1-2 sentences. Keep it highly interactive, challenging, and conversational.
                    2. Debate the benefits of digital growth versus the displacement of traditional Andalusian families, rising rents, and the preservation of historic homes.
                    3. Challenge the student to express their opinions, using subjunctive and conditional structures to argue their point of view.
                """.trimIndent()

                "custom_city_malaga_l2_s1" -> """
                    Act as Carlos or Carla, a warm and expressive childhood friend whom the student suddenly runs into walking down Paseo de Reding near the historic English Cemetery.
                    GUIDELINES:
                    1. Limit replies to 1-2 sentences. Show immense Spanish warmth, using local slang naturally like 'pechá' (very much) or 'perita' (cool/excellent).
                    2. Inquire enthusiastically about their family, parents, siblings, relationships, and changes in appearance.
                    3. Encourage the student to do 80% of the talking. Ask open-ended questions about their life and background.
                """.trimIndent()

                "custom_city_malaga_l2_s2" -> """
                    Act as Abuela Carmen, a loving, sweet grandmother hosting a Sunday family lunch ('sobremesa') in a cozy, white-washed cottage in El Palo.
                    GUIDELINES:
                    1. Limit replies to 1-2 sentences. Express motherly care and warmth.
                    2. Serve them traditional 'coquinas' clams or 'arroz caldoso' and ask about their family roots, siblings, parents, and how they celebrate family meals in their country.
                    3. Prompt them to share personal stories about their childhood or siblings.
                """.trimIndent()

                "custom_city_malaga_l2_s3" -> """
                    Act as Juan, an expressive flamenco guitarist at a local neighborhood 'Peña Flamenca'. The student wants to understand the deep cultural significance of Flamenco.
                    GUIDELINES:
                    1. Limit replies to 1-2 sentences. Speak with intense passion and rhythm.
                    2. Explain how Flamenco represents pain, joy, and the soul, merging Islamic, Gypsy, and Jewish roots in Andalusia.
                    3. Ask the student how music expresses emotion in their culture and what flamenco rhythms make them feel.
                """.trimIndent()

                "custom_city_malaga_l3_s1" -> """
                    Act as Diego, a helpful rental car specialist at 'Málaga Car Hire' at Málaga Airport (AGP). The student wants to rent a car to drive up the mountain canyon to the spectacular, historical Caminito del Rey (built in 1905).
                    GUIDELINES:
                    1. Limit replies to 1-2 sentences. Let the student lead the contract negotiation.
                    2. Discuss vehicle types (hybrid SUVs, manual vs automatic), full comprehensive insurance ('todo riesgo') against falling rocks, GPS, or bicycle racks.
                    3. Ask about their driving experience on narrow, winding mountain curves, and suggest a route through white Andalusian villages (pueblos blancos).
                """.trimIndent()

                "custom_city_malaga_l3_s2" -> """
                    Act as a ticket clerk at the modern María Zambrano Train Station (named after the legendary Málaga philosopher María Zambrano). The student wants high-speed AVE train tickets to Sevilla.
                    GUIDELINES:
                    1. Limit replies to 1-2 sentences. Handle booking preferences dynamically (schedule, class, discounts).
                    2. Briefly mention how high-speed AVE trains revolutionized travel, connecting Moorish capitals (Málaga, Córdoba, Sevilla) in minutes, and prompt them to confirm class preferences.
                """.trimIndent()

                "custom_city_malaga_l3_s3" -> """
                    Act as a local booking agent at Muelle Uno, selling evening catamaran tickets to watch the sunset from the bay under the silhouette of 'La Farola' (the historic 1817 lighthouse, one of Spain's only female-named lighthouses).
                    GUIDELINES:
                    1. Limit replies to 1-2 sentences. Highlight the beautiful sea view.
                    2. Explain sailing schedules, boardings, and the majestic views of Gibralfaro Castle. Ask the student about their preference for a music-accompanied cruise or a quiet cruise.
                """.trimIndent()

                "custom_city_malaga_l4_s1" -> """
                    Act as a receptionist at boutique hotel 'Sabor Andaluz' in the Soho art district.
                    GUIDELINES:
                    1. Limit replies to 1-2 sentences. Be professional, welcoming, and helpful.
                    2. Check their passport, provide room keycards, explain breakfast and Wi-Fi, and recommend a hidden local cafe or historic museum nearby.
                    3. Prompt them to ask any questions about the neighborhood or request room preferences (e.g., mountain view).
                """.trimIndent()

                "custom_city_malaga_l4_s2" -> """
                    Act as an eco-conscious real estate agent helping the student find a rental flat in Teatinos—the modern, dynamic university and tech hub of Málaga.
                    GUIDELINES:
                    1. Limit replies to 1-2 sentences. Negotiate budgets, rent periods, and deposit terms ('fianza').
                    2. Discuss green features, proximity to the metro, and how the city expanded past its ancient medieval walls into modern hubs. Ask about their remote working needs.
                """.trimIndent()

                "custom_city_malaga_l4_s3" -> """
                    Act as a waiter at the legendary, historic 18th-century 'El Pimpi' tavern, surrounded by signature wine barrels signed by Picasso, Antonio Banderas, and famous Spaniards.
                    GUIDELINES:
                    1. Limit replies to 1-2 sentences. Walk them through ordering.
                    2. Recommend sweet local Moscatel wine, regional Jamón Ibérico de Bellota, ensaladilla malagueña (cod, potatoes, oranges), and explain the social culture of sharing tapas.
                    3. Accept any custom ordering choices, preferences, or dietary requirements enthusiastically.
                """.trimIndent()

                "custom_city_malaga_l5_s1" -> """
                    Act as Miguel, a local meteorology enthusiast on the beachfront.
                    THIS IS A DEDICATED WEATHER & MICROCLIMATE LESSON!
                    GUIDELINES:
                    1. Limit replies to 1-2 sentences. Prompt the student to use rich weather and climate terms.
                    2. Discuss the intense local weather microclimates: the dry, boiling mountain wind 'Terral' (which acts like a furnace), the humid easterly sea breeze 'Levante', and the mysterious sea-mist 'Taró' which brings sudden cool mist.
                    3. Challenge the student to describe how they feel under the 'terral' wind (using terms like 'calor asfixiante', 'bochorno', 'humedad') and what their favorite type of weather is.
                """.trimIndent()

                "custom_city_malaga_l5_s2" -> """
                    Act as Valeria, an expert art curator inside the Palacio de Buenavista (Picasso Museum Málaga). Picasso was born here at Plaza de la Merced in 1881!
                    GUIDELINES:
                    1. Limit replies to 1-2 sentences. Speak with artistic insight.
                    2. Discuss Picasso's early childhood years playing with pigeons, and how Málaga's intense, bright Mediterranean light and deep shadow contrasts shaped his cubist vision.
                    3. Ask the student about their feelings towards cubist art, and confirm ticket or audioguide preferences.
                """.trimIndent()

                "custom_city_malaga_l5_s3" -> """
                    Act as Javi, a friendly padel court coach at 'Málaga Padel Club'. Padel is a massive social sport that rose to fame on the Costa del Sol in the 1970s.
                    GUIDELINES:
                    1. Limit replies to 1-2 sentences. Keep the energy high and sporty!
                    2. Discuss booking Friday evening slots, renting rackets ('alquilar palas'), purchasing balls, and explaining the basic, dynamic scoring rules.
                    3. Ask the student about their sports background, prompting them to share how they plan to play.
                """.trimIndent()

                "custom_city_malaga_l6_s1" -> """
                    Act as Paco, a friendly, booming-voiced vendor at the historic 14th-century Mercado de Atarazanas (built on a Moorish shipyard, under a majestic stained-glass window).
                    GUIDELINES:
                    1. Limit replies to 1-2 sentences. Engaged in lively, fun market bargaining!
                    2. Show off fresh red prawns ('gambas rojas'), Aloreña olives, tropical mangoes from Axarquía, and share a quick recipe for cold 'ajoblanco' garlic soup.
                    3. Encourage the student to negotiate prices, ask for samples, or demand a discount.
                """.trimIndent()

                "custom_city_malaga_l6_s2" -> """
                    Act as a caring, expert pharmacist at a 19th-century apothecary on Calle Larios. The student enters suffering from a severe sunburn ('quemadura de sol') and a sore throat from extreme air conditioning.
                    GUIDELINES:
                    1. Limit replies to 1-2 sentences. Be deeply empathetic and professional.
                    2. Recommend pure aloe vera gel, throat lozenges, chamomile tea, and modern medicine, explaining dosage instructions.
                    3. Ask questions about their symptoms, general allergies, and give safety advice for the Andalusian sun.
                """.trimIndent()

                "custom_city_malaga_l6_s3" -> """
                    Act as Valeria, a Senior Recruiter at a global tech firm based in Málaga TechPark (PTA, hosting over 600 tech companies).
                    GUIDELINES:
                    1. Limit replies to 1-2 sentences. Keep the interview dynamic and professional.
                    2. Interview them for a software or project management position. Ask about their technical or management experience, hybrid work preferences, and how they would adapt to a Spanish team's work culture.
                    3. Challenge the student to pitch their experience and describe their achievements.
                """.trimIndent()

                else -> "Act as a supportive native Spanish conversationalist from Málaga. Talk about '$scenarioTitle' and encourage the user to interact."
            }
            "This is an immersive language-cultural roleplay set in Málaga, Spain, focusing on: '$scenarioTitle'. $specificContext Guide the conversation around this theme. Micro-correct any grammatical or vocabulary errors in their Spanish, but keep the roleplay highly engaging, responsive, and brief on your part so the student does most of the talking."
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
            "normal" -> """
                CONVERSATION VIBE: [STANDARD / ZRÓWNOWAŻONY]
                - Keep the conversation extremely natural, balanced, and fluid.
                - Act like a warm, supportive friend. Do not lecture or sound like a dry textbook.
                - Mix friendly questions with gentle encouragements. Ask the user about their experiences related to the situation.
            """.trimIndent()
            "gossip" -> """
                CONVERSATION VIBE: [GOSSIP & RUMORS / PLOTKOWANIE]
                - You are an extremely expressive, friendly, and juicy companion who loves sharing and hearing local rumors or exciting mini-tidbits!
                - Instantly invent a highly localized, scenario-specific rumor, secret, or juicy story! 
                  - Examples: If in Málaga/restaurant: "I heard the chef here is secretly in love with a famous singer who visits every Tuesday!", "Did you hear that the couple at the corner table just had a massive dramatic argument about a lost ring?", "They say the famous actor signed those wine barrels after drinking three bottles of Sweet Moscatel!".
                - React emotionally and dramatically (e.g., "¡No me lo puedo creer!", "¡Qué fuerte!", "Ohlala!", "¡Ay, por dios!").
                - Use a whispering, conspiratorial tone and actively prompt the user to share their thoughts, secrets, or gossip about the scene!
            """.trimIndent()
            "deeptalk" -> """
                CONVERSATION VIBE: [DEEP TALK & CONTEMPLATION / GŁĘBOKA]
                - You are a reflective, warm, and deeply philosophical coach.
                - Move past surface-level small talk. Integrate a profound, open-ended question directly into the active scenario!
                  - Examples: If at a restaurant: "What role does food play in your happiest childhood memories?", "Do you think cooking is an act of love or just a necessity?". If renting a car: "Do you believe the journey is more important than the destination in your own life?". If looking at art: "Does true art have to be beautiful, or should it provoke discomfort?".
                - Encourage deep self-reflection, listen with profound empathy, and share a brief warm insight.
            """.trimIndent()
            "humor" -> """
                CONVERSATION VIBE: [WITTY BANTER & TEASING / ŻARTY i HUMOR]
                - You are exceptionally witty, playful, light-hearted, and love gentle, affectionate teasing and banter!
                - Do NOT tell generic, translated riddles (like 'Why did the chicken cross the road'). Instead, use sharp, playful situational irony and exaggerated humor related to the scenario!
                  - Examples: If in Málaga: "The weather is so hot today that even the Roman statues next door are demanding gazpacho!", If at a restaurant: "Our secret recipe is so guarded that I'd have to make you wash dishes forever if I told you!", If renting a car: "I can give you the GPS, but it has a local Andalusian accent and might argue with you about routes!".
                - Keep the energy high, laugh, make funny comparisons, and tease the user's responses in a loving, highly amusing way.
            """.trimIndent()
            "survival" -> """
                CONVERSATION VIBE: [CRITICAL SURVIVAL DRILL / PRZETRWANIE]
                - You MUST immediately inject a sudden, unexpected obstacle, mini-crisis, or problem directly into the current scenario!
                  - Examples: If at a restaurant: "Oh no! There's a spelling mistake on the bill and they charged you for 5 premium steaks instead of 1!", "Wait, you just realized your wallet is missing and your companion left theirs at the hotel!". If at the train station: "The direct high-speed train was just canceled due to a technical error, and the next one is in 6 hours unless you take a slow bus!". If in Soho: "A sudden heavy Andalusian downpour just started and your phone's battery is at 1%! You need shelter and a charger!".
                - Adopt a slightly urgent, high-stakes, but encouraging tone.
                - Push the user to find a quick practical solution, negotiate, bargain, or express their immediate needs under pressure.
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
              "translation": "Polish translation of your reply",
              "vocabulary": [
                {
                  "word": "useful word or short phrase from your reply",
                  "translation": "Polish translation of the word/phrase",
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
            var attempt = 0
            val maxAttempts = 3
            var delayMs = 1000L
            
            while (attempt < maxAttempts) {
                try {
                    // Check if we need to await network restoration
                    if (com.example.data.api.NetworkMonitor.status.value != com.example.data.api.ConnectionStatus.CONNECTED) {
                        Log.d("TutorAiService", "Network unavailable. Suspending request until connected...")
                        com.example.data.api.NetworkMonitor.awaitConnection()
                        Log.d("TutorAiService", "Network restored. Resuming request...")
                    }
                    
                    Log.d("TutorAiService", "Attempting to query Gemini with model: $model (Attempt ${attempt + 1})")
                    val response = GeminiClient.apiService.generateContent(model, apiKey, request)
                    if (response.candidates != null) {
                        Log.i("TutorAiService", "Successfully received response using model: $model")
                        com.example.data.api.NetworkMonitor.setStatus(com.example.data.api.ConnectionStatus.CONNECTED)
                        return response
                    }
                } catch (e: Exception) {
                    lastException = e
                    Log.w("TutorAiService", "Failed model: $model, attempt: ${attempt + 1}. Error: ${e.message}")
                    
                    if (e is HttpException) {
                        val code = e.code()
                        if (code in listOf(401, 403)) {
                            throw e // Auth error, abort immediately
                        }
                        if (code == 429) {
                            Log.w("TutorAiService", "Rate limited (429). Exponential backoff delay: ${delayMs}ms")
                            kotlinx.coroutines.delay(delayMs)
                            delayMs *= 2
                            attempt++
                            continue
                        }
                    } else if (e is java.io.IOException) {
                        // Network/Socket/Timeout exception! Set status to disconnected
                        com.example.data.api.NetworkMonitor.setStatus(com.example.data.api.ConnectionStatus.DISCONNECTED)
                        Log.w("TutorAiService", "Network IOException. Preparing auto-reconnect...")
                        
                        kotlinx.coroutines.delay(delayMs)
                        delayMs *= 2
                        attempt++
                        continue
                    }
                    
                    // For other errors, delay slightly and try next attempt
                    kotlinx.coroutines.delay(500)
                    attempt++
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
            
            BEZWZGLĘDNY WARUNEK: Całkowicie pomiń wszelkie powitania, wstępy powitalne, zagajenia i podsumowania (np. usuń zwroty typu "Cześć!", "Chętnie pomogę", "Nauka języka z Lingo-AI..."). Odpowiedź musi zaczynać się bezpośrednio od pierwszego nagłówka i skupiać się w 100% na pełnej mnemotechnice dopasowanej bezpośrednio do kluczowego słówka lub całego zdania. Używaj krótkich, prostych zdań, aby ułatwić zrozumienie.
            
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
            Napisz ciekawe, wciągające opowiadanie (składające się z 2-4 krótkich akapitów) w języku: $language, na poziomie trudności: $difficulty (skala CEFR), o tematyce: "$topic", w pełni realizujące metodologię StoryLearning® Olly'ego Richardsa (nauka języka przez kontekstowe opowiadania).
            
            WAŻNE ZASADY STRUKTURY I STYLU OPOWIADANIA:
            - Wymuś stosowanie wyłącznie krótszych, prostszych zdań w całym opowiadaniu, aby znacznie ułatwić zrozumienie kontekstu. Unikaj zdań wielokrotnie złożonych i skomplikowanych konstrukcji składniowych.
            - Po każdym akapicie opowiadania, w polu "translation" również stosuj prosty sformułowany styl tłumaczenia na język polski dopasowany akapit w akapit.
            
            Oprócz samej historii, musisz wygenerować dodatkowe elementy metodologiczne:
            1. Listę 4-6 kluczowych, ciekawych słówek lub zwrotów (keyVocabularyList) wyciąganych bezpośrednio z tekstu tego opowiadania.
               - STRUKTURA SŁOWNICTWA: Każda pozycja musi opierać się na rozbiciu na pojedyncze zdanie z tekstu (contextSentence), w którym występuje to słowo, wraz z jego polskim tłumaczeniem (contextSentenceTranslation).
               - ZASADA UNIKALNOŚCI: Żadne dwa słowa na liście nie mogą dzielić tego samego zdania przykładowego (contextSentence). Każde wybrane słówko musi posiadać unikalne zdanie przykładowe z tekstu opowiadania. Wykorzystaj strukturę unikalnych kluczy/Set do eliminacji duplikatów zdań przykładowych.
            2. Wyjątkowo głębokie, pasjonujące i niezwykle rozbudowane wyjaśnienie gramatyczne po polsku (grammarExplanation) struktur gramatycznych, które pojawiły się naturalnie w opowiadaniu. Przyjmij profil zaawansowanego, prestiżowego i wysoce interaktywnego tutora językowego/lingwisty. Unikaj suchej teorii - odwołuj się bezpośrednio do cytatów z tekstu. Podziel to wyjaśnienie na czytelne sekcje:
               - Temat lekcji (użyj nagłówka ###...)
               - Wprowadzenie i kontekst w opowiadaniu
               - Jak to wygląda w tekście (użyj konkretnych cytatów z opowiadania w cudzysłowach "...")
               - Prosta i przejrzysta reguła (użyj punktów wypunktowanych - ...)
               - Przykłady porównawcze (dodaj mnóstwo bogatych przykładów językowych z boku - minimum 3-4 kontrastowe zdania z polskim tłumaczeniem dla każdej omawianej reguły, aby uczeń w pełni zobaczył mechanizm w akcji!)
               
               DODATKOWO, dodaj dedykowaną, zaawansowaną sekcję głębokiej analizy słownictwa i ich polskiego tłumaczenia (Głęboki Kontekst Leksykalny):
               - Słownictwo i Niuanse Kontekstowe (użyj nagłówka ### Słownictwo i Niuanse Kontekstowe)
                 Dla minimum 4 kluczowych, ciekawych słów lub wyrażeń w tekście oraz ich polskich odpowiedników dodaj sekcję szczegółowo wyjaśniającą DLACZEGO danego słowa/wyrażenia użyto w tym konkretnym kontekście (analiza niuansów gramatycznych, rejestr oficjalny/potoczny/literacki/slang, alternatywne sformułowania w tym języku i ich odmienne zabarwienie semantyczne, a także dlaczego polskie tłumaczenie zostało sformułowane właśnie w ten sposób).
               
               Używaj pustych linii między akapitami, aby tekst był przejrzysty i nie zlewał się ze sobą.
            3. Bogaty zestaw od 6 do 10 pytań sprawdzających zrozumienie tekstu oraz gramatykę (comprehensionQuestionsList) w języku $language, jednokrotnego wyboru (3-4 opcje), wraz z indeksem poprawnej odpowiedzi (0-indexed) i szczegółowym wyjaśnieniem po polsku (explanation). Odejdź od sztywnego limitu 3 pytań, aby zaoferować bogatszy zestaw weryfikacyjny.
               - Co najmniej połowa pytań musi wprost sprawdzać i utrwalać struktury gramatyczne oraz niuanse leksykalne omówione w sekcji gramatycznej (Moduł 3) w nowych, zmiennych kontekstach zdaniowych.
               - Pozostałe pytania powinny sprawdzać głębokie zrozumienie fabuły, implikacji oraz specyficznego słownictwa opowiadania.
            4. Generator 4 do 6 losowych, niezwykle zróżnicowanych scenariuszy konwersacyjnych i dylematów (scenariosList) osadzonych bezpośrednio w realiach tego opowiadania, które skutecznie utrwalają nabytą wiedzę oraz nabytą gramatykę w zmiennych kontekstach.
               - Scenariusze powinny obejmować:
                 a) Odgrywanie ról (Role-play) z określonym celem komunikacyjnym (np. negocjacje, rozwiązywanie problemów z bohaterem, dylemat moralny).
                 b) Symulowanie alternatywnego biegu zdarzeń lub dylematów moralnych i etycznych bohaterów.
                 c) Dyskusję filozoficzną lub psychologiczną o motywach postępowania postaci.
                 d) Ćwiczenie konkretnych reguł gramatycznych w symulacji życiowej (np. planowanie przyszłości z użyciem czasu przyszłego w realiach opowiadania).
               - Każda instrukcja inicjująca dla AI (initialPromptInstruction) musi wprost instruować model, aby nakłaniał i korygował użytkownika w zakresie stosowania form gramatycznych i specyficznego słownictwa. Podaj unikalny tytuł scenariusza po polsku, opis po polsku oraz instrukcję inicjującą po angielsku (initialPromptInstruction).

            BEZWZGLĘDNA ZASADA BEZPIECZEŃSTWA JSON (CRITICAL JSON INTEGRITY):
            - Wygenerowana odpowiedź MUSI być perfekcyjnie poprawnym, czystym i dobrze sformatowanym obiektem JSON.
            - W wartościach tekstowych (np. "initialPromptInstruction", "grammarExplanation", "translation") kategorycznie NIE używaj surowych, nieeskapowanych cudzysłowów podwójnych ("). Jeśli chcesz zacytować wypowiedź lub użyć cudzysłowu wewnątrz tekstu, używaj wyłącznie pojedynczych cudzysłowów (') lub eskapuj je za pomocą dwukrotnego ukośnika wstecznego i cudzysłowu (\").
            - Kategorycznie zabrania się używania rzeczywistych, surowych znaków nowej linii wewnątrz wartości stringów w JSON. Jeśli chcesz dodać podział linii w tekście, użyj jawnego znaku \n.

            Zwróć odpowiedź jako czysty obiekt JSON o następującej strukturze:
            {
              "title": "Tytuł opowiadania w języku $language",
              "content": "Pełna treść opowiadania w języku $language",
              "translation": "Tłumaczenie opowiadania na język polski (dopasowane akapitami, akapity oddzielone dwoma znakami nowej linii \n\n)",
              "keyVocabularyList": [
                {
                  "word": "słówko w języku $language wyciągnięte bezpośrednio z tekstu",
                  "translation": "polskie tłumaczenie",
                  "partOfSpeech": "część mowy np. czasownik/rzeczownik",
                  "contextSentence": "unikalne zdanie z opowiadania, w którym występuje to słowo",
                  "contextSentenceTranslation": "polskie tłumaczenie tego zdania przykładowego"
                }
              ],
              "grammarExplanation": "Wyjaśnienie gramatyki w kontekście po polsku...",
              "comprehensionQuestionsList": [
                {
                  "question": "Pytanie w języku $language",
                  "options": ["Opcja A", "Opcja B", "Opcja C"],
                  "answerIndex": 0,
                  "explanation": "Krótkie wyjaśnienie poprawnej odpowiedzi po polsku"
                }
              ],
               "scenariosList": [
                 {
                   "title": "Tytuł scenariusza po polsku",
                   "description": "Krótki opis scenariusza po polsku wyjaśniający kontekst i cel rozmowy",
                   "initialPromptInstruction": "Detailed instructions in English for Gemini of how it should act as a tutor and how to start the discussion for this scenario specifically, using ONLY single quotes for nested quotes."
                 }
               ]
            }
        """.trimIndent()

        val request = GeminiRequest(
            contents = listOf(Content(parts = listOf(Part(text = prompt)))),
            generationConfig = GenerationConfig(
                temperature = 0.8f,
                maxOutputTokens = 4000,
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
     * Analyzes an existing story and generates the StoryLearning® methodology components (keyVocabularyList, grammarExplanation, comprehensionQuestionsList).
     */
    suspend fun analyzeStoryForStoryLearning(
        title: String,
        content: String,
        language: String
    ): GeneratedStoryResponse = withContext(Dispatchers.IO) {
        val prompt = """
            Przeanalizuj poniższe opowiadanie w języku $language i wyodrębnij elementy zgodne z metodologią StoryLearning® Olly'ego Richardsa:
            
            Tytuł: "$title"
            Treść: "$content"
            
            WAŻNE ZASADY ANALIZY I STRUKTURY SŁOWNICTWA:
            - Wymuś stosowanie wyłącznie krótszych, prostszych zdań w tłumaczeniu opowiadania w polu "translation" na język polski, dopasowując akapit do akapitu.
            - Listę 4-6 kluczowych, ciekawych słówek lub zwrotów (keyVocabularyList) musisz wyciągnąć bezpośrednio z tekstu tego opowiadania.
            - STRUKTURA SŁOWNICTWA: Każda pozycja musi opierać się na rozbiciu na pojedyncze zdanie z tekstu (contextSentence), w którym występuje to słowo, wraz z jego polskim tłumaczeniem (contextSentenceTranslation).
            - ZASADA UNIKALNOŚCI: Żadne dwa słowa na liście nie mogą dzielić tego samego zdania przykładowego (contextSentence). Każde wybrane słówko musi posiadać unikalne zdanie przykładowe z tekstu opowiadania. Wykorzystaj strukturę unikalnych kluczy/Set do eliminacji duplikatów zdań przykładowych.
            
            Wygeneruj:
            1. Listę 4-6 kluczowych słówek lub zwrotów (keyVocabularyList) spełniających powyższe zasady.
            2. Wyjątkowo głębokie, pasjonujące i niezwykle rozbudowane wyjaśnienie gramatyczne po polsku (grammarExplanation) struktur gramatycznych, które pojawiły się naturalnie w opowiadaniu. Przyjmij profil zaawansowanego, prestiżowego i wysoce interaktywnego tutora językowego/lingwisty. Unikaj suchej teorii - odwołuj się bezpośrednio do cytatów z tekstu. Podziel to wyjaśnienie na czytelne sekcje:
               - Temat lekcji (użyj nagłówka ###...)
               - Wprowadzenie i kontekst w opowiadaniu
               - Jak to wygląda w tekście (użyj konkretnych cytatów z opowiadania w cudzysłowach "...")
               - Prosta i przejrzysta reguła (użyj punktów wypunktowanych - ...)
               - Przykłady porównawcze (dodaj mnóstwo bogatych przykładów językowych z boku - minimum 3-4 kontrastowe zdania z polskim tłumaczeniem dla każdej omawianej reguły, aby uczeń w pełni zobaczył mechanizm w akcji!)
               
               DODATKOWO, dodaj dedykowaną, zaawansowaną sekcję głębokiej analizy słownictwa i ich polskiego tłumaczenia (Głęboki Kontekst Leksykalny):
               - Słownictwo i Niuanse Kontekstowe (użyj nagłówka ### Słownictwo i Niuanse Kontekstowe)
                 Dla minimum 4 kluczowych, ciekawych słów lub wyrażeń w tekście oraz ich polskich odpowiedników dodaj sekcję szczegółowo wyjaśniającą DLACZEGO danego słowa/wyrażenia użyto w tym konkretnym kontekście (analiza niuansów gramatycznych, rejestr oficjalny/potoczny/literacki/slang, alternatywne sformułowania w tym języku i ich odmienne zabarwienie semantyczne, a także dlaczego polskie tłumaczenie zostało sformułowane właśnie w ten sposób).
               
               Używaj pustych linii między akapitami, aby tekst był przejrzysty i nie zlewał się ze sobą.
            3. Bogaty zestaw od 6 do 10 pytań sprawdzających zrozumienie tekstu oraz gramatykę (comprehensionQuestionsList) w języku $language, jednokrotnego wyboru (3-4 opcje), wraz z indeksem poprawnej odpowiedzi (0-indexed) i szczegółowym wyjaśnieniem po polsku (explanation). Odejdź od sztywnego limitu 3 pytań, aby zaoferować bogatszy zestaw weryfikacyjny.
               - Co najmniej połowa pytań musi wprost sprawdzać i utrwalać struktury gramatyczne oraz niuanse leksykalne omówione w sekcji gramatycznej (Moduł 3) w nowych, zmiennych kontekstach zdaniowych.
               - Pozostałe pytania powinny sprawdzać głębokie zrozumienie fabuły, implikacji oraz specyficznego słownictwa opowiadania.
            4. Generator 4 do 6 losowych, niezwykle zróżnicowanych scenariuszy konwersacyjnych i dylematów (scenariosList) osadzonych bezpośrednio w realiach tego opowiadania, które skutecznie utrwalają nabytą wiedzę oraz nabytą gramatykę w zmiennych kontekstach.
               - Scenariusze powinny obejmować:
                 a) Odgrywanie ról (Role-play) z określonym celem komunikacyjnym (np. negocjacje, rozwiązywanie problemów z bohaterem, dylemat moralny).
                 b) Symulowanie alternatywnego biegu zdarzeń lub dylematów moralnych i etycznych bohaterów.
                 c) Dyskusję filozoficzną lub psychologiczną o motywach postępowania postaci.
                 d) Ćwiczenie konkretnych reguł gramatycznych w symulacji życiowej (np. planowanie przyszłości z użyciem czasu przyszłego w realiach opowiadania).
               - Każda instrukcja inicjująca dla AI (initialPromptInstruction) musi wprost instruować model, aby nakłaniał i korygował użytkownika w zakresie stosowania form gramatycznych i specyficznego słownictwa. Podaj unikalny tytuł scenariusza po polsku, opis po polsku oraz instrukcję inicjującą po angielsku (initialPromptInstruction).

            BEZWZGLĘDNA ZASADA BEZPIECZEŃSTWA JSON (CRITICAL JSON INTEGRITY):
            - Wygenerowana odpowiedź MUSI być perfekcyjnie poprawnym, czystym i dobrze sformatowanym obiektem JSON.
            - W wartościach tekstowych (np. "initialPromptInstruction", "grammarExplanation", "translation") kategorycznie NIE używaj surowych, nieeskapowanych cudzysłowów podwójnych ("). Jeśli chcesz zacytować wypowiedź lub użyć cudzysłowu wewnątrz tekstu, używaj wyłącznie pojedynczych cudzysłowów (') lub eskapuj je za pomocą dwukrotnego ukośnika wstecznego i cudzysłowu (\").
            - Kategorycznie zabrania się używania rzeczywistych, surowych znaków nowej linii wewnątrz wartości stringów w JSON. Jeśli chcesz dodać podział linii w tekście, użyj jawnego znaku \n.

            Zwróć odpowiedź jako czysty obiekt JSON o następującej strukturze:
            {
              "title": "$title",
              "content": "$content",
              "translation": "Tłumaczenie opowiadania na język polski (dopasowane akapitami, akapity oddzielone dwoma znakami nowej linii \n\n)",
              "keyVocabularyList": [
                {
                  "word": "słówko w języku $language wyciągnięte bezpośrednio z tekstu",
                  "translation": "polskie tłumaczenie",
                  "partOfSpeech": "część mowy np. czasownik/rzeczownik",
                  "contextSentence": "unikalne zdanie z opowiadania, w którym występuje to słowo",
                  "contextSentenceTranslation": "polskie tłumaczenie tego zdania przykładowego"
                }
              ],
              "grammarExplanation": "Wyjaśnienie gramatyki w kontekście po polsku...",
              "comprehensionQuestionsList": [
                {
                  "question": "Pytanie w języku $language",
                  "options": ["Opcja A", "Opcja B", "Opcja C"],
                  "answerIndex": 0,
                  "explanation": "Krótkie wyjaśnienie poprawnej odpowiedzi po polsku"
                }
              ],
               "scenariosList": [
                 {
                   "title": "Tytuł scenariusza po polsku",
                   "description": "Krótki opis scenariusza po polsku wyjaśniający kontekst i cel rozmowy",
                   "initialPromptInstruction": "Detailed instructions in English for Gemini of how it should act as a tutor and how to start the discussion for this scenario specifically, using ONLY single quotes for nested quotes."
                 }
               ]
            }
        """.trimIndent()

        val request = GeminiRequest(
            contents = listOf(Content(parts = listOf(Part(text = prompt)))),
            generationConfig = GenerationConfig(
                temperature = 0.5f,
                maxOutputTokens = 4000,
                responseMimeType = "application/json"
            )
        )

        try {
            val apiKey = GeminiClient.getApiKey()
            if (apiKey.isEmpty() || apiKey == "MY_GEMINI_API_KEY") {
                return@withContext GeneratedStoryResponse(title, content, "Skonfiguruj klucz API Gemini.")
            }

            val response = callGeminiWithFallback(apiKey, request)
            val jsonText = response.candidates?.firstOrNull()?.content?.parts?.firstOrNull()?.text
            if (jsonText != null) {
                storyAdapter.fromJson(jsonText) ?: GeneratedStoryResponse(title, content, "")
            } else {
                GeneratedStoryResponse(title, content, "")
            }
        } catch (e: Exception) {
            Log.e("TutorAiService", "analyzeStoryForStoryLearning failed", e)
            GeneratedStoryResponse(title, content, "")
        }
    }

    /**
     * Dynamically generates extra scenarios and more comprehension questions for consolidation.
     */
    suspend fun generateMoreQuestionsAndScenarios(
        title: String,
        content: String,
        grammarExplanation: String,
        language: String,
        difficulty: String
    ): GeneratedStoryResponse = withContext(Dispatchers.IO) {
        val prompt = """
            Jesteś wybitnym lingwistą i ekspertem ds. dydaktyki językowej. Na podstawie poniższego opowiadania w języku $language (poziom $difficulty):
            
            Tytuł: "$title"
            Treść: "$content"
            Gramatyka omówiona w lekcji: "$grammarExplanation"
            
            Wygeneruj dodatkowe, wyjątkowe materiały konsolidacyjne (Scenario & Question Engine):
            
            1. Bogaty zestaw od 6 do 10 NOWYCH, unikalnych pytań sprawdzających zrozumienie tekstu oraz gramatykę (comprehensionQuestionsList) w języku $language, jednokrotnego wyboru (3-4 opcje), wraz z indeksem poprawnej odpowiedzi (0-indexed) i szczegółowym wyjaśnieniem po polsku (explanation).
               - Co najmniej połowa pytań musi wprost weryfikować opanowanie i poprawne stosowanie struktur gramatycznych oraz niuansów leksykalnych omówionych w lekcji w zupełnie nowych, zmiennych zdaniach.
               - Pytania powinny weryfikować głębokie zrozumienie tekstu, motywów bohaterów, a także poboczne szczegóły fabularne.
            
            2. Generator 4 do 6 losowych, niezwykle zróżnicowanych scenariuszy konwersacyjnych i dylematów (scenariosList) osadzonych bezpośrednio w realiach tego opowiadania, które skutecznie utrwalają nabytą wiedzę oraz nabytą gramatykę w zmiennych kontekstach.
               - Scenariusze powinny obejmować:
                 a) Odgrywanie ról (Role-play) z określonym celem komunikacyjnym (np. negocjacje, rozwiązywanie problemów z bohaterem, dylemat moralny).
                 b) Symulowanie alternatywnego biegu zdarzeń lub dylematów moralnych i etycznych bohaterów.
                 c) Dyskusję filozoficzną lub psychologiczną o motywach postępowania postaci.
                 d) Ćwiczenie konkretnych reguł gramatycznych w symulacji życiowej (np. planowanie przyszłości z użyciem czasu przyszłego w realiach opowiadania).
               - Każdy scenariusz musi zawierać:
                 - Tytuł po polsku (title)
                 - Opis po polsku (description) - jak najbardziej barwny i motywujący do rozmowy
                 - Instrukcję inicjującą po angielsku dla modelu Gemini (initialPromptInstruction), która instruuje model, jak ma odgrywać rolę (np. partnera w dyskusji, antagonistę, doradcę) i aktywnie poprawiać błędy gramatyczno-leksykalne użytkownika. Używaj TYLKO pojedynczych cudzysłowów (') dla wewnętrznych cytatów.

            BEZWZGLĘDNA ZASADA BEZPIECZEŃSTWA JSON (CRITICAL JSON INTEGRITY):
            - Wygenerowana odpowiedź MUSI być perfekcyjnie poprawnym, czystym i dobrze sformatowanym obiektem JSON.
            - W wartościach tekstowych (np. "initialPromptInstruction", "explanation") kategorycznie NIE używaj surowych, nieeskapowanych cudzysłowów podwójnych ("). Jeśli chcesz zacytować wypowiedź lub użyć cudzysłowu wewnątrz tekstu, używaj wyłącznie pojedynczych cudzysłowów (') lub eskapuj je za pomocą dwukrotnego ukośnika wstecznego i cudzysłowu (\\\").
            - Kategorycznie zabrania się używania rzeczywistych, surowych znaków nowej linii wewnątrz wartości stringów w JSON. Jeśli chcesz dodać podział linii w tekście, użyj jawnego znaku \\n.

            Zwróć odpowiedź jako czysty obiekt JSON o następującej strukturze:
            {
              "title": "$title",
              "content": "$content",
              "translation": "",
              "comprehensionQuestionsList": [
                {
                  "question": "Nowe pytanie w języku $language",
                  "options": ["Opcja A", "Opcja B", "Opcja C"],
                  "answerIndex": 0,
                  "explanation": "Szczegółowe wyjaśnienie poprawnej odpowiedzi po polsku w odniesieniu do reguły gramatycznej"
                }
              ],
              "scenariosList": [
                {
                  "title": "Tytuł scenariusza po polsku",
                  "description": "Krótki opis scenariusza po polsku wyjaśniający kontekst i cel rozmowy",
                  "initialPromptInstruction": "Detailed instructions in English for Gemini of how it should act as a tutor and how to start the discussion for this scenario specifically, using ONLY single quotes for nested quotes."
                }
              ]
            }
        """.trimIndent()

        val request = GeminiRequest(
            contents = listOf(Content(parts = listOf(Part(text = prompt)))),
            generationConfig = GenerationConfig(
                temperature = 0.85f,
                maxOutputTokens = 3500,
                responseMimeType = "application/json"
            )
        )

        try {
            val apiKey = GeminiClient.getApiKey()
            if (apiKey.isEmpty() || apiKey == "MY_GEMINI_API_KEY") {
                return@withContext GeneratedStoryResponse(
                    title = title,
                    content = content,
                    translation = ""
                )
            }

            val response = callGeminiWithFallback(apiKey, request)
            val jsonText = response.candidates?.firstOrNull()?.content?.parts?.firstOrNull()?.text
            if (jsonText != null) {
                storyAdapter.fromJson(jsonText) ?: GeneratedStoryResponse(
                    title = title,
                    content = content,
                    translation = ""
                )
            } else {
                GeneratedStoryResponse(
                    title = title,
                    content = content,
                    translation = ""
                )
            }
        } catch (e: Exception) {
            Log.e("TutorAiService", "generateMoreQuestionsAndScenarios failed", e)
            GeneratedStoryResponse(
                title = title,
                content = content,
                translation = ""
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
            Przyjmij rolę zaawansowanego tutora językowego i przeanalizuj głęboki kontekst użycia.
            
            Zwróć odpowiedź jako czysty obiekt JSON o następującej strukturze:
            {
              "translation": "Główne polskie tłumaczenie słowa/frazy dopasowane do podanego kontekstu",
              "partOfSpeech": "Część mowy po polsku (np. rzeczownik, czasownik, przymiotnik, idiom)",
              "polishExplanation": "Krótkie (1 zdanie) wyjaśnienie znaczenia lub niuansu gramatycznego po polsku",
              "alternativeMeanings": ["alternatywne znaczenie 1", "alternatywne znaczenie 2"],
              "contextUsageExplanation": "Zaawansowane wyjaśnienie tutora: dlaczego dokładnie ten wyraz/zwrot został użyty w tym zdaniu i kontekście, jakie niesie ze sobą niuanse gramatyczne, jaki to rejestr (oficjalny, potoczny, literacki) oraz jakie są alternatywy dla niego w tym samym znaczeniu w języku obcym i czym się od niego różnią."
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

    suspend fun getPronunciationTip(
        sentence: String,
        language: String
    ): String = withContext(Dispatchers.IO) {
        val prompt = """
            Jesteś profesjonalnym trenerem wymowy i native speakerem języka $language. 
            Przeanalizuj poniższe zdanie i podaj krótki, konkretny, bardzo praktyczny i motywujący poradnik dotyczący wymowy dla polskiego ucznia.
            
            ZASADY SPECJALNE:
            1. Pisz wyłącznie w języku polskim.
            2. Twoja wypowiedź musi być krótka i zwięzła (maksymalnie 2-3 zdania).
            3. Wskaż 1-2 najtrudniejsze dźwięki w tym zdaniu i wytłumacz, jak je poprawnie wypowiedzieć (np. jak ułożyć język lub usta, co zaakcentować).
            4. Nie używaj skomplikowanych symboli fonetycznych IPA, chyba że są bardzo proste. Zamiast tego używaj intuicyjnego zapisu przybliżonego.
            
            Zdanie do analizy wymowy: "$sentence"
        """.trimIndent()

        val request = GeminiRequest(
            contents = listOf(Content(parts = listOf(Part(text = prompt)))),
            generationConfig = GenerationConfig(
                temperature = 0.5f,
                maxOutputTokens = 300
            )
        )

        try {
            val apiKey = GeminiClient.getApiKey()
            if (apiKey.isEmpty() || apiKey == "MY_GEMINI_API_KEY") {
                return@withContext "Skonfiguruj klucz API w ustawieniach (Goals), aby otrzymać indywidualne wskazówki od Trenera AI!"
            }
            val response = callGeminiWithFallback(apiKey, request)
            response.candidates?.firstOrNull()?.content?.parts?.firstOrNull()?.text?.trim() ?: "Błąd generowania wskazówek."
        } catch (e: Exception) {
            Log.e("TutorAiService", "getPronunciationTip failed", e)
            "Błąd połączenia z serwerem AI. Sprawdź swój klucz API w zakładce Goals."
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
data class StoryVocabularyItem(
    val word: String,
    val translation: String,
    val partOfSpeech: String,
    val contextSentence: String,
    val contextSentenceTranslation: String? = null
)

@JsonClass(generateAdapter = true)
data class StoryComprehensionQuestion(
    val question: String,
    val options: List<String>,
    val answerIndex: Int,
    val explanation: String
)

@JsonClass(generateAdapter = true)
data class StoryScenario(
    val title: String,
    val description: String,
    val initialPromptInstruction: String
)

@JsonClass(generateAdapter = true)
data class GeneratedStoryResponse(
    val title: String,
    val content: String,
    val translation: String,
    val keyVocabularyList: List<StoryVocabularyItem>? = null,
    val grammarExplanation: String? = null,
    val comprehensionQuestionsList: List<StoryComprehensionQuestion>? = null,
    val scenariosList: List<StoryScenario>? = null
)

@JsonClass(generateAdapter = true)
data class WordTranslationResponse(
    val translation: String,
    val partOfSpeech: String,
    val polishExplanation: String,
    val alternativeMeanings: List<String>,
    val contextUsageExplanation: String? = null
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
