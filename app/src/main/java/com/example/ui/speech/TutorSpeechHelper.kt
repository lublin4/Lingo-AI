package com.example.ui.speech

import android.content.Context
import android.speech.tts.TextToSpeech
import android.util.Log
import java.util.Locale
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf

class TutorSpeechHelper(context: Context, private val onInitSuccess: () -> Unit = {}) {
    private var tts: TextToSpeech? = null
    private var isInitialized = false
    var onSpeechFinished: (() -> Unit)? = null
    var isSpeaking: Boolean by mutableStateOf(false)
    var selectedVoice: String = "Kore"

    init {
        tts = TextToSpeech(context.applicationContext) { status ->
            if (status == TextToSpeech.SUCCESS) {
                isInitialized = true
                tts?.setOnUtteranceProgressListener(object : android.speech.tts.UtteranceProgressListener() {
                    override fun onStart(utteranceId: String?) {
                        isSpeaking = true
                    }
                    override fun onDone(utteranceId: String?) {
                        isSpeaking = false
                        onSpeechFinished?.invoke()
                    }
                    @Deprecated("Deprecated in Java")
                    override fun onError(utteranceId: String?) {
                        isSpeaking = false
                    }
                })
                onInitSuccess()
            } else {
                Log.e("TutorSpeechHelper", "TextToSpeech initialization failed.")
            }
        }
    }

    fun speak(text: String, languageName: String, cefrLevel: String = "B1", customSpeechRate: Float? = null, stressLevel: Int = 0) {
        if (!isInitialized) {
            Log.w("TutorSpeechHelper", "TTS not initialized yet.")
            return
        }
        isSpeaking = true
        val locale = getLocaleForLanguage(languageName)
        val result = tts?.setLanguage(locale)
        if (result == TextToSpeech.LANG_MISSING_DATA || result == TextToSpeech.LANG_NOT_SUPPORTED) {
            Log.w("TutorSpeechHelper", "Language $languageName ($locale) not supported, fallback to system default.")
            tts?.setLanguage(Locale.getDefault())
        } else {
            // Select high-quality voice if available for this locale based on the selected voice profile
            try {
                val voices = tts?.voices
                if (!voices.isNullOrEmpty()) {
                    val localeVoices = voices.filter { 
                        it.locale.language == locale.language && 
                        (locale.country.isEmpty() || it.locale.country == locale.country) 
                    }
                    if (localeVoices.isNotEmpty()) {
                        // Sort by network/local, local naming patterns, then quality
                        val sortedVoices = localeVoices.sortedWith(
                            compareBy<android.speech.tts.Voice> { it.isNetworkConnectionRequired }
                                .thenByDescending { !it.name.contains("local", ignoreCase = true) }
                                .thenByDescending { it.quality }
                        )

                        // Heuristic voice matching based on the chosen profile (Kore, Zephyr, Despina)
                        val profileName = selectedVoice.trim().lowercase()
                        val chosenVoice = when {
                            profileName == "zephyr" -> {
                                // Zephyr - Bright / Jasny: Prefer bright female-like voices or the 2nd sorted voice for variety
                                sortedVoices.find { it.name.contains("female", ignoreCase = true) || it.name.contains("-f-", ignoreCase = true) }
                                    ?: if (sortedVoices.size > 1) sortedVoices[1] else sortedVoices.firstOrNull()
                            }
                            profileName == "despina" -> {
                                // Despina - Smooth / Gładki: Prefer smooth/warm voices or the 3rd sorted voice for soft variety
                                sortedVoices.find { it.name.contains("smooth", ignoreCase = true) || it.name.contains("warm", ignoreCase = true) }
                                    ?: if (sortedVoices.size > 2) sortedVoices[2] else sortedVoices.firstOrNull()
                            }
                            else -> {
                                // Kore - Firm / Stabilny: Our primary choice, very clear and structured diction. Prefer male-like or the 1st sorted voice
                                sortedVoices.find { it.name.contains("male", ignoreCase = true) || it.name.contains("-m-", ignoreCase = true) }
                                    ?: sortedVoices.firstOrNull()
                            }
                        }

                        if (chosenVoice != null) {
                            tts?.voice = chosenVoice
                            Log.i("TutorSpeechHelper", "Selected premium voice for $selectedVoice: ${chosenVoice.name}, isNetworkRequired: ${chosenVoice.isNetworkConnectionRequired}")
                        }
                    }
                }
            } catch (e: Exception) {
                Log.e("TutorSpeechHelper", "Error choosing high quality voice", e)
            }
        }
        
        // Dynamically scale speech rate based on user CEFR level and selected voice profile:
        // A1-A2 (Beginner): 0.82f (clearer, slightly paced but lively)
        // B1-B2 (Intermediate): 0.95f (very natural conversation pace)
        // C1-C2 (Advanced): 1.04f (fluent, realistic native speed)
        val baseSpeedRate = when (stressLevel) {
            1 -> 1.08f // Moderate pressure (slightly accelerated, more urgent)
            2 -> 1.18f // High stress (rapid, rushed native pace)
            else -> when (cefrLevel.uppercase()) {
                "A1" -> 0.80f // Calm, encouraging
                "A2" -> 0.86f
                "B1" -> 0.92f
                "B2" -> 0.96f
                "C1", "C2" -> 1.02f
                else -> 0.92f
            }
        }

        // Apply Voice Profile pitch and speedRate modifications:
        // 1. Kore (Firm / Stabilny): very precise diction, no vowel dragging. Standard-to-slightly-firm pitch (0.96f), steady speedRate * 0.94f.
        // 2. Zephyr (Bright / Jasny): lively, bright intonations. High pitch (1.14f), energetic speedRate * 1.06f.
        // 3. Despina (Smooth / Gładki): calm, soft, smooth mid-range. Gentle pitch (1.00f), comfortable speedRate * 0.90f.
        val profile = selectedVoice.trim().lowercase()
        val speedRate = customSpeechRate ?: when (profile) {
            "zephyr" -> baseSpeedRate * 1.06f
            "despina" -> baseSpeedRate * 0.90f
            else -> baseSpeedRate * 0.94f // Kore (very orderly diction)
        }
        val pitch = when (profile) {
            "zephyr" -> 1.14f
            "despina" -> 1.00f
            else -> 0.96f // Kore
        }
        
        tts?.setSpeechRate(speedRate)
        tts?.setPitch(pitch)
        
        // Clean text of all bracketed interjections like [ANNOUNCER...] or (Sighs...) so TTS doesn't speak them.
        val cleanedText = text.replace(Regex("\\[.*?\\]"), "")
                              .replace(Regex("\\(.*?\\)"), "")
                              .replace(Regex("\\s+"), " ")
                              .trim()
        
        tts?.speak(cleanedText, TextToSpeech.QUEUE_FLUSH, null, "tutor_speech_utterance_id")
    }

    fun stop() {
        tts?.stop()
        isSpeaking = false
    }

    fun shutdown() {
        tts?.stop()
        tts?.shutdown()
        isSpeaking = false
    }

    private fun getLocaleForLanguage(language: String): Locale {
        return when (language.trim().lowercase()) {
            "spanish" -> Locale("es", "ES")
            "french" -> Locale.FRANCE
            "german" -> Locale.GERMANY
            "italian" -> Locale.ITALY
            "japanese" -> Locale.JAPAN
            "chinese" -> Locale.CHINA
            "portuguese" -> Locale("pt", "PT")
            "korean" -> Locale.KOREA
            "english" -> Locale.US
            else -> Locale.getDefault()
        }
    }
}
