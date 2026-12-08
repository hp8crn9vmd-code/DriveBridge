package com.headswap.desk.qa;

import android.app.Activity;
import android.app.Instrumentation;
import android.app.UiAutomation;
import android.media.AudioAttributes;
import android.media.AudioRecord;
import android.os.Build;
import android.os.Bundle;
import android.os.ParcelFileDescriptor;
import android.os.SystemClock;
import com.headswap.desk.dex.RegisteredPlaybackMix;
import java.io.InputStream;

/** Single instrumentation entry for the two opt-in, emulator-only hardware probes. */
public final class CompatibilityProbe extends Instrumentation {
    private String probe;
    private String panelToken;
    private Bundle probeOptions;
    @Override public void onCreate(Bundle options) {
        super.onCreate(options);
        probe = options == null ? null : options.getString("probe");
        panelToken = options == null ? null : options.getString("panel_token");
        probeOptions = options == null ? new Bundle() : new Bundle(options);
        start();
    }
    @Override public void onStart() {
        if ("display-owner-diagnostic".equals(probe)) { DisplayOwnerDiagnosticProbe.run(this); return; }
        if ("launcher-split-integration".equals(probe)) { LauncherSplitIntegrationProbe.run(this, panelToken); return; }
        if ("catalog-workspace-integration".equals(probe)) { CatalogWorkspaceIntegrationProbe.run(this, panelToken); return; }
        if ("generic-fullscreen".equals(probe)) { GenericFullscreenProbe.run(this); return; }
        if ("vdm-latency".equals(probe)) { VdmLatencyProbe.run(this); return; }
        if ("vdm-ime".equals(probe)) { VdmFunctionalProbe.run(this, false); return; }
        if ("legacy-ime-awake".equals(probe)) { VdmFunctionalProbe.run(this, false, true); return; }
        if ("vdm-audio".equals(probe)) { VdmFunctionalProbe.run(this, true); return; }
        if ("vdm-recovery".equals(probe)) { VdmRecoveryProbe.run(this); return; }
        if ("legacy-vdm-recovery".equals(probe)) { LegacyVdmRecoveryProbe.run(this, probeOptions); return; }
        if ("vdm-runtime".equals(probe)) { VdmRuntimeProbe.run(this); return; }
        if ("vdm-gates".equals(probe)) { VirtualDeviceGateProbe.run(this); return; }
        if ("av-playout".equals(probe)) { AvPlayoutProbe.run(this); return; }
        if ("surface-timing".equals(probe)) { SurfaceTimingProbe.run(this); return; }
        if ("wireless-opt-out".equals(probe)) { WirelessOptOutProbe.run(this); return; }
        if ("branding".equals(probe)) { BrandingProbe.run(this); return; }
        if ("media-artwork".equals(probe)) { MediaArtworkProbe.run(this); return; }
        if ("wireless-dashboard".equals(probe)) { DesktopKnobProbe.run(this, true); return; }
        if ("desktop-knob".equals(probe)) { DesktopKnobProbe.run(this); return; }
        if ("desktop-knob-raw-back".equals(probe)) { DesktopKnobProbe.run(this, false, true); return; }
        if ("hardware-input".equals(probe)) { HardwareInputProbe.run(this); return; }
        if ("pairing-ui".equals(probe)) { PhonePairingUiProbe.run(this); return; }
        if ("pairing-receipt-samsung".equals(probe)) { PairingReplyReceiptProbe.run(this); return; }
        if ("activation-flow".equals(probe)) { ActivationFlowProbe.run(this); return; }
        if ("notification-shade".equals(probe)) { NotificationShadeProbe.run(this); return; }
        if ("display-isolation".equals(probe)) { DisplayIsolationProbe.run(this); return; }
        if ("density".equals(probe)) { ProjectionDensityProbe.run(this); return; }
        if ("panel".equals(probe)) { PanelProbe.run(this, panelToken); return; }
        if ("panel-reconnect".equals(probe)) { PanelReconnectProbe.run(this, panelToken); return; }
        if ("offline-ime".equals(probe)) { OfflineImeProbe.run(this); return; }
        if ("unavailable-ime".equals(probe)) { OfflineImeProbe.unavailable(this); return; }
        if ("helper-ime".equals(probe)) { OfflineImeProbe.run(this, true); return; }
        if ("usb-music-loss".equals(probe)) { UsbMusicLossProbe.run(this); return; }
        if ("drivedeck-notifications".equals(probe)) { DriveDeckRuntimeProbe.run(this, false, true); return; }
        if ("drivedeck-fullscreen".equals(probe)) { DriveDeckRuntimeProbe.run(this, true); return; }
        if ("drivedeck".equals(probe)) { DriveDeckRuntimeProbe.run(this); return; }
        if ("components".equals(probe)) { ComponentProbe.run(this); return; }
        if ("settings".equals(probe)) { DesktopSettingsProbe.run(this); return; }
        if ("first-run".equals(probe)) { FirstRunProbe.run(this); return; }
        if ("phone-curtain".equals(probe)) { PhoneCurtainProbe.run(this); return; }
        Bundle result = new Bundle(); int code = Activity.RESULT_CANCELED;
        boolean repeatAudio = "audio-repeat".equals(probe);
        if ((!repeatAudio && !"audio".equals(probe)) || !(Build.HARDWARE.equals("ranchu") || Build.HARDWARE.equals("goldfish"))) {
            result.putString("error", "Select -e probe audio or panel on a disposable Android emulator."); finish(code, result); return;
        }
        UiAutomation ui = getUiAutomation(UiAutomation.FLAG_DONT_SUPPRESS_ACCESSIBILITY_SERVICES);
        try {
            ui.adoptShellPermissionIdentity("android.permission.CAPTURE_AUDIO_OUTPUT","android.permission.MODIFY_AUDIO_ROUTING");
            int testUid = getTargetContext().getPackageManager().getApplicationInfo(getContext().getPackageName(), 0).uid;
            if (testUid == android.os.Process.myUid()) throw new IllegalStateException("Fixture must use a separate UID");
            // No media or navigation is playing during the negative control.
            if (repeatAudio) {
                int passed = 0, failed = 0;
                int[] usages = {AudioAttributes.USAGE_ALARM, AudioAttributes.USAGE_MEDIA,
                    AudioAttributes.USAGE_ASSISTANCE_NAVIGATION_GUIDANCE, AudioAttributes.USAGE_ASSISTANT};
                for (int cycle = 1; cycle <= 5; cycle++) {
                    for (int usage : usages) {
                        Bundle trial = new Bundle();
                        String key = "cycle_" + cycle + "_usage_" + usage;
                        long start = SystemClock.elapsedRealtime();
                        try {
                            measureIsolated(ui, usage, trial);
                            result.putString(key, "PASS " + trial.getString("usage_" + usage));
                            passed++;
                        } catch (Exception | LinkageError failure) {
                            result.putString(key, "FAIL " + failure.getClass().getSimpleName() + ": " + failure.getMessage());
                            failed++;
                        } finally {
                            result.putLong(key + "_ms", SystemClock.elapsedRealtime() - start);
                        }
                    }
                }
                result.putInt("audioRouteTrials", 20);
                result.putInt("audioRoutePassed", passed);
                result.putInt("audioRouteFailed", failed);
                if (failed != 0) throw new IllegalStateException("Repeated audio route gate failed: " + failed + "/20");
            } else {
                measure(ui, AudioAttributes.USAGE_ALARM, false, result);
                measure(ui, AudioAttributes.USAGE_MEDIA, true, result);
                measure(ui, AudioAttributes.USAGE_ASSISTANCE_NAVIGATION_GUIDANCE, true, result);
                measure(ui, AudioAttributes.USAGE_ASSISTANT, true, result);
            }
            code = Activity.RESULT_OK;
        } catch (Exception | LinkageError e) {
            result.putString("error", android.util.Log.getStackTraceString(e));
        } finally {
            ui.dropShellPermissionIdentity();
            finish(code, result);
        }
    }

