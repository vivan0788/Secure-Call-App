package com.vivanx.securecallapp

import android.app.KeyguardManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import android.telecom.Call
import android.telecom.InCallService
import android.telecom.VideoProfile
import androidx.core.app.NotificationCompat

class SecureInCallService : InCallService() {

    companion object {
        var activeCall: Call? = null
        private const val CHANNEL_ID = "secure_call_channel"
        const val NOTIFICATION_ID = 1001
        const val ACTION_ANSWER = "com.example.securecall.ACTION_ANSWER"
        const val ACTION_REJECT = "com.example.securecall.ACTION_REJECT"
    }

    override fun onCallAdded(call: Call) {
        super.onCallAdded(call)
        activeCall = call
        createNotificationChannel()

        val callerNumber = call.details?.handle?.schemeSpecificPart ?: "Unknown Caller"

        // Call state changes monitor karein
        call.registerCallback(object : Call.Callback() {
            override fun onStateChanged(call: Call, state: Int) {
                super.onStateChanged(call, state)
                when (state) {
                    Call.STATE_ACTIVE -> {
                        showOngoingCallNotification(callerNumber, "Call Connected")
                        openOngoingActivity()
                    }
                    Call.STATE_DISCONNECTED -> {
                        cancelNotification()
                    }
                }
            }
        })

        // Outgoing call (DIALING / CONNECTING)
        if (call.state == Call.STATE_DIALING ||
            call.state == Call.STATE_CONNECTING ||
            call.state == Call.STATE_SELECT_PHONE_ACCOUNT
        ) {
            showOngoingCallNotification(callerNumber, "Calling...")
            openOngoingActivity()
            return
        }

        // Incoming Call
        val keyguardManager = getSystemService(Context.KEYGUARD_SERVICE) as KeyguardManager
        val isLocked = keyguardManager.isKeyguardLocked

        val intent = Intent(this, IncomingCallActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra("IS_LOCKED", isLocked)
        }
        val fullScreenPendingIntent = PendingIntent.getActivity(
            this, 0, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val builder = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_menu_call)
            .setContentTitle(if (isLocked) "Incoming Call (Locked)" else "Incoming Call")
            .setContentText(if (isLocked) "Unlock karke receive karein" else callerNumber)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setCategory(NotificationCompat.CATEGORY_CALL)
            .setFullScreenIntent(fullScreenPendingIntent, true)
            .setOngoing(true)
            .setAutoCancel(false)

        if (!isLocked) {
            val answerIntent = Intent(this, CallActionReceiver::class.java).apply {
                action = ACTION_ANSWER
            }
            val answerPendingIntent = PendingIntent.getBroadcast(
                this, 2, answerIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            builder.addAction(android.R.drawable.ic_menu_call, "Answer", answerPendingIntent)
        }

        val rejectIntent = Intent(this, CallActionReceiver::class.java).apply {
            action = ACTION_REJECT
        }
        val rejectPendingIntent = PendingIntent.getBroadcast(
            this, 3, rejectIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        builder.addAction(android.R.drawable.ic_menu_close_clear_cancel, "Reject", rejectPendingIntent)

        val notificationManager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        notificationManager.notify(NOTIFICATION_ID, builder.build())

        try {
            startActivity(intent)
        } catch (e: Exception) {
            // Full screen intent fallback
        }
    }

    private fun showOngoingCallNotification(number: String, statusText: String) {
        val ongoingIntent = Intent(this, OngoingCallActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val openPendingIntent = PendingIntent.getActivity(
            this, 10, ongoingIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val endIntent = Intent(this, CallActionReceiver::class.java).apply {
            action = ACTION_REJECT
        }
        val endPendingIntent = PendingIntent.getBroadcast(
            this, 11, endIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_menu_call)
            .setContentTitle(statusText)
            .setContentText(number)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_CALL)
            .setContentIntent(openPendingIntent)
            .setOngoing(true)
            .setAutoCancel(false)
            .addAction(android.R.drawable.ic_menu_close_clear_cancel, "End Call", endPendingIntent)
            .build()

        val notificationManager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        notificationManager.notify(NOTIFICATION_ID, notification)
    }

    private fun openOngoingActivity() {
        val ongoingIntent = Intent(this, OngoingCallActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        try {
            startActivity(ongoingIntent)
        } catch (e: Exception) {
            // Notification tap se khulega
        }
    }

    private fun cancelNotification() {
        val notificationManager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        notificationManager.cancel(NOTIFICATION_ID)
    }

    override fun onCallRemoved(call: Call) {
        super.onCallRemoved(call)
        if (activeCall == call) {
            activeCall = null
        }
        cancelNotification()
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Active Calls",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Persistent incoming and ongoing call notifications"
                enableVibration(true)
            }
            val manager = getSystemService(NotificationManager::class.java)
            manager.createNotificationChannel(channel)
        }
    }
}

class CallActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val call = SecureInCallService.activeCall ?: return
        val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

        when (intent.action) {
            SecureInCallService.ACTION_ANSWER -> {
                if (call.state == Call.STATE_RINGING) {
                    call.answer(VideoProfile.STATE_AUDIO_ONLY)
                }
            }
            SecureInCallService.ACTION_REJECT -> {
                call.disconnect()
                notificationManager.cancel(SecureInCallService.NOTIFICATION_ID)
            }
        }
    }
}
