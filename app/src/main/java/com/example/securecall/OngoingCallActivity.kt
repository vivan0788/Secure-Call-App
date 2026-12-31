package com.vivanx.securecallapp

import android.Manifest
import android.content.pm.PackageManager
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
    private var currentCall: Call? = null
    private var timerStarted = false

    private val callCallback = object : Call.Callback() {
        override fun onStateChanged(call: Call, state: Int) {
            super.onStateChanged(call, state)
            runOnUiThread {
                updateUIForState(state)
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_ongoing_call)

        tvCallStatus = findViewById(R.id.tvCallStatus)
        val tvCallerName = findViewById<TextView>(R.id.tvCallerName)
        val tvCallerNumber = findViewById<TextView>(R.id.tvCallerNumber)
        chronometer = findViewById(R.id.chronometerCallTimer)
        val btnEndCall = findViewById<Button>(R.id.btnEndCall)

        currentCall = SecureInCallService.activeCall
        val number = currentCall?.details?.handle?.schemeSpecificPart ?: "Unknown"
        tvCallerNumber.text = number
        tvCallerName.text = getContactName(number)

        currentCall?.registerCallback(callCallback)
        currentCall?.state?.let { updateUIForState(it) }

        btnEndCall.setOnClickListener {
            currentCall?.disconnect()
            finish()
        }
    }

    private fun updateUIForState(state: Int) {
        when (state) {
            Call.STATE_ACTIVE -> {
                tvCallStatus.text = "Call Connected"
                if (!timerStarted) {
                    chronometer.base = SystemClock.elapsedRealtime()
                    chronometer.start()
                    timerStarted = true
                }
            }
            Call.STATE_RINGING -> {
                tvCallStatus.text = "Ringing..."
            }
            Call.STATE_DIALING, Call.STATE_CONNECTING -> {
                tvCallStatus.text = "Calling..."
            }
            Call.STATE_DISCONNECTED -> {
                chronometer.stop()
                tvCallStatus.text = "Call Ended"
                finish()
            }
        }
    }

    private fun getContactName(phoneNumber: String): String {
        if (phoneNumber == "Unknown") return "Unknown"
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.READ_CONTACTS)
            != PackageManager.PERMISSION_GRANTED
        ) {
            return "Unknown Caller"
        }

        val uri = Uri.withAppendedPath(
            ContactsContract.PhoneLookup.CONTENT_FILTER_URI,
            Uri.encode(phoneNumber)
        )
        val projection = arrayOf(ContactsContract.PhoneLookup.DISPLAY_NAME)
        return try {
            contentResolver.query(uri, projection, null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) cursor.getString(0) else "Unknown Caller"
            } ?: "Unknown Caller"
        } catch (e: Exception) {
            "Unknown Caller"
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        currentCall?.unregisterCallback(callCallback)
        chronometer.stop()
    }
}
