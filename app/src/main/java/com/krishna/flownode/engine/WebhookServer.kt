package com.krishna.flownode.engine

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.Inet4Address
import java.net.NetworkInterface
import java.net.ServerSocket

class WebhookServer(
    private val scope: CoroutineScope,
    private val onRequest: suspend (method: String, path: String, body: String) -> Pair<String, String>
) {
    private var serverSocket: ServerSocket? = null
    private var job: Job? = null

    val isRunning: Boolean
        get() = job?.isActive == true

    fun start(port: Int) {
        stop()
        job = scope.launch(Dispatchers.IO) {
            try {
                val socket = ServerSocket(port)
                serverSocket = socket
                while (isActive && !socket.isClosed) {
                    val client = socket.accept()
                    launch(Dispatchers.IO) {
                        client.use { s ->
                            val reader = BufferedReader(InputStreamReader(s.getInputStream()))
                            val requestLine = reader.readLine() ?: return@use
                            val parts = requestLine.split(" ")
                            val method = parts.getOrNull(0) ?: "GET"
                            val path = parts.getOrNull(1)?.trimStart('/') ?: ""

                            var contentLength = 0
                            while (true) {
                                val header = reader.readLine() ?: break
                                if (header.isEmpty()) break
                                if (header.lowercase().startsWith("content-length:")) {
                                    contentLength = header.substringAfter(":").trim().toIntOrNull() ?: 0
                                }
                            }

                            val bodyChars = CharArray(contentLength.coerceIn(0, 65_536))
                            if (contentLength > 0) reader.read(bodyChars, 0, bodyChars.size)
                            val (contentType, respBody) = onRequest(method, path, String(bodyChars))

                            val out = OutputStreamWriter(s.getOutputStream(), Charsets.UTF_8)
                            out.write("HTTP/1.1 200 OK\r\n")
                            out.write("Content-Type: $contentType; charset=utf-8\r\n")
                            out.write("Content-Length: ${respBody.toByteArray().size}\r\n")
                            out.write("Connection: close\r\n\r\n")
                            out.write(respBody)
                            out.flush()
                        }
                    }
                }
            } catch (_: Exception) {}
        }
    }

    fun stop() {
        runCatching { serverSocket?.close() }
        serverSocket = null
        job?.cancel()
        job = null
    }

    companion object {
        fun localLanIp(): String {
            return runCatching {
                val ifaces = NetworkInterface.getNetworkInterfaces()
                while (ifaces.hasMoreElements()) {
                    val addrs = ifaces.nextElement().inetAddresses
                    while (addrs.hasMoreElements()) {
                        val a = addrs.nextElement()
                        if (!a.isLoopbackAddress && a is Inet4Address) {
                            return a.hostAddress ?: "127.0.0.1"
                        }
                    }
                }
                "127.0.0.1"
            }.getOrDefault("127.0.0.1")
        }
    }
}
