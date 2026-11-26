package com.daemon.remote.voice

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.Voice
import java.util.Locale

/**
 * STT + TTS на телефоне.
 * Голос: предпочитаем мужской RU neural (Google), не «робот-женщина».
 */
class VoiceBridge(
    context: Context,
    private val onPartial: (String) -> Unit,
    private val onFinal: (String) -> Unit,
    private val onError: (String) -> Unit,
    private val onListeningChanged: (Boolean) -> Unit,
) {
    private val appContext = context.applicationContext
    private var recognizer: SpeechRecognizer? = null
    private var tts: TextToSpeech? = null
    private var ttsReady = false

    init {
        tts = TextToSpeech(appContext) { status ->
            ttsReady = status == TextToSpeech.SUCCESS
            if (ttsReady) {
                configureNaturalMaleVoice()
            }
        }
    }

    fun isRecognitionAvailable(): Boolean =
        SpeechRecognizer.isRecognitionAvailable(appContext)

    fun startListening() {
        if (!isRecognitionAvailable()) {
            onError("Распознавание речи недоступно на устройстве")
            return
        }
        stopListening()
        val sr = SpeechRecognizer.createSpeechRecognizer(appContext)
        recognizer = sr
        sr.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) {
                onListeningChanged(true)
            }

            override fun onBeginningOfSpeech() = Unit
            override fun onRmsChanged(rmsdB: Float) = Unit
            override fun onBufferReceived(buffer: ByteArray?) = Unit
            override fun onEndOfSpeech() {
                onListeningChanged(false)
            }

            override fun onError(error: Int) {
                onListeningChanged(false)
                onError(errorLabel(error))
            }

            override fun onResults(results: Bundle?) {
                onListeningChanged(false)
                val text = results
                    ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    ?.firstOrNull()
                    .orEmpty()
                if (text.isNotBlank()) onFinal(text) else onError("Пустой результат")
            }

            override fun onPartialResults(partialResults: Bundle?) {
                val text = partialResults
                    ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    ?.firstOrNull()
                    .orEmpty()
                if (text.isNotBlank()) onPartial(text)
            }

            override fun onEvent(eventType: Int, params: Bundle?) = Unit
        })

        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(
                RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                RecognizerIntent.LANGUAGE_MODEL_FREE_FORM,
            )
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "ru-RU")
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
        }
        sr.startListening(intent)
    }

    fun stopListening() {
        recognizer?.runCatching {
            stopListening()
            cancel()
            destroy()
        }
        recognizer = null
        onListeningChanged(false)
    }

    fun speak(text: String) {
        if (!ttsReady || text.isBlank()) return
        // Чуть «человечнее»: паузы после пунктуации через SSML-подобные замены не везде
        // поддержаны — оставляем естественный темп + выбранный male neural voice.
        tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "daemon-reply")
    }

    fun release() {
        stopListening()
        tts?.stop()
        tts?.shutdown()
        tts = null
        ttsReady = false
    }

    private fun configureNaturalMaleVoice() {
        val engine = tts ?: return
        engine.language = Locale("ru", "RU")
        engine.setSpeechRate(0.96f)
        engine.setPitch(0.88f) // ниже = мужской тембр даже на нейтральном голосе

        val voices = runCatching { engine.voices }.getOrNull().orEmpty()
        val ru = voices.filter { v ->
            val tag = v.locale.toLanguageTag().lowercase()
            val lang = v.locale.language.lowercase()
            lang == "ru" || tag.startsWith("ru")
        }

        val picked = pickBestMaleVoice(ru) ?: pickBestMaleVoice(voices.toList())
        if (picked != null) {
            engine.voice = picked
        }
    }

    /**
     * Приоритет: neural/wavenet/studio + male + ru → high quality male → любой ru male → любой ru.
     */
    private fun pickBestMaleVoice(candidates: List<Voice>): Voice? {
        if (candidates.isEmpty()) return null

        fun score(v: Voice): Int {
            val name = (v.name + " " + v.locale.toLanguageTag()).lowercase()
            var s = 0
            if (v.locale.language.equals("ru", ignoreCase = true)) s += 50
            if ("male" in name || "man" in name || name.contains("#male")) s += 40
            if ("female" in name || "woman" in name) s -= 60
            if ("neural" in name || "wavenet" in name || "studio" in name ||
                "natural" in name || "journey" in name
            ) {
                s += 30
            }
            if ("local" in name && "network" !in name) s += 5
            s += when (v.quality) {
                Voice.QUALITY_VERY_HIGH -> 20
                Voice.QUALITY_HIGH -> 12
                Voice.QUALITY_NORMAL -> 4
                else -> 0
            }
            // Google ru-ru-x-dfc / denser male-ish ids иногда без слова male
            if (Regex("ru-ru-x-[a-z]{3}").containsMatchIn(name)) s += 8
            return s
        }

        return candidates.maxByOrNull(::score)
    }

    private fun errorLabel(code: Int): String = when (code) {
        SpeechRecognizer.ERROR_AUDIO -> "Ошибка аудио"
        SpeechRecognizer.ERROR_CLIENT -> "Ошибка клиента STT"
        SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "Нет разрешения на микрофон"
        SpeechRecognizer.ERROR_NETWORK -> "Сеть STT"
        SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> "Таймаут сети STT"
        SpeechRecognizer.ERROR_NO_MATCH -> "Не распознано, повтори"
        SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> "Распознаватель занят"
        SpeechRecognizer.ERROR_SERVER -> "Ошибка сервера STT"
        SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "Тишина — скажи команду"
        else -> "STT ошибка ($code)"
    }
}
