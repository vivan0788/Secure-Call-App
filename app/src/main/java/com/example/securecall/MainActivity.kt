package com.vivanx.securecallapp

import android.Manifest
import android.app.role.RoleManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.ContactsContract
import android.text.Editable
import android.text.TextWatcher
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.EditText
import android.widget.ListView
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat

data class ContactItem(val name: String, val number: String) {
    override fun toString(): String = "$name\n$number"
}

class MainActivity : AppCompatActivity() {

    private lateinit var tvStatus: TextView
    private lateinit var etPhoneNumber: EditText
    private lateinit var lvContacts: ListView
    private val allContacts = mutableListOf<ContactItem>()
    private val filteredContacts = mutableListOf<ContactItem>()
    private lateinit var contactsAdapter: ArrayAdapter<ContactItem>

    private val roleRequestLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) {
        updateRoleStatus()
    }

    private val callPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { isGranted ->
        if (isGranted) {
            val number = etPhoneNumber.text.toString().trim()
            if (number.isNotEmpty()) placeCall(number)
        } else {
            Toast.makeText(this, "Call lagane ke liye permission zaroori hai", Toast.LENGTH_SHORT).show()
        }
    }

    private val multiPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { permissions ->
        if (permissions[Manifest.permission.READ_CONTACTS] == true) {
            loadContacts()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        tvStatus = findViewById(R.id.tvStatus)
        etPhoneNumber = findViewById(R.id.etPhoneNumber)
        lvContacts = findViewById(R.id.lvContacts)
        val btnSetDefault = findViewById<Button>(R.id.btnSetDefault)
        val btnCall = findViewById<Button>(R.id.btnCall)

        contactsAdapter = ArrayAdapter(this, android.R.layout.simple_list_item_1, filteredContacts)
        lvContacts.adapter = contactsAdapter

        lvContacts.setOnItemClickListener { _, _, position, _ ->
            val contact = filteredContacts[position]
            checkPermissionAndCall(contact.number)
        }

        etPhoneNumber.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                filterContacts(s?.toString() ?: "")
            }
            override fun afterTextChanged(s: Editable?) {}
        })

        btnSetDefault.setOnClickListener {
            requestDefaultDialerRole()
        }

        btnCall.setOnClickListener {
            val input = etPhoneNumber.text.toString().trim()
            if (input.isEmpty()) {
                Toast.makeText(this, "Pehle phone number daalein", Toast.LENGTH_SHORT).show()
            } else {
                checkPermissionAndCall(input)
            }
        }

        requestAppPermissions()
        updateRoleStatus()
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.READ_CONTACTS)
            == PackageManager.PERMISSION_GRANTED
        ) {
            loadContacts()
        }
    }

    private fun requestAppPermissions() {
        val permissionsToRequest = mutableListOf<String>()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED
            ) {
                permissionsToRequest.add(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.READ_CONTACTS)
            != PackageManager.PERMISSION_GRANTED
        ) {
            permissionsToRequest.add(Manifest.permission.READ_CONTACTS)
        }
        if (permissionsToRequest.isNotEmpty()) {
            multiPermissionLauncher.launch(permissionsToRequest.toTypedArray())
        }
    }

    private fun loadContacts() {
        allContacts.clear()
        val projection = arrayOf(
            ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
            ContactsContract.CommonDataKinds.Phone.NUMBER
        )
        contentResolver.query(
            ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
            projection,
            null,
            null,
            ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME + " ASC"
        )?.use { cursor ->
            val nameIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME)
            val numIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.NUMBER)
            while (cursor.moveToNext()) {
                val name = cursor.getString(nameIdx) ?: "Unknown"
                val number = cursor.getString(numIdx)?.replace("\\s+".toRegex(), "") ?: continue
                allContacts.add(ContactItem(name, number))
            }
        }
        filterContacts(etPhoneNumber.text.toString())
    }

    private fun filterContacts(query: String) {
        filteredContacts.clear()
        if (query.isBlank()) {
            filteredContacts.addAll(allContacts)
        } else {
            val q = query.lowercase()
            filteredContacts.addAll(
                allContacts.filter {
                    it.name.lowercase().contains(q) || it.number.contains(q)
                }
            )
        }
        contactsAdapter.notifyDataSetChanged()
    }

    private fun checkPermissionAndCall(number: String) {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.CALL_PHONE)
            == PackageManager.PERMISSION_GRANTED
        ) {
            placeCall(number)
        } else {
            etPhoneNumber.setText(number)
            callPermissionLauncher.launch(Manifest.permission.CALL_PHONE)
        }
    }

    private fun placeCall(number: String) {
        val intent = Intent(Intent.ACTION_CALL).apply {
            data = Uri.parse("tel:$number")
        }
        startActivity(intent)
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
