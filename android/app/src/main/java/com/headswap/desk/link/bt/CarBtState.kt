package com.headswap.desk.link.bt

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import com.headswap.desk.link.car.CarMac

/**
 * Check whether the phone is connected to the car via Bluetooth (A2DP or HEADSET), using public APIs; the hidden `BluetoothDevice.isConnected`
 * is not used. Needed for the Bluetooth reconnection check: the car ACL may have arrived before we started listening for carlife.
 */
object CarBtState {
    private const val PROXY_TIMEOUT_MS = 2_000L
    private val PROFILES = intArrayOf(BluetoothProfile.A2DP, BluetoothProfile.HEADSET)

    /**
     * The [done] callback arrives on the main thread exactly once. [mac] is the selected car address; null (no car selected) means
     * any connected A2DP or HEADSET device qualifies. Return false if BLUETOOTH_CONNECT is missing or Bluetooth is off.
     */
    @SuppressLint("MissingPermission")
    fun check(ctx: Context, mac: String?, done: (Boolean) -> Unit) {
        val main = Handler(Looper.getMainLooper())
        val adapter = ctx.getSystemService(BluetoothManager::class.java)?.adapter
        val granted = Build.VERSION.SDK_INT < 31 || ctx.checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED
        if (adapter == null || !granted || !adapter.isEnabled) return done(false)
        try {
            if (mac == null) {      // address not needed: do not start a proxy
                return done(PROFILES.any { adapter.getProfileConnectionState(it) == BluetoothAdapter.STATE_CONNECTED })
            }
        } catch (_: SecurityException) {
            return done(false)
        }

        // only the main thread mutates state below: dispatch proxy callbacks via main.post
        var left = PROFILES.size
        var found = false
        var finished = false
        fun finish() {
            if (finished) return
            finished = true
            done(found)
        }
        fun oneDone(ok: Boolean) {
            if (ok) found = true
            if (--left == 0) finish()
        }
        main.postDelayed({ finish() }, PROXY_TIMEOUT_MS)      // the proxy may never connect
        for (profile in PROFILES) {
            val listener = object : BluetoothProfile.ServiceListener {
                override fun onServiceConnected(p: Int, proxy: BluetoothProfile) {
                    val ok = try {
                        proxy.connectedDevices.any { CarMac.same(it.address, mac) }
                    } catch (_: SecurityException) {
                        false
                    }
                    try {
                        adapter.closeProfileProxy(p, proxy)
                    } catch (_: Exception) {
                    }
                    main.post { oneDone(ok) }
                }

                override fun onServiceDisconnected(p: Int) {}
            }
            val asked = try {
                adapter.getProfileProxy(ctx.applicationContext, listener, profile)
            } catch (_: SecurityException) {
                false
            }
            if (!asked) oneDone(false)
        }
    }
}
