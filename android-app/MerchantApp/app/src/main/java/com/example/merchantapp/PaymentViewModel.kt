package com.example.merchantapp

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.UUID
import java.util.concurrent.TimeUnit
import java.util.concurrent.ConcurrentHashMap

data class PaymentEvent(
    val transactionId: String,
    val merchantId: String,
    val amountPaise: Long,
    val currency: String,
    val status: String,
    val timestamp: String
) {
    val isDemo: Boolean
        get() = status == "DEMO_ONLY" && currency == "INR"

    companion object {
        fun parse(json: JSONObject): PaymentEvent? {
            if (json.optString("event") != "DEMO_PAYMENT_SUCCESS") return null
            val id = json.optString("transactionId")
            val merchant = json.optString("merchantId")
            val amountValue = json.opt("amount") as? Number ?: return null
            val amount = amountValue.toLong()
            val currency = json.optString("currency")
            val status = json.optString("status")
            val timestamp = json.optString("timestamp")
            if (!id.matches(Regex("^[A-Za-z0-9_-]{8,100}$")) ||
                merchant != BuildConfig.MERCHANT_ID ||
                amount <= 0 ||
                amount > 100_000_000L ||
                amountValue.toDouble() != amount.toDouble() ||
                currency != "INR" ||
                status != "DEMO_ONLY" ||
                runCatching { Instant.parse(timestamp) }.isFailure
            ) return null
            return PaymentEvent(id, merchant, amount, currency, status, timestamp)
        }
    }
}

data class MerchantUiState(
    val merchantId: String = BuildConfig.MERCHANT_ID,
    val screen: Screen = Screen.DASHBOARD,
    val payee: UpiPayment? = null,
    val amountText: String = "",
    val history: List<PaymentEvent> = emptyList(),
    val lastPayment: PaymentEvent? = null,
    val connected: Boolean = false,
    val loading: Boolean = false,
    val error: String? = null
) {
    private val today: LocalDate get() = LocalDate.now()
    private fun isToday(event: PaymentEvent): Boolean = runCatching {
        Instant.parse(event.timestamp).atZone(ZoneId.systemDefault()).toLocalDate() == today
    }.getOrDefault(false)
    val totalPaise: Long get() = history.filter(::isToday).sumOf { it.amountPaise }
    val transactionCount: Int get() = history.size
}

enum class Screen { DASHBOARD, SCANNER, PAYMENT, RESULT }

class PaymentViewModel(application: Application) : AndroidViewModel(application) {
    private val baseUrl = BuildConfig.BACKEND_BASE_URL.trimEnd('/')
    private val merchantId = BuildConfig.MERCHANT_ID
    private val httpClient = OkHttpClient.Builder().callTimeout(15, TimeUnit.SECONDS).build()
    private val mutableState = MutableStateFlow(MerchantUiState())
    val state: StateFlow<MerchantUiState> = mutableState.asStateFlow()
    private val paymentNotices = Channel<PaymentEvent>(Channel.BUFFERED)
    val notices = paymentNotices.receiveAsFlow()
    private val handledTransactions = ConcurrentHashMap.newKeySet<String>()
    private val webSocket = WebSocketManager(
        baseUrl,
        onEvent = ::handleWebSocketEvent,
        onConnectionChanged = { connected ->
            mutableState.value = mutableState.value.copy(connected = connected)
            if (connected) loadHistory()
        }
    )

    init {
        webSocket.connect()
        loadHistory()
    }

    fun openScanner() {
        mutableState.value = mutableState.value.copy(screen = Screen.SCANNER, error = null)
    }

    fun qrScanned(payload: String): Boolean {
        val parsed = UpiQrParser.parse(payload)
        parsed.onSuccess { payment ->
            android.util.Log.d(TAG, "Parsed UPI QR: payee set, amount=${if (payment.amount != null) "fixed" else "open"}")
            mutableState.value = mutableState.value.copy(
                screen = Screen.PAYMENT,
                payee = payment,
                amountText = payment.amount?.toPlainString().orEmpty(),
                error = null
            )
        }.onFailure { error ->
            android.util.Log.w(TAG, "Rejected UPI QR: ${error.message}")
            mutableState.value = mutableState.value.copy(error = error.message ?: "Invalid UPI QR")
        }
        return parsed.isSuccess
    }

    fun setAmount(value: String) {
        if (value.matches(Regex("^\\d{0,7}(\\.\\d{0,2})?$"))) {
            mutableState.value = mutableState.value.copy(amountText = value, error = null)
        }
    }

    fun cancelPayment() {
        mutableState.value = mutableState.value.copy(screen = Screen.DASHBOARD, payee = null, error = null)
    }

