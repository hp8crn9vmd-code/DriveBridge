package com.headswap.desk.qa

import android.app.Activity
import android.app.Instrumentation
import android.app.UiAutomation
import android.content.*
import android.graphics.Bitmap
import android.graphics.PixelFormat
import android.hardware.display.DisplayManager
import android.media.AudioAttributes
import android.media.AudioRecord
import android.media.ImageReader
import android.os.*
import android.view.Display
import android.view.KeyEvent
import com.headswap.desk.dex.*
import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.math.*

/** Actual production VDM gateway, external-UID apps, local IME and registered playback capture. */
internal object VdmFunctionalProbe {
    @JvmStatic @JvmOverloads fun run(test: Instrumentation, audio: Boolean, keepPhoneAwake: Boolean = false) {
        val result = Bundle()
        var ui: UiAutomation? = null
        var scene: Scene? = null
        try {
            check(Build.HARDWARE in listOf("ranchu", "goldfish"))
            check(Build.VERSION.SDK_INT >= 33 && (!audio || Build.VERSION.SDK_INT >= 37))
            val legacyIme = Build.VERSION.SDK_INT < 37
            check(!keepPhoneAwake || (legacyIme && !audio))
            result.putString("imePowerScenario", if (keepPhoneAwake) "PHONE_ON" else "PHONE_OFF")
            val automation = test.getUiAutomation(UiAutomation.FLAG_DONT_SUPPRESS_ACCESSIBILITY_SERVICES)
            ui = automation
            automation.adoptShellPermissionIdentity(DelegatedDesktopAccess.ADD_TRUSTED_DISPLAY,
                DelegatedDesktopAccess.ADD_ALWAYS_UNLOCKED_DISPLAY, DelegatedDesktopAccess.INJECT_EVENTS,
                DelegatedDesktopAccess.REAL_GET_TASKS, DelegatedDesktopAccess.MEDIA_CONTENT_CONTROL,
                ShellDisplayIme.PERMISSION, "android.permission.DUMP", "android.permission.WAKE_LOCK",
                "android.permission.CAPTURE_AUDIO_OUTPUT", "android.permission.MODIFY_AUDIO_ROUTING")
            val active = Scene(test, automation, legacyIme = legacyIme).also { scene = it }
            active.start(threeChildren = legacyIme)
            result.putInt("sdk", Build.VERSION.SDK_INT)
            if (audio) verifyAudio(active, result) else verifyIme(active, result, keepPhoneAwake)
        } catch (error: Throwable) {
            result.putString("error", android.util.Log.getStackTraceString(error))
            scene?.let { active ->
                runCatching { active.frames.lastOrNull()?.save(File(active.context.filesDir, "qa-vdm-functional-failed.png")) }
                runCatching { File(active.context.filesDir, "qa-vdm-functional-inputmethod.txt")
                    .writeText(shell(active.ui, "dumpsys input_method")) }
                runCatching { result.putString("fixture", active.fixture()) }
                runCatching { File(active.context.filesDir, "qa-vdm-functional-input.txt")
                    .writeText(shell(active.ui, "dumpsys input")) }
                runCatching { File(active.context.filesDir, "qa-vdm-functional-window.txt")
                    .writeText(shell(active.ui, "dumpsys window windows")) }
            }
        } finally {
            runCatching { scene?.close() }.onFailure { result.putString("cleanupError", it.toString()) }
            ui?.let {
                runCatching { shell(it, "input keyevent KEYCODE_WAKEUP") }
                runCatching { shell(it, "wm dismiss-keyguard") }
                it.dropShellPermissionIdentity()
            }
        }
        test.finish(if (result.containsKey("error") || result.containsKey("cleanupError")) Activity.RESULT_CANCELED else Activity.RESULT_OK, result)
    }

