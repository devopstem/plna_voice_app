package com.daemon.remote.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Assignment
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.VolumeUp
import androidx.compose.material.icons.outlined.Wifi
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.daemon.protocol.DaemonProtocol
import com.daemon.remote.ui.theme.BlobBlue
import com.daemon.remote.ui.theme.BlobPink
import com.daemon.remote.ui.theme.BlobViolet
import com.daemon.remote.ui.theme.CanvasLilac
import com.daemon.remote.ui.theme.Danger
import com.daemon.remote.ui.theme.GlassSoft
import com.daemon.remote.ui.theme.GlassWhite
import com.daemon.remote.ui.theme.InkDeep
import com.daemon.remote.ui.theme.InkSoft
import com.daemon.remote.ui.theme.MicFab
import com.daemon.remote.ui.theme.Mist
import com.daemon.remote.ui.theme.Snow

data class DaemonUiState(
    val host: String = "",
    val port: String = DaemonProtocol.DEFAULT_PORT.toString(),
    val token: String = "",
    /** Пароль подтверждения опасных команд на телефоне (не токен Daemon). */
    val confirmPassword: String = "",
    val status: String = "Готов",
    val transcript: String = "",
    val log: String = "Орб = микрофон. Опасные команды — пароль в диалоге.",
    val listening: Boolean = false,
    val busy: Boolean = false,
    val settingsOpen: Boolean = false,
    val speakReplies: Boolean = true,
    val wakeEnabled: Boolean = false,
    val wakeStatus: String = "Выкл",
    /** Фраза без «подтверди», ждущая пароль. */
    val pendingConfirmPhrase: String? = null,
    val confirmError: String? = null,
)

