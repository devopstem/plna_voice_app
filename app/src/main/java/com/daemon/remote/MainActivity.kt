package com.daemon.remote

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import com.daemon.protocol.DaemonProtocol
import com.daemon.remote.net.DaemonClient
import com.daemon.remote.ui.DaemonScreen
import com.daemon.remote.ui.DaemonUiState
import com.daemon.remote.ui.theme.DaemonTheme
import com.daemon.remote.voice.VoiceBridge
import com.daemon.remote.voice.WakeEvents
import com.daemon.remote.voice.WakeListenService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject

class MainActivity : ComponentActivity() {

    private var ui by mutableStateOf(DaemonUiState())
    private var voice: VoiceBridge? = null
    private var pendingListen = false
    private var pendingWake = false

    private val micPermission = registerForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) {
            when {
                pendingWake -> enableWakeInternal()
                pendingListen -> startVoice()
            }
        } else {
            Toast.makeText(this, "Нужен доступ к микрофону", Toast.LENGTH_SHORT).show()
            ui = ui.copy(status = "Нет микрофона", wakeEnabled = false)
        }
        pendingListen = false
        pendingWake = false
    }

    private val notifPermission = registerForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { /* optional */ }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        loadPrefs()
        askNotificationPermission()

        voice = VoiceBridge(
            context = this,
            onPartial = { text -> ui = ui.copy(transcript = text) },
            onFinal = { text ->
                ui = ui.copy(transcript = text, status = "Отправляю…", listening = false)
                sendSkill(text, speak = ui.speakReplies)
            },
            onError = { err ->
                ui = ui.copy(status = err, listening = false)
            },
            onListeningChanged = { listening ->
                ui = ui.copy(
                    listening = listening,
                    status = if (listening) "Слушаю" else ui.status,
                )
            },
        )

        lifecycleScope.launch {
            WakeEvents.commands.collectLatest { cmd ->
                ui = ui.copy(transcript = cmd, status = "Wake → ПК")
                sendSkill(cmd, speak = ui.speakReplies)
            }
        }
        lifecycleScope.launch {
            WakeEvents.woke.collectLatest {
                ui = ui.copy(status = "Я здесь")
                if (ui.speakReplies) voice?.speak("Слушаю")
            }
        }
        lifecycleScope.launch {
            WakeEvents.status.collectLatest { s -> ui = ui.copy(wakeStatus = s) }
        }
        lifecycleScope.launch {
            WakeEvents.running.collectLatest { on -> ui = ui.copy(wakeEnabled = on) }
        }
        lifecycleScope.launch {
            WakeEvents.listening.collectLatest { listening ->
                if (ui.wakeEnabled) ui = ui.copy(listening = listening)
            }
        }

        if (ui.wakeEnabled) ensureMicThenWake()

        setContent {
            DaemonTheme {
                DaemonScreen(
                    state = ui,
                    onHost = { ui = ui.copy(host = it) },
                    onPort = { ui = ui.copy(port = it) },
                    onToken = { ui = ui.copy(token = it) },
                    onConfirmPassword = { ui = ui.copy(confirmPassword = it) },
                    onToggleSettings = {
                        val opening = !ui.settingsOpen
                        ui = ui.copy(settingsOpen = opening)
                        if (!opening) savePrefs()
                    },
                    onToggleSpeak = {
                        ui = ui.copy(speakReplies = !ui.speakReplies)
                        savePrefs()
                    },
                    onToggleWake = { toggleWake() },
                    onOpenBatterySettings = { openBatterySettings() },
                    onMicClick = { toggleMic() },
                    onQuickSkill = { sendSkill(it, speak = ui.speakReplies) },
                    onConfirmWithPassword = { password -> confirmDangerous(password) },
                    onDismissConfirm = {
                        ui = ui.copy(pendingConfirmPhrase = null, confirmError = null)
                    },
                    onPing = { sendRaw(DaemonProtocol.pingRequest(ui.token), speak = false) },
                    onInfo = { sendRaw(DaemonProtocol.infoRequest(ui.token), speak = false) },
                )
            }
        }
    }

    override fun onDestroy() {
        voice?.release()
        super.onDestroy()
    }

    private fun toggleMic() {
        if (ui.listening && !ui.wakeEnabled) {
            voice?.stopListening()
            return
        }
        ensureMicAndListen()
    }

    private fun toggleWake() {
        if (ui.wakeEnabled) {
            WakeListenService.stop(this)
            ui = ui.copy(wakeEnabled = false, wakeStatus = "Выкл")
            savePrefs()
        } else {
            ensureMicThenWake()
        }
    }

    private fun ensureMicThenWake() {
        val granted = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.RECORD_AUDIO,
        ) == PackageManager.PERMISSION_GRANTED
        if (granted) enableWakeInternal()
        else {
            pendingWake = true
            micPermission.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    private fun enableWakeInternal() {
        WakeListenService.start(this)
        ui = ui.copy(wakeEnabled = true, wakeStatus = "Запуск…", status = "Wake вкл")
        savePrefs()
        maybePromptBattery()
    }

    private fun ensureMicAndListen() {
        val granted = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.RECORD_AUDIO,
        ) == PackageManager.PERMISSION_GRANTED
        if (granted) startVoice()
        else {
            pendingListen = true
            micPermission.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    private fun startVoice() {
        ui = ui.copy(status = "Слушаю", transcript = "")
        voice?.startListening()
    }

    private fun confirmDangerous(password: String) {
        val phrase = ui.pendingConfirmPhrase ?: return
        val expected = ui.confirmPassword
        if (expected.isBlank()) {
            ui = ui.copy(
                confirmError = "Сначала задай пароль подтверждения в настройках",
                settingsOpen = true,
            )
            return
        }
        if (password != expected) {
            ui = ui.copy(confirmError = "Неверный пароль")
            return
        }
        ui = ui.copy(pendingConfirmPhrase = null, confirmError = null)
        sendSkill("подтверди $phrase", speak = ui.speakReplies)
    }

    private fun sendSkill(text: String, speak: Boolean) {
        sendRaw(DaemonProtocol.skillRequest(ui.token, text), speak = speak, originalPhrase = text)
    }

    private fun sendRaw(
        payload: String,
        speak: Boolean,
        originalPhrase: String? = null,
    ) {
        val host = DaemonClient.normalizeHost(ui.host)
        val port = ui.port.trim().replace(',', '.').toIntOrNull()
        if (host.isEmpty() || port == null || ui.token.isBlank()) {
            Toast.makeText(this, "Заполни хост / порт / токен в настройках", Toast.LENGTH_SHORT)
                .show()
            ui = ui.copy(settingsOpen = true, host = host)
            return
        }
        if (host != ui.host) ui = ui.copy(host = host)
        savePrefs()
        ui = ui.copy(busy = true, status = "Связь…", log = "→ $host:$port")

        lifecycleScope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching { DaemonClient(host, port).request(payload) }
            }
            result.onSuccess { body ->
                val message = extractMessage(body) ?: body
                val pending = extractConfirmPhrase(message, originalPhrase)
                if (pending != null) {
                    ui = ui.copy(
                        busy = false,
                        status = "Нужно подтверждение",
                        log = message,
                        pendingConfirmPhrase = pending,
                        confirmError = null,
                    )
                    if (speak) voice?.speak("Нужно подтверждение паролем")
                    return@onSuccess
                }
                ui = ui.copy(busy = false, status = "Готов", log = message)
                if (speak && message.isNotBlank()) {
                    voice?.speak(message)
                    ui = ui.copy(status = "Говорю ответ")
                }
                extractProtocolVersion(body)?.let { v ->
                    if (DaemonProtocol.isProtocolMismatch(v)) {
                        Toast.makeText(
                            this@MainActivity,
                            "Протокол: телефон=${DaemonProtocol.PROTOCOL_VERSION}, ПК=$v",
                            Toast.LENGTH_LONG,
                        ).show()
                    }
                }
            }.onFailure { err ->
                ui = ui.copy(
                    busy = false,
                    status = "Ошибка связи",
                    settingsOpen = true,
                    log = err.message ?: err.javaClass.simpleName,
                )
            }
        }
    }

    /**
     * Daemon: «Это опасная команда. Скажи: подтверди …»
     * → открываем UI с паролем вместо голоса.
     */
    private fun extractConfirmPhrase(message: String, original: String?): String? {
        val marker = "подтверди "
        val idx = message.indexOf(marker, ignoreCase = true)
        if (message.contains("опасная команда", ignoreCase = true) && idx >= 0) {
            return message.substring(idx + marker.length).trim().ifBlank { null }
        }
        if (idx >= 0 && message.contains("Скажи:", ignoreCase = true)) {
            return message.substring(idx + marker.length).trim().ifBlank { null }
        }
        // fallback: исходная фраза без «подтверди»
        if (message.contains("опасная команда", ignoreCase = true) && !original.isNullOrBlank()) {
            return original.removePrefix("подтверди ").trim()
        }
        return null
    }

    private fun extractMessage(json: String): String? = runCatching {
        JSONObject(json).optString("message").takeIf { it.isNotBlank() }
    }.getOrNull()

    private fun extractProtocolVersion(json: String): Int? = runCatching {
        val o = JSONObject(json)
        if (o.has("protocol_version")) o.getInt("protocol_version") else null
    }.getOrNull()

    private fun prefs() = getSharedPreferences("daemon_remote", Context.MODE_PRIVATE)

    private fun loadPrefs() {
        val sp = prefs()
        ui = ui.copy(
            host = sp.getString("host", "") ?: "",
            port = sp.getInt("port", DaemonProtocol.DEFAULT_PORT).toString(),
            token = sp.getString("token", "") ?: "",
            confirmPassword = sp.getString("confirm_password", "") ?: "",
            speakReplies = sp.getBoolean("speak", true),
            wakeEnabled = sp.getBoolean("wake", false),
        )
    }

    private fun savePrefs() {
        prefs().edit()
            .putString("host", DaemonClient.normalizeHost(ui.host))
            .putInt(
                "port",
                ui.port.trim().replace(',', '.').toIntOrNull()
                    ?: DaemonProtocol.DEFAULT_PORT,
            )
            .putString("token", ui.token.trim())
            .putString("confirm_password", ui.confirmPassword)
            .putBoolean("speak", ui.speakReplies)
            .putBoolean("wake", ui.wakeEnabled)
            .apply()
    }

    private fun askNotificationPermission() {
        if (Build.VERSION.SDK_INT >= 33) {
            val ok = ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED
            if (!ok) notifPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    private fun maybePromptBattery() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M) return
        val pm = getSystemService(POWER_SERVICE) as PowerManager
        if (pm.isIgnoringBatteryOptimizations(packageName)) return
        Toast.makeText(
            this,
            "Для работы во сне: Настройки → Батарея без ограничений",
            Toast.LENGTH_LONG,
        ).show()
    }

    private fun openBatterySettings() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            val intent = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
                data = Uri.parse("package:$packageName")
            }
            runCatching { startActivity(intent) }.onFailure {
                startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
            }
        }
    }
}
