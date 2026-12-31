package com.vivanx.securecallapp

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioManager
import android.net.Uri
import android.os.Bundle
import android.os.SystemClock
import android.provider.ContactsContract
import android.telecom.Call
import android.widget.Button
import android.widget.Chronometer
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat

class OngoingCallActivity : AppCompatActivity() {

    private lateinit var chronometer: Chronometer
    private lateinit var tvCallStatus: TextView
    private lateinit var btnMute: Button
    private lateinit var btnSpeaker: Button
    private lateinit var audioManager: AudioManager

    private var currentCall: Call? = null
    private var timerStarted = false
    private var isMuted = false
    private var isSpeakerOn = false

    private val callCallback = object : Call.Callback() {
        override fun onStateChanged(call: Call, state: Int) {
            super.onStateChanged(call, state)
            runOnUiThread { updateUIForState(state) }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_ongoing_call)

        audioManager = getSystemService(Context.AUDIO_SERVICE) as AudioManager

        tvCallStatus = findViewById(R.id.tvCallStatus)
        val tvCallerName = findViewById<TextView>(R.id.tvCallerName)
        val tvCallerNumber = findViewById<TextView>(R.id.tvCallerNumber)
        chronometer = findViewById(R.id.chronometerCallTimer)
        btnMute = findViewById(R.id.btnMute)
        btnSpeaker = findViewById(R.id.btnSpeaker)
        val btnEndCall = findViewById<Button>(R.id.btnEndCall)

        currentCall = SecureInCallService.activeCall
        val number = currentCall?.details?.handle?.schemeSpecificPart ?: "Unknown"
        tvCallerNumber.text = number
        tvCallerName.text = getContactName(number)

        currentCall?.registerCallback(callCallback)
        currentCall?.state?.let { updateUIForState(it) }

        btnMute.setOnClickListener {
            isMuted = !isMuted
            audioManager.isMicrophoneMute = isMuted
            btnMute.text = if (isMuted) "Unmute" else "Mute"
        }

        btnSpeaker.setOnClickListener {
            isSpeakerOn = !isSpeakerOn
            audioManager.isSpeakerphoneOn = isSpeakerOn
            btnSpeaker.text = if (isSpeakerOn) "Speaker ON" else "Speaker"
        }

        btnEndCall.setOnClickListener {
            currentCall?.disconnect()
            finish()
        }
    }

    private fun updateUIForState(state: Int) {
        when (state) {
            Call.STATE_ACTIVE -> {
                tvCallStatus.text = "CALL CONNECTED"
                tvCallStatus.setTextColor(0xFF3FB950.toInt())
                if (!timerStarted) {
                    chronometer.base = SystemClock.elapsedRealtime()
                    chronometer.start()
                    timerStarted = true
                }
            }
            Call.STATE_RINGING -> {
                tvCallStatus.text = "RINGING..."
                tvCallStatus.setTextColor(0xFF58A6FF.toInt())
            }
            Call.STATE_DIALING, Call.STATE_CONNECTING -> {
                tvCallStatus.text = "CALLING..."
                tvCallStatus.setTextColor(0xFFD29922.toInt())
            }
            Call.STATE_DISCONNECTED -> {
                chronometer.stop()
                tvCallStatus.text = "CALL ENDED"
                tvCallStatus.setTextColor(0xFFDA3633.toInt())
                finish()
            }
        }
    }

    private fun getContactName(phoneNumber: String): String {
        if (phoneNumber == "Unknown") return "Unknown"
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.READ_CONTACTS) != PackageManager.PERMISSION_GRANTED) {
            return "Unknown Caller"
        }
        val uri = Uri.withAppendedPath(ContactsContract.PhoneLookup.CONTENT_FILTER_URI, Uri.encode(phoneNumber))
        return try {
            contentResolver.query(uri, arrayOf(ContactsContract.PhoneLookup.DISPLAY_NAME), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) cursor.getString(0) else "Unknown Caller"
            } ?: "Unknown Caller"
        } catch (_: Exception) {
            "Unknown Caller"
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        currentCall?.unregisterCallback(callCallback)
        chronometer.stop()
    }
}
