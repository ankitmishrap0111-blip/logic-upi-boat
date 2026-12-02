package com.example.merchantapp

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp

private val PaymentGreen = Color(0xFF168653)
private val PaymentInk = Color(0xFF17352A)
private val PaymentPaleGreen = Color(0xFFE9F6EE)

@Composable
fun PaymentScreen(
    state: MerchantUiState,
    onAmountChanged: (String) -> Unit,
    onSimulate: () -> Unit,
    onCancel: () -> Unit
) {
    val payee = state.payee
    Column(Modifier.fillMaxSize().padding(22.dp), verticalArrangement = Arrangement.Center) {
        Text("CONFIRM PAYMENT · DEMO", color = PaymentGreen, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(18.dp))
        androidx.compose.material3.Card(
            colors = androidx.compose.material3.CardDefaults.cardColors(containerColor = Color.White),
            shape = RoundedCornerShape(22.dp)
        ) {
            Column(Modifier.fillMaxWidth().padding(20.dp)) {
                Text(payee?.payeeName ?: "UPI payee", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = PaymentInk)
                Text(payee?.upiId.orEmpty(), color = Color.Gray)
                payee?.note?.let { Text("Note: $it", Modifier.padding(top = 8.dp), color = Color.Gray) }
                Spacer(Modifier.height(18.dp))
                OutlinedTextField(
                    value = state.amountText,
                    onValueChange = onAmountChanged,
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("Amount (₹ INR)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    enabled = !state.loading
                )
                Spacer(Modifier.height(10.dp))
                Text("Payment mode: DEMO · No money will be transferred.", color = PaymentGreen, style = MaterialTheme.typography.bodySmall)
            }
        }
        state.error?.let {
            Spacer(Modifier.height(10.dp))
            Text(it, color = Color(0xFFB3261E))
        }
        Spacer(Modifier.height(18.dp))
        Button(
            onClick = onSimulate,
            enabled = !state.loading,
            modifier = Modifier.fillMaxWidth().height(54.dp),
            colors = ButtonDefaults.buttonColors(containerColor = PaymentGreen),
            shape = RoundedCornerShape(16.dp)
        ) {
            if (state.loading) CircularProgressIndicator(Modifier.size(22.dp), color = Color.White)
            else Text("SIMULATE PAYMENT", fontWeight = FontWeight.Bold)
        }
        OutlinedButton(onClick = onCancel, modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) {
            Text("CANCEL")
        }
    }
}

@Composable
fun ResultScreen(state: MerchantUiState, onDone: () -> Unit) {
    val payment = state.lastPayment
    Column(
        Modifier.fillMaxSize().padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(Modifier.size(78.dp).background(PaymentPaleGreen, CircleShape), contentAlignment = Alignment.Center) {
            Text("✓", style = MaterialTheme.typography.headlineLarge, color = PaymentGreen, fontWeight = FontWeight.Bold)
        }
        Spacer(Modifier.height(20.dp))
        Text("DEMO PAYMENT RECEIVED", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = PaymentGreen)
        Text(payment?.let { formatRupees(it.amountPaise) } ?: "Demo event accepted", style = MaterialTheme.typography.headlineLarge, color = PaymentInk)
        Spacer(Modifier.height(8.dp))
        Text("SIMULATED ONLY · NOT A REAL PAYMENT", color = Color(0xFF9A5A00), style = MaterialTheme.typography.labelLarge)
        payment?.let { Text("Transaction ID: ${it.transactionId}", Modifier.padding(top = 12.dp), color = Color.Gray) }
        Spacer(Modifier.height(28.dp))
        Button(onClick = onDone, colors = ButtonDefaults.buttonColors(containerColor = PaymentGreen)) {
            Text("BACK TO DASHBOARD")
        }
    }
}
