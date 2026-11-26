package com.daemon.remote.net

import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.ConnectException
import java.net.InetSocketAddress
import java.net.Socket
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.nio.charset.StandardCharsets

/**
 * Один TCP-запрос → одна JSON-строка ответа (протокол Daemon v1).
 *
 * Важно: не закрывать OutputStream/Writer до чтения ответа —
 * закрытие потока закрывает весь Socket.
 */
class DaemonClient(
    private val host: String,
    private val port: Int,
    private val connectTimeoutMs: Int = 4_000,
    private val soTimeoutMs: Int = 8_000,
) {
    fun request(line: String): String {
        try {
            Socket().use { socket ->
                socket.tcpNoDelay = true
                socket.connect(InetSocketAddress(host, port), connectTimeoutMs)
                socket.soTimeout = soTimeoutMs

                val payload = (line.trimEnd('\n', '\r') + "\n")
                    .toByteArray(StandardCharsets.UTF_8)
                val out = socket.getOutputStream()
                out.write(payload)
                out.flush()

                val reader = BufferedReader(
                    InputStreamReader(socket.getInputStream(), StandardCharsets.UTF_8),
                )
                return reader.readLine()
                    ?: throw IllegalStateException("пустой ответ от Daemon")
            }
        } catch (e: ConnectException) {
            throw IllegalStateException(
                "Нет соединения с $host:$port\n" +
                    "1) На ПК запусти Daemon:\n" +
                    "   ./build/plna_voice --daemon --token=devsecret --bind=0.0.0.0 --port=9090\n" +
                    "2) Эмулятор → хост 10.0.2.2\n" +
                    "3) Реальный телефон → IP ПК (hostname -I), не 10.0.2.2",
                e,
            )
        } catch (e: SocketTimeoutException) {
            throw IllegalStateException(
                "Таймаут $host:$port — Daemon не отвечает или firewall режет порт 9090",
                e,
            )
        } catch (e: UnknownHostException) {
            throw IllegalStateException(
                "Неверный хост «$host». Используй точки: 10.0.2.2 или 192.168.x.x",
                e,
            )
        }
    }

    companion object {
        /** Русская клавиатура часто ставит запятые: 10,0,2,2 → 10.0.2.2 */
        fun normalizeHost(raw: String): String =
            raw.trim()
                .replace(',', '.')
                .replace(" ", "")
                .removePrefix("http://")
                .removePrefix("https://")
                .substringBefore('/')
    }
}
