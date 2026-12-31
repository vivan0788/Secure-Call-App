package com.vivanx.securecallapp

import android.app.role.RoleManager
import android.content.Context
import android.os.Build
import android.os.Bundle
import android.widget.Button
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity

class MainActivity : AppCompatActivity() {

    private lateinit var tvStatus: TextView

    private val roleRequestLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) {
        updateRoleStatus()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        tvStatus = findViewById(R.id.tvStatus)
        val btnSetDefault = findViewById<Button>(R.id.btnSetDefault)

        btnSetDefault.setOnClickListener {
            requestDefaultDialerRole()
        }

        updateRoleStatus()
    }

    private fun requestDefaultDialerRole() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val roleManager = getSystemService(Context.ROLE_SERVICE) as RoleManager
            if (roleManager.isRoleAvailable(RoleManager.ROLE_DIALER)) {
                if (!roleManager.isRoleHeld(RoleManager.ROLE_DIALER)) {
                    val intent = roleManager.createRequestRoleIntent(RoleManager.ROLE_DIALER)
                    roleRequestLauncher.launch(intent)
                } else {
                    Toast.makeText(this, "App pehle se Default Dialer hai!", Toast.LENGTH_SHORT).show()
                }
            }
        } else {
            Toast.makeText(this, "Android 10 ya usse upar ka phone chahiye", Toast.LENGTH_LONG).show()
        }
    }

    private fun updateRoleStatus() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val roleManager = getSystemService(Context.ROLE_SERVICE) as RoleManager
            val isDefault = roleManager.isRoleHeld(RoleManager.ROLE_DIALER)
            tvStatus.text = if (isDefault) {
                "Status: Active (Default Dialer)"
            } else {
                "Status: Not Set as Default"
            }
        }
    }
}
