package com.headswap.desk.link.car

/** Pure car Bluetooth autostart logic without android.*: verified by JVM tests. */
object CarMac {
    /** Same address? Case insensitive (CDM returns lowercase MAC, BluetoothDevice uppercase); null never matches. */
    fun same(a: String?, b: String?): Boolean = a != null && b != null && a.equals(b, ignoreCase = true)
}

/**
 * Car disconnect debounce: the head unit emits ACL_DISCONNECTED/ACL_CONNECTED bursts on reconnection (Vezel log: five cycles in seven seconds),
 * so waiting must not stop immediately. [arm] starts or restarts the timer, [cancel] cancels it on ACL_CONNECTED,
 * [fire] checks whether the deadline has passed without cancellation; fires once. Single thread (main).
 */
class AutoOffDebounce(private val delayMs: Long, private val clock: () -> Long) {
    private var dueAt = -1L

    val pending: Boolean get() = dueAt >= 0

    fun arm() {
        dueAt = clock() + delayMs
    }

    fun cancel() {
        dueAt = -1L
    }

    fun fire(): Boolean {
        if (dueAt < 0 || clock() < dueAt) return false
        dueAt = -1L
        return true
    }
}

/** At most once per [intervalMs]: unrelated devices constantly send ACL events; avoid log spam. */
class MinInterval(private val intervalMs: Long, private val clock: () -> Long) {
    private var last = -1L

    fun tryAcquire(): Boolean {
        val now = clock()
        if (last >= 0 && now - last < intervalMs) return false
        last = now
        return true
    }
}

/** Security mode for joining the car network. Remember successful mode ([CarWifi.sec]); avoid further probing: one network, one MAC. */
object CarSecPolicy {
    fun first(remembered: String?, hasPass: Boolean): String = when {
        !hasPass -> "open"
        remembered == "wpa3" -> "wpa3"
        else -> "wpa2"
    }

    /** Retry WPA3 after WPA2 failure only if successful security mode is unknown (otherwise the car may simply be offline). */
    fun retryWpa3(remembered: String?, tried: String, hasPass: Boolean): Boolean =
        hasPass && tried == "wpa2" && remembered == null
}

/** Delay before requesting the car network while waiting for all six Wi-Fi channels (the head unit may join the phone network first). */
const val CAR_NET_DELAY_MS = 15_000L

/**
 * Car was connected (USB/wireless session or car network) within this interval: request its network immediately, without
 * [CAR_NET_DELAY_MS]. Cable unplugged or Wi-Fi lost: the car is nearby, so do not wait for it on the phone network (Pavel's log
 * 2026-10-17: 15 seconds of silence at every wired-to-wireless transition).
 */
const val CAR_RECENT_MS = 60_000L

/** Time allowed for system network discovery and approval; if unsuccessful, suggest manual Wi-Fi setup. */
const val CAR_NET_TIMEOUT_MS = 90_000L

/** Delay before suggesting Bluetooth reconnection when RFCOMM `carlife` receives no accept (head unit opens it only on BT connection). */
const val BT_HINT_MS = 15_000L

/** Wireless connection method of selected car; bound to its Bluetooth address (see CarProfile). */
enum class CarConnMode {
    UNKNOWN,
    /** Head unit sent TARGET_INFO over Bluetooth: Wi-Fi Direct, phone joins its group. */
    BT_CARLIFE,
    /** All six channels connected from peer on beacon subnet, without Wi-Fi Direct. */
    HOTSPOT,
}

/** Events determining the car network request lifecycle. */
enum class CarNetEvent { AUTO_OFF, STOP, USB_WINS, DESTROY, SESSION_START, SESSION_END }

/** Pure car network request logic without android.*: verified by JVM tests. */
object CarNetPolicy {
    /**
     * Request when the car network is configured, Wi-Fi waiting is active (automatic or manual), no session (USB or
     * wireless) or six-channel connection exists, no request is pending or issued, and at least [delayMs] has elapsed.
     * Do not request a network for a Wi-Fi Direct car ([wifiDirectCar]): phone joins head unit group, and the request interferes.
     */
    fun shouldRequest(
        carWifiSet: Boolean,
        autoOrManualWaiting: Boolean,
        sessionActive: Boolean,
        usbActive: Boolean,
        alreadyRequesting: Boolean,
        waitedMs: Long,
        sixOfSixReady: Boolean,
        wifiDirectCar: Boolean,
        delayMs: Long = CAR_NET_DELAY_MS,
    ): Boolean = carWifiSet && autoOrManualWaiting && !sessionActive && !usbActive && !alreadyRequesting &&
        !sixOfSixReady && !wifiDirectCar && waitedMs >= delayMs

    /**
     * Car network request delay: zero if connected within [CAR_RECENT_MS] ([sinceCarMs], null means never
     * connected) or selected car is connected via Bluetooth ([carBtNear]): it is nearby and active; waiting on the phone
     * network is unnecessary (Pavel 2026-10-18: first CarLife tile tap failed with not found during the 15-second wait).
     * Also zero if all six channels previously connected on this car network ([carNetProven]): the head unit provides its own Wi-Fi and does not
     * join the phone network; Bluetooth selection is not available to everyone (Pavel 2026-10-19: CDM failed, 15 seconds at every startup).
     */
    fun delayMs(sinceCarMs: Long?, carBtNear: Boolean = false, carNetProven: Boolean = false): Long =
        if (carBtNear || carNetProven || (sinceCarMs != null && sinceCarMs in 0 until CAR_RECENT_MS)) 0L else CAR_NET_DELAY_MS

    /**
     * Release network on stopping waiting, cable connection or service death. Do not release on wireless session start/end: the car
     * network carries its TCP, and waiting normally resumes on the same network after the session ends.
     */
    fun shouldRelease(event: CarNetEvent): Boolean = when (event) {
        CarNetEvent.AUTO_OFF, CarNetEvent.STOP, CarNetEvent.USB_WINS, CarNetEvent.DESTROY -> true
        CarNetEvent.SESSION_START, CarNetEvent.SESSION_END -> false
    }
}

/** Pure Bluetooth reconnection hint logic without android.*: verified by JVM tests. */
object BtReconnectHint {
    /**
     * Show when waiting without a session for [BT_HINT_MS] and the head unit has never connected to RFCOMM `carlife`, although
     * phone and car are connected via Bluetooth (Mazda opens carlife only at BT connection), and this car
     * has not previously connected via hotspot. Show once per wait. If head unit already sent TARGET_INFO ([targetInfoThisWait]),
     * it opened carlife, so Bluetooth reconnection is unnecessary.
     */
    fun shouldShow(
        waiting: Boolean,
        sessionActive: Boolean,
        waitedMs: Long,
        acceptsThisWait: Int,
        targetInfoThisWait: Boolean,
        carBtConnected: Boolean,
        mode: CarConnMode,
        alreadyShown: Boolean,
    ): Boolean = waiting && !sessionActive && waitedMs >= BT_HINT_MS && acceptsThisWait == 0 && !targetInfoThisWait &&
        carBtConnected && mode != CarConnMode.HOTSPOT && !alreadyShown
}
