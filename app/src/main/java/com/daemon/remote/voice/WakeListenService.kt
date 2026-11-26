package com.daemon.remote.voice

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import androidx.core.app.NotificationCompat
import com.daemon.remote.MainActivity
import com.daemon.remote.R

/**
 * Foreground-сервис: слушает wake-слово даже при погашенном экране.
 * OEM могут ограничивать микрофон в Doze — в настройках включи
 * «без ограничений батареи» для Daemon Remote.
 */
class WakeListenService : Service() {

    private val mainHandler = Handler(Looper.getMainLooper())
    private var recognizer: SpeechRecognizer? = null
    private var wakeLock: PowerManager.WakeLock? = null
    private var running = false
    private var awaitingCommand = false
    private var restartPosted = false

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                stopSelfSafe()
                return START_NOT_STICKY
            }
            else -> startWakeLoop()
        }
        return START_STICKY
    }

    override fun onDestroy() {
        running = false
        mainHandler.removeCallbacksAndMessages(null)
        destroyRecognizer()
        releaseWakeLock()
        WakeEvents.setRunning(false)
        WakeEvents.setListening(false)
        WakeEvents.setStatus("Выкл")
        super.onDestroy()
    }

    private fun startWakeLoop() {
        if (running) return
        if (!SpeechRecognizer.isRecognitionAvailable(this)) {
            WakeEvents.setStatus("STT недоступен")
            stopSelf()
            return
        }
        running = true
        acquireWakeLock()
        startAsForeground()
        WakeEvents.setRunning(true)
        WakeEvents.setStatus("Слушаю «Деймон»")
        mainHandler.post { beginListening() }
    }

    private fun startAsForeground() {
        ensureChannel()
        val open = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val stop = PendingIntent.getService(
            this,
            1,
            Intent(this, WakeListenService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val notification: Notification = NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("plna voice слушает")
            .setContentText("Скажи «Деймон», затем команду")
            .setSmallIcon(R.drawable.ic_wake_mic)
            .setContentIntent(open)
            .addAction(0, "Стоп", stop)
            .setOngoing(true)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()

        if (Build.VERSION.SDK_INT >= 34) {
            startForeground(
                NOTIF_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE,
            )
        } else {
            startForeground(NOTIF_ID, notification)
        }
    }

    private fun beginListening() {
        if (!running) return
        destroyRecognizer()
        val sr = SpeechRecognizer.createSpeechRecognizer(applicationContext)
        recognizer = sr
        sr.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) {
                WakeEvents.setListening(true)
                WakeEvents.setStatus(
                    if (awaitingCommand) "Говори команду…" else "Слушаю «Деймон»",
                )
            }

            override fun onBeginningOfSpeech() = Unit
            override fun onRmsChanged(rmsdB: Float) = Unit
            override fun onBufferReceived(buffer: ByteArray?) = Unit

            override fun onEndOfSpeech() {
                WakeEvents.setListening(false)
            }

            override fun onError(error: Int) {
                WakeEvents.setListening(false)
                // Тишина / нет совпадения — норма для wake-цикла.
                scheduleRestart(delayMs = if (error == SpeechRecognizer.ERROR_RECOGNIZER_BUSY) 800L else 250L)
            }

            override fun onResults(results: Bundle?) {
                WakeEvents.setListening(false)
                val text = results
                    ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    ?.firstOrNull()
                    .orEmpty()
                handleUtterance(text)
                scheduleRestart(delayMs = 200L)
            }

            override fun onPartialResults(partialResults: Bundle?) {
                val text = partialResults
                    ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    ?.firstOrNull()
                    .orEmpty()
                if (text.isBlank()) return
                // Быстрый wake по partial, чтобы не ждать тишину.
                if (!awaitingCommand) {
                    val m = WakePhrases.match(text)
                    if (m.woke && m.command.isNotBlank()) {
                        awaitingCommand = false
                        WakeEvents.emitWoke()
                        WakeEvents.emitCommand(m.command)
                    }
                }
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
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)
            putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, packageName)
            // Короче ждать речь — цикл wake быстрее.
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 1200)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 900)
        }
        runCatching { sr.startListening(intent) }
            .onFailure {
                WakeEvents.setStatus("Ошибка STT")
                scheduleRestart(600L)
            }
    }

    private fun handleUtterance(raw: String) {
        if (raw.isBlank()) return
        if (awaitingCommand) {
            awaitingCommand = false
            WakeEvents.emitCommand(raw.trim())
            WakeEvents.setStatus("Слушаю «Деймон»")
            return
        }
        val m = WakePhrases.match(raw)
        if (!m.woke) return
        WakeEvents.emitWoke()
        if (m.command.isNotBlank()) {
            WakeEvents.emitCommand(m.command)
            WakeEvents.setStatus("Слушаю «Деймон»")
        } else {
            awaitingCommand = true
            WakeEvents.setStatus("Я здесь — говори команду")
        }
    }

    private fun scheduleRestart(delayMs: Long) {
        if (!running || restartPosted) return
        restartPosted = true
        mainHandler.postDelayed({
            restartPosted = false
            if (running) beginListening()
        }, delayMs)
    }

    private fun destroyRecognizer() {
        recognizer?.runCatching {
            stopListening()
            cancel()
            destroy()
        }
        recognizer = null
    }

    private fun acquireWakeLock() {
        if (wakeLock?.isHeld == true) return
        val pm = getSystemService(POWER_SERVICE) as PowerManager
        wakeLock = pm.newWakeLock(
            PowerManager.PARTIAL_WAKE_LOCK,
            "daemon:wake_listen",
        ).also {
            it.setReferenceCounted(false)
            it.acquire(6 * 60 * 60 * 1000L) // 6ч, потом перезапуск сервиса
        }
    }

    private fun releaseWakeLock() {
        wakeLock?.runCatching { if (isHeld) release() }
        wakeLock = null
    }

    private fun stopSelfSafe() {
        running = false
        mainHandler.removeCallbacksAndMessages(null)
        destroyRecognizer()
        releaseWakeLock()
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun ensureChannel() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val mgr = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
        val ch = NotificationChannel(
            CHANNEL_ID,
            "Daemon wake",
            NotificationManager.IMPORTANCE_LOW,
        ).apply {
            description = "Фоновое прослушивание wake-слова plna voice"
            setShowBadge(false)
        }
        mgr.createNotificationChannel(ch)
    }

    companion object {
        const val ACTION_STOP = "com.daemon.remote.WAKE_STOP"
        private const val CHANNEL_ID = "daemon_wake"
        private const val NOTIF_ID = 42

        fun start(context: Context) {
            val i = Intent(context, WakeListenService::class.java)
            ContextCompatStart.start(context, i)
        }

        fun stop(context: Context) {
            val i = Intent(context, WakeListenService::class.java).setAction(ACTION_STOP)
            ContextCompatStart.start(context, i)
        }
    }
}

/** startForegroundService / startService без тянуть весь androidx.core в companion. */
private object ContextCompatStart {
    fun start(context: Context, intent: Intent) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            context.startForegroundService(intent)
        } else {
            context.startService(intent)
        }
    }
}
