package com.example.merchantapp

import java.math.BigDecimal
import java.net.URI
import java.net.URLDecoder
import java.nio.charset.StandardCharsets

data class UpiPayment(
    val upiId: String,
    val payeeName: String?,
    val amount: BigDecimal?,
    val currency: String,
    val note: String?
)

object UpiQrParser {
    private val upiIdPattern = Regex("^[A-Za-z0-9._-]{2,100}@[A-Za-z0-9.-]{2,100}$")

    fun parse(payload: String): Result<UpiPayment> = runCatching {
        require(payload.length <= 4096) { "QR payload is too long" }
        val uri = URI(payload.trim())
        require(uri.scheme.equals("upi", ignoreCase = true) && uri.host.equals("pay", ignoreCase = true)) {
            "This is not a UPI payment QR"
        }
        val params = parseQuery(uri.rawQuery.orEmpty())
        val upiId = params["pa"]?.trim().orEmpty()
        require(upiIdPattern.matches(upiId)) { "UPI ID is missing or invalid" }

        val amount = params["am"]?.trim()?.takeIf(String::isNotEmpty)?.let {
            val parsed = BigDecimal(it)
            require(parsed > BigDecimal.ZERO && parsed.scale().coerceAtLeast(0) <= 2) {
                "QR amount must be positive and have at most two decimal places"
            }
            parsed
        }
        val currency = params["cu"]?.trim()?.uppercase().takeUnless { it.isNullOrEmpty() } ?: "INR"
        require(currency.matches(Regex("^[A-Z]{3}$"))) { "Currency code is invalid" }

        UpiPayment(
            upiId = upiId,
            payeeName = params["pn"]?.trim()?.takeIf(String::isNotEmpty),
            amount = amount,
            currency = currency,
            note = params["tn"]?.trim()?.takeIf(String::isNotEmpty)
        )
    }

    private fun parseQuery(query: String): Map<String, String> {
        val result = linkedMapOf<String, String>()
        query.split("&").filter(String::isNotEmpty).forEach { pair ->
            val separator = pair.indexOf('=')
            val rawKey = if (separator < 0) pair else pair.substring(0, separator)
            val rawValue = if (separator < 0) "" else pair.substring(separator + 1)
            val key = decode(rawKey).lowercase()
            if (key.isNotEmpty() && key !in result) result[key] = decode(rawValue)
        }
        return result
    }

    private fun decode(value: String): String =
        URLDecoder.decode(value, StandardCharsets.UTF_8.name())
}
