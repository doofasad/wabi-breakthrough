package com.wabi.breakthrough

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.telephony.PhoneStateListener
import android.telephony.TelephonyManager
import androidx.core.app.NotificationCompat

/**
 * Spike watchdog: a small foreground service that runs only while focus is on.
 * Its job is diagnostic, not decision-making. It logs incoming-call sightings
 * from telephony so the tester can tell apart two failures:
 * - no log entry at all  -> the app was killed or never saw the call
 * - telephony entry only -> calls are seen, but the call-screening role is missing
 * The screening service remains the only component that silences or allows a call.
 */
class WatchdogService : Service() {

    private var telephonyManager: TelephonyManager? = null
    private var listenerRegistered = false

    @Suppress("DEPRECATION")
    private val phoneStateListener = object : PhoneStateListener() {
        override fun onCallStateChanged(state: Int, phoneNumber: String?) {
            if (state != TelephonyManager.CALL_STATE_RINGING) return
            try {
                val store = BreakthroughStore(this@WatchdogService)
                val number = phoneNumber.orEmpty()
                val decision = BreakthroughDecider.decide(
                    rawNumber = number,
                    isVip = store.isVip(number),
                    lastCallAtMillis = store.lastCallAt(number),
                    nowMillis = System.currentTimeMillis(),
                    focusOn = store.focusOn
                )
                store.appendLog(
                    BreakthroughLogEntry(
                        timeMillis = System.currentTimeMillis(),
                        numberDisplay = number.ifBlank { "Withheld" },
                        source = "telephony observer",
                        actionLabel = decision.action.name,
                        reason = "${decision.reasonCode} - ${decision.explanation} (observer only, no call change)"
                    )
                )
            } catch (e: Exception) {
                // Diagnostic logging must never crash the watchdog.
            }
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        createChannel()
        val notification = buildNotification()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(NOTIF_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(NOTIF_ID, notification)
        }
        registerPhoneListener()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        registerPhoneListener()
        return START_STICKY
    }

    override fun onDestroy() {
        unregisterPhoneListener()
        super.onDestroy()
    }

    @Suppress("DEPRECATION")
    private fun registerPhoneListener() {
        if (listenerRegistered) return
        try {
            val manager = getSystemService(Context.TELEPHONY_SERVICE) as? TelephonyManager ?: return
            telephonyManager = manager
            manager.listen(phoneStateListener, PhoneStateListener.LISTEN_CALL_STATE)
            listenerRegistered = true
        } catch (e: SecurityException) {
            listenerRegistered = false
        } catch (e: Exception) {
            listenerRegistered = false
        }
    }

    @Suppress("DEPRECATION")
    private fun unregisterPhoneListener() {
        if (!listenerRegistered) return
        try {
            telephonyManager?.listen(phoneStateListener, PhoneStateListener.LISTEN_NONE)
        } catch (e: Exception) {
            // Nothing useful to do while shutting down.
        }
        listenerRegistered = false
    }

    private fun createChannel() {
        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val channel = NotificationChannel(
            CHANNEL_ID,
            "Breakthrough focus",
            NotificationManager.IMPORTANCE_LOW
        ).apply { description = "Shows while Breakthrough focus mode is watching calls." }
        manager.createNotificationChannel(channel)
    }

    private fun buildNotification(): Notification =
        NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_menu_call)
            .setContentTitle("Breakthrough focus is on")
            .setContentText("Watching for VIP and repeat callers. Tap stop in the app to turn off.")
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .build()

    companion object {
        private const val CHANNEL_ID = "breakthrough_focus_watchdog"
        private const val NOTIF_ID = 1001

        fun start(context: Context) {
            val intent = Intent(context, WatchdogService::class.java)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, WatchdogService::class.java))
        }
    }
}