private data class Suggestion(
    val title: String,
    val phrase: String,
    val icon: ImageVector,
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DaemonScreen(
    state: DaemonUiState,
    onHost: (String) -> Unit,
    onPort: (String) -> Unit,
    onToken: (String) -> Unit,
    onConfirmPassword: (String) -> Unit,
    onToggleSettings: () -> Unit,
    onToggleSpeak: () -> Unit,
    onToggleWake: () -> Unit,
    onOpenBatterySettings: () -> Unit,
    onMicClick: () -> Unit,
    onQuickSkill: (String) -> Unit,
    onConfirmWithPassword: (password: String) -> Unit,
    onDismissConfirm: () -> Unit,
    onPing: () -> Unit,
    onInfo: () -> Unit,
) {
    val suggestions = remember {
        listOf(
            Suggestion("ОЗУ", "сколько озу", Icons.Filled.Memory),
            Suggestion("Диск", "сколько места на диске", Icons.Filled.Storage),
            Suggestion("Аптайм", "аптайм", Icons.Filled.Timer),
            Suggestion("IP", "мой ip", Icons.Outlined.Wifi),
            Suggestion("Громкость 40%", "поставь громкость 40", Icons.Outlined.VolumeUp),
            Suggestion("Блок экрана", "заблокируй экран", Icons.Filled.Lock),
            Suggestion("Браузер", "открой браузер", Icons.AutoMirrored.Outlined.Assignment),
            Suggestion("Swap", "сколько свапа", Icons.Filled.Memory),
        )
    }

    val orbScale by animateFloatAsState(
        targetValue = if (state.listening) 1.06f else 1f,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "orbTap",
    )

    Box(Modifier.fillMaxSize()) {
        SoftBackdrop()

        Column(
            Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 22.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            TopBar(onSettings = onToggleSettings)

            Text(
                text = "plna voice",
                style = MaterialTheme.typography.displayLarge.copy(
                    fontSize = 30.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = (-0.5).sp,
                ),
                color = InkDeep,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = when {
                    state.listening -> "Слушаю…"
                    state.wakeEnabled -> "Wake · ${state.wakeStatus}"
                    else -> state.status
                },
                style = MaterialTheme.typography.labelLarge,
                color = InkSoft,
            )

            Spacer(Modifier.height(8.dp))
            Box(
                modifier = Modifier
                    .scale(orbScale)
                    .clickable(
                        enabled = !state.busy || state.listening,
                        indication = null,
                        interactionSource = remember { MutableInteractionSource() },
                        onClick = onMicClick,
                    ),
                contentAlignment = Alignment.Center,
            ) {
                DaemonOrb(
                    listening = state.listening,
                    busy = state.busy,
                    awake = state.wakeEnabled,
                )
            }

            AnimatedVisibility(
                visible = state.transcript.isNotBlank(),
                enter = fadeIn() + slideInVertically(),
                exit = fadeOut(),
            ) {
                Text(
                    text = state.transcript,
                    style = MaterialTheme.typography.titleLarge,
                    color = InkDeep,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                )
            }

            Spacer(Modifier.height(12.dp))
            Text(
                text = "Быстрые команды",
                style = MaterialTheme.typography.labelLarge,
                color = Mist,
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(8.dp))
            SuggestionGrid(
                items = suggestions,
                enabled = !state.busy && state.pendingConfirmPhrase == null,
                onClick = onQuickSkill,
            )

            if (state.log.isNotBlank()) {
                Spacer(Modifier.height(16.dp))
                GlassCard {
                    Text(
                        text = state.log,
                        style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.sp),
                        color = InkSoft,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
            Spacer(Modifier.height(28.dp))
        }
    }

    if (state.settingsOpen) {
        val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = onToggleSettings,
            sheetState = sheet,
            containerColor = CanvasLilac,
        ) {
            SettingsSheet(
                state = state,
                onHost = onHost,
                onPort = onPort,
                onToken = onToken,
                onConfirmPassword = onConfirmPassword,
                onToggleSpeak = onToggleSpeak,
                onToggleWake = onToggleWake,
                onOpenBatterySettings = onOpenBatterySettings,
                onPing = onPing,
                onInfo = onInfo,
            )
        }
    }

    if (state.pendingConfirmPhrase != null) {
        ConfirmPasswordSheet(
            phrase = state.pendingConfirmPhrase,
            error = state.confirmError,
            onConfirm = onConfirmWithPassword,
            onDismiss = onDismissConfirm,
        )
    }
}

@Composable
private fun SoftBackdrop() {
    Canvas(Modifier.fillMaxSize().background(CanvasLilac)) {
        val w = size.width
        val h = size.height
        drawCircle(
            brush = Brush.radialGradient(
                listOf(BlobBlue.copy(alpha = 0.55f), Color.Transparent),
                center = Offset(w * 0.85f, h * 0.18f),
                radius = w * 0.65f,
            ),
            radius = w * 0.65f,
            center = Offset(w * 0.85f, h * 0.18f),
        )
        drawCircle(
            brush = Brush.radialGradient(
                listOf(BlobViolet.copy(alpha = 0.5f), Color.Transparent),
                center = Offset(w * 0.2f, h * 0.75f),
                radius = w * 0.7f,
            ),
            radius = w * 0.7f,
            center = Offset(w * 0.2f, h * 0.75f),
        )
        drawCircle(
            brush = Brush.radialGradient(
                listOf(BlobPink.copy(alpha = 0.28f), Color.Transparent),
                center = Offset(w * 0.5f, h * 0.4f),
                radius = w * 0.45f,
            ),
            radius = w * 0.45f,
            center = Offset(w * 0.5f, h * 0.4f),
        )
    }
}

@Composable
private fun TopBar(onSettings: () -> Unit) {
    Box(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
    ) {
        GlassIconButton(
            onClick = onSettings,
            modifier = Modifier.align(Alignment.CenterEnd),
        ) {
            Icon(Icons.Outlined.Settings, contentDescription = "Настройки", tint = InkDeep)
        }
    }
}

@Composable
private fun GlassIconButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    Box(
        modifier = modifier
            .size(44.dp)
            .shadow(8.dp, CircleShape, clip = false)
            .clip(CircleShape)
            .background(GlassWhite)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { content() }
}

@Composable
private fun SuggestionGrid(
    items: List<Suggestion>,
    enabled: Boolean,
    onClick: (String) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        for (row in items.chunked(2)) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                row.forEach { item ->
                    SuggestionChip(
                        title = item.title,
                        icon = item.icon,
                        enabled = enabled,
                        onClick = { onClick(item.phrase) },
                        modifier = Modifier.weight(1f),
                    )
                }
                if (row.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun SuggestionChip(
    title: String,
    icon: ImageVector,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(18.dp))
            .background(GlassWhite)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, contentDescription = null, tint = InkSoft, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(8.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
            color = InkDeep,
            maxLines = 2,
        )
    }
}

@Composable
private fun GlassCard(content: @Composable () -> Unit) {
    Box(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(GlassSoft)
            .padding(14.dp),
    ) { content() }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ConfirmPasswordSheet(
    phrase: String,
    error: String?,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var password by remember { mutableStateOf("") }
    val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheet,
        containerColor = CanvasLilac,
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                "Подтверждение",
                style = MaterialTheme.typography.headlineMedium,
                color = Danger,
            )
            Text(
                "Опасная команда на ПК:\n«$phrase»\n\nВведи пароль подтверждения из настроек.",
                color = InkSoft,
                style = MaterialTheme.typography.bodyMedium,
            )
            OutlinedTextField(
                value = password,
                onValueChange = { password = it },
                label = { Text("Пароль подтверждения") },
                singleLine = true,
                visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                modifier = Modifier.fillMaxWidth(),
                colors = fieldColors(),
            )
            if (error != null) {
                Text(error, color = Danger, fontSize = 13.sp)
            }
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OutlinedButton(
                    onClick = onDismiss,
                    modifier = Modifier.weight(1f),
                ) { Text("Отмена") }
                Button(
                    onClick = { onConfirm(password) },
                    modifier = Modifier.weight(1f),
                    colors = ButtonDefaults.buttonColors(containerColor = Danger),
                ) { Text("Подтвердить", color = Snow) }
            }
        }
    }
}

