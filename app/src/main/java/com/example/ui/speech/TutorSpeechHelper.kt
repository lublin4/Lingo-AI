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

    fun speak(text: String, languageName: String, cefrLevel: String = "B1") {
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
            // Select high-quality voice if available for this locale
            try {
                val voices = tts?.voices
                if (!voices.isNullOrEmpty()) {
                    val localeVoices = voices.filter { 
                        it.locale.language == locale.language && 
                        (locale.country.isEmpty() || it.locale.country == locale.country) 
                    }
                    if (localeVoices.isNotEmpty()) {
                        // Prefer network voices (Google's neural/wavenet high-fidelity streaming voices)
                        // which sound incredibly lifelike, lively, and human-like compared to local synthesized ones.
                        val bestVoice = localeVoices.sortedWith(
                            compareByDescending<android.speech.tts.Voice> { it.isNetworkConnectionRequired } // Prefer network/neural voices first!
                                .thenByDescending { !it.name.contains("local", ignoreCase = true) } // Prefer non-local/non-static
                                .thenByDescending { it.quality } // Then quality rank
                        ).firstOrNull()
                        
                        if (bestVoice != null) {
                            tts?.voice = bestVoice
                            Log.i("TutorSpeechHelper", "Selected premium voice: ${bestVoice.name}, isNetworkRequired: ${bestVoice.isNetworkConnectionRequired}")
                        }
                    }
                }
            } catch (e: Exception) {
                Log.e("TutorSpeechHelper", "Error choosing high quality voice", e)
            }
        }
        
        // Dynamically scale speech rate based on user CEFR level to sound fully natural:
        // A1-A2 (Beginner): 0.88f (clearer, slightly paced but lively)
        // B1-B2 (Intermediate): 0.95f (very natural conversation pace)
        // C1-C2 (Advanced): 1.02f (fluent, realistic native speed)
        val speedRate = when (cefrLevel.uppercase()) {
            "A1" -> 0.82f
            "A2" -> 0.88f
            "B1" -> 0.95f
            "B2" -> 1.00f
            "C1", "C2" -> 1.04f
            else -> 0.95f
        }
        
        tts?.setSpeechRate(speedRate)
        tts?.setPitch(1.03f) // A slightly elevated pitch (1.03) sounds warm, patient, and highly encouraging
        
        tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "tutor_speech_utterance_id")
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
