package com.example.merchantapp

import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import org.json.JSONObject
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.TimeUnit

class WebSocketManager(
    private val baseUrl: String,
    private val onEvent: (JSONObject) -> Unit,
    private val onConnectionChanged: (Boolean) -> Unit
) {
    private val client = OkHttpClient.Builder()
        .readTimeout(0, TimeUnit.MILLISECONDS)
        .build()
    @Volatile private var socket: WebSocket? = null
    @Volatile private var stopped = false
    private val retryPending = AtomicBoolean(false)
    private val retryExecutor = Executors.newSingleThreadScheduledExecutor()

    fun connect() {
        if (stopped || socket != null) return
        val url = baseUrl.trimEnd('/')
            .replaceFirst("https://", "wss://")
            .replaceFirst("http://", "ws://") + "/events"
        socket = client.newWebSocket(Request.Builder().url(url).build(), object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                retryPending.set(false)
                android.util.Log.d(TAG, "WebSocket connected to $url")
                onConnectionChanged(true)
            }

            override fun onMessage(webSocket: WebSocket, text: String) {
                runCatching { JSONObject(text) }
                    .onSuccess(onEvent)
                    .onFailure { android.util.Log.w(TAG, "Ignoring malformed event", it) }
            }

            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                socket = null
                android.util.Log.d(TAG, "WebSocket closed (code=$code, reason=$reason)")
                onConnectionChanged(false)
                scheduleReconnect()
            }

            override fun onFailure(webSocket: WebSocket, error: Throwable, response: Response?) {
                socket = null
                android.util.Log.w(TAG, "WebSocket connection failed", error)
                onConnectionChanged(false)
                scheduleReconnect()
            }
        })
    }

    fun disconnect() {
        stopped = true
        socket?.close(1000, "App stopped")
        socket = null
        retryExecutor.shutdownNow()
        client.dispatcher.executorService.shutdown()
    }

    private fun scheduleReconnect() {
        if (!stopped && retryPending.compareAndSet(false, true)) {
            retryExecutor.schedule({
                retryPending.set(false)
                connect()
            }, 3, TimeUnit.SECONDS)
        }
    }

    private companion object {
        const val TAG = "DemoWs"
    }
}
