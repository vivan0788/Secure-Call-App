package com.vivanx.securecallapp

import android.Manifest
import android.app.role.RoleManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.CallLog
import android.provider.ContactsContract
import android.text.Editable
import android.text.TextWatcher
import android.view.View
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ListView
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class ContactItem(val name: String, val number: String) {
    override fun toString(): String = "$name\n$number"
}

class MainActivity : AppCompatActivity() {

    private lateinit var tvDialDisplay: TextView
    private lateinit var tvStatus: TextView
    private lateinit var lvContacts: ListView
    private lateinit var lvRecents: ListView
    private lateinit var etSearchContact: EditText

    private val allContacts = mutableListOf<ContactItem>()
    private val filteredContacts = mutableListOf<ContactItem>()
    private lateinit var contactsAdapter: ArrayAdapter<ContactItem>

    private val recentCalls = mutableListOf<ContactItem>()
    private lateinit var recentsAdapter: ArrayAdapter<ContactItem>

    private var pendingCallNumber: String? = null

    private val roleRequestLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) {
        updateRoleStatus()
    }

    private val callPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { isGranted ->
        if (isGranted && !pendingCallNumber.isNullOrEmpty()) {
            placeCall(pendingCallNumber!!)
            pendingCallNumber = null
        } else {
            Toast.makeText(this, "Call lagane ke liye permission zaroori hai", Toast.LENGTH_SHORT).show()
        }
    }

    private val multiPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { permissions ->
        if (permissions[Manifest.permission.READ_CONTACTS] == true) loadContacts()
        if (permissions[Manifest.permission.READ_CALL_LOG] == true) loadRecents()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        val prefs = getSharedPreferences("secure_call_prefs", Context.MODE_PRIVATE)

        // Tabs & Nav Buttons
        val tabKeypad = findViewById<LinearLayout>(R.id.tabKeypad)
        val tabRecents = findViewById<LinearLayout>(R.id.tabRecents)
        val tabContacts = findViewById<LinearLayout>(R.id.tabContacts)
        val tabSettings = findViewById<LinearLayout>(R.id.tabSettings)

        val navKeypad = findViewById<Button>(R.id.navKeypad)
        val navRecents = findViewById<Button>(R.id.navRecents)
        val navContacts = findViewById<Button>(R.id.navContacts)
        val navSettings = findViewById<Button>(R.id.navSettings)

        fun selectTab(selected: View, selectedBtn: Button) {
            tabKeypad.visibility = View.GONE
            tabRecents.visibility = View.GONE
            tabContacts.visibility = View.GONE
            tabSettings.visibility = View.GONE
            selected.visibility = View.VISIBLE

            listOf(navKeypad, navRecents, navContacts, navSettings).forEach {
                it.setTextColor(0xFF8B949E.toInt())
            }
            selectedBtn.setTextColor(0xFF58A6FF.toInt())
        }

        navKeypad.setOnClickListener { selectTab(tabKeypad, navKeypad) }
        navRecents.setOnClickListener {
            selectTab(tabRecents, navRecents)
            loadRecents()
        }
        navContacts.setOnClickListener {
            selectTab(tabContacts, navContacts)
            loadContacts()
        }
        navSettings.setOnClickListener {
            selectTab(tabSettings, navSettings)
            updateRoleStatus()
        }

        // Keypad Setup
        tvDialDisplay = findViewById(R.id.tvDialDisplay)
        val digitMap = mapOf(
            R.id.btn0 to "0", R.id.btn1 to "1", R.id.btn2 to "2",
            R.id.btn3 to "3", R.id.btn4 to "4", R.id.btn5 to "5",
            R.id.btn6 to "6", R.id.btn7 to "7", R.id.btn8 to "8",
            R.id.btn9 to "9", R.id.btnStar to "*", R.id.btnHash to "#"
        )
        digitMap.forEach { (id, digit) ->
            findViewById<Button>(id).setOnClickListener {
                tvDialDisplay.append(digit)
            }
        }
        findViewById<Button>(R.id.btnBackspace).setOnClickListener {
            val txt = tvDialDisplay.text.toString()
            if (txt.isNotEmpty()) tvDialDisplay.text = txt.dropLast(1)
        }
        findViewById<Button>(R.id.btnDialCall).setOnClickListener {
            val num = tvDialDisplay.text.toString().trim()
            if (num.isNotEmpty()) checkPermissionAndCall(num)
            else Toast.makeText(this, "Pehle number dial karein", Toast.LENGTH_SHORT).show()
        }

        // Contacts Setup
        lvContacts = findViewById(R.id.lvContacts)
        etSearchContact = findViewById(R.id.etSearchContact)
        contactsAdapter = ArrayAdapter(this, android.R.layout.simple_list_item_1, filteredContacts)
        lvContacts.adapter = contactsAdapter
        lvContacts.setOnItemClickListener { _, _, position, _ ->
            checkPermissionAndCall(filteredContacts[position].number)
        }
        etSearchContact.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                filterContacts(s?.toString() ?: "")
            }
            override fun afterTextChanged(s: Editable?) {}
        })

        // Recents Setup
        lvRecents = findViewById(R.id.lvRecents)
        recentsAdapter = ArrayAdapter(this, android.R.layout.simple_list_item_1, recentCalls)
        lvRecents.adapter = recentsAdapter
        lvRecents.setOnItemClickListener { _, _, position, _ ->
            val rawNum = recentCalls[position].number.substringBefore(" ")
            checkPermissionAndCall(rawNum)
        }

        // Settings Setup
        tvStatus = findViewById(R.id.tvStatus)
        findViewById<Button>(R.id.btnSetDefault).setOnClickListener { requestDefaultDialerRole() }

        val switchLock = findViewById<Switch>(R.id.switchLockProtection)
        val switchHide = findViewById<Switch>(R.id.switchHideCaller)
        switchLock.isChecked = prefs.getBoolean("lock_protection", true)
        switchHide.isChecked = prefs.getBoolean("hide_caller", true)

        switchLock.setOnCheckedChangeListener { _, isChecked ->
            prefs.edit().putBoolean("lock_protection", isChecked).apply()
        }
        switchHide.setOnCheckedChangeListener { _, isChecked ->
            prefs.edit().putBoolean("hide_caller", isChecked).apply()
        }

        requestAppPermissions()
        updateRoleStatus()
        loadContacts()
        loadRecents()
    }

    private fun requestAppPermissions() {
        val list = mutableListOf<String>()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED)
                list.add(Manifest.permission.POST_NOTIFICATIONS)
        }
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.READ_CONTACTS) != PackageManager.PERMISSION_GRANTED)
            list.add(Manifest.permission.READ_CONTACTS)
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.READ_CALL_LOG) != PackageManager.PERMISSION_GRANTED)
            list.add(Manifest.permission.READ_CALL_LOG)
        if (list.isNotEmpty()) multiPermissionLauncher.launch(list.toTypedArray())
    }

    private fun loadContacts() {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.READ_CONTACTS) != PackageManager.PERMISSION_GRANTED) return
        allContacts.clear()
        val projection = arrayOf(
            ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
            ContactsContract.CommonDataKinds.Phone.NUMBER
        )
        contentResolver.query(
            ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
            projection, null, null,
            ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME + " ASC"
        )?.use { cursor ->
            val nameIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME)
            val numIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.NUMBER)
            while (cursor.moveToNext()) {
                val name = cursor.getString(nameIdx) ?: "Unknown"
                val num = cursor.getString(numIdx)?.replace("\\s+".toRegex(), "") ?: continue
                allContacts.add(ContactItem(name, num))
            }
        }
        filterContacts(etSearchContact.text.toString())
    }

    private fun filterContacts(query: String) {
        filteredContacts.clear()
        if (query.isBlank()) filteredContacts.addAll(allContacts)
        else {
            val q = query.lowercase()
            filteredContacts.addAll(allContacts.filter { it.name.lowercase().contains(q) || it.number.contains(q) })
        }
        contactsAdapter.notifyDataSetChanged()
    }

    private fun loadRecents() {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.READ_CALL_LOG) != PackageManager.PERMISSION_GRANTED) return
        recentCalls.clear()
        val sdf = SimpleDateFormat("dd MMM, hh:mm a", Locale.getDefault())
        val projection = arrayOf(
            CallLog.Calls.CACHED_NAME,
            CallLog.Calls.NUMBER,
            CallLog.Calls.TYPE,
            CallLog.Calls.DATE
        )
        contentResolver.query(
            CallLog.Calls.CONTENT_URI,
            projection, null, null,
            CallLog.Calls.DATE + " DESC"
        )?.use { cursor ->
            val nameIdx = cursor.getColumnIndex(CallLog.Calls.CACHED_NAME)
            val numIdx = cursor.getColumnIndex(CallLog.Calls.NUMBER)
            val typeIdx = cursor.getColumnIndex(CallLog.Calls.TYPE)
            val dateIdx = cursor.getColumnIndex(CallLog.Calls.DATE)
            var count = 0
            while (cursor.moveToNext() && count < 50) {
                val name = cursor.getString(nameIdx) ?: "Unknown"
                val num = cursor.getString(numIdx) ?: continue
                val type = when (cursor.getInt(typeIdx)) {
                    CallLog.Calls.INCOMING_TYPE -> "↙ Incoming"
                    CallLog.Calls.OUTGOING_TYPE -> "↗ Outgoing"
                    CallLog.Calls.MISSED_TYPE -> "✖ Missed"
                    else -> "Call"
                }
                val time = sdf.format(Date(cursor.getLong(dateIdx)))
                recentCalls.add(ContactItem("$name ($type)", "$num  •  $time"))
                count++
            }
        }
        recentsAdapter.notifyDataSetChanged()
    }

    private fun checkPermissionAndCall(number: String) {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.CALL_PHONE) == PackageManager.PERMISSION_GRANTED) {
            placeCall(number)
        } else {
            pendingCallNumber = number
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
            if (roleManager.isRoleAvailable(RoleManager.ROLE_DIALER) && !roleManager.isRoleHeld(RoleManager.ROLE_DIALER)) {
                roleRequestLauncher.launch(roleManager.createRequestRoleIntent(RoleManager.ROLE_DIALER))
            } else {
                Toast.makeText(this, "App pehle se Default Dialer hai!", Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun updateRoleStatus() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val roleManager = getSystemService(Context.ROLE_SERVICE) as RoleManager
            tvStatus.text = if (roleManager.isRoleHeld(RoleManager.ROLE_DIALER))
                "Status: Active (Default Dialer)" else "Status: Not Set as Default"
        }
    }
}
