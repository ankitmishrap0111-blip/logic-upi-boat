package com.example.merchantapp

import android.Manifest
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import kotlinx.coroutines.flow.collect

class MainActivity : ComponentActivity() {
    private val viewModel: PaymentViewModel by viewModels()
    private lateinit var paymentNotifications: PaymentNotificationManager

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        paymentNotifications = PaymentNotificationManager(this)
        setContent {
            val state by viewModel.state.collectAsState()
            val notificationPermission = rememberLauncherForActivityResult(
                ActivityResultContracts.RequestPermission()
            ) {}
            LaunchedEffect(Unit) {
                if (Build.VERSION.SDK_INT >= 33) {
                    notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
                }
            }
            LaunchedEffect(viewModel) {
                viewModel.notices.collect(paymentNotifications::notifyPayment)
            }
            MaterialTheme {
                Surface(Modifier.fillMaxSize(), color = Color(0xFFF7FAF8)) {
                    when (state.screen) {
                        Screen.DASHBOARD -> DashboardScreen(state, viewModel::openScanner)
                        Screen.SCANNER -> QRScannerScreen(
                            error = state.error,
                            onBack = viewModel::cancelPayment,
                            onScanned = viewModel::qrScanned
                        )
                        Screen.PAYMENT -> PaymentScreen(
                            state = state,
                            onAmountChanged = viewModel::setAmount,
                            onSimulate = viewModel::simulatePayment,
                            onCancel = viewModel::cancelPayment
                        )
                        Screen.RESULT -> ResultScreen(state) { viewModel.cancelPayment() }
                    }
                }
            }
        }
    }

    override fun onDestroy() {
        if (::paymentNotifications.isInitialized) paymentNotifications.release()
        super.onDestroy()
    }
}