    private fun verifyIme(scene: Scene, result: Bundle, keepPhoneAwake: Boolean) {
        val expectedPhoneState = if (keepPhoneAwake) Display.STATE_ON else Display.STATE_OFF
        result.putString("imeStage", "CREATE_CHILD")
        val (token, child) = scene.child(1280, 720)
        scene.remote.launchChildApp(token, scene.fixturePackage, VdmImeFixture::class.java.name)
        await {
            val state = scene.fixture()
            state.contains("display=$child ") && Regex("width=([1-9][0-9]*)").containsMatchIn(state) &&
                shell(scene.ui, "dumpsys input").lineSequence().any {
                    it.contains(VdmImeFixture::class.java.name) && Regex("\\bdisplayId=$child\\b").containsMatchIn(it) && !it.contains("NOT_VISIBLE")
                }
        }
        // Distinguish an unavailable observer (-1) from a genuinely visible IME (1).
        check(DelegatedInputGateway.imeRoutesReady()) { "Keyboard route not confirmed" }
        val initialVisibility = scene.gateway.childImeVisibility(child, token)
        result.putInt("initialGatewayImeVisibility", initialVisibility)
        result.putBoolean("initialFixtureImeVisible", scene.fixture().contains("ime=true"))
        result.putBoolean("activationImeAvailable", ShellDisplayIme.availableInActivation(scene.context))
        if (initialVisibility != 0) {
            val direct = runCatching { ShellDisplayIme.isVisible(child, if (Build.VERSION.SDK_INT >= 37) 2000 else Process.myUid()) }
            result.putString("directImeObservation", direct.fold(
                { it.toString() },
                { e -> generateSequence(e) { it.cause }.take(4).joinToString(" -> ") { it.javaClass.simpleName } }
            ))
        }
        check(initialVisibility == 0) { "Initial gateway IME visibility=$initialVisibility" }
        check(runCatching { scene.gateway.childImeVisibility(0, token) }.isFailure)
        check(runCatching { scene.gateway.childImeVisibility(child, Binder()) }.isFailure)
        check(runCatching { scene.gateway.childImeVisibility(Int.MAX_VALUE, token) }.isFailure)
        result.putBoolean("imeRejectsPrimaryForeignAndWrongToken", true)
        // API33/34 diagnostic artifacts proved that a real keyboard is composed on
        // the child while the fixture's insets observer remains false. On those
        // APIs require the actual input window and compositor evidence instead.
        // Preserve the stricter fixture-insets gate on newer APIs.
        val legacyInsets = Build.VERSION.SDK_INT in 33..34
        result.putString("imeVisibilityEvidence", if (legacyInsets) "GATEWAY_WINDOW_PIXELS" else "GATEWAY_INSETS_PIXELS")
        await { scene.frames.last().color(16, 400) != null && scene.frames.last().changedLowerRegion() <= 250 }
        result.putInt("hiddenBaselineChangedPixels", scene.frames.last().changedLowerRegion())
        result.putString("imeStage", "PHONE_POWER")
        if (!keepPhoneAwake) shell(scene.ui, "input keyevent KEYCODE_SLEEP")
        await { scene.displays.getDisplay(0).state == expectedPhoneState }
        check(scene.displays.getDisplay(child).state == Display.STATE_ON)
        result.putInt("phoneStateBeforeTouch", scene.displays.getDisplay(0).state)
        result.putInt("childStateBeforeTouch", scene.displays.getDisplay(child).state)
        val state = scene.fixture()
        val x = Regex(" x=(\\d+)").find(state)!!.groupValues[1].toFloat()
        val y = Regex(" y=(\\d+)").find(state)!!.groupValues[1].toFloat()
        scene.remote.injectChildTouch(token, KeyEvent.ACTION_DOWN, x, y)
        scene.remote.injectChildTouch(token, KeyEvent.ACTION_UP, x, y)
        result.putString("imeStage", "WAIT_VISIBLE")
        try {
            await {
                scene.gateway.childImeVisibility(child, token) == 1 &&
                    if (legacyInsets) scene.onDisplay(child, " InputMethod'") &&
                        scene.frames.last().changedLowerRegion() > 250
                    else scene.fixture().contains("ime=true")
            }
        } finally {
            result.putInt("gatewayImeAfterTouch", runCatching { scene.gateway.childImeVisibility(child, token) }.getOrDefault(-1))
            result.putInt("phoneStateAfterTouch", scene.displays.getDisplay(0).state)
            result.putInt("childStateAfterTouch", scene.displays.getDisplay(child).state)
        }
        check(scene.displays.getDisplay(0).state == expectedPhoneState)
        // Insets/WM visibility can precede the animation's first compositor frame.
        // The fixture is solid green below the input; the actual IME must change that region.
        await { scene.frames.last().changedLowerRegion() > 250 && scene.gateway.childImeVisibility(child, token) == 1 }
        result.putBoolean("fixtureInsetsVisible", scene.fixture().contains("ime=true"))
        result.putInt("visibleChangedPixels", scene.frames.last().changedLowerRegion())
        check(scene.displays.getDisplay(child).state == Display.STATE_ON)
        scene.frames.last().save(File(scene.context.filesDir, "qa-vdm-ime-visible.png"))
        result.putBoolean(if (keepPhoneAwake) "localImeVisibleWithPhoneOn" else "localImeVisibleWithPhoneOff", true)
        result.putString("imeStage", "ENTER_TEXT")
        scene.remote.injectKey(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_A)
        scene.remote.injectKey(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_A)
        await { scene.fixture().contains("text=a ") }
        scene.remote.injectKey(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_BACK)
        scene.remote.injectKey(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_BACK)
        await {
            scene.gateway.childImeVisibility(child, token) == 0 &&
                scene.frames.last().changedLowerRegion() <= 250 &&
                (legacyInsets || scene.fixture().contains("ime=false"))
        }
        result.putInt("hiddenAfterBackChangedPixels", scene.frames.last().changedLowerRegion())
        check(scene.displays.getDisplay(child).state == Display.STATE_ON)
        check(scene.displays.getDisplay(0).state == expectedPhoneState)
        check(scene.onDisplay(child, VdmImeFixture::class.java.name)) { "Back closed the text activity" }
        check(scene.fixture().contains("text=a "))
        scene.frames.last().save(File(scene.context.filesDir, "qa-vdm-ime-hidden.png"))
        result.putBoolean("textEnteredAndSingleBackKeepsField", true)
        scene.remote.closeChildDisplay(token)
        await { scene.displays.getDisplay(child) == null }
        check(runCatching { scene.gateway.childImeVisibility(child, token) }.isFailure)
        result.putBoolean("imeRejectsReleasedChild", true)
        result.putString("imeStage", "COMPLETE")
        result.putInt("child", child)
    }

