package com.headswap.desk.dex

import com.headswap.desk.link.ReceiverAudioCalibration
import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.content.res.ColorStateList
import android.graphics.Color
import android.hardware.usb.UsbManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.Settings
import android.text.Editable
import android.text.InputFilter
import android.text.InputType
import android.text.TextWatcher
import android.view.View
import android.view.WindowInsets
import android.widget.Button
import android.widget.FrameLayout
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.ScrollView
import android.widget.TextView
import com.headswap.desk.AppLog
import com.headswap.desk.BuildConfig
import com.headswap.desk.BridgeService
import com.headswap.desk.aa.AaPrefs
import com.headswap.desk.aa.DesktopGeometryPolicy
import com.headswap.desk.aa.DesktopResolution
import com.headswap.desk.CarLifeState
import com.headswap.desk.component.DesktopComponentEntry
import com.headswap.desk.component.DesktopComponents
import com.headswap.desk.MainActivity
import com.headswap.desk.ui.Actions
import com.headswap.desk.link.car.CarLifeConnectionMode
import com.headswap.desk.link.car.WirelessPrefs
import com.headswap.desk.link.car.WirelessCarLife
import com.headswap.desk.link.car.WirelessSetupActivity
import com.headswap.desk.ui.LogShare
import com.headswap.desk.update.ComponentPackages
import com.headswap.desk.update.ComponentUpdatesActivity
import com.headswap.desk.update.DesktopComponent
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.runBlocking
import rikka.shizuku.Shizuku