@Composable
private fun fieldColors() = OutlinedTextFieldDefaults.colors(
    focusedBorderColor = MicFab,
    unfocusedBorderColor = Mist.copy(alpha = 0.4f),
    focusedLabelColor = MicFab,
    unfocusedLabelColor = Mist,
    cursorColor = MicFab,
    focusedTextColor = Snow,
    unfocusedTextColor = Snow,
)

@Composable
private fun SettingsSheet(
    state: DaemonUiState,
    onHost: (String) -> Unit,
    onPort: (String) -> Unit,
    onToken: (String) -> Unit,
    onConfirmPassword: (String) -> Unit,
    onToggleSpeak: () -> Unit,
    onToggleWake: () -> Unit,
    onOpenBatterySettings: () -> Unit,
    onPing: () -> Unit,
    onInfo: () -> Unit,
) {
    val colors = fieldColors()
    Column(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp)
            .padding(bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text("Настройки", style = MaterialTheme.typography.headlineMedium, color = InkDeep)
        Text(
            "Хост = IP ПК (hostname -I). Эмулятор: 10.0.2.2",
            style = MaterialTheme.typography.bodyMedium,
            color = Mist,
        )
        OutlinedTextField(
            value = state.host,
            onValueChange = onHost,
            label = { Text("Хост ПК") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
            colors = colors,
        )
        OutlinedTextField(
            value = state.port,
            onValueChange = onPort,
            label = { Text("Порт") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
            colors = colors,
        )
        OutlinedTextField(
            value = state.token,
            onValueChange = onToken,
            label = { Text("Токен Daemon") },
            singleLine = true,
            visualTransformation = PasswordVisualTransformation(),
            modifier = Modifier.fillMaxWidth(),
            colors = colors,
        )
        OutlinedTextField(
            value = state.confirmPassword,
            onValueChange = onConfirmPassword,
            label = { Text("Пароль подтверждения (опасные команды)") },
            singleLine = true,
            visualTransformation = PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
            modifier = Modifier.fillMaxWidth(),
            colors = colors,
        )
        Text(
            "Этот пароль только на телефоне. Для reboot/apt/kill введи его в диалоге.",
            color = Mist,
            fontSize = 12.sp,
        )

        SettingsToggle(
            title = "Озвучивать ответы",
            checked = state.speakReplies,
            onToggle = onToggleSpeak,
        )
        SettingsToggle(
            title = "Слушать «Деймон» в фоне",
            subtitle = state.wakeStatus,
            checked = state.wakeEnabled,
            onToggle = onToggleWake,
        )
        TextButton(onClick = onOpenBatterySettings) {
            Text("Батарея без ограничений", color = MicFab)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(selected = false, onClick = onPing, label = { Text("Ping") })
            FilterChip(selected = false, onClick = onInfo, label = { Text("Info") })
        }
    }
}

@Composable
private fun SettingsToggle(
    title: String,
    checked: Boolean,
    onToggle: () -> Unit,
    subtitle: String? = null,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(GlassWhite)
            .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, color = InkDeep, fontWeight = FontWeight.SemiBold)
            if (subtitle != null) {
                Text(subtitle, color = Mist, fontSize = 12.sp)
            }
        }
        Switch(checked = checked, onCheckedChange = { onToggle() })
    }
}