    private fun verifyAudio(scene: Scene, result: Bundle) {
        val (_, child) = scene.child(640, 360)
        val uid = scene.context.packageManager.getApplicationInfo(scene.fixturePackage, 0).uid
        check(uid != Process.myUid()) { "Audio fixture must have a different UID" }
        shell(scene.ui, "input keyevent KEYCODE_SLEEP")
        await { scene.displays.getDisplay(0).state == Display.STATE_OFF }
        // Start with the excluded usage, so previous fixture playback cannot make it pass.
        for (usage in intArrayOf(AudioAttributes.USAGE_ALARM, AudioAttributes.USAGE_MEDIA,
            AudioAttributes.USAGE_ASSISTANCE_NAVIGATION_GUIDANCE, AudioAttributes.USAGE_ASSISTANT)) {
            RegisteredPlaybackMix.open(scene.context).use { mix ->
                val record = mix.record
                record.startRecording()
                check(record.recordingState == AudioRecord.RECORDSTATE_RECORDING)
                val launch = shell(scene.ui, "am start -W --display $child -f 0x10008000 -n " +
                    "${scene.fixturePackage}/${MixToneActivity::class.java.name} --ei usage $usage")
                check("Status: ok" in launch) { "Tone did not start: $launch" }
                await { scene.onDisplay(child, MixToneActivity::class.java.name) }
                val frequency = if (usage == AudioAttributes.USAGE_ASSISTANCE_NAVIGATION_GUIDANCE) 1500 else 1000
                val pcm = ShortArray(1920)
                var samples = 0; var peak = 0; var matching = 0
                val until = SystemClock.elapsedRealtime() + 3200
                while (SystemClock.elapsedRealtime() < until) {
                    val count = record.read(pcm, 0, pcm.size, AudioRecord.READ_NON_BLOCKING)
                    check(count >= 0) { "PCM read failed $count" }
                    val frames = count / 2
                    var real = 0.0; var imaginary = 0.0; var energy = 0.0
                    for (index in 0 until frames) {
                        val value = pcm[index * 2].toInt()
                        peak = max(peak, abs(value))
                        val angle = 2 * PI * index * frequency / 48000
                        real += value * cos(angle); imaginary += value * sin(angle)
                        energy += value.toDouble() * value
                    }
                    if (frames >= 192 && energy > frames * 64 &&
                        2 * (real * real + imaginary * imaginary) > .7 * frames * energy) matching++
                    samples += frames
                    SystemClock.sleep(8)
                }
                val value = "frames=$samples peak=$peak frequencyHz=$frequency matchingWindows=$matching display=$child"
                result.putString("usage_$usage", value)
                check(samples >= 24000 && if (usage == AudioAttributes.USAGE_ALARM) matching == 0 else matching >= 3) {
                    "Unexpected captured VDM playback: $value"
                }
                check(scene.displays.getDisplay(0).state == Display.STATE_OFF) { "Playback woke the phone" }
                record.stop()
            }
        }
        result.putBoolean("externalUidPlaybackFromVdmChild", true)
        result.putBoolean("phoneRemainsOffDuringPlayback", true)
    }

