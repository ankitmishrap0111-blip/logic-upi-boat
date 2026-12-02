package com.example.merchantapp

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

private val DashboardGreen = Color(0xFF168653)
private val DashboardInk = Color(0xFF17352A)
private val DashboardPaleGreen = Color(0xFFE9F6EE)

@Composable
fun DashboardScreen(state: MerchantUiState, onScan: () -> Unit) {
    Column(Modifier.fillMaxSize().padding(20.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Merchant demo", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = DashboardInk)
                Text("${state.merchantId} · DEMO MODE", color = DashboardGreen, style = MaterialTheme.typography.labelMedium)
            }
            Text(
                if (state.connected) "● Connected" else "● Offline",
                color = if (state.connected) DashboardGreen else Color.Gray,
                style = MaterialTheme.typography.labelMedium
            )
        }
        Spacer(Modifier.height(20.dp))
        Card(colors = CardDefaults.cardColors(containerColor = DashboardPaleGreen), shape = RoundedCornerShape(24.dp)) {
            Column(Modifier.fillMaxWidth().padding(22.dp)) {
                Text("TODAY'S DEMO COLLECTION", style = MaterialTheme.typography.labelMedium, color = DashboardInk)
                Spacer(Modifier.height(6.dp))
                Text(formatRupees(state.totalPaise), style = MaterialTheme.typography.headlineLarge, fontWeight = FontWeight.Bold, color = DashboardInk)
                Text("${state.transactionCount} demo transactions", color = DashboardInk)
            }
            state.lastPayment?.let { payment ->
                Spacer(Modifier.height(10.dp))
                Card(colors = CardDefaults.cardColors(containerColor = Color.White), shape = RoundedCornerShape(18.dp)) {
                    Column(Modifier.fillMaxWidth().padding(16.dp)) {
                        Text("LAST DEMO TRANSACTION", color = Color.Gray, style = MaterialTheme.typography.labelSmall)
                        Text("${formatRupees(payment.amountPaise)} · ${payment.transactionId}", color = DashboardInk, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
        Spacer(Modifier.height(14.dp))
        Button(
            onClick = onScan,
            modifier = Modifier.fillMaxWidth().height(54.dp),
            colors = ButtonDefaults.buttonColors(containerColor = DashboardGreen),
            shape = RoundedCornerShape(16.dp)
        ) {
            Text("SCAN UPI QR", fontWeight = FontWeight.Bold)
        }
        state.error?.let {
            Spacer(Modifier.height(8.dp))
            Text(it, color = Color(0xFFB3261E), style = MaterialTheme.typography.bodySmall)
        }
        Spacer(Modifier.height(18.dp))
        Text("Recent demo payments", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = DashboardInk)
        Spacer(Modifier.height(8.dp))
        if (state.history.isEmpty()) {
            Card(colors = CardDefaults.cardColors(containerColor = Color.White)) {
                Text("Your demo transactions will appear here.", Modifier.padding(18.dp), color = Color.Gray)
            }
        } else {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(state.history, key = { it.transactionId }) { event -> TransactionRow(event) }
            }
        }
    }
}

@Composable
private fun TransactionRow(event: PaymentEvent) {
    Card(colors = CardDefaults.cardColors(containerColor = Color.White), shape = RoundedCornerShape(16.dp)) {
        Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            androidx.compose.foundation.layout.Box(
                Modifier.size(38.dp).background(DashboardPaleGreen, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Text("✓", color = DashboardGreen, fontWeight = FontWeight.Bold)
            }
            Column(Modifier.weight(1f).padding(start = 12.dp)) {
                Text("Demo payment", fontWeight = FontWeight.SemiBold, color = DashboardInk)
                Text(event.transactionId, style = MaterialTheme.typography.labelSmall, color = Color.Gray)
            }
            Text(formatRupees(event.amountPaise), fontWeight = FontWeight.Bold, color = DashboardGreen)
        }
    }
}
