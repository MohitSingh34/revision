package com.example.revision.hardware.audio

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.speech.tts.Voice
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale

data class TtsUiState(
    val isReady: Boolean = false,
    val isSpeaking: Boolean = false,
    val currentSection: String? = null,
    val speechRate: Float = 1.0f,
    val pitch: Float = 1.0f,
    val selectedVoiceName: String? = null,
    val voices: List<Voice> = emptyList(),
    val engines: List<TextToSpeech.EngineInfo> = emptyList(),
    val selectedEngine: String? = null,
    val error: String? = null
)

class CardTtsManager(private val context: Context) {
    private val _state = MutableStateFlow(TtsUiState())
    val state: StateFlow<TtsUiState> = _state.asStateFlow()

    private var tts: TextToSpeech? = null
    private val sectionByUtteranceId = mutableMapOf<String, String>()

    init {
        initEngine(null)
    }

    fun initEngine(enginePackage: String?) {
        tts?.stop()
        tts?.shutdown()
        _state.value = _state.value.copy(
            isReady = false,
            isSpeaking = false,
            currentSection = null,
            selectedEngine = enginePackage,
            error = null
        )

        lateinit var instance: TextToSpeech
        val listener = TextToSpeech.OnInitListener { status ->
            if (status == TextToSpeech.SUCCESS) {
                val voices = runCatching {
                    instance.voices
                        ?.sortedWith(
                            compareByDescending<Voice> { isVoiceInstalled(it) }
                                .thenBy { it.isNetworkConnectionRequired }
                                .thenBy { it.locale.getDisplayName(Locale.getDefault()) }
                                .thenBy { it.name }
                        )
                        .orEmpty()
                }.getOrDefault(emptyList())
                val engines = runCatching { instance.engines }.getOrDefault(emptyList())
                val defaultVoice = runCatching { instance.voice?.name }.getOrNull()
                instance.setSpeechRate(_state.value.speechRate)
                instance.setPitch(_state.value.pitch)
                _state.value = _state.value.copy(
                    isReady = true,
                    voices = voices,
                    engines = engines,
                    selectedEngine = enginePackage ?: instance.defaultEngine,
                    selectedVoiceName = _state.value.selectedVoiceName ?: defaultVoice,
                    error = null
                )
            } else {
                _state.value = _state.value.copy(
                    isReady = false,
                    error = "Text-to-Speech initialization failed (code=$status)"
                )
            }
        }

        instance = if (enginePackage != null) {
            TextToSpeech(context.applicationContext, listener, enginePackage)
        } else {
            TextToSpeech(context.applicationContext, listener)
        }

        instance.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) {
                val label = utteranceId?.let { sectionByUtteranceId[it] }
                _state.value = _state.value.copy(isSpeaking = true, currentSection = label)
            }

            override fun onDone(utteranceId: String?) {
                val isLast = utteranceId?.endsWith("_last") == true
                if (isLast) {
                    _state.value = _state.value.copy(isSpeaking = false, currentSection = null)
                }
            }

            @Deprecated("Deprecated in Java")
            override fun onError(utteranceId: String?) {
                _state.value = _state.value.copy(isSpeaking = false, currentSection = null)
            }

            override fun onError(utteranceId: String?, errorCode: Int) {
                _state.value = _state.value.copy(
                    isSpeaking = false,
                    currentSection = null,
                    error = "TTS error (code=$errorCode)"
                )
            }
        })
        tts = instance
    }

    fun setSpeechRate(rate: Float) {
        val clamped = rate.coerceIn(0.5f, 2.5f)
        tts?.setSpeechRate(clamped)
        _state.value = _state.value.copy(speechRate = clamped)
    }

    fun setPitch(pitch: Float) {
        val clamped = pitch.coerceIn(0.5f, 2.0f)
        tts?.setPitch(clamped)
        _state.value = _state.value.copy(pitch = clamped)
    }

    fun selectVoice(voiceName: String) {
        val match = _state.value.voices.firstOrNull { it.name == voiceName } ?: return
        tts?.voice = match
        _state.value = _state.value.copy(selectedVoiceName = match.name)
    }

    fun speakSections(sections: List<Pair<String, String>>) {
        val engine = tts ?: return
        if (!_state.value.isReady) return
        val cleaned = sections
            .map { (label, raw) -> label to cleanForSpeech(raw) }
            .filter { it.second.isNotBlank() }
        if (cleaned.isEmpty()) return

        engine.stop()
        sectionByUtteranceId.clear()
        engine.setSpeechRate(_state.value.speechRate)
        engine.setPitch(_state.value.pitch)

        cleaned.forEachIndexed { idx, (label, text) ->
            val isLast = idx == cleaned.lastIndex
            val uttId = "utt_${System.currentTimeMillis()}_$idx" + if (isLast) "_last" else ""
            sectionByUtteranceId[uttId] = label
            val mode = if (idx == 0) TextToSpeech.QUEUE_FLUSH else TextToSpeech.QUEUE_ADD
            val params = Bundle()
            engine.speak(text, mode, params, uttId)
        }
    }

    fun stop() {
        tts?.stop()
        _state.value = _state.value.copy(isSpeaking = false, currentSection = null)
    }

    fun shutdown() {
        tts?.stop()
        tts?.shutdown()
        tts = null
    }

    fun openSystemTtsSettings() {
        runCatching {
            val intent = Intent("com.android.settings.TTS_SETTINGS").apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        }
    }

    companion object {
        fun cleanForSpeech(raw: String): String {
            return raw
                .replace(Regex("\\{\\{c\\d+::([^}]+)\\}\\}"), "$1")
                .replace(Regex("```[a-zA-Z0-9_-]*\\n?"), " ")
                .replace("```", " ")
                .replace(Regex("!\\[[^\\]]*\\]\\([^)]*\\)"), " ")
                .replace(Regex("\\[([^\\]]+)\\]\\([^)]*\\)"), "$1")
                .replace(Regex("[#*_`>$~]+"), " ")
                .replace(Regex("\\s+"), " ")
                .trim()
        }

        fun isVoiceInstalled(voice: Voice): Boolean {
            val features = voice.features ?: emptySet()
            return !features.contains(TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED) &&
                !features.contains("notInstalled")
        }

        fun formatVoiceLabel(voice: Voice): String {
            val localeName = voice.locale.getDisplayName(Locale.getDefault())
            val network = if (voice.isNetworkConnectionRequired) "Online" else "Offline"
            val installed = if (isVoiceInstalled(voice)) "Ready" else "Not installed"
            val code = voice.name.substringAfterLast("#").take(18)
            return "$localeName · $code ($installed · $network)"
        }
    }
}