    /** In repeated trials, replace the previous fixture BEFORE opening the next route.
     * The original one-pass test opens the route first, which can capture the preceding
     * assistant tone before its Activity receives onPause. Never discard captured samples. */
    private void measureIsolated(UiAutomation ui, int usage, Bundle result) throws Exception {
        int frequency = usage == AudioAttributes.USAGE_ALARM ? 2000 :
            usage == AudioAttributes.USAGE_ASSISTANCE_NAVIGATION_GUIDANCE ? 1500 :
            usage == AudioAttributes.USAGE_ASSISTANT ? 1250 : 1000;
        launchTone(ui, usage, frequency);
        // am start -W confirms the new Activity; let its predecessor finish onPause/release.
        // This is a declared test-fixture separation, not a production retry or PCM filter.
        SystemClock.sleep(300);
        try (RegisteredPlaybackMix mix = RegisteredPlaybackMix.Companion.open(getTargetContext())) {
            AudioRecord recorder = mix.getRecord();
            recorder.startRecording();
            if (recorder.getRecordingState() != AudioRecord.RECORDSTATE_RECORDING) throw new IllegalStateException("Recorder did not start");
            short[] pcm = new short[1920]; int peak = 0, samples = 0, matchingWindows = 0;
            int[] frequencies = {1000, 1250, 1500, 2000};
            int[] observed = new int[frequencies.length];
            long end = SystemClock.elapsedRealtime() + 3200;
            while (SystemClock.elapsedRealtime() < end) {
                int n = recorder.read(pcm, 0, pcm.length, AudioRecord.READ_NON_BLOCKING);
                if (n < 0) throw new IllegalStateException("read returned " + n);
                int frames = n / 2;
                double energy = 0;
                for (int f = 0; f < frames; f++) {
                    int value = pcm[2*f]; peak = Math.max(peak, Math.abs(value));
                    energy += (double)value * value;
                }
                if (frames >= 192 && energy > frames * 64) {
                    for (int k = 0; k < frequencies.length; k++) {
                        double real = 0, imag = 0;
                        for (int f = 0; f < frames; f++) {
                            double angle = 2 * Math.PI * f * frequencies[k] / 48000;
                            real += pcm[2*f] * Math.cos(angle); imag += pcm[2*f] * Math.sin(angle);
                        }
                        if (2*(real*real + imag*imag) > .7 * frames * energy) {
                            observed[k]++;
                            if (frequencies[k] == frequency) matchingWindows++;
                        }
                    }
                }
                samples += frames;
                SystemClock.sleep(8);
            }
            String value = "frames=" + samples + ", peak=" + peak + ", frequencyHz=" + frequency +
                ", matchingWindows=" + matchingWindows + ", windowsBy1000_1250_1500_2000=" + java.util.Arrays.toString(observed);
            result.putString("usage_" + usage, value);
            boolean expectedSignal = usage != AudioAttributes.USAGE_ALARM;
            if (samples < 24000 || (expectedSignal ? matchingWindows < 3 : peak != 0))
                throw new IllegalStateException("Unexpected isolated PCM for usage " + usage + ": " + value);
            for (int k = 0; k < frequencies.length; k++)
                if (frequencies[k] != frequency && observed[k] != 0)
                    throw new IllegalStateException("Previous or unexpected tone captured: " + value);
            recorder.stop();
        }
    }

