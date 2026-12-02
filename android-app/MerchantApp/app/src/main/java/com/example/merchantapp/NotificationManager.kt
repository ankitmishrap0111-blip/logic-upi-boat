package com.example.merchantapp

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.media.SoundPool
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import java.util.concurrent.atomic.AtomicBoolean

class PaymentNotificationManager(context: Context) {
    private val appContext = context.applicationContext
    private val notificationManager =
        appContext.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
    private val soundPool = SoundPool.Builder()
        .setMaxStreams(1)
        .setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_NOTIFICATION)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()
        )
        .build()
    private val soundReady = AtomicBoolean(false)
    private var soundId = 0

    init {
        soundPool.setOnLoadCompleteListener { _, loadedSoundId, status ->
            soundReady.set(status == 0 && loadedSoundId == soundId)
            if (status != 0) android.util.Log.e("DemoNotification", "Could not load notification sound (status=$status)")
        }
        soundId = runCatching {
            appContext.contentResolver.openAssetFileDescriptor(
                android.provider.Settings.System.DEFAULT_NOTIFICATION_URI,
                "r"
            )?.use { soundPool.load(it, 1) }
        }.getOrNull() ?: 0
        if (soundId == 0) {
            android.util.Log.e("DemoNotification", "Could not load notification sound; will use ringtone fallback")
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationChannel(CHANNEL_ID, "Demo payments", NotificationManager.IMPORTANCE_DEFAULT).apply {
                setSound(null, null)
                notificationManager.createNotificationChannel(this)
            }
        }
    }

    fun notifyPayment(event: PaymentEvent) {
        if (!event.isDemo) return
        val amount = formatRupees(event.amountPaise)
        val notification = NotificationCompat.Builder(appContext, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_notify_chat)
            .setContentTitle("Demo payment received")
            .setContentText("DEMO PAYMENT RECEIVED: $amount")
            .setStyle(NotificationCompat.BigTextStyle().bigText("DEMO PAYMENT RECEIVED: $amount"))
            .setAutoCancel(true)
            .build()
        if (Build.VERSION.SDK_INT < 33 ||
            ContextCompat.checkSelfPermission(appContext, Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED
        ) {
            notificationManager.notify(event.transactionId.hashCode(), notification)
            android.util.Log.d(TAG, "Posted demo notification for id=${event.transactionId}")
        } else {
            android.util.Log.w(TAG, "Notification permission not granted; skipping notification")
        }
        if (soundReady.get()) {
            if (soundPool.play(soundId, 1f, 1f, 1, 0, 1f) == 0) {
                android.util.Log.w(TAG, "SoundPool.play returned 0; using ringtone fallback")
                playFallbackSound()
            } else {
                android.util.Log.d(TAG, "Played notification sound via SoundPool")
            }
        } else {
            playFallbackSound()
        }
    }

    private fun playFallbackSound() {
        val ringtone = RingtoneManager.getRingtone(
            appContext,
            android.provider.Settings.System.DEFAULT_NOTIFICATION_URI
        )
        if (ringtone == null) android.util.Log.e(TAG, "No notification sound is available")
        else {
            ringtone.play()
            android.util.Log.d(TAG, "Played notification sound via ringtone fallback")
        }
    }

    fun release() = soundPool.release()

    companion object {
        private const val TAG = "DemoNotif"
        private const val CHANNEL_ID = "demo_payments"
    }
}

fun formatRupees(paise: Long): String =
    "₹" + "%,.2f".format(java.util.Locale("en", "IN"), paise / 100.0)