    internal class Scene(val test: Instrumentation, val ui: UiAutomation, private val legacyIme: Boolean = false) : AutoCloseable {
        val context = test.targetContext
        val fixturePackage = test.context.packageName
        val displays = context.getSystemService(DisplayManager::class.java)
        val gateway = DelegatedInputGateway(context)
        val frames = mutableListOf<Frames>()
        lateinit var remote: IDexUserService
        private var lease: DelegatedBootstrapState.Lease? = null
        private var host: AutoCloseable? = null
        private var bound = false
        private val ready = CountDownLatch(1)
        private var group = -1
        var parent = -1
            private set
        private val connection = object : ServiceConnection {
            override fun onServiceConnected(name: ComponentName, binder: IBinder) {
                remote = IDexUserService.Stub.asInterface(binder); ready.countDown()
            }
            override fun onServiceDisconnected(name: ComponentName) { }
        }
        fun start(threeChildren: Boolean = false, reuseAuthenticatedLegacyHelper: Boolean = false) {
            lease = DelegatedDesktopAccess.begin { }
            if (reuseAuthenticatedLegacyHelper) {
                check(Build.VERSION.SDK_INT < 37 && ShellPanelClient.isConnected) { "Existing authenticated legacy helper required" }
                // The caller owns its lifetime. The actual display ownership checks below remain mandatory.
            } else {
                host = VdmProbeHost.start(test, ui)
            }
            val token = Binder()
            gateway.beginGeneration(1, token, true, mode = if (threeChildren) DesktopModePolicy.ANDROID_DESKTOP else DesktopModePolicy.DRIVEDECK)
            val intent = Intent(context, DelegatedDesktopService::class.java)
                .setAction(DelegatedDesktopService.BIND_ACTION_PREFIX + "vdm-functional-" + SystemClock.uptimeMillis())
                .putExtras(Bundle().apply { putBinder(DelegatedInputGateway.EXTRA_BINDER, gateway) })
            bound = context.bindService(intent, connection, Context.BIND_AUTO_CREATE)
            check(bound && ready.await(8, TimeUnit.SECONDS))
            val parentPixels = Frames(1280, 720).also(frames::add)
            parent = remote.startDesktopSized(parentPixels.reader.surface, token, 1280, 720, 128,
                DesktopModePolicy.ANDROID_DESKTOP)
            val parentDisplay = checkNotNull(displays.getDisplay(parent)) { "Parent display unavailable" }
            check(parent > 0 && parentDisplay.isValid && parentDisplay.flags and 128 != 0) {
                "Expected a live trusted projection display"
            }
            val reportedGroup = if (Build.VERSION.SDK_INT >= 37) gateway.verifiedVdmGroup(parent)
                else DesktopDisplayIsolation.groupId(parentDisplay)
            if (threeChildren && Build.VERSION.SDK_INT < 37) {
                // Local display split tests prove owned task placement, not wake-lock isolation.
                // The authenticated gateway already verified the actual parent UID at registration.
                // Retain the independent-group requirement for the dedicated isolation/VDM probes.
                check(parent in DelegatedInputGateway.ownedDisplayIds()) { "Parent ownership registration missing" }
                check(ShellPanelClient.verifiesDisplayOwner(parent)) { "Parent owner not confirmed by helper" }
                group = reportedGroup ?: -1
            } else {
                group = checkNotNull(reportedGroup) { "Display group readback unavailable" }
                check(group > 0 && (Build.VERSION.SDK_INT < 37 || VdmHostLink.ownsDisplay(parent)))
                if (Build.VERSION.SDK_INT >= 37) {
                    // Exercise the actual separate helper even when local evidence is readable.
                    check(ShellPanelClient.verifiesVdmDisplay(parent, group)) { "Independent helper rejected correct display" }
                    check(!ShellPanelClient.verifiesVdmDisplay(parent, if (group == Int.MAX_VALUE) group - 1 else group + 1)) {
                        "Independent helper accepted incorrect group"
                    }
                    check(!ShellPanelClient.verifiesVdmDisplay(0, group)) { "Primary phone display was accepted" }
                }
            }
        }
        fun child(w: Int, h: Int): Pair<IBinder, Int> {
            val token = Binder()
            val pixels = Frames(w, h).also(frames::add)
            val id = remote.createChildDisplay(pixels.reader.surface, token, w, h, 128)
            val display = checkNotNull(displays.getDisplay(id))
            if (Build.VERSION.SDK_INT >= 37) {
                check(gateway.verifiedVdmGroup(id) == group && VdmHostLink.ownsDisplay(id))
            } else if (legacyIme) {
                // Legacy helper verifies the actual registered owner. Group readback may be
                // unavailable; the IME test independently requires phone OFF and child ON.
                check(id in DelegatedInputGateway.ownedDisplayIds() && ShellPanelClient.verifiesDisplayOwner(id))
                check(DesktopDisplayIsolation.independent(display))
            } else {
                // LOCAL owns independent groups per display; only VDM guarantees one family group.
                check(DesktopDisplayIsolation.confirmedIndependence(display) == true)
            }
            return token to id
        }
        // The fixture must have a visible input window on the exact child display.
        // API37 hides TaskInfo.displayId from this app process; use the same independent
        // system observation already required for the IME and raw input fixtures.
        fun onDisplay(id: Int, name: String): Boolean =
            shell(ui, "dumpsys input").lineSequence().any {
                it.contains(name) && Regex("\\bdisplayId=$id\\b").containsMatchIn(it) &&
                    !it.contains("NOT_VISIBLE")
            }
        fun fixture(): String = shell(ui, "run-as $fixturePackage cat files/vdm-ime.txt")
        override fun close() {
            val stopped = runCatching { if (::remote.isInitialized) remote.stop() }.isSuccess
            val native = VdmHostLink.nativeHostLifetime
            host?.close()
            if (!stopped && native?.isBinderAlive == true) await { !native.isBinderAlive }
            if (bound) context.unbindService(connection)
            gateway.deactivate()
            lease?.let(DelegatedDesktopAccess::end)
            frames.forEach(Frames::close)
        }
    }