    private void launchTone(UiAutomation ui, int usage, int frequency) throws Exception {
        String cmd = "am start -W -f 0x10008000 -n com.headswap.desk.test/com.headswap.desk.qa.MixToneActivity --ei usage " + usage + " --ei tone_hz " + frequency;
        try (InputStream stream = new ParcelFileDescriptor.AutoCloseInputStream(ui.executeShellCommand(cmd))) {
            String launch = new String(stream.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8);
            if (!launch.contains("Status: ok")) throw new IllegalStateException("Fixture did not start: " + launch);
        }
    }

    private void measure(UiAutomation ui, int usage, boolean expectedSignal, Bundle result) throws Exception {
        try (RegisteredPlaybackMix mix = RegisteredPlaybackMix.Companion.open(getTargetContext())) {
            AudioRecord recorder = mix.getRecord();
            recorder.startRecording();
            if (recorder.getRecordingState() != AudioRecord.RECORDSTATE_RECORDING) throw new IllegalStateException("Recorder did not start");
            String cmd = "am start -W -f 0x10008000 -n com.headswap.desk.test/com.headswap.desk.qa.MixToneActivity --ei usage " + usage;
            try (InputStream stream = new ParcelFileDescriptor.AutoCloseInputStream(ui.executeShellCommand(cmd))) {
                String launch = new String(stream.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8);
                if (!launch.contains("Status: ok")) throw new IllegalStateException("Fixture did not start: " + launch);
            }
            int frequency = usage == AudioAttributes.USAGE_ASSISTANCE_NAVIGATION_GUIDANCE ? 1500 : 1000;
            short[] pcm = new short[1920]; int peak = 0, samples = 0, matchingWindows = 0;
            long end = SystemClock.elapsedRealtime() + 3200;
            while (SystemClock.elapsedRealtime() < end) {
                int n = recorder.read(pcm, 0, pcm.length, AudioRecord.READ_NON_BLOCKING);
                if (n < 0) throw new IllegalStateException("read returned " + n);
                double real = 0, imag = 0, energy = 0; int frames = n / 2;
                for (int f = 0; f < frames; f++) {
                    int value = pcm[2*f]; peak = Math.max(peak, Math.abs(value));
                    double angle = 2 * Math.PI * f * frequency / 48000;
                    real += value * Math.cos(angle); imag += value * Math.sin(angle);
                    energy += (double)value * value;
                }
                if (frames >= 192 && energy > frames * 64 && 2*(real*real + imag*imag) > .7 * frames * energy) matchingWindows++;
                samples += frames;
                SystemClock.sleep(8);
            }
            result.putString("usage_" + usage, "frames=" + samples + ", peak=" + peak + ", frequencyHz=" + frequency + ", matchingWindows=" + matchingWindows);
            if (samples < 24000 || (expectedSignal ? matchingWindows < 3 : matchingWindows != 0))
                throw new IllegalStateException("Unexpected PCM for usage " + usage + ": " + result.getString("usage_" + usage));
            recorder.stop();
        }
    }
}
