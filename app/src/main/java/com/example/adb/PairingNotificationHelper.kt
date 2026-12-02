package com.example.adb

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.RemoteInput
import androidx.core.content.ContextCompat
import com.example.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.launch

object PairingNotificationHelper {
    const val CHANNEL_ID = "shellbridge_wireless_pairing"
    const val NOTIFICATION_ID = 4102
    const val KEY_PAIRING_INPUT = "key_pairing_code_and_port"
    const val ACTION_PAIR_REPLY = "com.example.adb.ACTION_PAIR_REPLY"
    const val EXTRA_DEFAULT_HOST = "extra_default_host"
    const val EXTRA_DEFAULT_PORT = "extra_default_port"

    private val _pairingFeedback = MutableSharedFlow<Pair<Boolean, String>>(extraBufferCapacity = 4)
    val pairingFeedback: SharedFlow<Pair<Boolean, String>> = _pairingFeedback.asSharedFlow()

    fun emitFeedback(success: Boolean, message: String) {
        _pairingFeedback.tryEmit(success to message)
    }

    fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Pairing Debug Nirkabel",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Notifikasi cepat untuk memasukkan kode pairing 6-digit Wireless Debugging"
            }
            manager.createNotificationChannel(channel)
        }
    }

    fun showPairingPromptNotification(
        context: Context,
        defaultHost: String = "127.0.0.1",
        defaultPort: Int = 0
    ): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) return false
        }

        ensureChannel(context)

        val remoteInput = RemoteInput.Builder(KEY_PAIRING_INPUT)
            .setLabel(
                if (defaultPort > 0) "Kode 6-digit (Port $defaultPort terdeteksi)"
                else "Format: KODE PORT (contoh: 482910 37415)"
            )
            .build()

        val replyIntent = Intent(context, PairingReplyReceiver::class.java).apply {
            action = ACTION_PAIR_REPLY
            putExtra(EXTRA_DEFAULT_HOST, defaultHost)
            putExtra(EXTRA_DEFAULT_PORT, defaultPort)
        }

        val flags = PendingIntent.FLAG_UPDATE_CURRENT or
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) PendingIntent.FLAG_MUTABLE else 0

        val replyPendingIntent = PendingIntent.getBroadcast(context, NOTIFICATION_ID, replyIntent, flags)

        val action = NotificationCompat.Action.Builder(
            android.R.drawable.ic_menu_send,
            "Pasangkan",
            replyPendingIntent
        ).addRemoteInput(remoteInput).build()

        val bodyText = if (defaultPort > 0) {
            "Layanan pairing terdeteksi di $defaultHost:$defaultPort. Balas dengan kode 6-digit dari Opsi Developer."
        } else {
            "Buka Debug Nirkabel -> Pasangkan perangkat, lalu balas dengan: <6-digit kode> <port>"
        }

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle("Mizzx PRIME • Pairing Wireless ADB")
            .setContentText(bodyText)
            .setStyle(NotificationCompat.BigTextStyle().bigText(bodyText))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .addAction(action)
            .setAutoCancel(false)
            .build()

        NotificationManagerCompat.from(context).notify(NOTIFICATION_ID, notification)
        return true
    }

    fun updateNotificationResult(context: Context, success: Boolean, message: String) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS)
            != PackageManager.PERMISSION_GRANTED
        ) {
            return
        }
        ensureChannel(context)
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(if (success) "Pairing Wireless ADB Berhasil" else "Pairing Wireless ADB Gagal")
            .setContentText(message)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setAutoCancel(true)
            .build()
        NotificationManagerCompat.from(context).notify(NOTIFICATION_ID, notification)
    }
}

class PairingReplyReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != PairingNotificationHelper.ACTION_PAIR_REPLY) return
        val results = RemoteInput.getResultsFromIntent(intent) ?: return
        val rawInput = results.getCharSequence(PairingNotificationHelper.KEY_PAIRING_INPUT)?.toString()?.trim().orEmpty()
        val defaultHost = intent.getStringExtra(PairingNotificationHelper.EXTRA_DEFAULT_HOST) ?: "127.0.0.1"
        val defaultPort = intent.getIntExtra(PairingNotificationHelper.EXTRA_DEFAULT_PORT, 0)

        val parts = rawInput.split(Regex("[\\s:]+")).filter { it.isNotEmpty() }
        val code = parts.firstOrNull { it.length == 6 && it.all(Char::isDigit) }
        val port = parts.firstOrNull { it != code && it.toIntOrNull() in 1..65535 }?.toIntOrNull()
            ?: defaultPort

        if (code == null || port <= 0) {
            val msg = "Format tidak valid. Masukkan 6-digit kode dan port (contoh: 123456 37415)."
            PairingNotificationHelper.updateNotificationResult(context, false, msg)
            PairingNotificationHelper.emitFeedback(false, msg)
            return
        }

        val pendingResult = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                val keyManager = AdbKeyManager(context.applicationContext)
                val pairingClient = AdbPairingClient(keyManager)
                when (val result = pairingClient.pair(defaultHost, port, code)) {
                    is AdbPairingClient.PairingResult.Success -> {
                        val msg = "Terpasang dengan ${result.peerGuid}. Silakan sambungkan ke port koneksi."
                        PairingNotificationHelper.updateNotificationResult(context, true, msg)
                        PairingNotificationHelper.emitFeedback(true, msg)
                    }
                    is AdbPairingClient.PairingResult.Failure -> {
                        PairingNotificationHelper.updateNotificationResult(context, false, result.reason)
                        PairingNotificationHelper.emitFeedback(false, result.reason)
                    }
                }
            } finally {
                pendingResult.finish()
            }
        }
    }
}