    internal class Frames(w: Int, h: Int) : AutoCloseable {
        val reader = ImageReader.newInstance(w, h, PixelFormat.RGBA_8888, 3)
        private val thread = HandlerThread("qa-vdm-functional-images").apply { start() }
        private var bitmap: Bitmap? = null
        init {
            reader.setOnImageAvailableListener({ source -> source.acquireLatestImage()?.use { image ->
                val plane = image.planes[0]
                val padded = Bitmap.createBitmap(plane.rowStride / plane.pixelStride, image.height, Bitmap.Config.ARGB_8888)
                padded.copyPixelsFromBuffer(plane.buffer)
                val crop = Bitmap.createBitmap(padded, 0, 0, image.width, image.height)
                synchronized(this) { bitmap?.recycle(); bitmap = crop }
                if (padded !== crop) padded.recycle()
            } }, Handler(thread.looper))
        }
        @Synchronized fun color(x: Int, y: Int): Int? = bitmap?.getPixel(x, y)
        @Synchronized fun changedLowerRegion(): Int {
            val frame = bitmap ?: return 0
            var changed = 0
            for (y in frame.height / 2 until frame.height - 64 step 8)
                for (x in 8 until frame.width - 8 step 8)
                    if ((frame.getPixel(x, y) and 0xffffff) != 0x164934) changed++
            return changed
        }
        /** Measure known test fixture colors in the actual composed parent frame. */
        private fun matchesFixture(color: Int, touched: Boolean): Boolean =
            kotlin.math.abs(android.graphics.Color.red(color) - if (touched) 168 else 12) <= 10 &&
                kotlin.math.abs(android.graphics.Color.green(color) - if (touched) 45 else 89) <= 10 &&
                kotlin.math.abs(android.graphics.Color.blue(color) - if (touched) 145 else 56) <= 10

