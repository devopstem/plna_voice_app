package com.daemon.protocol

/**
 * Контракт Daemon control-plane для Android.
 * Этот файл живёт в git-submodule `protocol/` — без C++ исходников ядра.
 *
 * Обновление на телефоне:
 *   git submodule update --remote
 * затем сравнить PROTOCOL_VERSION / DAEMON_API_VERSION с ответом op=info.
 *
 * API 0.2.0: JSON user-skills, Android wake-сервис, glass UI (см. CHANGELOG).
 */
object DaemonProtocol {
    const val PROTOCOL_VERSION: Int = 1
    const val DAEMON_API_VERSION: String = "0.2.0"
    const val DEFAULT_PORT: Int = 9090

    object Op {
        const val PING = "ping"
        const val SKILL = "skill"
        const val INFO = "info"
    }

    object SkillId {
        const val OPEN_BROWSER = "os.open_browser"
        const val STATUS_RAM = "os.status_ram"
        const val STATUS_DISK = "os.status_disk"
        const val STATUS_UPTIME = "os.status_uptime"
    }

    fun pingRequest(token: String): String =
        """{"v":$PROTOCOL_VERSION,"token":${jsonStr(token)},"op":"${Op.PING}"}"""

    fun infoRequest(token: String): String =
        """{"v":$PROTOCOL_VERSION,"token":${jsonStr(token)},"op":"${Op.INFO}"}"""

    fun skillRequest(token: String, text: String): String =
        """{"v":$PROTOCOL_VERSION,"token":${jsonStr(token)},"op":"${Op.SKILL}","text":${jsonStr(text)}}"""

    /** true, если телефонный контракт новее/старше ответа daemon. */
    fun isProtocolMismatch(serverProtocolVersion: Int): Boolean =
        serverProtocolVersion != PROTOCOL_VERSION

    private fun jsonStr(s: String): String =
        buildString {
            append('"')
            for (c in s) {
                when (c) {
                    '\\' -> append("\\\\")
                    '"' -> append("\\\"")
                    '\n' -> append("\\n")
                    '\r' -> append("\\r")
                    '\t' -> append("\\t")
                    else -> append(c)
                }
            }
            append('"')
        }
}
