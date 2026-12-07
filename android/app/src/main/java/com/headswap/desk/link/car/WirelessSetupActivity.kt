package com.headswap.desk.link.car

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.text.InputType
import android.widget.EditText
import android.widget.ScrollView
import android.widget.TextView
import com.headswap.desk.AppLocale
import com.headswap.desk.CarLifeState
import com.headswap.desk.dex.DesktopSetupViews

/** Configuration only. The foreground BridgeService owns all connection resources. */
class WirelessSetupActivity : Activity() {
    private lateinit var ui: DesktopSetupViews
    private lateinit var status: TextView
    private lateinit var selectedCar: TextView
    private lateinit var network: TextView
    private val main = Handler(Looper.getMainLooper())
    private var afterPermission: (() -> Unit)? = null
    private val refresh = object : Runnable {
        override fun run() { updateStatus(); main.postDelayed(this, 1000) }
    }

    override fun attachBaseContext(base: android.content.Context) = super.attachBaseContext(AppLocale.wrap(base))

    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        ui = DesktopSetupViews(this)
        val content = ui.column().apply { setPadding(ui.dp(16), ui.dp(16), ui.dp(16), ui.dp(24)) }
        val scroll = ScrollView(this).apply { setBackgroundColor(ui.background); addView(content) }
        setContentView(scroll)
        ui.button(content, "‹ Connection") { finish() }
        ui.text(content, "CarLife over Wi-Fi", 26f, true)
        ui.text(content, "For head units supporting wireless CarLife. HeadSwap activation is a separate step on the home screen.")
        val connection = ui.section(content, "Connection")
        ui.toggle(connection, "Wireless connection", WirelessPrefs(this).enabled) {
            WirelessPrefs(this).enabled = it
            updateStatus()
        }
        status = ui.text(connection, "")
        ui.button(connection, "Allow connection") { withPermissions { updateStatus() } }
        ui.button(connection, "Connect over Wi-Fi") { withPermissions { WirelessCarLife.startReady(this); updateStatus() } }
        ui.text(connection, "Enable Wi-Fi and Bluetooth on the phone. Open wireless CarLife on the head unit. Connection, video and audio use Wi-Fi.")
        ui.button(connection, "Open Wi-Fi") { startActivity(Intent(Settings.Panel.ACTION_WIFI)) }
        ui.button(connection, "Open Bluetooth") { startActivity(Intent(Settings.ACTION_BLUETOOTH_SETTINGS)) }

        val car = ui.section(content, "My head unit")
        selectedCar = ui.text(car, "")
        ui.text(car, "Select the paired Bluetooth device of the head unit. When it appears, HeadSwap can start connecting automatically if desktop access is active.")
        ui.button(car, "Select head unit") { withPermissions { CarPairing.start(this) } }
        ui.button(car, "Forget head unit") { CarPairing.forget(this); updateStatus() }

        val wifi = ui.section(content, "Head unit network")
        network = ui.text(wifi, "")
        ui.text(wifi, "Wi-Fi Direct is configured automatically through Bluetooth. If the head unit uses its own hotspot, specify its network. If it connects to the phone hotspot, enable that hotspot in Android settings.")
        ui.button(wifi, "Specify head unit network") { editNetwork() }
        ui.button(wifi, "Remove network") { CarWifi(this).clear(); updateStatus() }
        ui.text(content, "This mode requires wireless CarLife support on the head unit. Bluetooth alone is not sufficient.")
    }

    override fun onResume() { super.onResume(); main.removeCallbacks(refresh); main.post(refresh) }
    override fun onPause() { main.removeCallbacks(refresh); super.onPause() }

    private fun updateStatus() {
        if (!::status.isInitialized) return
        status.text = WirelessCarLife.unavailableReason(this) ?: when {
            CarLifeState.wirelessSession && CarLifeState.running -> "CarLife connected over Wi-Fi"
            CarLifeState.wireless != null -> CarLifeState.wireless
            else -> "Ready to connect"
        }
        selectedCar.text = CarProfile(this).let { it.btName ?: if (it.isSet) "Head unit selected" else "Head unit not selected yet" }
        network.text = CarWifi(this).ssid?.let { "Saved network: $it" } ?: "No manually configured network"
    }

    private fun withPermissions(action: () -> Unit) {
        if (!WirelessPrefs(this).enabled) {
            status.text = "Enable wireless connection first"
            return
        }
        val missing = WirelessCarLife.missingPermissions(this)
        if (missing.isEmpty()) { action(); return }
        afterPermission = action
        requestPermissions(missing.toTypedArray(), REQUEST_PERMISSIONS)
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode != REQUEST_PERMISSIONS) return
        val next = afterPermission
        afterPermission = null
        if (grantResults.isNotEmpty() && grantResults.all { it == PackageManager.PERMISSION_GRANTED } &&
            WirelessCarLife.missingPermissions(this).isEmpty()) next?.invoke()
        updateStatus()
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == CarPairing.REQ_CAR_PAIR) { CarPairing.onResult(this, resultCode, data); updateStatus() }
    }

    private fun editNetwork() {
        val saved = CarWifi(this)
        val box = ui.column().apply { setPadding(ui.dp(20), ui.dp(8), ui.dp(20), 0) }
        val name = EditText(this).apply {
            hint = "Head unit Wi-Fi network name"
            setSingleLine(true)
            setText(saved.ssid)
        }
        val password = EditText(this).apply {
            hint = "Password, empty for an open network"
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
            setSingleLine(true)
            isSaveEnabled = false
            setText(saved.pass)
        }
        box.addView(name); box.addView(password)
        val dialog = AlertDialog.Builder(this).setTitle("Head unit network").setView(box)
            .setPositiveButton("Save", null).setNegativeButton("Cancel", null).create()
        dialog.setOnShowListener {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                val ssid = name.text.toString()
                val pass = password.text.toString()
                if (ssid.isBlank() || ssid.toByteArray(Charsets.UTF_8).size > 32) {
                    name.error = "Enter a network name of up to 32 bytes"
                } else if (pass.isNotEmpty() && pass.length !in 8..63) {
                    password.error = "Password must contain 8–63 characters"
                } else {
                    saved.save(ssid, pass)
                    dialog.dismiss()
                    updateStatus()
                }
            }
        }
        dialog.show()
    }

    companion object { private const val REQUEST_PERMISSIONS = 196 }
}