        @Synchronized fun fixtureColorFraction(touched: Boolean = false): Double {
            val frame = bitmap ?: return 0.0
            var hits = 0
            var total = 0
            for (y in 0 until frame.height step 8) for (x in 0 until frame.width step 8) {
                if (matchesFixture(frame.getPixel(x, y), touched)) hits++
                total++
            }
            return if (total == 0) 0.0 else hits.toDouble() / total
        }

        /** Pick a real matching pixel near the center of the fixture's visible region. */
        @Synchronized fun fixtureTouchPoint(touched: Boolean): Pair<Float, Float>? {
            val frame = bitmap ?: return null
            val matches = mutableListOf<Pair<Int, Int>>()
            for (y in 8 until frame.height - 8 step 8) for (x in 8 until frame.width - 8 step 8) {
                if (matchesFixture(frame.getPixel(x, y), touched)) matches.add(x to y)
            }
            if (matches.size < 16) return null
            val cx = matches.map { it.first }.average()
            val cy = matches.map { it.second }.average()
            val nearest = matches.minBy { (x, y) -> (x - cx) * (x - cx) + (y - cy) * (y - cy) }
            return nearest.first.toFloat() to nearest.second.toFloat()
        }
        @Synchronized fun save(file: File) { file.outputStream().use { checkNotNull(bitmap).compress(Bitmap.CompressFormat.PNG, 100, it) } }
        override fun close() {
            reader.setOnImageAvailableListener(null, null); thread.quitSafely(); thread.join(2000)
            reader.close(); synchronized(this) { bitmap?.recycle(); bitmap = null }
        }
    }
    private fun shell(ui: UiAutomation, command: String): String =
        ParcelFileDescriptor.AutoCloseInputStream(ui.executeShellCommand(command)).use { it.readBytes().toString(Charsets.UTF_8) }
    private fun await(condition: () -> Boolean) {
        val until = SystemClock.elapsedRealtime() + 12_000
        while (!condition()) { check(SystemClock.elapsedRealtime() < until) { "VDM functional condition timed out" }; SystemClock.sleep(80) }
    }
}