/** USB desktop setup; local ADB activation is a separate, explicit action. */
open class DexSetupActivity : Activity() {
    private lateinit var prefs: DexPrefs
    private val clusterPrefs by lazy { AaPrefs(this) }
    private lateinit var title: TextView
    private lateinit var hint: TextView
    private lateinit var progress: ProgressBar
    private lateinit var installedVersions: TextView
    private var driveDeckInstalled = false
    private lateinit var installProfileButton: Button
    private lateinit var connectionModeChoice: Button
    private lateinit var wirelessSetupButton: Button
    private var pairingPermissionAction: (() -> Unit)? = null
    private lateinit var initialSetupSection: LinearLayout
    private lateinit var activationStatus: TextView
    private lateinit var activationStatusHint: TextView
    private lateinit var activationProgress: ProgressBar
    private lateinit var initialSetupIntro: LinearLayout
    private lateinit var setupAccessButton: Button
    private lateinit var setupDoneButton: Button
    private var setupRequested = false
    private var phoneReplyAttempt: String? = null
    private lateinit var connectButton: Button
    private lateinit var connectButtonHint: TextView
    private lateinit var phoneActivationSection: LinearLayout
    private lateinit var computerActivationSection: LinearLayout
    private lateinit var computerActivationInstructions: TextView
    private lateinit var phoneActivationButton: Button
    private lateinit var cancelPhoneActivationButton: Button
    private lateinit var phonePairSection: LinearLayout
    private lateinit var phonePairCode: EditText
    private lateinit var phoneConnectSection: LinearLayout
    private lateinit var phoneConnectPort: EditText
    private lateinit var phoneActivationHint: TextView
    private lateinit var activationRepairSection: LinearLayout
    private lateinit var activationRepairHint: TextView
    private lateinit var activationRepairButton: Button
    private var phoneLaunchCommitted = false
    private var endingComputerAccess = false
    private var restoringDebugMode = false
    private var phoneStatusSeen = ""
    private var connectionButtonState = DesktopConnectionButtonPolicy.State.IDLE
    private lateinit var phoneScreenButton: Button
    private lateinit var phoneScreenHint: TextView
    private lateinit var phoneCurtainButton: Button
    private lateinit var idleModeChoice: Button
    private lateinit var idleTimeoutChoice: Button
    private var idleModeHelp = ""
    private val phoneIdle by lazy {
        PhoneScreenIdleController(this,
            isEnabled = { when (prefs.phoneIdleMode) {
                PhoneIdleMode.CURTAIN -> prefs.desktopPanelControl
                PhoneIdleMode.PANEL -> !CarLifePhoneIdleTimer.ownsPhysicalTimer && prefs.desktopPanelControl &&
                    (prefs.useShizuku || prefs.useDelegated && DelegatedPanelAccess.hasPermission(this))
                PhoneIdleMode.DISABLED -> false
            } },
            isConnected = { prefs.useDesktopService && !stopped && desktopIdleSessionReady() },
            prefersPhysicalOff = { prefs.phoneIdleMode == PhoneIdleMode.PANEL },
            requestPhysicalOff = {
                prefs.phoneIdleMode == PhoneIdleMode.PANEL && prefs.desktopPanelControl && desktopIdleSessionReady() &&
                    (prefs.useShizuku || prefs.useDelegated && DelegatedPanelAccess.isAvailable(this)) && runCatching {
                    startService(Intent(this, BridgeService::class.java).setAction(BridgeService.ACTION_PHONE_SCREEN_OFF)) != null
                }.getOrDefault(false)
            },
            panelBusy = { DexState.phoneScreenBusy }, panelOff = { DexState.phoneScreenOff })
    }
    private lateinit var desktopChoice: Button
    private lateinit var desktopChoiceHint: TextView
    private var selectedPanel: DesktopComponentEntry? = null
    private val profilePackageChange = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (DesktopComponent.entries.any { it.pkg == intent.data?.schemeSpecificPart }) renderInstalledVersions()
            if (intent.data?.schemeSpecificPart == selectedPanel?.packageName) {
                selectedPanel = DesktopComponents.selected(this@DexSetupActivity)
                renderAccessControls()
            }
        }
    }
    private val desktopProfileName: String get() = selectedPanel?.takeIf { prefs.desktopMode == DesktopModePolicy.ANDROID_DESKTOP }
        ?.let(DesktopProfilePicker::name) ?: DesktopModePolicy.label(prefs.desktopMode)
    private val desktopName: String get() = if (prefs.useDesktopService) desktopProfileName else "DeX"
    private lateinit var setup: LinearLayout
    private lateinit var shizukuSetup: LinearLayout
    private lateinit var shizukuHelp: TextView
    private lateinit var wizardComputerAction: Button
    private lateinit var shizukuGrantButton: Button
    private lateinit var shizukuManagerButton: Button
    private val ui by lazy { DesktopSetupViews(this) }
    private lateinit var homePage: ScrollView
    private lateinit var settingsPage: ScrollView
    private lateinit var settingsNavigator: DesktopSettingsNavigator
    private lateinit var activationAccessRow: DesktopSetupViews.PermissionRow
    private lateinit var appPermissionList: LinearLayout
    private val wizardStep get() = this is DesktopWizardActivationActivity
    private var wizardProfileAvailable = false
    private lateinit var noticesHint: TextView
    private lateinit var autoMusicChoice: DesktopSetupViews.Toggle
    private lateinit var imageSettings: LinearLayout
    private lateinit var audioSettings: LinearLayout
    private lateinit var phoneSettings: LinearLayout
    private lateinit var phoneControlDetails: LinearLayout
    private lateinit var accessChoice: Button
    private lateinit var adbOptions: Button
    private var manualAdbOpen = false
    private lateinit var adbAdvanced: LinearLayout
    private lateinit var finishComputerAccess: Button
    private lateinit var accessHint: TextView
    private lateinit var accessChangeHint: TextView
    private lateinit var densityChoice: Button
    private lateinit var resolutionChoice: Button
    private lateinit var fpsChoice: Button
    private var videoTuningHelp = ""
    private lateinit var usbAudioChoice: DesktopSetupViews.Toggle
    private lateinit var callControlsChoice: DesktopSetupViews.Toggle
    private var usbAudioHelp = ""
    private lateinit var usbAudioStatus: TextView
    private lateinit var panelControlChoice: DesktopSetupViews.Toggle
    private lateinit var navigationChoice: DesktopSetupViews.Toggle
    private lateinit var streetNamesChoice: DesktopSetupViews.Toggle
    private var panelControlHelp = ""
    private lateinit var panelControlStatus: TextView
    private var densityHelp = ""
    private lateinit var dpiAppsButton: Button
    private val densityPresets = listOf(0, 128, 160, 200)
    private lateinit var code: EditText
    private lateinit var host: EditText
    private lateinit var pairPort: EditText
    private lateinit var connectPort: EditText
    private lateinit var detail: TextView
    private val inputViews = mutableListOf<View>()
    private val main = Handler(Looper.getMainLooper())
    private val flow = DexSetupFlow()
    private var discovery: DexDiscovery? = null
    private var discoveryToken = -1L
    private var discoveryDeadline: Runnable? = null
    private var permissionAction: (() -> Unit)? = null
    private var visible = false
    private var receiverRegistered = false
    private val stopped: Boolean get() = Actions.isUsbAutoStartStopped()
    private var observedStop = false
    private var armed = false
    private var monitorBridge = false
    private var screenBusy = false
    private var retryUsbPermission = false
    private var deferredConnect = false
    private var restartAt = 0L
    private var bridgeStartedAt = 0L
    private var lastUsbScanAt = 0L
    private var applyingFields = false
    private var hostEdited = false
    private var pairPortEdited = false
    private var connectPortEdited = false
    private var lastDiscovery = ""
    private var lastError = ""
    private var applyingAccessChoice = false
    private var shizukuPermissionToken: Long? = null
    private var shizukuListenersRegistered = false
    private var launchInitialSetup = false
    private var activationStopPending = false
    private var setupResumeScheduled = false

    companion object {
        private const val REQUEST_SETTINGS_NOTIFICATIONS = DesktopPermissionList.REQUEST

        const val EXTRA_SHOW_ACTIVATION = "com.headswap.desk.SHOW_ACTIVATION"
        const val EXTRA_COMPUTER_ACTIVATION = "com.headswap.desk.COMPUTER_ACTIVATION"
        const val EXTRA_SHOW_PERMISSIONS = "com.headswap.desk.SHOW_PERMISSIONS"
        const val EXTRA_RETURN_TO_SETUP = "com.headswap.desk.RETURN_TO_SETUP"
        private const val REQUEST_NETWORK = 2
        private const val REQUEST_PAIRING_NOTIFICATIONS = 21
        private const val REQUEST_CALL_CONTROLS = 22
        private const val REQUEST_SHIZUKU = 1005
        private const val DISCOVERY_TIMEOUT_MS = 12_000L
        // Survives Activity recreation: returning to the app cannot start a second ADB worker.
        private val workerBusy = AtomicBoolean(false)
        private val worker = Executors.newSingleThreadExecutor { r -> Thread(r, "dex-setup").apply { isDaemon = true } }
    }

    private val refresh = object : Runnable {
        override fun run() {
            if (!visible) return
            phoneIdle.refresh()
            if (activationStopPending || permissionAction != null) {
                renderAccessControls()
                main.postDelayed(this, 500)
                return
            }
            if (observePhoneActivation()) {
                main.postDelayed(this, 500)
                return
            }
            if (intent.getBooleanExtra(EXTRA_RETURN_TO_SETUP, false)) {
                renderAccessControls()
                main.postDelayed(this, 500)
                return
            }
            if (!WirelessCarLife.preferUsb(this@DexSetupActivity)) {
                continuePendingConnection()
                when {
                    stopped -> {
                        observedStop = true
                        cancelContinuation()
                        showState("Stopped", "Select Connect to start a wireless connection.")
                    }
                    desktopConnectionReady() -> showState("$desktopName connected", "Video is being sent to CarLife. ${DesktopAudioState.status}" + lockIsolationHint())
                    BridgeService.alive -> showState("Connecting over Wi-Fi…", CarLifeState.status, busy = true)
                    workerBusy.get() || permissionAction != null || shizukuPermissionToken != null ||
                        flow.phase in setOf(DexSetupFlow.Phase.FIND_PAIRING, DexSetupFlow.Phase.PAIRING,
                            DexSetupFlow.Phase.FIND_CONNECT, DexSetupFlow.Phase.PROBING, DexSetupFlow.Phase.ACTIVATING) -> Unit
                    !DesktopAccess.isReadyForProjection(this@DexSetupActivity) -> showAccessSetup()
                    else -> { armed = false; monitorBridge = false; showState("Ready for Wi-Fi CarLife", CarLifeState.status) }
                }
                renderAccessControls()
                main.postDelayed(this, 500)
                return
            }
            Actions.observeUsbConnection(this@DexSetupActivity)
            if (stopped) {
                observedStop = true
                cancelContinuation()
                showState("Stopped", "Reconnect USB or select Connect.")
                main.postDelayed(this, 500)
                return
            }
            if (WirelessPrefs(this@DexSetupActivity).mode == CarLifeConnectionMode.USB && Actions.isUsbDetachedIdle()) {
                showUsbDetached()
                renderAccessControls()
                main.postDelayed(this, 500)
                return
            }
            if (observedStop) {
                observedStop = false
                if (prefs.useDesktopService) beginConnect(explicit = false)
            }
            val now = SystemClock.elapsedRealtime()
            continuePendingConnection()
            if (!stopped && restartAt == 0L && (monitorBridge || BridgeService.alive)) {
                monitorBridge = true
                when {
                    DexState.error != null -> {
                        lastError = DexState.error.orEmpty()
                        armed = false
                        showState("Desktop did not start", "$lastError\n\nSelect Connect to retry. If the error persists, send the log.")
                    }
                    desktopConnectionReady() -> showState("$desktopName connected",
                        "Desktop video is being sent to CarLife. " + (if (prefs.usbPlaybackAudio)
                            DesktopAudioState.status else "Audio remains on the phone's normal output.") + lockIsolationHint())
                    DexState.running && CarLifeState.running -> showState("Waiting for CarLife…",
                        "The head unit is not yet receiving video. Open CarLife or stop the connection.", busy = true)
                    Actions.lastUsbResult.state == Actions.UsbScanState.FAILED && !BridgeService.alive -> {
                        armed = false
                        lastError = Actions.lastUsbResult.detail.orEmpty()
                        showState("USB connection failed", "Reconnect the cable and select Connect.")
                    }
                    Actions.lastUsbResult.state == Actions.UsbScanState.WAITING_FOR_ACCESSORY -> {
                        showUsbResult(Actions.lastUsbResult)
                    }
                    bridgeStartedAt != 0L && now - bridgeStartedAt > 40_000 -> {
                        armed = false
                        showState("Desktop video did not appear", "Select Connect to retry or send the log.")
                    }
                    BridgeService.alive -> showState("Starting $desktopName…", "Waiting for the CarLife connection and phone video.", busy = true)
                }
            }
            // This only checks USB, never ADB. The USB gate deduplicates permission dialogs/starts.
            if (armed && !screenBusy && !CarLifeState.running && !monitorBridge && now - lastUsbScanAt >= 1_500) {
                scanUsb(retryPermission = false)
            }
            detail.updateText(buildString {
                if (lastDiscovery.isNotBlank()) append(lastDiscovery).append('\n')
                if (lastError.isNotBlank()) append(lastError).append('\n')
                append("Desktop: ").append(DexState.status)
                append("\nCarLife: ").append(CarLifeState.status)
            })
            renderAccessControls()
            main.postDelayed(this, 500)
        }
    }

    private val shizukuReceived = Shizuku.OnBinderReceivedListener {
        main.post {
            if (visible && !stopped && prefs.useShizuku && !screenBusy && !armed && !BridgeService.alive) {
                beginConnect(explicit = false)
            }
        }
    }
    private val shizukuDead = Shizuku.OnBinderDeadListener {
        main.post {
            if (!isDestroyed && prefs.useShizuku) {
                cancelContinuation()
                Actions.stopBridge(this, userInitiated = false)
                if (visible && !stopped) showShizukuSetup(DexPrivilegeAccess.status(this))
            }
        }
    }
    private val shizukuPermissionResult = Shizuku.OnRequestPermissionResultListener { requestCode, grantResult ->
        main.post {
            val token = shizukuPermissionToken
            if (requestCode != REQUEST_SHIZUKU || token == null || token != flow.token ||
                !visible || isDestroyed || stopped || !prefs.useShizuku) return@post
            shizukuPermissionToken = null
            if (grantResult == PackageManager.PERMISSION_GRANTED && DexPrivilegeAccess.isReady(this)) {
                readyWithDesktop()
            } else {
                showShizukuSetup(DexPrivilegeAccess.status(this), denied = true)
            }
        }
    }

    private val usbReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            when (intent.action) {
                MainActivity.ACTION_PERMISSION -> Actions.handleUsbPermissionResult(context, intent)?.let {
                    if (visible && !stopped) showUsbResult(it)
                }
                UsbManager.ACTION_USB_ACCESSORY_ATTACHED -> if (visible) usbAttached()
            }
        }
    }

    // API 30–32 have no NOT_EXPORTED contract; USB grant callbacks also verify a nonce and UsbManager permission.
    @android.annotation.SuppressLint("UnspecifiedRegisterReceiverFlag")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        AppLog.init(this)
        prefs = DexPrefs(this)
        launchInitialSetup = savedInstanceState == null && prefs.initialSetupAutoPending &&
            !prefs.initialSetupCompleted && !intent.getBooleanExtra(EXTRA_SHOW_ACTIVATION, false) &&
            !intent.getBooleanExtra(EXTRA_SHOW_PERMISSIONS, false) &&
            !intent.getBooleanExtra(EXTRA_RETURN_TO_SETUP, false)
        prefs.enabled = true
        setupRequested = savedInstanceState?.getBoolean("setup_requested") == true || intent.getBooleanExtra(EXTRA_SHOW_ACTIVATION, false)
        manualAdbOpen = savedInstanceState?.getBoolean("manual_adb_open") == true
        buildView()
        openSettings(savedInstanceState?.getBoolean("settings_open") == true)
        settingsNavigator.restore(savedInstanceState)
        if (savedInstanceState == null) {
            if (intent.getBooleanExtra(EXTRA_SHOW_PERMISSIONS, false)) openPermissionSettings()
            else if (setupRequested) openActivationSetup()
        }
        if (savedInstanceState != null && homePage.visibility == View.VISIBLE) {
            val y = savedInstanceState.getInt("page_scroll")
            homePage.post { homePage.scrollTo(0, y) }
        }
        if (intent.getBooleanExtra(EXTRA_COMPUTER_ACTIVATION, false)) homePage.post { showComputerActivationHelp() }
        Shizuku.addBinderReceivedListenerSticky(shizukuReceived)
        Shizuku.addBinderDeadListener(shizukuDead)
        Shizuku.addRequestPermissionResultListener(shizukuPermissionResult)
        shizukuListenersRegistered = true
        val usbFilter = IntentFilter().apply {
            addAction(MainActivity.ACTION_PERMISSION)
            addAction(UsbManager.ACTION_USB_ACCESSORY_ATTACHED)
        }
        if (Build.VERSION.SDK_INT >= 33) registerReceiver(usbReceiver, usbFilter, Context.RECEIVER_NOT_EXPORTED)
        else @Suppress("DEPRECATION") registerReceiver(usbReceiver, usbFilter)
        receiverRegistered = true

    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (intent.getBooleanExtra(EXTRA_SHOW_ACTIVATION, false)) {
            setupRequested = true
            openActivationSetup()
        }
        if (intent.getBooleanExtra(EXTRA_SHOW_PERMISSIONS, false)) openPermissionSettings()
        if (intent.getBooleanExtra(EXTRA_COMPUTER_ACTIVATION, false)) showComputerActivationHelp()
        if (intent.action == UsbManager.ACTION_USB_ACCESSORY_ATTACHED && visible) usbAttached()
    }

    override fun onStart() {
        super.onStart()
        registerReceiver(profilePackageChange, IntentFilter().apply {
            addAction(Intent.ACTION_PACKAGE_ADDED)
            addAction(Intent.ACTION_PACKAGE_CHANGED)
            addAction(Intent.ACTION_PACKAGE_REMOVED)
            addAction(Intent.ACTION_PACKAGE_REPLACED)
            addDataScheme("package")
        }, Context.RECEIVER_NOT_EXPORTED)
        visible = true
        if (launchInitialSetup) {
            launchInitialSetup = false
            startActivity(Intent(this, DesktopOnboardingActivity::class.java))
            return
        }
        Actions.observeUsbConnection(this)
        main.post(refresh)
        if (intent.getBooleanExtra(EXTRA_RETURN_TO_SETUP, false) && !setupRequested) return
        if (observePhoneActivation(force = true)) return
        when {
            setupRequested && prefs.useDelegated && !DelegatedDesktopAccess.isReady(this) -> showDelegatedSetup()
            stopped -> showState("Stopped", "Reconnect USB or select Connect.")
            WirelessPrefs(this).mode == CarLifeConnectionMode.USB && Actions.isUsbDetachedIdle() -> showUsbDetached()
            BridgeService.alive && CarLifeState.running -> { armed = true; monitorBridge = true; bridgeStartedAt = SystemClock.elapsedRealtime() }
            prefs.useDesktopService -> beginConnect(explicit = false)
            workerBusy.get() -> {
                deferredConnect = true
                showState("Finishing the previous check…", "The connection will continue automatically.", busy = true)
            }
            prefs.hasPaired -> beginConnect(explicit = false)
            else -> showSetup()
        }
    }

    override fun onStop() {
        unregisterReceiver(profilePackageChange)
        visible = false
        activationStopPending = false
        main.removeCallbacks(refresh)
        cancelContinuation()
        code.text.clear()
        phonePairCode.text.clear()
        super.onStop()
    }

    override fun onResume() {
        super.onResume()
        selectedPanel = DesktopComponents.selected(this)
        renderInstalledVersions()
        if (wizardStep) wizardProfileAvailable = DesktopOnboardingActivity.profileAvailable(this, prefs)
        refreshPermissionList()
        renderAccessControls()
        navigationChoice.control.isChecked = clusterPrefs.metaNavi
        streetNamesChoice.control.isChecked = clusterPrefs.metaNaviStreetNames
        phoneIdle.onStart()
    }

    override fun onPause() {
        phoneIdle.onStop()
        super.onPause()
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (::prefs.isInitialized) phoneIdle.onFocusChanged(hasFocus)
    }

    override fun onUserInteraction() {
        super.onUserInteraction()
        if (::prefs.isInitialized) phoneIdle.onUserInteraction()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        val settingsOpen = settingsPage.visibility == View.VISIBLE
        outState.putBoolean("settings_open", settingsOpen)
        settingsNavigator.save(outState)
        outState.putInt("page_scroll", if (settingsOpen) settingsPage.scrollY else homePage.scrollY)
        outState.putBoolean("manual_adb_open", manualAdbOpen)
        outState.putBoolean("setup_requested", setupRequested)
        super.onSaveInstanceState(outState)
    }

    override fun onDestroy() {
        closeDiscovery()
        if (shizukuListenersRegistered) {
            Shizuku.removeBinderReceivedListener(shizukuReceived)
            Shizuku.removeBinderDeadListener(shizukuDead)
            Shizuku.removeRequestPermissionResultListener(shizukuPermissionResult)
        }
        if (receiverRegistered) unregisterReceiver(usbReceiver)
        super.onDestroy()
    }

    private fun buildView() {
        val frame = FrameLayout(this).apply { setBackgroundColor(ui.background) }
        window.setDecorFitsSystemWindows(false)
        frame.setOnApplyWindowInsetsListener { view, insets ->
            val bars = insets.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.ime() or WindowInsets.Type.displayCutout())
            view.setPadding(bars.left, bars.top, bars.right, bars.bottom)
            insets
        }
        fun page(content: LinearLayout): ScrollView = ScrollView(this).apply {
            isFillViewport = true
            content.setPadding(dp(16), dp(12), dp(16), dp(20))
            content.isFocusableInTouchMode = true
            addView(content)
            frame.addView(this, FrameLayout.LayoutParams(-1, -1))
        }
        val home = ui.column()
        val settings = ui.column()
        homePage = page(home)
        settingsPage = page(settings)
        setContentView(frame)

        val header = LinearLayout(this).apply {
            gravity = android.view.Gravity.CENTER_VERTICAL
            home.addView(this, LinearLayout.LayoutParams(-1, -2))
        }
        ui.brand(header, 48)
        ui.text(header, "DriveBridge", 23f, true).layoutParams = LinearLayout.LayoutParams(0, -2, 1f)
        ui.button(header, "Settings") { openSettings(true) }.layoutParams = LinearLayout.LayoutParams(-2, -2)
        installedVersions = ui.text(home, "", 12f)
        renderInstalledVersions()
        initialSetupSection = ui.section(home)
        ui.text(initialSetupSection, "Initial setup", 18f, true)
        initialSetupIntro = ui.group(initialSetupSection)
        ui.text(initialSetupIntro, "Three short steps: DriveDeck, permissions and activation. Complete setup before connecting to the head unit for the first time.", 14f)
        ui.button(initialSetupIntro, "Set up application") {
            startActivity(Intent(this, DesktopOnboardingActivity::class.java))
        }
        settingsNavigator = DesktopSettingsNavigator(ui, settingsPage, settings) {
            if (wizardStep) returnToWizardPermissions() else if (intent.getBooleanExtra(EXTRA_RETURN_TO_SETUP, false)) finish() else openSettings(false)
        }
        val activation = settingsNavigator.subpage("activation", "Activation", "")
        if (wizardStep) ui.text(activation, "Initial setup · 3 of 3", 14f)
        activationStatus = ui.text(activation, "", 20f, true).apply { accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_POLITE }
        activationStatusHint = ui.text(activation, "", 14f)
        activationProgress = ProgressBar(this).apply {
            visibility = View.GONE
            activation.addView(this, LinearLayout.LayoutParams(dp(28), dp(28)))
        }
        val connection = ui.section(home, "Connection")
        title = ui.text(connection, "Ready for setup", 22f, true)
        hint = ui.text(connection, "", 15f)
        accessHint = ui.text(connection, "", 13f)
        progress = ProgressBar(this).apply {
            visibility = View.GONE
            connection.addView(this, LinearLayout.LayoutParams(dp(28), dp(28)))
        }
        connectButton = ui.button(connection, "Connect") {
            // Honor the action the user saw, even if USB disconnected since the last refresh.
            if (connectionButtonState.stopsSession) stop() else beginConnect(explicit = true)
        }
        connectButtonHint = ui.text(connection, "Select again to cancel the connection.", 13f).apply { visibility = View.GONE }
        phoneScreenButton = ui.button(connection, "Turn off phone panel") { togglePhoneScreen() }
        phoneCurtainButton = ui.button(connection, "Turn off phone screen") {
            phoneIdle.showNow(manualCurtain = true)
        }
        phoneScreenHint = ui.text(connection, "", 13f)
        setupAccessButton = ui.button(connection, "Activate") { openActivationSetup() }

        val profile = ui.section(home, "Profile")
        desktopChoice = ui.button(profile, "Profile: $desktopProfileName ▾") {
            if (!accessChoiceLocked()) DesktopProfilePicker.show(this, prefs.desktopMode, { !accessChoiceLocked() }, ::selectDesktopProfile)
        }.apply { setTextColor(Color.WHITE) }
        desktopChoiceHint = ui.text(profile, "", 13f)
        installProfileButton = ui.button(profile, "Install DriveDeck for DriveBridge") {
            startActivity(Intent(this, ComponentUpdatesActivity::class.java))
        }
        val transport = ui.section(home, "Connection type")
        connectionModeChoice = ui.button(transport, "") {
            if (!accessChoiceLocked()) {
                val wireless = WirelessPrefs(this)
                val choices = CarLifeConnectionMode.entries.toTypedArray()
                AlertDialog.Builder(this).setTitle("Connection type")
                    .setSingleChoiceItems(arrayOf("USB", "Wi-Fi", "Automatic"), choices.indexOf(wireless.mode)) { dialog, index ->
                        dialog.dismiss()
                        if (!accessChoiceLocked()) wireless.mode = choices[index]
                        renderAccessControls()
                    }.setNegativeButton("Cancel", null).show()
            }
        }
        wirelessSetupButton = ui.button(transport, "Set up wireless head unit") {
            startActivity(Intent(this, WirelessSetupActivity::class.java))
        }
        ui.text(transport, "Automatic: USB when a cable is connected; otherwise use the configured wireless head unit.", 13f)
        accessChoice = ui.button(activation, "") { chooseAccessMode() }
        accessChangeHint = ui.text(activation, "", 13f)
        phoneActivationSection = ui.group(activation)
        ui.text(phoneActivationSection,
            "Connect the phone to Wi-Fi and enable Wireless debugging in Developer options. On first launch, open Pair device with pairing code. Enter the six digits here or in the DriveBridge notification; keep the code window open.", 14f)
        phoneActivationHint = ui.text(phoneActivationSection, "", 14f)
        phonePairSection = ui.group(phoneActivationSection).apply { visibility = View.GONE }
        ui.text(phonePairSection, "Android displays the code under Wireless debugging → Pair device with pairing code. Keep that window open and reply in the DriveBridge notification. To enter it here, use split screen. A Wi-Fi connection alone is not sufficient.", 13f)
        phonePairCode = field(phonePairSection, "Six-digit code", "", 1005, secret = true, legacyBusyControl = false)
        phoneConnectSection = ui.group(phoneActivationSection).apply { visibility = View.GONE }
        ui.text(phoneConnectSection, "Already paired but activation cannot find the phone? Close the pairing code window. On the main Wireless debugging screen, find IP address & port and enter only that port below.", 13f)
        phoneConnectPort = field(phoneConnectSection, "Main debugging screen port", "", 1006, legacyBusyControl = false)
        ui.button(phoneConnectSection, "Retry saved connection") {
            if (PhonePairingService.submitConnectPort(phoneConnectPort.text.toString())) {
                phoneConnectPort.text.clear()
                phoneConnectPort.error = null
                android.widget.Toast.makeText(this, "Checking saved connection", android.widget.Toast.LENGTH_SHORT).show()
            } else {
                phoneConnectPort.error = "Enter the main debugging port (not the pairing port) during activation."
            }
        }
        phoneActivationButton = ui.button(phoneActivationSection, "Activate") {
            if (PhonePairingService.replyAttempt() != null) beginPhonePair() else beginPhoneActivation()
        }
        cancelPhoneActivationButton = ui.button(phoneActivationSection, "Cancel activation") {
            PhonePairingService.snapshot.attempt?.let { PhonePairingService.cancel(this, it) }
            renderAccessControls()
        }
        computerActivationSection = ui.group(activation)
        computerActivationInstructions = ui.text(computerActivationSection, "", 14f).apply { setTextIsSelectable(true) }
        ui.text(computerActivationSection,
            "The commands grant application access. On Android 17, automatic recovery after USB reconnection also requires Wi-Fi activation: the computer key does not replace DriveBridge's own pairing.", 13f)
        if (wizardStep) {
            ui.text(computerActivationSection, "The button below copies the computer commands. Run them in a terminal and finish setup here.", 13f)
            wizardComputerAction = ui.button(computerActivationSection, "Activate") {
                val guide = DesktopActivationGuide.instructions(prefs.usbPlaybackAudio, prefs.desktopPanelControl)
                getSystemService(android.content.ClipboardManager::class.java)
                    .setPrimaryClip(android.content.ClipData.newPlainText("DriveBridge activation", guide))
                android.widget.Toast.makeText(this, "Instructions and commands copied", android.widget.Toast.LENGTH_SHORT).show()
            }
        }
        ui.button(computerActivationSection, "Download Android Platform Tools") {
            runCatching { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(DesktopActivationGuide.PLATFORM_TOOLS_URL))) }
                .onFailure { android.widget.Toast.makeText(this, "Open developer.android.com/tools/releases/platform-tools", android.widget.Toast.LENGTH_LONG).show() }
        }
        shizukuSetup = ui.group(activation).apply { visibility = View.GONE }

        shizukuHelp = ui.text(shizukuSetup, "Start Shizuku and grant DriveBridge access once. While Shizuku is running, connect CarLife using the selected method. Restart the service after rebooting the phone.")
        shizukuManagerButton = ui.button(shizukuSetup, "Open Shizuku") { openShizuku() }
        shizukuGrantButton = ui.button(shizukuSetup, "Grant Shizuku access") { beginShizuku(explicit = true) }

        setup = ui.group(activation)
        ui.text(setup, "DeX pairing over ADB", 16f, true)
        ui.text(setup, "Enable Wi-Fi and wireless debugging. Open Settings and DriveBridge in split screen, then choose Pair device with pairing code in the debugging settings.")
        ui.text(setup, "Keep the code window open until completion. Only the code is required here; the application discovers the phone automatically.", 14f, true)
        ui.button(setup, "Open debugging settings") { withNetworkPermission { openDebugSettings() } }
        code = field(setup, "Six-digit code", "", 1003, secret = true)
        ui.button(setup, "Pair and connect") { beginPair(manual = false) }.also(inputViews::add)

        adbOptions = ui.button(activation, "Enter address and ports manually") {
            manualAdbOpen = !manualAdbOpen
            renderAccessControls()
        }
        adbAdvanced = ui.group(activation)
        ui.text(adbAdvanced, "These fields are normally unnecessary. Enter this phone's details from the debugging settings manually here if needed.", 13f)
        host = field(adbAdvanced, "This phone's IP address", prefs.host, 1004, address = true)
        pairPort = field(adbAdvanced, "Port from code window", "", 1002).apply { isSaveEnabled = false }
        connectPort = field(adbAdvanced, "Port from main debugging screen", prefs.connectPort.takeIf { it > 0 }?.toString().orEmpty(), 1001)
        ui.button(adbAdvanced, "Check manually") {
            val endpoint = manualEndpoint(connectPort) ?: return@button
            withNetworkPermission(endpoint.host) {
                if (!canBeginWork()) return@withNetworkPermission
                prepareAttempt(explicit = true)
                execute(flow.beginConnect(manual = endpoint))
            }
        }.also(inputViews::add)
        ui.button(adbAdvanced, "Pair using specified port") {
            setup.visibility = View.VISIBLE
            beginPair(manual = true)
        }.also(inputViews::add)
        ui.button(adbAdvanced, "Set up pairing again") {
            cancelContinuation()
            showSetup()
        }.also(inputViews::add)
        ui.button(adbAdvanced, "Open debugging settings") { withNetworkPermission { openDebugSettings() } }

        setupDoneButton = ui.button(activation, "Home screen") {
            if (wizardStep) {
                wizardProfileAvailable = DesktopOnboardingActivity.profileAvailable(this, prefs)
                if (wizardCanFinish()) {
                    prefs.initialSetupCompleted = true
                    prefs.initialSetupAutoPending = false
                    prefs.initialSetupInProgress = false
                    finish()
                } else renderAccessControls()
                return@button
            }
            if (intent.getBooleanExtra(EXTRA_RETURN_TO_SETUP, false)) {
                finish()
                return@button
            }
            setupRequested = false
            openSettings(false)
            renderAccessControls()
        }
        if (wizardStep) ui.button(activation, "Close setup") {
            prefs.initialSetupInProgress = false
            finish()
        }
        finishComputerAccess = ui.button(activation, "End access and close DriveBridge") {
            finishActivationForBackendChange()
        }
        activationRepairSection = ui.section(activation, "Activation setup incomplete").apply { visibility = View.GONE }
        activationRepairHint = ui.text(activationRepairSection, "")
        activationRepairButton = ui.button(activationRepairSection, "Repair activation setup") { confirmRestoreDebugMode() }
        detail = ui.text(adbAdvanced, "", 12f).apply { setTextIsSelectable(true) }
        watch(host) { hostEdited = true }
        watch(pairPort) { pairPortEdited = true }
        watch(connectPort) { connectPortEdited = true }
        setup.visibility = if (prefs.useDesktopService || prefs.hasPaired) View.GONE else View.VISIBLE

        buildDisplaySettings()
        buildOutputSettings()
        buildPermissionSettings()
        val components = settingsNavigator.block("DriveBridge components")
        ui.button(components, "Install and update components") {
            startActivity(Intent(this, com.headswap.desk.update.ComponentUpdatesActivity::class.java))
        }
        val maintenance = settingsNavigator.block("Maintenance")
        ui.button(maintenance, "Repeat initial setup") {
            prefs.initialSetupInProgress = false
            setupResumeScheduled = false
            startActivity(Intent(this, DesktopOnboardingActivity::class.java))
        }
        ui.button(maintenance, "Send log") { LogShare.shareLog(this) }
        renderAccessControls()
    }

    private fun buildDisplaySettings() {
        imageSettings = settingsNavigator.block("Video settings")
        resolutionChoice = ui.button(imageSettings, "") {
            if (!accessChoiceLocked()) {
                val values = DesktopResolution.entries
                android.app.AlertDialog.Builder(this).setTitle("Head unit screen resolution")
                    .setSingleChoiceItems(values.map { it.title }.toTypedArray(), values.indexOf(prefs.desktopResolution)) { dialog, index ->
                        dialog.dismiss()
                        if (!accessChoiceLocked()) {
                            if (values[index] == DesktopResolution.CUSTOM) showCustomResolution()
                            else prefs.desktopResolution = values[index]
                        }
                        renderAccessControls()
                    }.setNegativeButton("Cancel", null).show()
            }
        }
        densityChoice = ui.button(imageSettings, "") {
            if (!accessChoiceLocked()) {
                val densityValues = (densityPresets + prefs.desktopDensity).distinct()
                android.app.AlertDialog.Builder(this).setTitle("Head unit interface size")
                    .setSingleChoiceItems((densityValues.map { if (it == 0) "Auto — based on selected resolution" else "$it DPI" } + "Custom size…").toTypedArray(),
                        densityValues.indexOf(prefs.desktopDensity)) { dialog, index ->
                        dialog.dismiss()
                        if (!accessChoiceLocked()) {
                            if (index == densityValues.size) showCustomDensity()
                            else prefs.desktopDensity = densityValues[index]
                        }
                        renderAccessControls()
                    }.setNegativeButton("Cancel", null).show()
            }
        }
        fpsChoice = ui.button(imageSettings, "") {
            if (!accessChoiceLocked()) {
                val values = (listOf(1, 2, 4, 6, 8, 12, 16, 20) + prefs.desktopBitrateMbps).distinct().sorted()
                AlertDialog.Builder(this).setTitle("Video bitrate")
                    .setSingleChoiceItems((values.map { "$it Mbps" } + "Custom bitrate…").toTypedArray(),
                        values.indexOf(prefs.desktopBitrateMbps)) { dialog, index ->
                        dialog.dismiss()
                        if (!accessChoiceLocked()) {
                            if (index == values.size) showCustomBitrate()
                            else prefs.desktopBitrateMbps = values[index]
                        }
                        renderAccessControls()
                    }.setNegativeButton("Cancel", null).show()
            }
        }
        ui.help(resolutionChoice, "Head unit screen resolution") { densityHelp }
        ui.help(densityChoice, "Head unit interface size") {
            "The selected DPI sets the interface size on the head unit. Phone screen scaling is preserved.\n\n$densityHelp"
        }
        ui.help(fpsChoice, "Video bitrate") { videoTuningHelp }
        dpiAppsButton = ui.button(imageSettings, "Correct application DPI") {
            startActivity(Intent(this, DpiCorrectionActivity::class.java))
        }
        ui.help(dpiAppsButton, "Correct application DPI") {
            "Select applications that require separate scaling correction. It applies in Android Desktop and DriveDeck on the next connection. Phone screen scaling is preserved."
        }
    }

    /** Local installed package versions only; never called from the periodic status renderer. */
    private fun renderInstalledVersions() {
        driveDeckInstalled = runCatching { ComponentPackages.trustedInstalled(this, DesktopComponent.DRIVEDECK) != null }.getOrDefault(false)
        val components = DesktopComponent.entries.mapNotNull { spec ->
            val info = try { ComponentPackages.installed(this, spec) }
                catch (_: SecurityException) { null }
            info?.let {
                val version = it.versionName?.takeIf(String::isNotBlank)?.let { name -> "$name (${it.longVersionCode})" }
                    ?: "code ${it.longVersionCode}"
                "${spec.title.substringBefore(" · ")} $version"
            }
        }
        installedVersions.updateText((listOf("Version ${BuildConfig.VERSION_NAME}") + components).joinToString("  ·  "))
    }

    private fun buildOutputSettings() {
        audioSettings = settingsNavigator.block("Audio")
        usbAudioChoice = ui.toggle(audioSettings, "Send audio over USB (CarLife)", prefs.usbPlaybackAudio) { checked ->
            if (!applyingAccessChoice && !accessChoiceLocked() && prefs.useDelegated) {
                prefs.usbPlaybackAudio = checked
                renderAccessControls()
            }
        }
        ui.help(usbAudioChoice.row, "Send audio over USB (CarLife)") { usbAudioHelp }
        usbAudioStatus = ui.text(audioSettings, "", 13f)
        val navigationVoice = ui.toggle(audioSettings, "Navigation voice on the car's guidance channel", prefs.separateNavigationVoice) {
            prefs.separateNavigationVoice = it
        }
        ui.help(navigationVoice.row, "Navigation voice on the car's guidance channel") {
            "Experimental. Navigation prompts are sent as guidance, so the car can lower music while they play, instead of being mixed into music. Takes effect the next time audio starts. Not yet validated on head units; turn it off if prompts are missing."
        }
        ui.button(audioSettings, "Audio synchronization") { showReceiverAudioTiming() }
        val callControls = com.headswap.desk.PhoneCallControls(this)
        callControlsChoice = ui.toggle(audioSettings, "Call controls", prefs.callControls && callControls.permissionsGranted()) { checked ->
            prefs.callControls = checked
            if (checked && !callControls.permissionsGranted())
                requestPermissions(com.headswap.desk.CallControlPolicy.PERMISSIONS, REQUEST_CALL_CONTROLS)
        }
        ui.help(callControlsChoice.row, "Call controls") {
            "Lets DriveBridge accept, reject or end the current phone call when you ask it to. Android asks for phone-state and call-answering permissions. Your phone app stays the dialer; numbers and contacts are not read. The controls appear on the car screen during a call and need the display-over-other-apps permission."
        }
        autoMusicChoice = ui.toggle(audioSettings, "Automatically resume music on connection", prefs.autoMusicPlayback) {
            prefs.autoMusicPlayback = it
        }
        ui.help(autoMusicChoice.row, "Automatically resume music on connection") {
            "In DriveBridge Access mode, music resumes after video and audio are ready. Open a player and start a track first: the feature resumes existing playback. Automatic resumption is not yet available in Shizuku mode."
        }
        phoneSettings = settingsNavigator.subpage("phone-display", "Phone screen control", "")
        ui.text(phoneSettings, "When control is disabled, the phone manages its own screen. When enabled, DriveBridge manages screen blanking while connected to CarLife.")
        panelControlChoice = ui.toggle(phoneSettings, "Phone display control", prefs.desktopPanelControl) { checked ->
            if (!applyingAccessChoice && !accessChoiceLocked()) {
                prefs.desktopPanelControl = checked
                phoneIdle.refresh()
                renderAccessControls()
            }
        }
        ui.help(panelControlChoice.row, "Phone display control") { panelControlHelp }
        phoneControlDetails = ui.group(phoneSettings)
        panelControlStatus = ui.text(phoneControlDetails, "", 13f)
        idleModeChoice = ui.button(phoneControlDetails, "Screen blanking method") {
            val modes = listOf(PhoneIdleMode.PANEL, PhoneIdleMode.CURTAIN)
            android.app.AlertDialog.Builder(this).setTitle("Phone screen blanking method")
                .setSingleChoiceItems(modes.map { it.label }.toTypedArray(), modes.indexOf(prefs.phoneScreenMode)) { dialog, index ->
                    prefs.phoneScreenMode = modes[index]
                    dialog.dismiss()
                    phoneIdle.refresh()
                    renderAccessControls()
                }.setNegativeButton("Cancel", null).show()
        }
        ui.help(idleModeChoice, "Phone screen blanking method") { idleModeHelp }
        idleTimeoutChoice = ui.button(phoneControlDetails, "Blank after ▾") {
            val choices = PhoneIdleTimeout.entries
            android.app.AlertDialog.Builder(this).setTitle("Blank screen while connected to CarLife")
                .setSingleChoiceItems((choices.map { it.label } + "No timer").toTypedArray(),
                    if (prefs.phoneTimerEnabled) prefs.phoneIdleTimeout.ordinal else choices.size) { dialog, index ->
                    prefs.phoneTimerEnabled = index < choices.size
                    if (index < choices.size) prefs.phoneIdleTimeout = choices[index]
                    dialog.dismiss()
                    phoneIdle.refresh()
                    renderPhoneScreenControl()
                }.setNegativeButton("Cancel", null).show()
        }
        ui.help(idleTimeoutChoice, "Phone screen timer") {
            "Choose the idle time while connected to CarLife. Same as phone uses the system timer; No timer disables automatic blanking.\n\n$idleModeHelp"
        }
        val notices = settingsNavigator.block("Head unit notifications")
        val shade = ui.toggle(notices, "Show notification shade", false) {}
        shade.setEnabled(false)
        ui.help(shade.row, "Show notification shade") {
            "The notification shade is temporarily disabled pending interface rework. Phone pairing notifications and instrument cluster guidance work independently."
        }
        noticesHint = ui.text(notices, "Temporarily disabled", 13f)
        val hud = settingsNavigator.block("Instrument cluster and HUD")
        ui.help(hud.getChildAt(0), "Instrument cluster and HUD") {
            "The track title and available artwork come from the Android media session. Display depends on instrument cluster capabilities."
        }
        navigationChoice = ui.toggle(hud, "Navigation guidance on instrument cluster and HUD", clusterPrefs.metaNavi) {
            clusterPrefs.metaNavi = it
            renderSettingsOverview()
        }
        ui.help(navigationChoice.row, "Navigation guidance on instrument cluster and HUD") {
            "Grant DriveBridge notification access and start route guidance. On Android 16 and later, DriveBridge can also read the turn and distance from the Navigator or Maps card in the open head unit window. Guidance appears if the head unit has subscribed to navigation."
        }
        streetNamesChoice = ui.toggle(hud, "Show street names", clusterPrefs.metaNaviStreetNames) {
            clusterPrefs.metaNaviStreetNames = it
        }
        ui.help(streetNamesChoice.row, "Show street names") {
            "Sends the street name of the next maneuver to a compatible instrument cluster or HUD. Display and screen selection depend on the vehicle. Experimental feature."
        }
        val appNotifications = ui.button(hud, "Application notification settings") {
            openNotificationSettings(Intent(Settings.ACTION_ALL_APPS_NOTIFICATION_SETTINGS),
                Settings.ACTION_MANAGE_ALL_APPLICATIONS_SETTINGS,
                "Open application notification settings on the phone and allow notifications for the navigation app.")
        }
        ui.help(appNotifications, "Application notification settings") {
            "Opens Android system settings. Allow route guidance notifications for the navigation app so DriveBridge can transmit guidance."
        }

    }

    private fun showReceiverAudioTiming() {
        val selected = ReceiverAudioCalibration.selected(this)
        val dialog = AlertDialog.Builder(this).setTitle("Audio synchronization")
        if (selected == null) {
            dialog.setMessage("Synchronization operates automatically. After the first CarLife connection, set a correction for your head unit here.")
                .setPositiveButton("OK", null).show()
            return
        }
        val input = EditText(this).apply {
            inputType = InputType.TYPE_CLASS_NUMBER
            filters = arrayOf(InputFilter.LengthFilter(4))
            setSingleLine(); setText(selected.ms.toString()); selectAll()
            contentDescription = "Additional audio delay, milliseconds"
        }
        val alert = dialog.setMessage("${selected.name}\n\nHeadSwap synchronizes streams automatically. If CarLife speaker audio still leads the video, specify the difference: 0 to 2000 ms. 0 means automatic only. This correction does not apply to Bluetooth.")
            .setView(input).setNegativeButton("Cancel", null).setPositiveButton("Save", null).create()
        alert.setOnShowListener {
            alert.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                val ms = input.text.toString().toIntOrNull()
                if (ms == null || ms !in 0..ReceiverAudioCalibration.MAX_MS) input.error = "Enter 0 to 2000 ms"
                else { ReceiverAudioCalibration.set(this, selected, ms); alert.dismiss() }
            }
        }
        alert.show()
    }

    private fun buildPermissionSettings() {
        val permissions = settingsNavigator.subpage("permissions", "Application permissions", "")
        ui.help(ui.text(permissions, "Permission status", 16f, true), "Permission status") {
            "A green check means access is granted; a red cross means it is not. Select a row to configure the permission. Status refreshes when you return."
        }
        activationAccessRow = ui.permission(permissions, "Desktop access") { openActivationSetup() }
        appPermissionList = ui.group(permissions)
        refreshPermissionList()
    }

    private fun refreshPermissionList() {
        if (!::appPermissionList.isInitialized) return
        appPermissionList.removeAllViews()
        DesktopPermissionList(this, ui).headswap(appPermissionList)
    }

    private fun hasNotificationAccess(): Boolean = runCatching {
        getSystemService(android.app.NotificationManager::class.java).isNotificationListenerAccessGranted(
            android.content.ComponentName(this, com.headswap.desk.cluster.ClusterNavigationListener::class.java))
    }.getOrDefault(false)

    private fun renderSettingsOverview() {
        if (!::settingsNavigator.isInitialized || settingsPage.visibility != View.VISIBLE) return
        val listener = hasNotificationAccess()
        val battery = DesktopOnboardingActivity.batteryExempt(this)
        val notificationBlock = PhonePairingService.notificationBlock(this, needsCode = true)
        noticesHint.updateText("Temporarily disabled")
        val missing = mutableListOf<String>()
        val usbRequired = DesktopUsbDebugging.required(this)
        val usbState = DesktopUsbDebugging.state(this)
        if (usbRequired && usbState == DesktopUsbDebuggingPolicy.State.DISABLED) missing += "USB debugging"
        if (!DesktopAccess.isReady(this)) missing += "application activation"
        if (clusterPrefs.metaNavi && !listener) missing += "notification access"
        if (notificationBlock != null) missing += when (notificationBlock) {
            PairingNotificationBlock.CODE_CHANNEL -> "code entry notification"
            PairingNotificationBlock.PROGRESS_CHANNEL -> "activation notifications"
            PairingNotificationBlock.APP -> "DriveBridge notifications"
        }
        settingsNavigator.summary("permissions", when {
            missing.isNotEmpty() -> "Setup required: ${missing.joinToString(", ")}"
            !battery -> "Permissions granted · battery restrictions can be removed"
            else -> "All ready"
        })
        val access = DesktopAccess.isReady(this)
        activationAccessRow.update(access, if (access) "Permissions granted" else "Application activation required")
    }

    private fun openNotificationSettings(primary: Intent, fallback: String, instructions: String) {
        for (intent in listOf(primary, Intent(fallback))) {
            try {
                startActivity(intent)
                return
            } catch (_: android.content.ActivityNotFoundException) {
                // Some vendor Settings packages omit the more specific screen.
            } catch (_: SecurityException) {
                // The OEM may also expose a screen that only system apps can start.
            }
        }
        android.app.AlertDialog.Builder(this).setTitle("Notification settings").setMessage(instructions)
            .setPositiveButton("Close", null).show()
    }

    private fun openSettings(open: Boolean) {
        if (open && settingsPage.visibility != View.VISIBLE) settingsNavigator.open(null)
        homePage.visibility = if (open) View.GONE else View.VISIBLE
        settingsPage.visibility = if (open) View.VISIBLE else View.GONE
        setTitle(if (open) "Settings" else "DriveBridge")
        if (open) renderSettingsOverview()
    }

    @Suppress("DEPRECATION")
    override fun onBackPressed() {
        if (settingsPage.visibility == View.VISIBLE) settingsNavigator.back() else super.onBackPressed()
    }

    private fun field(parent: LinearLayout, label: String, initial: String, id: Int, secret: Boolean = false,
        address: Boolean = false, legacyBusyControl: Boolean = true) = EditText(this).apply {
        this.id = id
        hint = label
        setTextColor(Color.WHITE); setHintTextColor(Color.LTGRAY); setSingleLine(true)
        inputType = when {
            address -> InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD
            secret -> InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_VARIATION_PASSWORD
            else -> InputType.TYPE_CLASS_NUMBER
        }
        filters = arrayOf(InputFilter.LengthFilter(if (address) 80 else if (secret) 6 else 5))
        setText(initial)
        isSaveEnabled = !secret
        importantForAutofill = View.IMPORTANT_FOR_AUTOFILL_NO
        parent.addView(this, LinearLayout.LayoutParams(-1, dp(52)))
        // The phone activation prompt stays editable while its foreground worker is waiting.
        // Toggling enabled off/on during a status refresh dismisses Android's input connection.
        if (legacyBusyControl) inputViews.add(this)
    }


    private fun accessLabel(mode: DesktopAccessMode): String = when (mode) {
        DesktopAccessMode.COMPUTER -> "DriveBridge Access"
        DesktopAccessMode.SHIZUKU -> "Shizuku"
        DesktopAccessMode.LEGACY_ADB -> "Built-in ADB (fallback)"
    }

    private fun chooseAccessMode() {
        if (accessChoiceLocked()) return
        val methods = ActivationMethod.entries
        AlertDialog.Builder(this).setTitle("Activation method")
            .setSingleChoiceItems(methods.map { it.label }.toTypedArray(), methods.indexOf(prefs.activationMethod)) { dialog, index ->
                dialog.dismiss()
                val method = methods[index]
                if (accessChoiceLocked() || method == prefs.activationMethod) return@setSingleChoiceItems
                val backend = method.backend(prefs.desktopMode)
                if (backend == null) {
                    AlertDialog.Builder(this).setTitle("Samsung DeX")
                        .setMessage("Use Shizuku or Wi-Fi pairing for this profile. Computer activation is available for Android Desktop and components.")
                        .setPositiveButton("OK", null).show()
                    return@setSingleChoiceItems
                }
                if (requireBackendHandoff(backend)) return@setSingleChoiceItems
                cancelContinuation()
                prefs.activationMethod = method
                manualAdbOpen = false
                renderAccessControls()
                showAccessSetup()
            }.setNegativeButton("Cancel", null).show()
    }

    private fun selectDesktopProfile(mode: Int, entry: DesktopComponentEntry?, mediaAllowed: Boolean) {
        if (accessChoiceLocked()) return
        if (requireBackendHandoff(prefs.accessModeFor(mode))) return
        if (entry == null) DesktopComponents.clear(this)
        else if (!DesktopComponents.select(this, entry, mediaAllowed)) {
            AlertDialog.Builder(this).setTitle("Component changed")
                .setMessage("Reopen the profile list and verify the installed application's package and signature.")
                .setPositiveButton("OK", null).show()
            return
        }
        selectedPanel = entry
        cancelContinuation()
        prefs.desktopMode = mode
        manualAdbOpen = false
        renderAccessControls()
        showAccessSetup()
    }

    private fun requireBackendHandoff(next: DesktopAccessMode): Boolean {
        if (!DesktopBackendTransitionPolicy.requiresActivationEnd(DelegatedDesktopAccess.ownsActivation,
                prefs.accessMode, next)) return false
        showBackendHandoff(next)
        return true
    }

    private fun showBackendHandoff(next: DesktopAccessMode) {
        AlertDialog.Builder(this).setTitle("Switch to ${accessLabel(next)}")
            .setMessage("End the current activation first. DriveBridge will close and release the desktop service. Then reopen the application and select again.")
            .setPositiveButton("End access and close") { _, _ -> finishActivationForBackendChange() }
            .setNegativeButton("Cancel", null).show()
    }

    private fun finishActivationForBackendChange() {
        if (accessChoiceLocked() || !DelegatedDesktopAccess.ownsActivation) return
        if (DelegatedDesktopAccess.requestStop()) {
            endingComputerAccess = true
            cancelContinuation()
            val recovery = if (IndependentRecoveryAccess.hasManagedState(this))
                " The additional debugging mode will be closed if its owner is verified. If restoration cannot be confirmed, the incomplete setup message will remain at the next launch." else ""
            showState("Ending DriveBridge access…", "The application will close after releasing the desktop.$recovery", busy = true)
            renderAccessControls()
        }
    }

    private fun numberField(label: String, value: Int, maxDigits: Int) = EditText(this).apply {
        hint = label
        inputType = InputType.TYPE_CLASS_NUMBER
        filters = arrayOf(InputFilter.LengthFilter(maxDigits))
        setSingleLine(true)
        setText(value.toString())
        selectAll()
    }

    private fun showCustomResolution() {
        val width = numberField("Width, pixels", prefs.customDesktopWidth, 5)
        val height = numberField("Height, pixels", prefs.customDesktopHeight, 5)
        val fields = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(24), dp(8), dp(24), 0)
            addView(TextView(this@DexSetupActivity).apply {
                text = "Long side 640–1920, short side 480–1080, even dimensions. Landscape, portrait and square are supported. Both the phone and head unit must support the size."
            })
            addView(width)
            addView(height)
        }
        val dialog = android.app.AlertDialog.Builder(this).setTitle("Custom resolution")
            .setView(fields).setPositiveButton("Save", null).setNegativeButton("Cancel", null).create()
        dialog.setOnShowListener {
            dialog.getButton(android.app.AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                if (accessChoiceLocked()) { dialog.dismiss(); renderAccessControls(); return@setOnClickListener }
                val w = width.text.toString().toIntOrNull()
                val h = height.text.toString().toIntOrNull()
                if (w == null || w !in DesktopGeometryPolicy.MIN_SHORT..DesktopGeometryPolicy.MAX_LONG || w % 2 != 0) {
                    width.error = "Enter an even width from 480 to 1920"; return@setOnClickListener
                }
                if (h == null || h !in DesktopGeometryPolicy.MIN_SHORT..DesktopGeometryPolicy.MAX_LONG || h % 2 != 0) {
                    height.error = "Enter an even height from 480 to 1920"; return@setOnClickListener
                }
                if (!DesktopGeometryPolicy.accepts(w, h)) {
                    height.error = "Long side 640–1920 and short side 480–1080"; return@setOnClickListener
                }
                runCatching { prefs.setCustomDesktopSize(w, h) }
                    .onSuccess { dialog.dismiss(); renderAccessControls() }
                    .onFailure { height.error = it.message ?: "Size not supported" }
            }
        }
        dialog.show()
    }

    private fun showCustomBitrate() {
        val value = numberField("Mbps", prefs.desktopBitrateMbps, 2)
        val fields = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(24), dp(8), dp(24), 0)
            addView(TextView(this@DexSetupActivity).apply {
                text = "Integer from 1 to 20 Mbps. Frame rate adapts automatically. Actual bitrate may be reduced based on head unit and connection capabilities."
            })
            addView(value)
        }
        val dialog = AlertDialog.Builder(this).setTitle("Custom video bitrate")
            .setView(fields).setPositiveButton("Save", null).setNegativeButton("Cancel", null).create()
        dialog.setOnShowListener {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                if (accessChoiceLocked()) { dialog.dismiss(); renderAccessControls(); return@setOnClickListener }
                val mbps = value.text.toString().trim().toIntOrNull()
                if (mbps == null || mbps !in 1..20) {
                    value.error = "Enter an integer from 1 to 20"; return@setOnClickListener
                }
                prefs.desktopBitrateMbps = mbps
                dialog.dismiss()
                renderAccessControls()
            }
        }
        dialog.show()
    }

    private fun showCustomDensity() {
        val value = numberField("DPI", prefs.desktopDensity.takeIf { it > 0 } ?: 160, 4)
        val fields = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(24), dp(8), dp(24), 0)
            addView(TextView(this@DexSetupActivity).apply {
                text = "96 to 640 DPI. A higher value produces a larger interface. This setting affects only the head unit desktop."
            })
            addView(value)
        }
        val dialog = android.app.AlertDialog.Builder(this).setTitle("Custom interface size")
            .setView(fields).setPositiveButton("Save", null).setNegativeButton("Cancel", null).create()
        dialog.setOnShowListener {
            dialog.getButton(android.app.AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                if (accessChoiceLocked()) { dialog.dismiss(); renderAccessControls(); return@setOnClickListener }
                val dpi = value.text.toString().toIntOrNull()
                if (dpi == null || dpi !in 96..640) {
                    value.error = "Enter a number from 96 to 640"; return@setOnClickListener
                }
                prefs.desktopDensity = dpi
                dialog.dismiss()
                renderAccessControls()
            }
        }
        dialog.show()
    }

    private fun beginShizuku(explicit: Boolean) {
        if (!canBeginWork()) return
        prepareAttempt(explicit)
        when (val status = DexPrivilegeAccess.status(this)) {
            DexPrivilegeAccess.Status.READY -> readyWithDesktop()
            DexPrivilegeAccess.Status.PERMISSION_REQUIRED -> {
                showShizukuSetup(status)
                if (!explicit) return
                shizukuPermissionToken = flow.token
                showState("Grant Shizuku access", "Confirm the request for DriveBridge. The connection will then continue automatically.", busy = true)
                try { DexPrivilegeAccess.requestPermission(REQUEST_SHIZUKU) }
                catch (_: Exception) {
                    shizukuPermissionToken = null
                    showShizukuSetup(DexPrivilegeAccess.status(this))
                }
            }
            else -> showShizukuSetup(status)
        }
    }

    /** Every backend prepares its access first; only this continuation chooses a transport. */
    private fun readyWithDesktop() {
        if (!visible || stopped) return
        if (!DesktopAccess.isReadyForProjection(this)) { showAccessSetup(); return }
        if (wizardStep) {
            showState("Access active", "Select Finish setup, then connect the head unit.")
            return
        }
        setup.visibility = View.GONE
        shizukuSetup.visibility = View.GONE
        armed = true
        // No local ADB work is needed after activation, irrespective of the CarLife transport.
        if (!WirelessCarLife.preferUsb(this)) {
            if (retryUsbPermission && WirelessCarLife.missingPermissions(this).isNotEmpty()) {
                armed = false
                WirelessCarLife.start(this)
                return
            }
            if (WirelessCarLife.startReady(this)) {
                monitorBridge = true
                bridgeStartedAt = SystemClock.elapsedRealtime()
                showState("Connecting over Wi-Fi…", "Open wireless CarLife on the head unit.", busy = true)
            } else {
                armed = false
                showState("Set up Wi-Fi CarLife", WirelessCarLife.unavailableReason(this) ?: CarLifeState.status)
            }
        } else scanUsb(retryUsbPermission)
    }

    private fun beginDelegated(explicit: Boolean) {
        if (!canBeginWork()) return
        prepareAttempt(explicit)
        if (prefs.desktopMode == DesktopModePolicy.SAMSUNG_DEX) {
            showState("Choose Android Desktop or DriveDeck", "DriveBridge Access without Shizuku does not yet support Samsung DeX. Change the desktop profile.")
            return
        }
        if (DelegatedDesktopAccess.isReady(this)) readyWithDesktop() else {
            showDelegatedSetup()
            if (explicit) openActivationSetup()
        }
    }

    private fun showAccessSetup() {
        when {
            prefs.useDelegated -> showDelegatedSetup()
            prefs.useShizuku -> showShizukuSetup(DexPrivilegeAccess.status(this))
            else -> showSetup()
        }
    }

    private fun showDelegatedSetup() {
        setup.visibility = View.GONE
        shizukuSetup.visibility = View.GONE
        if (DelegatedDesktopAccess.isReady(this)) {
            showState("DriveBridge Access active", "Connect CarLife using the selected method. The desktop will start automatically.")
        } else {
            showState("Activation required", "Activate DriveBridge, then connect CarLife using the selected method.")
        }
    }

    private fun openActivationSetup() {
        setupRequested = true
        openSettings(true)
        if (intent.getBooleanExtra(EXTRA_RETURN_TO_SETUP, false)) settingsNavigator.openEntry("activation")
        else settingsNavigator.open("activation")
        renderAccessControls()
    }

    private fun wizardCanFinish(): Boolean = DesktopOnboardingPolicy.canComplete(prefs.initialSetupReviewed,
        wizardProfileAvailable, if (prefs.useDelegated) DesktopAccess.activationSetupComplete(this) else DesktopAccess.isReadyForProjection(this))

    private fun returnToWizardPermissions() {
        prefs.initialSetupStep = 1
        startActivity(Intent(this, DesktopOnboardingActivity::class.java))
        finish()
    }

    private fun openPermissionSettings() {
        openSettings(true)
        if (intent.getBooleanExtra(EXTRA_RETURN_TO_SETUP, false)) settingsNavigator.openEntry("permissions")
        else settingsNavigator.open("permissions")
        renderSettingsOverview()
    }

    private fun showComputerActivationHelp() {
        if (accessChoiceLocked() || requireBackendHandoff(DesktopAccessMode.COMPUTER)) return
        if (ActivationMethod.COMPUTER.backend(prefs.desktopMode) == null) return
        prefs.activationMethod = ActivationMethod.COMPUTER
        openActivationSetup()
    }

    private fun beginPhoneActivation() {
        if (canRetryFailedProjection()) {
            stopProjectionForActivation()
            return
        }
        if (!canStartPhoneActivation()) return
        if (DesktopUsbDebugging.confirmedMissing(this)) {
            AlertDialog.Builder(this).setTitle("Enable USB debugging")
                .setMessage(DesktopUsbDebugging.MISSING)
                .setNegativeButton("Later", null)
                .setPositiveButton("Open settings") { _, _ -> openDebugSettings() }.show()
            return
        }
        if (DesktopActivationCoordinator.currentStep(this) == DesktopReadinessPolicy.Step.RECONFIGURATION_REQUIRED) {
            showState("Access update required", "The selected features require additional permissions. End the current access using the button below, reopen DriveBridge and reactivate.")
            return
        }
        if (independentRecoveryApplicable() && !prefs.independentRecoveryWithoutWifi) {
            AlertDialog.Builder(this).setTitle("Automatic recovery")
                .setMessage("To recover after USB disconnection, DriveBridge will enable network ADB debugging for previously authorized keys. It is accessible through network interfaces without TLS. This mode lasts until normal ADB mode is restored or the phone reboots.")
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Allow and activate") { _, _ ->
                    if (canStartPhoneActivation()) {
                        prefs.independentRecoveryWithoutWifi = true
                        startNotificationActivation(openSettings = !prefs.hasPaired)
                    }
                }.show()
        } else startNotificationActivation(openSettings = !prefs.hasPaired)
    }

    private fun startNotificationActivation(openSettings: Boolean, allowWithoutNotification: Boolean = false,
        requestNotificationPermission: Boolean = true) {
        if (!canStartPhoneActivation()) return
        if (DesktopActivationCoordinator.isReady(this)) {
            prepareAttempt(explicit = true)
            PhonePairingService.start(this, allowWithoutNotification = allowWithoutNotification)
            observePhoneActivation(force = true)
            return
        }
        if (!allowWithoutNotification && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED &&
            requestNotificationPermission) {
            pairingPermissionAction = { startNotificationActivation(openSettings, requestNotificationPermission = false) }
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), REQUEST_PAIRING_NOTIFICATIONS)
            return
        }
        val block = PhonePairingService.notificationBlock(this, !prefs.hasPaired)
        if (!allowWithoutNotification && block != null) {
            showPairingNotificationBlocked(block, openSettings)
            return
        }
        withNetworkPermission {
            if (!visible || !canStartPhoneActivation()) return@withNetworkPermission
            prepareAttempt(explicit = true)
            if (PhonePairingService.start(this, allowWithoutNotification = allowWithoutNotification) == null) {
                PhonePairingService.notificationBlock(this, !prefs.hasPaired)?.let { showPairingNotificationBlocked(it, openSettings) }
                return@withNetworkPermission
            }
            showState("Activation on phone", "Checking access. If a new code is needed, enter it here or in the DriveBridge notification.", busy = true)
            if (openSettings) openDebugSettings()
        }
    }

    private fun showPairingNotificationBlocked(block: PairingNotificationBlock, openSettings: Boolean = !prefs.hasPaired) {
        val reason = when (block) {
            PairingNotificationBlock.APP -> "DriveBridge notifications are disabled."
            PairingNotificationBlock.CODE_CHANNEL -> "The pairing code entry channel is disabled."
            PairingNotificationBlock.PROGRESS_CHANNEL -> "The DriveBridge activation channel is disabled."
        }
        AlertDialog.Builder(this).setTitle("Pairing code entry")
            .setMessage("$reason Enable notifications or continue entering the code in the application. Both belong to the same activation.")
            .setPositiveButton("Notification settings") { _, _ ->
                runCatching { startActivity(PhonePairingService.notificationSettings(this, block)) }
                    .onFailure { startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, packageName)) }
            }
            .setNegativeButton("Enter in application") { _, _ ->
                startNotificationActivation(openSettings, allowWithoutNotification = true)
            }.show()
    }

    private fun beginPhonePair() {
        val value = PairingReplyPolicy.code(phonePairCode.text)
        if (value == null) {
            phonePairCode.error = "Enter the six-digit code"
            phonePairCode.requestFocus()
            return
        }
        val attempt = phoneReplyAttempt
        if (attempt != null && PhonePairingService.submitCode(this, attempt, value)) phonePairCode.text.clear()
        else phonePairCode.error = "This input has already ended. Wait for the activation result."
    }

    private fun canStartPhoneActivation(): Boolean {
        if (!visible || activationStopPending || !prefs.useDelegated || prefs.activationMethod != ActivationMethod.WIFI || phoneLaunchCommitted || PhonePairingService.active) return false
        if (BridgeService.alive || DexState.running) {
            showState("Stop the connection first", "Stop the session using the home screen button, then retry activation.")
            return false
        }
        if (workerBusy.get()) {
            showState("Previous operation is still finishing", "Wait for it to finish and select Activate again.")
            return false
        }
        return true
    }

    /** A failed projection must not trap the user behind a disabled reactivation button. */
    private fun canRetryFailedProjection(): Boolean = visible && !endingComputerAccess && permissionAction == null && prefs.useDelegated &&
        prefs.activationMethod == ActivationMethod.WIFI && !activationStopPending &&
        !phoneLaunchCommitted && !PhonePairingService.active && !workerBusy.get() &&
        DexState.error != null && !desktopConnectionReady() && (BridgeService.alive || DexState.running)

    private fun stopProjectionForActivation() {
        cancelContinuation()
        activationStopPending = true
        Actions.stopBridge(this)
        val deadline = SystemClock.elapsedRealtime() + 5_000
        showState("Preparing reactivation…", "Ending the failed connection. Granted permissions are preserved.", busy = true)
        main.post(object : Runnable {
            override fun run() {
                if (!activationStopPending || !visible || isDestroyed) return
                if (!BridgeService.alive && !DexState.running) {
                    activationStopPending = false
                    screenBusy = false
                    beginPhoneActivation()
                } else if (SystemClock.elapsedRealtime() >= deadline) {
                    activationStopPending = false
                    showState("Connection is still finishing", "Wait for it to stop and select Reactivate.")
                } else main.postDelayed(this, 100)
            }
        })
    }

    private fun confirmRestoreDebugMode() {
        if (accessChoiceLocked() || !DesktopActivationUiPolicy.showRepair(IndependentRecoveryAccess.snapshot(this).kind)) return
        AlertDialog.Builder(this).setTitle("Restore normal ADB mode?")
            .setMessage("The additional network ADB mode used by DriveBridge will be disabled. Debugging connections, including those of computers and other applications, may be interrupted. Android Wireless debugging settings will be preserved. Desktop access may require Wi-Fi reactivation.")
            .setNegativeButton("Cancel", null)
            .setPositiveButton("Restore normal mode") { _, _ -> restoreDebugMode() }.show()
    }

    private fun restoreDebugMode() {
        if (accessChoiceLocked() || !workerBusy.compareAndSet(false, true)) return
        val app = applicationContext
        restoringDebugMode = true
        showState("Restoring normal ADB mode…", "Wait for verification that the additional port has closed.", busy = true)
        worker.execute {
            val result = runCatching { IndependentRecoveryAccess.restoreExplicitly(app) }
            workerBusy.set(false)
            main.post {
                if (isFinishing || isDestroyed) return@post
                restoringDebugMode = false
                screenBusy = false
                result.fold(
                    onSuccess = { showState("Normal ADB mode restored", "The additional port is closed and recovery without Wi-Fi is disabled. Android Wireless debugging settings are preserved. Reactivate the desktop through Wi-Fi if necessary.") },
                    onFailure = { showState("Mode restoration not confirmed", it.message ?: "Could not confirm restoration of normal mode. Try again or reboot the phone.") }
                )
                renderAccessControls()
            }
        }
    }

    private fun observePhoneActivation(force: Boolean = false): Boolean {
        if (!prefs.useDelegated) return false
        if (!PhonePairingService.active && PhonePairingService.resumeCommittedActivation(this)) {
            phoneLaunchCommitted = false
            showState("Checking desktop…", "Permissions granted. Checking the independent display and automatic recovery.", busy = true)
            return true
        }
        val attempt = PhonePairingService.snapshot
        if (PhonePairingService.active) {
            phoneLaunchCommitted = attempt.phase == PhonePairingService.Phase.DISPATCHED
            showState("Activation on phone", attempt.message, busy = true)
            return true
        }
        val status = PhoneActivationStatus.read(this)
        // The new process may already hold grants while its original launcher is still checking them.
        // Keep that exact transaction busy; do not offer a second activation in this interval.
        if (status.phase == PhoneActivationStatus.Phase.PENDING &&
            status.activationBinding != PhoneCommittedActivationPolicy.Binding.OTHER) {
            phoneLaunchCommitted = true
            showState("Enabling DriveBridge access…", "Checking independent display startup. Activation will continue automatically.", busy = true)
            return true
        }
        val ready = DesktopAccess.activationSetupComplete(this)
        val baseReady = DelegatedDesktopAccess.isReady(this)
        // A receipt describes one earlier attempt. Live capabilities take precedence after restart.
        if (ready) {
            phoneLaunchCommitted = false
            if (!setupResumeScheduled && prefs.initialSetupInProgress && prefs.initialSetupStep == 2 &&
                !intent.getBooleanExtra(EXTRA_RETURN_TO_SETUP, false)) {
                setupResumeScheduled = true
                startActivity(Intent(this, DesktopOnboardingActivity::class.java))
                return true
            }
            if (force || phoneStatusSeen != "live-ready") {
                phoneStatusSeen = "live-ready"
                cancelContinuation()
                showState("DriveBridge Access active", "Connect CarLife using the selected method. Reactivation checks access without unnecessary pairing.")
                if (!setupRequested && !stopped && visible && !intent.getBooleanExtra(EXTRA_RETURN_TO_SETUP, false)) readyWithDesktop()
                return true
            }
            return false
        }
        val liveStatus = activationUiStatus(ready)
        if (liveStatus.state == DesktopActivationUiPolicy.State.CONNECTED ||
            liveStatus.state == DesktopActivationUiPolicy.State.ACCESS_ACTIVE) {
            phoneLaunchCommitted = false
            val key = "live:${liveStatus.state}:${liveStatus.recovery}"
            if (force || phoneStatusSeen != key) {
                phoneStatusSeen = key
                showState(activationSummary(liveStatus), activationExplanation(liveStatus))
                return true
            }
            return false
        }
        if (attempt.phase == PhonePairingService.Phase.FAILED || attempt.phase == PhonePairingService.Phase.CANCELLED) {
            val key = "service:${attempt.attempt}:${attempt.phase}:${attempt.message}"
            if (force || phoneStatusSeen != key) {
                phoneStatusSeen = key
                phoneLaunchCommitted = false
                cancelContinuation()
                showState(if (attempt.phase == PhonePairingService.Phase.FAILED) "Activation incomplete" else "Activation canceled", attempt.message)
                return true
            }
            return false
        }
        if (baseReady) {
            phoneLaunchCommitted = false
            if (force || phoneStatusSeen != "live-access") {
                phoneStatusSeen = "live-access"
                showState("Desktop preparation incomplete", "Application permissions are preserved. Select Reactivate to check the connection and prepare the independent display.")
                return true
            }
            return false
        }
        val key = "${status.phase}:${status.startedElapsedMs}:${status.message}"
        when (status.phase) {
            PhoneActivationStatus.Phase.PENDING -> {
                phoneLaunchCommitted = true
                showState("Enabling DriveBridge access…", "Wait for the restart and activation result.", busy = true)
                return true
            }
            PhoneActivationStatus.Phase.FAILED -> if (force || phoneStatusSeen != key || phoneLaunchCommitted) {
                phoneStatusSeen = key
                phoneLaunchCommitted = false
                cancelContinuation()
                showState("Activation incomplete", status.message)
                return true
            }
            PhoneActivationStatus.Phase.READY, PhoneActivationStatus.Phase.IDLE -> {
                phoneLaunchCommitted = false
            }
        }
        return false
    }

    private fun showShizukuSetup(status: DexPrivilegeAccess.Status, denied: Boolean = false) {
        setup.visibility = View.GONE
        shizukuSetup.visibility = if (status == DexPrivilegeAccess.Status.READY) View.GONE else View.VISIBLE
        shizukuManagerButton.updateText(if (status == DexPrivilegeAccess.Status.NOT_INSTALLED) "Install Shizuku" else "Open Shizuku")
        val instruction = when (status) {
            DexPrivilegeAccess.Status.NOT_INSTALLED -> "Install Shizuku from its official page, start it and return here."
            DexPrivilegeAccess.Status.NOT_RUNNING -> "The Shizuku service is not running. Open and start it; DriveBridge will continue connecting automatically when you return."
            DexPrivilegeAccess.Status.PERMISSION_REQUIRED -> if (denied) "Access not granted. Select Connect to retry the request." else "Select Connect and grant DriveBridge access in the Shizuku prompt."
            DexPrivilegeAccess.Status.DENIED_PERMANENTLY -> "Open Shizuku → Authorized applications and authorize DriveBridge. Then return here."
            DexPrivilegeAccess.Status.READY -> "Connect CarLife using the selected method; the desktop will start automatically. A running Shizuku service does not require Wi-Fi for USB connections."
        }
        shizukuHelp.updateText(if (status == DexPrivilegeAccess.Status.NOT_INSTALLED)
            "Setup is performed in the official Shizuku application."
        else "Restart Shizuku after rebooting the phone.")
        val heading = when (status) {
            DexPrivilegeAccess.Status.NOT_INSTALLED -> "Shizuku required"
            DexPrivilegeAccess.Status.NOT_RUNNING -> "Start Shizuku"
            DexPrivilegeAccess.Status.PERMISSION_REQUIRED, DexPrivilegeAccess.Status.DENIED_PERMANENTLY -> "Grant Shizuku access"
            DexPrivilegeAccess.Status.READY -> "Shizuku ready"
        }
        showState(heading, instruction)
    }

    private fun openShizuku() {
        val intent = packageManager.getLaunchIntentForPackage(DexPrivilegeAccess.MANAGER_PACKAGE)
            ?: Intent(Intent.ACTION_VIEW, Uri.parse(DexPrivilegeAccess.DOWNLOAD_URL))
        try { startActivity(intent) }
        catch (_: Exception) { showState("Could not open Shizuku", "Open Shizuku on the phone and start the service.") }
    }

    private fun accessChoiceLocked(): Boolean = endingComputerAccess || activationStopPending || PhonePairingService.active || phoneLaunchCommitted || screenBusy || armed || monitorBridge || workerBusy.get() ||
        BridgeService.alive || DexState.running || restartAt != 0L || permissionAction != null || shizukuPermissionToken != null

    private fun independentRecoveryApplicable(): Boolean = Build.VERSION.SDK_INT >= 37 && prefs.useDelegated &&
        prefs.desktopMode != DesktopModePolicy.SAMSUNG_DEX

    private fun activationUiStatus(setupReady: Boolean = DesktopAccess.activationSetupComplete(this)): DesktopActivationUiPolicy.Status {
        val facts = if (prefs.useDelegated) DesktopActivationCoordinator.facts(this) else null
        val needsNewGrants = facts != null && facts.grants &&
            (prefs.usbPlaybackAudio && !facts.audio || prefs.desktopPanelControl && !facts.panel && !facts.panelUnsupported)
        return DesktopActivationUiPolicy.status(
            inProgress = restoringDebugMode || activationStopPending || PhonePairingService.active || phoneLaunchCommitted,
            committedBlocked = PhonePairingService.blocksProjectionForCommittedActivation(this),
            accessReady = DesktopAccess.isReady(this), needsNewGrants = needsNewGrants,
            hostMissing = facts != null && facts.hostRequired && !facts.host,
            projectionReady = desktopConnectionReady(), setupReady = setupReady,
            attemptFailed = !setupReady && PhonePairingService.snapshot.phase == PhonePairingService.Phase.FAILED,
            recoveryRequested = IndependentRecoveryAccess.requested(this),
            recoveryNeedsApply = facts?.modePending == true,
            recoveryNeedsVerification = facts?.recoveryNeedsVerification == true,
            usbDebuggingMissing = facts?.usbDebuggingMissing == true)
    }

    private fun activationSummary(status: DesktopActivationUiPolicy.Status): String = when (status.state) {
        DesktopActivationUiPolicy.State.ACTIVATING -> "In progress…"
        DesktopActivationUiPolicy.State.INCOMPLETE -> "Preparation incomplete"
        DesktopActivationUiPolicy.State.NEEDS_ACCESS -> "Activation required"
        DesktopActivationUiPolicy.State.NEEDS_UPDATED_ACCESS -> "Access update required"
        DesktopActivationUiPolicy.State.DESKTOP_UNAVAILABLE -> "Desktop unavailable"
        DesktopActivationUiPolicy.State.CONNECTED -> "Desktop connected"
        DesktopActivationUiPolicy.State.READY, DesktopActivationUiPolicy.State.ACCESS_ACTIVE -> "Access active"
        DesktopActivationUiPolicy.State.FAILED -> "Activation incomplete"
        DesktopActivationUiPolicy.State.USB_DEBUGGING_REQUIRED -> "Enable USB debugging"
    }

    private fun recoveryExplanation(status: DesktopActivationUiPolicy.Status): String = when (status.recovery) {
        DesktopActivationUiPolicy.Recovery.NEEDS_SETUP -> "Recovery after disconnection requires setup. Reactivation will verify the selected recovery method."
        DesktopActivationUiPolicy.Recovery.UNVERIFIED -> "Readiness for the next reconnection has not yet been confirmed."
        DesktopActivationUiPolicy.Recovery.NOT_REQUIRED, DesktopActivationUiPolicy.Recovery.READY -> ""
    }

    private fun activationExplanation(status: DesktopActivationUiPolicy.Status): String = when (status.state) {
        DesktopActivationUiPolicy.State.ACTIVATING -> hint.text.toString()
        DesktopActivationUiPolicy.State.INCOMPLETE -> "Permissions are preserved, but the current activation check is incomplete. Select Reactivate."
        DesktopActivationUiPolicy.State.NEEDS_ACCESS -> "Activate DriveBridge using the selected method, then connect CarLife."
        DesktopActivationUiPolicy.State.NEEDS_UPDATED_ACCESS -> "The selected features require additional permissions. End the current access using the button below, reopen DriveBridge and reactivate."
        DesktopActivationUiPolicy.State.DESKTOP_UNAVAILABLE -> "Application permissions are preserved, but the independent display is unavailable. Retry the connection; if recovery does not finish, reactivate."
        DesktopActivationUiPolicy.State.CONNECTED -> listOf("Video is being sent to CarLife. ${DesktopAudioState.status}", recoveryExplanation(status)).filter(String::isNotBlank).joinToString("\n")
        DesktopActivationUiPolicy.State.ACCESS_ACTIVE -> listOf("Application permissions and desktop are available.", recoveryExplanation(status)).filter(String::isNotBlank).joinToString("\n")
        DesktopActivationUiPolicy.State.READY -> "Connect CarLife using the selected method. Reactivation is required after rebooting the phone or updating the application."
        DesktopActivationUiPolicy.State.FAILED -> PhonePairingService.snapshot.message
        DesktopActivationUiPolicy.State.USB_DEBUGGING_REQUIRED -> DesktopUsbDebugging.MISSING
    }

    private fun renderAccessControls() {
        val desktop = prefs.useDesktopService
        val enabled = !accessChoiceLocked()
        val computerReady = prefs.useDelegated && DelegatedDesktopAccess.isReady(this)
        val accessReady = DesktopAccess.isReady(this)
        initialSetupSection.visibility = if (prefs.initialSetupCompleted) View.GONE else View.VISIBLE
        setupDoneButton.visibility = if (wizardStep || !PhonePairingService.active && !phoneLaunchCommitted) View.VISIBLE else View.GONE
        setupDoneButton.isEnabled = !wizardStep || (!PhonePairingService.active && !phoneLaunchCommitted && wizardCanFinish())
        setupDoneButton.updateText(if (wizardStep) "Finish setup" else if (intent.getBooleanExtra(EXTRA_RETURN_TO_SETUP, false)) "Return to setup" else "Home screen")
        val activationReady = DesktopAccess.activationSetupComplete(this)
        val activationUi = activationUiStatus(activationReady)
        setupAccessButton.visibility = if (activationReady || activationUi.state == DesktopActivationUiPolicy.State.CONNECTED) View.GONE else View.VISIBLE
        setupAccessButton.updateText(if (computerReady) "Reactivate" else "Activate")
        setupAccessButton.isEnabled = !PhonePairingService.active && !phoneLaunchCommitted
        val activationInProgress = restoringDebugMode || activationStopPending || PhonePairingService.active || phoneLaunchCommitted
        settingsNavigator.summary("activation", activationSummary(activationUi))
        activationProgress.visibility = if (activationInProgress) View.VISIBLE else View.GONE
        activationStatus.updateText(if (activationInProgress) title.text.toString() else activationSummary(activationUi))
        activationStatusHint.updateText(activationExplanation(activationUi))
        val wirelessPrefs = WirelessPrefs(this)
        val wirelessSelected = wirelessPrefs.enabled
        val transportLabel = when (wirelessPrefs.mode) {
            CarLifeConnectionMode.USB -> "USB"
            CarLifeConnectionMode.WIFI -> "Wi-Fi"
            CarLifeConnectionMode.AUTO -> "Automatic"
        }
        connectionModeChoice.updateText("$transportLabel ▾")
        connectionModeChoice.isEnabled = enabled
        wirelessSetupButton.visibility = if (wirelessSelected) View.VISIBLE else View.GONE
        wirelessSetupButton.isEnabled = enabled
        accessHint.updateText(when {
            computerReady && !DelegatedDesktopInstrumentation.keyboardRoutingReady -> "DriveBridge is waiting for the head unit keyboard."
            desktop -> "$transportLabel CarLife · ${prefs.desktopResolutionLabel}"
            else -> "$transportLabel CarLife · DeX over ADB · 1280 × 720"
        })
        if (desktop) setup.visibility = View.GONE
        adbOptions.visibility = if (desktop) View.GONE else View.VISIBLE
        adbAdvanced.visibility = if (!desktop && manualAdbOpen) View.VISIBLE else View.GONE
        adbOptions.updateText(if (manualAdbOpen) "Hide manual entry" else "Enter address and ports manually")
        desktopChoice.updateText("Profile: $desktopProfileName ▾")
        desktopChoice.isEnabled = enabled
        installProfileButton.visibility = if (prefs.desktopMode == DesktopModePolicy.DRIVEDECK && !driveDeckInstalled) View.VISIBLE else View.GONE
        desktopChoiceHint.updateText(if (prefs.desktopMode == DesktopModePolicy.DRIVEDECK && !driveDeckInstalled)
            "Install DriveDeck for DriveBridge from Components for this profile. The regular DriveDeck version is not compatible."
            else if (!enabled) "Stop the connection to change the profile."
            else when (prefs.desktopMode) {
                DesktopModePolicy.DRIVEDECK -> "Map and player side by side on the head unit."
                DesktopModePolicy.SAMSUNG_DEX -> "Samsung desktop on the head unit."
                else -> "Application sidebar and Android desktop on the head unit."
            })
        accessChoice.updateText("Method: ${prefs.activationMethod.label} ▾")
        accessChoice.isEnabled = enabled
        accessChangeHint.visibility = if (enabled) View.GONE else View.VISIBLE
        accessChangeHint.updateText("Stop the connection to change the activation method.")
        activationRepairSection.visibility = if (!activationInProgress &&
            DesktopActivationUiPolicy.showRepair(IndependentRecoveryAccess.snapshot(this).kind)) View.VISIBLE else View.GONE
        activationRepairButton.isEnabled = enabled
        activationRepairHint.updateText("Closure of additional network debugging has not been confirmed. " +
            if (enabled) "Repair requires separate confirmation: it may interrupt computer and other application debugging connections."
            else "Stop the connection first. Then repair setup with separate confirmation.")
        finishComputerAccess.visibility = if (!wizardStep && DelegatedDesktopAccess.ownsActivation) View.VISIBLE else View.GONE
        finishComputerAccess.isEnabled = enabled && DelegatedDesktopAccess.ownsActivation
        densityChoice.isEnabled = enabled
        dpiAppsButton.isEnabled = desktop
        resolutionChoice.isEnabled = enabled && desktop
        fpsChoice.isEnabled = enabled && desktop
        resolutionChoice.updateText("Resolution: ${prefs.desktopResolutionLabel} ▾")
        densityChoice.updateText("Interface size: ${if (prefs.desktopDensity == 0) "auto" else "${prefs.desktopDensity} DPI"} ▾")
        fpsChoice.updateText("Video bitrate: ${prefs.desktopBitrateMbps} Mbps ▾")
        videoTuningHelp = if (desktop)
            "Frame rate adapts to the video and the phone and head unit capabilities. The selected bitrate sets the upper limit of the video stream."
            else "Automatic FPS and selected bitrate are unavailable in fallback ADB DeX mode. Use Shizuku for these settings in DeX."
        densityHelp = when {
            !enabled -> "Stop the connection to change video settings."
            !desktop -> "DeX over ADB uses 1280 × 720. The selected DPI applies on the next connection."
            else -> "Changes apply on the next connection. Auto selects DPI based on resolution."
        }
        applyingAccessChoice = true
        try { usbAudioChoice.control.isChecked = prefs.usbPlaybackAudio } finally { applyingAccessChoice = false }
        usbAudioChoice.setEnabled(enabled && prefs.useDelegated)
        autoMusicChoice.setEnabled(prefs.useDelegated)
        usbAudioHelp = when {
            !prefs.useDelegated -> "Audio transmission to CarLife is available in DriveBridge Access mode. Audio can remain on the car's Bluetooth connection here."
            !enabled -> "Stop the connection to change audio routing. ${if (prefs.usbPlaybackAudio) "Music and guidance are sent through CarLife." else "Audio remains on the phone's normal output."}"
            !prefs.usbPlaybackAudio -> "Audio remains on the phone's normal output, such as car Bluetooth."
            !DesktopAudioAccess.hasPermission(this) -> "Audio transmission is selected. Activate access to send phone music and guidance to CarLife."
            else -> "Phone music and guidance are sent through CarLife. Changes to this setting apply after reactivation."
        }
        usbAudioStatus.updateText(when {
            !prefs.useDelegated || !prefs.usbPlaybackAudio -> ""
            DesktopAudioState.error != null -> DesktopAudioState.error.orEmpty()
            !DesktopAudioAccess.hasPermission(this) -> "Activation required for audio transmission"
            else -> DesktopAudioState.status
        })
        usbAudioStatus.visibility = if (usbAudioStatus.text.isEmpty()) View.GONE else View.VISIBLE
        applyingAccessChoice = true
        try { panelControlChoice.control.isChecked = prefs.desktopPanelControl } finally { applyingAccessChoice = false }
        panelControlChoice.setEnabled(enabled && desktop)
        settingsNavigator.summary("phone-display", if (prefs.desktopPanelControl) "Controlled by DriveBridge" else "Controlled by phone")
        phoneControlDetails.visibility = View.VISIBLE
        idleModeChoice.isEnabled = desktop && prefs.desktopPanelControl
        idleTimeoutChoice.isEnabled = desktop && prefs.desktopPanelControl
        panelControlHelp = when {
            !desktop -> "Screen control is unavailable in fallback ADB DeX mode. Use Shizuku or the Android Desktop profile."
            !enabled -> "Stop the connection to change screen control access. The method and timer of an already enabled feature can be adjusted below."
            !prefs.desktopPanelControl -> "Enable screen control to change the blanking method and timer. Saved values are shown below."
            prefs.phoneScreenMode == PhoneIdleMode.CURTAIN -> "Keep DriveBridge open on the phone. Double-tap to remove dimming."
            PhonePanelPolicy.prefersCurtain -> "On this model, hardware power-off may blank the head unit video. Select Dim screen to preserve video."
            DelegatedPanelAccess.unsupportedThisActivation -> PhoneActivationPolicy.PANEL_MESSAGE
            !DelegatedPanelAccess.isAvailable(this) -> "For the timer and double-tap, reactivate on the phone or with --screen on a computer. DriveBridge will request panel control and screen activity timing access."
            else -> "Before turning off the panel, DriveBridge opens its own screen for double-tap. The previous phone application may pause until wake-up."
        }
        panelControlStatus.updateText(when {
            DexState.phoneScreenError != null -> DexState.phoneScreenError.orEmpty()
            !prefs.desktopPanelControl -> ""
            !desktop -> "Unavailable for the selected activation method"
            prefs.phoneScreenMode == PhoneIdleMode.CURTAIN -> ""
            prefs.useDelegated && DelegatedPanelAccess.unsupportedThisActivation -> PhoneActivationPolicy.PANEL_MESSAGE
            prefs.useDelegated && !DelegatedPanelAccess.isAvailable(this) -> "Activation required for panel control"
            else -> ""
        })
        panelControlStatus.visibility = if (panelControlStatus.text.isEmpty()) View.GONE else View.VISIBLE
        renderConnectionControl()
        renderPhoneActivationControls()
        renderPhoneScreenControl()
        renderSettingsOverview()
    }

    private fun renderPhoneActivationControls() {
        val method = prefs.activationMethod
        val desktopWifi = prefs.useDelegated && method == ActivationMethod.WIFI
        phoneActivationSection.visibility = if (desktopWifi) View.VISIBLE else View.GONE
        phoneActivationSection.keepScreenOn = desktopWifi && (PhonePairingService.active || phoneLaunchCommitted)
        if (wizardStep) {
            wizardComputerAction.updateText(if (DelegatedDesktopAccess.isReady(this)) "Reactivate" else "Activate")
            shizukuGrantButton.updateText(if (method == ActivationMethod.SHIZUKU && DesktopAccess.isReady(this)) "Reactivate" else "Activate")
        }
        computerActivationSection.visibility = if (method == ActivationMethod.COMPUTER) View.VISIBLE else View.GONE
        if (method == ActivationMethod.COMPUTER) {
            computerActivationInstructions.updateText(DesktopActivationGuide.instructions(prefs.usbPlaybackAudio, prefs.desktopPanelControl))
        }
        shizukuSetup.visibility = if (method == ActivationMethod.SHIZUKU) View.VISIBLE else View.GONE
        val nextReplyAttempt = PhonePairingService.replyAttempt()
        if (phoneReplyAttempt != nextReplyAttempt) { phonePairCode.text.clear(); phonePairCode.error = null }
        phoneReplyAttempt = nextReplyAttempt
        phonePairSection.visibility = if (phoneReplyAttempt != null) View.VISIBLE else View.GONE
        phonePairCode.isEnabled = phoneReplyAttempt != null
        phoneConnectSection.visibility = if (PhonePairingService.canSubmitConnectPort()) View.VISIBLE else View.GONE
        val baseReady = DelegatedDesktopAccess.isReady(this)
        val attempt = PhonePairingService.snapshot
        phoneActivationButton.updateText(when {
            phoneReplyAttempt != null -> "Confirm code"
            activationStopPending || PhonePairingService.active || phoneLaunchCommitted -> "Activating…"
            DesktopUsbDebugging.confirmedMissing(this) -> "Open debugging settings"
            baseReady -> "Reactivate"
            else -> "Activate"
        })
        phoneActivationButton.isEnabled = phoneReplyAttempt != null || canRetryFailedProjection() ||
            (!activationStopPending && !PhonePairingService.active && !phoneLaunchCommitted &&
            !screenBusy && !workerBusy.get() && permissionAction == null && !BridgeService.alive && !DexState.running)
        cancelPhoneActivationButton.visibility = if (PhonePairingService.active && attempt.phase != PhonePairingService.Phase.DISPATCHED) View.VISIBLE else View.GONE
        phoneActivationHint.updateText(when {
            PhonePairingService.active -> attempt.message
            DesktopUsbDebugging.required(this) && DesktopUsbDebugging.state(this) != DesktopUsbDebuggingPolicy.State.ENABLED ->
                DesktopUsbDebugging.INSTRUCTION
            canRetryFailedProjection() -> "Reactivation will stop the failed connection and recheck the desktop."
            BridgeService.alive || DexState.running -> "To reactivate, first stop the connection on the home screen."
            baseReady -> "Existing access is checked first. If it is ready, new codes and a Wi-Fi connection are not needed."
            prefs.hasPaired -> "Saved pairing is checked automatically. A new code is needed only if Android removed authorization."
            else -> "Enter the code once. DriveBridge uses saved pairing on reactivation."
        })
    }

    private fun lockIsolationHint(): String {
        if (prefs.desktopMode == DesktopModePolicy.SAMSUNG_DEX) return ""
        return "\n" + when (DexState.independentPhoneLock) {
            true -> "Locking the phone does not turn off the head unit display."
            false -> "Use DriveBridge screen blanking with this firmware."
            null -> "Display independence from phone locking has not yet been confirmed."
        }
    }

    private fun renderConnectionControl() {
        val wireless = !WirelessCarLife.preferUsb(this)
        val state = DesktopConnectionButtonPolicy.state(
            stopped = stopped, detached = !wireless && Actions.isUsbDetachedIdle(),
            serviceAlive = BridgeService.alive, desktopRunning = DexState.running,
            carLifeRunning = CarLifeState.running,
            videoFlowing = DesktopConnectionState.videoIsFlowing(SystemClock.elapsedRealtime()),
            failed = DexState.error != null || !wireless && Actions.lastUsbResult.state == Actions.UsbScanState.FAILED,
            working = screenBusy || deferredConnect || restartAt != 0L ||
                permissionAction != null || shizukuPermissionToken != null,
            connectionPending = armed || monitorBridge && BridgeService.alive,
        )
        connectionButtonState = state
        connectButton.updateText(state.label)
        val color = when (state) {
            DesktopConnectionButtonPolicy.State.IDLE -> Color.rgb(30, 120, 65)
            DesktopConnectionButtonPolicy.State.CONNECTING, DesktopConnectionButtonPolicy.State.CONNECTED -> Color.rgb(183, 40, 43)
        }
        if (connectButton.backgroundTintList?.defaultColor != color) {
            connectButton.backgroundTintList = ColorStateList.valueOf(color)
        }
        connectButton.setTextColor(Color.WHITE)
        connectButton.isEnabled = !phoneLaunchCommitted && !PhonePairingService.active
        connectButton.contentDescription = state.label
        connectButton.tooltipText = null
        connectButtonHint.updateText("The connection is not ready yet. Waiting can be stopped.")
        connectButtonHint.visibility = if (state == DesktopConnectionButtonPolicy.State.CONNECTING && !phoneLaunchCommitted) View.VISIBLE else View.GONE

    }

    private fun desktopIdleSessionReady(): Boolean = BridgeService.alive && DexState.running &&
        CarLifeState.running && DexState.error == null && DesktopConnectionState.aliveForIdleTimer(SystemClock.elapsedRealtime())

    private fun desktopConnectionReady(): Boolean = BridgeService.alive && DexState.running &&
        CarLifeState.running && DexState.error == null && DesktopConnectionState.videoIsFlowing(SystemClock.elapsedRealtime())

    private fun renderPhoneScreenControl() {
        val available = prefs.useDesktopService && BridgeService.alive && DexState.running && !stopped &&
            (prefs.desktopPanelControl || DexState.phoneScreenOff)
        val visibility = if (available) View.VISIBLE else View.GONE
        val mode = prefs.phoneScreenMode
        val canBlankPanel = available && prefs.desktopPanelControl && (prefs.useShizuku || prefs.useDelegated && DelegatedPanelAccess.isAvailable(this))
        idleModeChoice.updateText("Blanking method: ${mode.label} ▾")
        idleTimeoutChoice.updateText("Blank after: ${if (prefs.phoneTimerEnabled) prefs.phoneIdleTimeout.label else "No timer"} ▾")
        idleModeHelp = when {
            mode == PhoneIdleMode.CURTAIN -> "The DriveBridge window on the phone is dimmed. Keep it open. Double-tap the screen to restore the picture."
            prefs.useDelegated && DelegatedPanelAccess.unsupportedThisActivation -> PhoneActivationPolicy.PANEL_MESSAGE
            prefs.useDelegated && !DelegatedPanelAccess.hasPermission(this) -> "For hardware panel power-off, reactivate with screen control enabled."
            else -> "Phone panel power is turned off during projection. Double-tap restores the picture."
        }
        phoneCurtainButton.visibility = if (available && prefs.desktopPanelControl && mode == PhoneIdleMode.CURTAIN && !DexState.phoneScreenOff) View.VISIBLE else View.GONE
        phoneCurtainButton.updateText("Dim phone screen")
        phoneCurtainButton.isEnabled = desktopConnectionReady() && !DexState.phoneScreenBusy
        phoneScreenButton.visibility = if (DexState.phoneScreenOff || canBlankPanel && mode == PhoneIdleMode.PANEL) View.VISIBLE else View.GONE
        phoneScreenHint.visibility = visibility
        phoneScreenButton.updateText(when {
            DexState.phoneScreenBusy -> "Changing screen state…"
            DexState.phoneScreenOff -> "Turn on phone screen"
            else -> "Turn off phone panel"
        })
        val enabled = (canBlankPanel || DexState.phoneScreenOff) && !DexState.phoneScreenBusy
        if (phoneScreenButton.isEnabled != enabled) phoneScreenButton.isEnabled = enabled
        phoneScreenHint.updateText(DexState.phoneScreenError ?: idleModeHelp)
    }

    private fun togglePhoneScreen() {
        if (!(prefs.useShizuku || prefs.useDelegated && DelegatedPanelAccess.isAvailable(this)) || !BridgeService.alive || !DexState.running || stopped || DexState.phoneScreenBusy) return
        val action = if (DexState.phoneScreenOff) BridgeService.ACTION_PHONE_SCREEN_ON else BridgeService.ACTION_PHONE_SCREEN_OFF
        try { startService(Intent(this, BridgeService::class.java).setAction(action)) }
        catch (_: Exception) {
            android.app.AlertDialog.Builder(this)
                .setMessage("Could not change the phone screen state. Retry after connecting the desktop.")
                .setPositiveButton("OK", null).show()
        }
    }

    private fun beginConnect(explicit: Boolean) {
        if (!visible || endingComputerAccess || phoneLaunchCommitted || PhonePairingService.active) return
        if (prefs.desktopMode == DesktopModePolicy.DRIVEDECK && !driveDeckInstalled) {
            showState("Install DriveDeck for DriveBridge", "Open Components and install the adapted DriveDeck, then return to the connection.")
            return
        }
        if (DesktopBackendTransitionPolicy.blocksProjection(DelegatedDesktopAccess.ownsActivation, prefs.accessMode)) {
            if (explicit) showBackendHandoff(prefs.accessMode)
            else showState("End previous activation", "Select End access and close DriveBridge, then open the application to connect through ${accessLabel(prefs.accessMode)}.")
            return
        }
        if (WirelessPrefs(this).mode != CarLifeConnectionMode.WIFI) Actions.observeUsbConnection(this)
        // A deliberate retry must not be superseded by the next refresh noticing
        // the previous Stop (especially while a permission dialog is open).
        if (explicit || !stopped) observedStop = false
        when (Actions.connectDecision(explicit, BridgeService.alive, desktopConnectionReady())) {
            DexAutoConnectPolicy.Decision.STOPPED -> return
            DexAutoConnectPolicy.Decision.MONITOR -> {
                armed = true
                monitorBridge = true
                if (bridgeStartedAt == 0L) bridgeStartedAt = SystemClock.elapsedRealtime()
                if (desktopConnectionReady()) {
                    showState("$desktopName connected", "Video is already being sent through CarLife.")
                } else {
                    showState("Starting $desktopName…", "The connection is already in progress. Wait for video.", busy = true)
                }
                return
            }
            DexAutoConnectPolicy.Decision.RESTART -> {
                Actions.stopBridge(this, userInitiated = false)
                cancelContinuation()
                restartAt = SystemClock.elapsedRealtime()
                showState("Restarting connection…", "This takes a few seconds.", busy = true)
                return
            }
            DexAutoConnectPolicy.Decision.CONNECT -> Unit
        }
        if (prefs.useDelegated) { beginDelegated(explicit); return }
        if (prefs.useShizuku) { beginShizuku(explicit); return }
        if (!prefs.hasPaired) { showSetup(); return }
        if (!canBeginWork()) {
            deferredConnect = true
            return
        }
        withNetworkPermission {
            prepareAttempt(explicit)
            execute(flow.beginConnect(saved = savedEndpoint()))
        }
    }

    private fun continuePendingConnection() {
        if (stopped) return
        if (restartAt != 0L) {
            if (!BridgeService.alive) {
                restartAt = 0
                beginConnect(explicit = true)
            } else if (SystemClock.elapsedRealtime() - restartAt > 5_000) {
                restartAt = 0
                showState("Could not stop the desktop", "Select Stop and retry the connection.")
            }
        } else if (deferredConnect && !workerBusy.get()) {
            deferredConnect = false
            if (prefs.useDesktopService || prefs.hasPaired) beginConnect(explicit = false) else showSetup()
        }
    }

    private fun beginPair(manual: Boolean) {
        if (prefs.useDesktopService) return
        val value = code.text.toString()
        if (!value.matches(Regex("[0-9]{6}"))) {
            code.error = "Enter the six-digit code"
            code.requestFocus()
            showState("Enter pairing code", "The code is shown in the open wireless debugging window.")
            return
        }
        val endpoint = if (manual) manualEndpoint(pairPort) ?: return else null
        if (!canBeginWork()) return
        withNetworkPermission(endpoint?.host) {
            prepareAttempt(explicit = true)
            execute(flow.beginPair(value, manual = endpoint))
        }
    }

    private fun prepareAttempt(explicit: Boolean) {
        cancelContinuation()
        if (explicit) {
            observedStop = false
            Actions.resumeUsbAutoStart()
        }
        retryUsbPermission = explicit
        lastError = ""
        monitorBridge = false
        bridgeStartedAt = 0
    }

    private fun canBeginWork(): Boolean {
        if (!workerBusy.get()) return true
        deferredConnect = true // Only a connection may resume; never repeat pairing automatically.
        showState("Finishing the previous check…", "Wait for it to finish. Re-pairing does not start automatically.", busy = true)
        return false
    }

    private fun execute(command: DexSetupFlow.Command) {
        when (command) {
            DexSetupFlow.Command.None -> Unit
            is DexSetupFlow.Command.Discover -> {
                if (command.token != flow.token) return
                if (!hasNetworkPermission()) {
                    withNetworkPermission { execute(command) }
                    return
                }
                val pairing = command.kind == DexService.PAIRING
                showState(if (pairing) "Searching for pairing window…" else "Searching for phone…",
                    if (pairing) "Keep the code window open in split screen." else "Checking saved connection. Enable Wi-Fi and wireless debugging.", busy = true)
                startDiscovery(command.token)
                cancelDeadline()
                discoveryDeadline = Runnable { execute(flow.expired(command.token, command.kind)) }.also { main.postDelayed(it, DISCOVERY_TIMEOUT_MS) }
            }
            is DexSetupFlow.Command.Pair -> {
                cancelDeadline()
                showState("Pairing phone…", "Do not close the code window in Settings.", busy = true)
                launch(command.token, DexSetupFlow.Phase.PAIRING, {
                    runBlocking { DexAccess.pair(applicationContext, command.endpoint.port, command.code, command.endpoint.host) }
                }) {
                    code.text.clear()
                    phonePairCode.text.clear()
                    setup.visibility = View.GONE
                    execute(flow.paired(command.token))
                }
            }
            is DexSetupFlow.Command.Probe -> {
                cancelDeadline()
                showState("Checking phone…", "The CarLife connection will continue automatically after the check.", busy = true)
                launch(command.token, DexSetupFlow.Phase.PROBING, {
                    DexAccess.probe(applicationContext, command.endpoint.port, command.endpoint.host)
                    prefs.host = command.endpoint.host
                    prefs.connectPort = command.endpoint.port
                }) { execute(flow.verified(command.token)) }
            }
            is DexSetupFlow.Command.Ready -> {
                closeDiscovery()
                readyWithDesktop()
            }
            is DexSetupFlow.Command.ProbeFailed -> showSetupFailure(command.error, DexSetupFlow.Phase.PROBING)
            is DexSetupFlow.Command.NotFound -> {
                closeDiscovery()
                if (command.kind == DexService.PAIRING) {
                    setup.visibility = View.VISIBLE
                    showState("Pairing window not found", "Open the code window in split screen, enter a fresh code and select Pair and connect.")
                } else {
                    showState("Phone not found yet", "Enable Wi-Fi and wireless debugging, then select Connect. Re-pairing is normally unnecessary.")
                }
            }
        }
    }

    private fun launch(token: Long, phase: DexSetupFlow.Phase, work: () -> Unit, success: () -> Unit) {
        if (!workerBusy.compareAndSet(false, true)) {
            flow.cancel()
            closeDiscovery()
            showState("The previous check is still finishing", "Select the required button again after a few seconds.")
            return
        }
        worker.execute {
            val result = runCatching(work)
            workerBusy.set(false)
            main.post {
                if (!visible || isDestroyed || stopped || !flow.isCurrent(token, phase)) return@post
                result.fold(onSuccess = { success() }, onFailure = { failure ->
                    if (phase == DexSetupFlow.Phase.PROBING && failure is DexAccessException) {
                        execute(flow.probeFailed(token, failure))
                        return@fold
                    }
                    flow.failed(token)
                    showSetupFailure(failure, phase)
                })
            }
        }
    }

    private fun showSetupFailure(failure: Throwable, phase: DexSetupFlow.Phase) {
        closeDiscovery()
        armed = false
        lastError = failure.message ?: failure.javaClass.simpleName
        if (phase == DexSetupFlow.Phase.PAIRING) {
            code.text.clear()
            setup.visibility = View.VISIBLE
        }
        showState(if (phase == DexSetupFlow.Phase.PAIRING) "Pairing incomplete" else "Phone not ready yet", friendlyFailure(failure, phase))
        AppLog.i("DEX setup failed: ${failure.javaClass.simpleName}")
    }

    private fun startDiscovery(token: Long) {
        if (discovery != null && discoveryToken == token) return
        closeDiscovery()
        discoveryToken = token
        discovery = DexDiscovery(this) { pairing, connection, error ->
            if (!visible || token != flow.token) return@DexDiscovery
            applyingFields = true
            try {
                (pairing ?: connection)?.let { if (!hostEdited) host.setText(it.host) }
                if (!pairPortEdited) pairPort.setText(pairing?.port?.toString().orEmpty())
                if (!connectPortEdited && connection != null) connectPort.setText(connection.port.toString())
            } finally { applyingFields = false }
            lastDiscovery = "Pairing: ${pairing?.let { "${it.host}:${it.port}" } ?: "not found"}\nConnection: ${connection?.let { "${it.host}:${it.port}" } ?: "not found"}"
            if (error != null) lastError = error
            execute(flow.discovered(token, pairing, connection))
        }.also { it.start() }
    }

    private fun closeDiscovery() {
        cancelDeadline()
        discovery?.close()
        discovery = null
        discoveryToken = -1
    }
    private fun cancelDeadline() {
        discoveryDeadline?.let(main::removeCallbacks)
        discoveryDeadline = null
    }

    private fun cancelContinuation() {
        flow.cancel()
        closeDiscovery()
        armed = false
        monitorBridge = false
        deferredConnect = false
        screenBusy = false
        restartAt = 0
        permissionAction = null
        shizukuPermissionToken = null
    }

    private fun stop() {
        if (phoneLaunchCommitted) return
        cancelContinuation()
        code.text.clear()
        phonePairCode.text.clear()
        Actions.stopBridge(this)
        showState("Stopped", "Reconnect USB or select Connect.")
    }

    private fun usbAttached() {
        if (phoneLaunchCommitted || PhonePairingService.active || WirelessPrefs(this).mode == CarLifeConnectionMode.WIFI) return
        Actions.observeUsbConnection(this)
        if (stopped) return
        when {
            !CarLifeState.running && BridgeService.alive && prefs.useDesktopService && DesktopAccess.isReady(this) -> {
                armed = true
                scanUsb(retryPermission = false)
            }
            armed -> scanUsb(retryPermission = false)
            screenBusy -> Unit // The active flow will scan USB after its single probe completes.
            prefs.useDesktopService || prefs.hasPaired -> beginConnect(explicit = false)
            else -> showSetup()
        }
    }

    private fun scanUsb(retryPermission: Boolean) {
        if (!visible || stopped || !armed || WirelessPrefs(this).mode == CarLifeConnectionMode.WIFI) return
        if (prefs.useDesktopService && !DesktopAccess.isReady(this)) {
            cancelContinuation()
            showAccessSetup()
            return
        }
        lastUsbScanAt = SystemClock.elapsedRealtime()
        showUsbResult(Actions.scan(this, "DeX: phone ready", retryPermission))
    }

    private fun showUsbResult(result: Actions.UsbScanResult) {
        when (result.state) {
            Actions.UsbScanState.DETACHED -> showUsbDetached()
            Actions.UsbScanState.WAITING_FOR_ACCESSORY -> {
                monitorBridge = false
                bridgeStartedAt = 0
                showState("Ready for automatic connection", if (prefs.useDesktopService)
                    "Open CarLife on the head unit and connect the USB cable. The desktop will start automatically; Wi-Fi and pairing are not needed for the connection."
                else "Open CarLife on the head unit and connect a USB data cable.")
            }
            Actions.UsbScanState.PERMISSION_REQUESTED -> showState("Grant USB access", "Confirm the system prompt on the phone. The desktop will then start automatically.")
            Actions.UsbScanState.STARTING, Actions.UsbScanState.ALREADY_RUNNING -> {
                monitorBridge = true
                if (bridgeStartedAt == 0L) bridgeStartedAt = SystemClock.elapsedRealtime()
                showState("Starting $desktopName…", "Waiting for the CarLife connection and phone video.", busy = true)
            }
            Actions.UsbScanState.FAILED -> {
                armed = false
                lastError = result.detail.orEmpty()
                showState("USB connection failed", "Grant USB access or reconnect the cable, then select Connect.")
            }
        }
    }

    private fun showUsbDetached() {
        cancelContinuation()
        bridgeStartedAt = 0
        lastError = ""
        if (BridgeService.alive) {
            showState("USB disconnected", "Brief reconnection window. If the cable is not reconnected, the session will end automatically.")
        } else {
            showState("Session stopped", "The phone can be connected to a computer. On the next CarLife connection, the desktop will start automatically if access is active.")
        }
    }

    private fun showSetup() {
        if (prefs.useDelegated) { showDelegatedSetup(); return }
        if (prefs.useShizuku) { showShizukuSetup(DexPrivilegeAccess.status(this)); return }
        setup.visibility = View.VISIBLE
        showState("Initial connection required", "Enter the code from debugging settings once. The application will then connect automatically.")
    }

    private fun showState(value: String, explanation: String, busy: Boolean = false) {
        title.updateText(value)
        val panelWarning = prefs.useDelegated && DelegatedPanelAccess.unsupportedThisActivation &&
            !explanation.contains(PhoneActivationPolicy.PANEL_MESSAGE)
        hint.updateText(if (panelWarning) explanation + "\n" + PhoneActivationPolicy.PANEL_MESSAGE else explanation)
        screenBusy = busy
        val visibility = if (busy) View.VISIBLE else View.GONE
        if (progress.visibility != visibility) progress.visibility = visibility
        inputViews.forEach { if (it.isEnabled == busy) it.isEnabled = !busy }
        renderAccessControls()
    }

    private fun friendlyFailure(error: Throwable, phase: DexSetupFlow.Phase): String {
        val pairing = phase == DexSetupFlow.Phase.PAIRING
        val problem = error as? DexAccessException
        return when (problem?.reason) {
            DexAccessReason.PERMISSION_DENIED -> "Allow the application to access the local network, then retry the connection."
            DexAccessReason.INVALID_HOST, DexAccessReason.NETWORK_UNREACHABLE -> "Connect to Wi-Fi and enable wireless debugging, then retry."
            DexAccessReason.IDENTITY_FAILURE -> "Could not open the saved key. Send the log from Settings."
            DexAccessReason.AUTHORIZATION_REJECTED, DexAccessReason.TLS_VERSION_UNSUPPORTED, DexAccessReason.TLS_PROTOCOL,
            DexAccessReason.LOCAL_ADB_CONFIGURATION, DexAccessReason.LOCAL_ADB_RESTORE_REQUIRED,
            DexAccessReason.USB_DEBUGGING_DISABLED -> problem?.message.orEmpty()
            DexAccessReason.PAIR_REJECTED -> "Open a new pairing window and enter a fresh code. Keep the window open until completion."
            else -> if (pairing) "Open a new code window in split screen and retry. If the error persists, send the log." else "Verify that wireless debugging is enabled and select Connect. If the phone removed pairing, set it up again in Activation."
        }
    }

    private fun hasNetworkPermission() = Build.VERSION.SDK_INT < 37 ||
        checkSelfPermission(Manifest.permission.ACCESS_LOCAL_NETWORK) == PackageManager.PERMISSION_GRANTED

    private fun withNetworkPermission(address: String? = null, action: () -> Unit) {
        if (hasNetworkPermission() || address == "127.0.0.1" || address == "::1") { action(); return }
        permissionAction = action
        showState("Allow discovery of this phone", "Local network access is required for automatic connection.")
        if (Build.VERSION.SDK_INT >= 37) requestPermissions(arrayOf(Manifest.permission.ACCESS_LOCAL_NETWORK), REQUEST_NETWORK)
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == REQUEST_SETTINGS_NOTIFICATIONS) {
            refreshPermissionList()
            renderSettingsOverview()
            return
        }
        if (requestCode == REQUEST_CALL_CONTROLS) {
            if (!com.headswap.desk.PhoneCallControls(this).permissionsGranted()) {
                com.headswap.desk.AppLog.i("calls: call control permissions denied; call controls off")
                prefs.callControls = false
                callControlsChoice.control.isChecked = false
            }
            refreshPermissionList()
            return
        }
        if (requestCode == REQUEST_PAIRING_NOTIFICATIONS) {
            val action = pairingPermissionAction
            pairingPermissionAction = null
            action?.invoke()
            return
        }
        if (requestCode != REQUEST_NETWORK) return
        val action = permissionAction
        permissionAction = null
        if (hasNetworkPermission() && visible) action?.invoke() else if (visible) {
            showState("Local network permission required", "Grant it in application settings, then retry.")
        }
    }

    private fun savedEndpoint(): DexEndpoint? {
        return if (prefs.connectPort in 1..65535 && DexAccess.acceptsHost(prefs.host)) DexEndpoint(prefs.host, prefs.connectPort) else null
    }
    private fun manualEndpoint(port: EditText): DexEndpoint? {
        val address = host.text.toString().trim()
        val number = port.text.toString().toIntOrNull()
        if (!DexAccess.acceptsHost(address)) {
            host.error = "This phone's IP address is required"
            return null
        }
        if (number == null || number !in 1..65535) { port.error = "Enter a port from 1 to 65535"; return null }
        return DexEndpoint(address, number)
    }

    private fun openDebugSettings() {
        try { startActivity(Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS)) }
        catch (_: Exception) { startActivity(Intent(Settings.ACTION_SETTINGS)) }
    }
    private fun watch(field: EditText, edited: () -> Unit) {
        field.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) { if (!applyingFields) edited() }
            override fun afterTextChanged(s: Editable?) = Unit
        })
    }
    private fun TextView.updateText(value: String) { if (text.toString() != value) text = value }
    private fun dp(value: Int) = (value * resources.displayMetrics.density).toInt()
}
