package com.example.merchantapp

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.math.BigDecimal

class UpiQrParserTest {
    @Test
    fun parsesFixedAmountAndDecodedFields() {
        val result = UpiQrParser.parse(
            "upi://pay?pa=merchant%40upi&pn=Demo%20Merchant&am=500.00&cu=INR&tn=Order%20123"
        )
        assertTrue(result.isSuccess)
        val payment = result.getOrThrow()
        assertEquals("merchant@upi", payment.upiId)
        assertEquals("Demo Merchant", payment.payeeName)
        assertEquals(BigDecimal("500.00"), payment.amount)
        assertEquals("INR", payment.currency)
        assertEquals("Order 123", payment.note)
    }

    @Test
    fun parsesOpenAmountQr() {
        val payment = UpiQrParser.parse("upi://pay?pa=merchant@upi&pn=Merchant").getOrThrow()
        assertEquals(null, payment.amount)
        assertEquals("INR", payment.currency)
    }

    @Test
    fun safelyRejectsInvalidOrUnsupportedQr() {
        assertFalse(UpiQrParser.parse("https://example.com").isSuccess)
        assertFalse(UpiQrParser.parse("upi://pay?pn=Missing+UPI+ID").isSuccess)
        assertFalse(UpiQrParser.parse("upi://pay?pa=merchant@upi&am=-1").isSuccess)
        assertFalse(UpiQrParser.parse("upi://pay?pa=merchant@upi&am=1.234").isSuccess)
    }
}
