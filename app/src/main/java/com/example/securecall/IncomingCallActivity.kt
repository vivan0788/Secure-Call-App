package com.vivanx.securecallapp

import android.app.KeyguardManager
import android.content.Context
import android.os.Build
import android.os.Bundle
import android.telecom.Call
import android.telecom.VideoProfile
import android.view.WindowManager
import android.widget.Button
import android.widget.TextView
import android.widget.Toast
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity

class IncomingCallActivity : FragmentActivity() {

    private var isLocked: Boolean = true

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(
                WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON
            )
        }

        setContentView(R.layout.activity_incoming_call)

        val prefs = getSharedPreferences("secure_call_prefs", Context.MODE_PRIVATE)
        val hideCaller = prefs.getBoolean("hide_caller", true)

        val tvCallBadge = findViewById<TextView>(R.id.tvCallBadge)
        val tvCallerInfo = findViewById<TextView>(R.id.tvCallerInfo)
        val tvLockHint = findViewById<TextView>(R.id.tvLockHint)
        val btnAnswer = findViewById<Button>(R.id.btnAnswer)
        val btnReject = findViewById<Button>(R.id.btnReject)

        val keyguardManager = getSystemService(Context.KEYGUARD_SERVICE) as KeyguardManager
        isLocked = intent.getBooleanExtra("IS_LOCKED", keyguardManager.isKeyguardLocked)

        val callerNumber = SecureInCallService.activeCall?.details?.handle?.schemeSpecificPart ?: "Unknown"

        if (isLocked) {
            tvCallBadge.text = "LOCKED INCOMING CALL"
            tvCallerInfo.text = if (hideCaller) "Hidden Caller" else callerNumber
            tvLockHint.text = "Call receive karne ke liye unlock karein"
            btnAnswer.text = "Unlock & Answer"
        } else {
            tvCallBadge.text = "INCOMING CALL"
            tvCallerInfo.text = callerNumber
            tvLockHint.text = "Secure Call"
            btnAnswer.text = "Answer"
        }

        btnReject.setOnClickListener {
            SecureInCallService.activeCall?.disconnect()
            finish()
        }

        btnAnswer.setOnClickListener {
            if (isLocked && keyguardManager.isKeyguardLocked) showAuthPrompt()
            else answerCall()
        }
    }

    private fun showAuthPrompt() {
        val executor = ContextCompat.getMainExecutor(this)
        val biometricPrompt = BiometricPrompt(
            this,
            executor,
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                    super.onAuthenticationSucceeded(result)
                    answerCall()
                }

                override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                    super.onAuthenticationError(errorCode, errString)
                    Toast.makeText(applicationContext, "Auth Failed: $errString", Toast.LENGTH_SHORT).show()
                }
            }
        )

        val promptInfo = BiometricPrompt.PromptInfo.Builder()
            .setTitle("Call Receive Karne ke liye Unlock Karein")
            .setSubtitle("Apna Fingerprint ya Screen Lock PIN daalein")
            .setAllowedAuthenticators(
                BiometricManager.Authenticators.BIOMETRIC_WEAK or
                BiometricManager.Authenticators.DEVICE_CREDENTIAL
            )
            .build()

        biometricPrompt.authenticate(promptInfo)
    }

    private fun answerCall() {
        val call = SecureInCallService.activeCall
        if (call != null && call.state == Call.STATE_RINGING) {
            call.answer(VideoProfile.STATE_AUDIO_ONLY)
            finish()
        } else {
            Toast.makeText(this, "Koi active ringing call nahi hai", Toast.LENGTH_SHORT).show()
            finish()
        }
    }
}