    fun simulatePayment() {
        val current = mutableState.value
        val payee = current.payee ?: return
        if (payee.currency != "INR") {
            mutableState.value = current.copy(error = "Only INR QR codes are supported by this demo.")
            return
        }
        val paise = runCatching {
            BigDecimal(current.amountText).movePointRight(2).setScale(0, RoundingMode.UNNECESSARY).longValueExact()
        }.getOrNull()
        if (paise == null || paise <= 0) {
            mutableState.value = current.copy(error = "Enter a valid amount greater than ₹0.")
            return
        }
        if (paise > 100_000_000L) {
            mutableState.value = current.copy(error = "Demo amount cannot exceed ₹1,000,000.00.")
            return
        }
        mutableState.value = current.copy(loading = true, error = null)
        viewModelScope.launch(Dispatchers.IO) {
            val transactionId = "DEMO-${UUID.randomUUID()}"
            val body = JSONObject()
                .put("merchantId", merchantId)
                .put("payeeUpiId", payee.upiId)
                .put("amount", paise)
                .put("mode", "DEMO")
                .put("transactionId", transactionId)
            val request = Request.Builder()
                .url("$baseUrl/api/demo/payment")
                .post(body.toString().toRequestBody("application/json".toMediaType()))
                .build()
            android.util.Log.d(TAG, "POST /api/demo/payment amountPaise=$paise transactionId=$transactionId")
            val result = runCatching {
                httpClient.newCall(request).execute().use { response ->
                    val responseText = response.body?.string().orEmpty()
                    android.util.Log.d(TAG, "Payment response code=${response.code}")
                    if (!response.isSuccessful) {
                        val detail = runCatching { JSONObject(responseText).optString("error") }.getOrNull()
                        error(detail?.takeIf(String::isNotBlank) ?: "Backend rejected the demo payment (${response.code}).")
                    }
                    PaymentEvent.parse(JSONObject(responseText))
                        ?: error("Backend returned an invalid demo event.")
                }
            }
            result.onSuccess { event ->
                android.util.Log.d(TAG, "Demo event accepted: id=${event.transactionId} status=${event.status}")
                mutableState.value = mutableState.value.copy(screen = Screen.RESULT, loading = false, error = null)
                handlePaymentEvent(event)
            }.onFailure { error ->
                android.util.Log.e(TAG, "Demo payment request failed", error)
                mutableState.value = mutableState.value.copy(
                    loading = false,
                    error = error.message ?: "Could not reach demo backend."
                )
            }
        }
    }

    private fun loadHistory() {
        viewModelScope.launch(Dispatchers.IO) {
            runCatching {
                val request = Request.Builder()
                    .url(
                        "$baseUrl/api/demo/transactions".toHttpUrl().newBuilder()
                            .addQueryParameter("merchantId", merchantId)
                            .addQueryParameter("limit", "1000")
                            .build()
                    )
                    .get()
                    .build()
                httpClient.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) error("Could not load demo transaction history.")
                    val json = JSONObject(response.body?.string().orEmpty())
                    val items = json.getJSONArray("transactions")
                    buildList {
                        for (index in 0 until items.length()) {
                            PaymentEvent.parse(items.getJSONObject(index))?.let(::add)
                        }
                    }
                }
            }.onSuccess { events ->
                events.forEach { handledTransactions.add(it.transactionId) }
                val merged = (events + mutableState.value.history)
                    .distinctBy(PaymentEvent::transactionId)
                    .sortedByDescending(PaymentEvent::timestamp)
                    .take(1000)
                android.util.Log.d(TAG, "Loaded ${events.size} demo transactions from backend")
                mutableState.value = mutableState.value.copy(
                    history = merged,
                    lastPayment = merged.firstOrNull(),
                    error = null
                )
            }.onFailure { error ->
                android.util.Log.w(TAG, "Could not load demo history", error)
                mutableState.value = mutableState.value.copy(error = error.message)
            }
        }
    }

    private fun handleWebSocketEvent(json: JSONObject) {
        if (json.optString("event") != "DEMO_PAYMENT_SUCCESS") return
        val event = PaymentEvent.parse(json)
        if (event == null) android.util.Log.w(TAG, "Ignoring invalid demo payment event")
        else {
            android.util.Log.d(TAG, "WebSocket event received: id=${event.transactionId} status=${event.status}")
            handlePaymentEvent(event)
        }
    }

    private fun handlePaymentEvent(event: PaymentEvent) {
        if (!event.isDemo) {
            android.util.Log.w(TAG, "Ignoring non-demo event id=${event.transactionId}")
            return
        }
        if (!handledTransactions.add(event.transactionId)) {
            android.util.Log.d(TAG, "Duplicate event ignored: id=${event.transactionId}")
            return
        }
        val current = mutableState.value
        val history = (listOf(event) + current.history).distinctBy(PaymentEvent::transactionId).take(1000)
        mutableState.value = current.copy(
            history = history,
            lastPayment = event
        )
        viewModelScope.launch { paymentNotices.send(event) }
    }

    override fun onCleared() {
        webSocket.disconnect()
        httpClient.dispatcher.executorService.shutdown()
        paymentNotices.close()
    }

    private companion object {
        const val TAG = "DemoPay"
    }
}
