package com.example.ui.speech

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.util.Locale

class TutorSpeechRecognizer(
    private val context: Context,
    private val onResults: (String) -> Unit,
    private val onErrorCallback: (String, Int) -> Unit = { _, _ -> }
) {
    private var speechRecognizer: SpeechRecognizer? = null
    var isListening by mutableStateOf(false)
    var rmsLevel by mutableStateOf(0f)
    var isAvailable by mutableStateOf(false)
    private var currentLanguageCode: String = "en-US"

    init {
        ensureRecognizerCreated()
    }

    private fun ensureRecognizerCreated() {
        if (speechRecognizer != null) return
        
        try {
            // Check if recognition is available in the system
            isAvailable = SpeechRecognizer.isRecognitionAvailable(context)
            
            // On some custom Android builds, the availability check can return false even if it works.
            // We force create it anyway as a fallback.
            speechRecognizer = SpeechRecognizer.createSpeechRecognizer(context).apply {
                setRecognitionListener(object : RecognitionListener {
                    override fun onReadyForSpeech(params: Bundle?) {
                        Log.d("TutorSpeechRecognizer", "Ready for speech")
                        isListening = true
                        rmsLevel = 0f
                    }

                    override fun onBeginningOfSpeech() {
                        Log.d("TutorSpeechRecognizer", "Beginning of speech")
                        isListening = true
                    }

                    override fun onRmsChanged(rmsdB: Float) {
                        // Normalize the RMS value for beautiful UI meters
                        rmsLevel = rmsdB
                    }

                    override fun onBufferReceived(buffer: ByteArray?) {}

                    override fun onEndOfSpeech() {
                        Log.d("TutorSpeechRecognizer", "End of speech")
                        isListening = false
                    }

                    override fun onError(error: Int) {
                        isListening = false
                        rmsLevel = 0f
                        val message = when (error) {
                            SpeechRecognizer.ERROR_AUDIO -> "Audio recording error"
                            SpeechRecognizer.ERROR_CLIENT -> "Client side error"
                            SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "Insufficient permissions"
                            SpeechRecognizer.ERROR_NETWORK -> "Network error"
                            SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> "Network timeout"
                            SpeechRecognizer.ERROR_NO_MATCH -> "No speech recognized"
                            SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> "Speech recognizer is busy"
                            SpeechRecognizer.ERROR_SERVER -> "Server error"
                            SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "No speech input timeout"
                            else -> "Unknown speech recognition error"
                        }
                        Log.e("TutorSpeechRecognizer", "Error: $message ($error)")
                        
                        // If the recognizer is BUSY (error 8) or CLIENT error, we destroy it to recreate fresh next time
                        if (error == SpeechRecognizer.ERROR_RECOGNIZER_BUSY || error == SpeechRecognizer.ERROR_CLIENT) {
                            recreateRecognizer()
                        }
                        
                        onErrorCallback(message, error)
                    }

                    override fun onResults(results: Bundle?) {
                        isListening = false
                        rmsLevel = 0f
                        val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                        val bestMatch = matches?.firstOrNull()
                        if (!bestMatch.isNullOrBlank()) {
                            Log.d("TutorSpeechRecognizer", "Result found: $bestMatch")
                            onResults(bestMatch)
                        } else {
                            onErrorCallback("No match found", SpeechRecognizer.ERROR_NO_MATCH)
                        }
                    }

                    override fun onPartialResults(partialResults: Bundle?) {}

                    override fun onEvent(eventType: Int, params: Bundle?) {}
                })
            }
            isAvailable = true
        } catch (e: Exception) {
            Log.e("TutorSpeechRecognizer", "Initialization failed: ${e.message}", e)
            isAvailable = false
        }
    }

    fun recreateRecognizer() {
        try {
            speechRecognizer?.destroy()
        } catch (e: Exception) {
            Log.e("TutorSpeechRecognizer", "Error destroying during recreation: ${e.message}")
        }
        speechRecognizer = null
        ensureRecognizerCreated()
    }

    fun startListening(languageCode: String) {
        ensureRecognizerCreated()
        if (speechRecognizer == null) {
            Log.e("TutorSpeechRecognizer", "SpeechRecognizer could not be created")
            return
        }
        currentLanguageCode = languageCode
        
        // Cancel any active operations cleanly
        try {
            speechRecognizer?.cancel()
        } catch (e: Exception) {
            Log.e("TutorSpeechRecognizer", "Cancel failed: ${e.message}")
        }
        
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, languageCode)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, languageCode)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, false)
        }
        try {
            speechRecognizer?.startListening(intent)
            isListening = true // Immediately flag as listening to show active UI
        } catch (e: Exception) {
            Log.e("TutorSpeechRecognizer", "Failed to start listening, recreating...", e)
            recreateRecognizer()
            try {
                speechRecognizer?.startListening(intent)
                isListening = true
            } catch (ex: Exception) {
                Log.e("TutorSpeechRecognizer", "Critical failure starting listening", ex)
                isListening = false
            }
        }
    }

    fun stop() {
        try {
            speechRecognizer?.stopListening()
            speechRecognizer?.cancel()
        } catch (e: Exception) {
            Log.e("TutorSpeechRecognizer", "Error stopping: ${e.message}")
        }
        isListening = false
        rmsLevel = 0f
    }

    fun shutdown() {
        stop()
        try {
            speechRecognizer?.destroy()
        } catch (e: Exception) {
            Log.e("TutorSpeechRecognizer", "Error destroying: ${e.message}")
        }
        speechRecognizer = null
    }
}
