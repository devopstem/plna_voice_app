package com.daemon.remote.voice

import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow

object WakeEvents {
    private val _commands = MutableSharedFlow<String>(extraBufferCapacity = 16)
    val commands: SharedFlow<String> = _commands.asSharedFlow()

    private val _woke = MutableSharedFlow<Unit>(extraBufferCapacity = 8)
    val woke: SharedFlow<Unit> = _woke.asSharedFlow()

    private val _running = MutableStateFlow(false)
    val running: StateFlow<Boolean> = _running.asStateFlow()

    private val _listening = MutableStateFlow(false)
    val listening: StateFlow<Boolean> = _listening.asStateFlow()

    private val _status = MutableStateFlow("Выкл")
    val status: StateFlow<String> = _status.asStateFlow()

    fun emitCommand(text: String) {
        _commands.tryEmit(text)
    }

    fun emitWoke() {
        _woke.tryEmit(Unit)
    }

    fun setRunning(value: Boolean) {
        _running.value = value
    }

    fun setListening(value: Boolean) {
        _listening.value = value
    }

    fun setStatus(value: String) {
        _status.value = value
    }
}
