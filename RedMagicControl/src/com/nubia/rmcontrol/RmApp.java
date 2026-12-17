package com.nubia.rmcontrol;

import android.app.Application;
import android.net.ConnectivityManager;
import android.net.Network;
import android.util.Log;

/**
 * Application hook for work that must run without the user opening the panel.
 *
 * The app is android:persistent="true", so AMS creates this at boot and keeps the
 * process alive — which is what makes the offline-Doze revert path trustworthy: the
 * callback that restores stock timings cannot be killed off in the background.
 */
public class RmApp extends Application {

    private static final String TAG = "RMControl";

    private final ConnectivityManager.NetworkCallback mNetCallback =
            new ConnectivityManager.NetworkCallback() {
                @Override
                public void onAvailable(Network network) {
                    // A network exists again -> notifications can be delivered -> stock timings.
                    OfflineDoze.apply(RmApp.this, false);
                }

                @Override
                public void onLost(Network network) {
                    OfflineDoze.apply(RmApp.this, true);
                }
            };

    @Override
    public void onCreate() {
        super.onCreate();

        // The device can boot straight into airplane mode, so evaluate now rather than
        // waiting for a transition.
        OfflineDoze.reapply(this);

        // Magic Slider: slider_uewake publishes the switch state; we turn it into an action.
        // Nothing happens unless the user picks a mode (persist.sys.rm.slider.mode).
        SliderWatcher.start(this);

        // Shoulder-trigger -> touch mapper: publish the display orientation so the
        // trigger_map daemon picks the portrait vs landscape target set. No-op cost
        // (just mirrors rotation into sys.rm.trig_rot) until the user maps triggers.
        TriggerRotationWatcher.start(this);

        // Fast charging is the other time this device gets hot while nobody is holding it.
        // No-op unless the user enables it (persist.sys.rm.chargecool).
        LevelTiles.start(this);
        ChargeCooling.start(this);
        ChargeSeparation.start(this);

        // "Max WiFi" during games: keep the link out of power-save while GameSpace has
        // flipped persist.sys.power_mode_perf. No-op until a game triggers it.
        GamePerfWifi.start(this);

        // RKP: on by default since 10-05 (no provisioned keys -> keystore -74 -> Play Integrity
        // fails even BASIC). Enable once; the user can turn it off afterwards and that sticks.
        Rkp.ensureDefaultedOn(this);

        // External-display caps ("no more than 1080p/60") re-applied on every connection.
        // No-op until the user sets a limit; must live here rather than in the panel because the
        // whole point is that it applies without anyone opening the app.
        ExternalDisplay.start(this);

        // Touchpad + display-off tiles into the collapsed shade while a screen is plugged in.
        ExtDisplayTiles.start(this);

        // Persistent logcat went default-off (XDA #307): clear files left by older builds, once.
        LogPersist.cleanupOnce(this);

        // Ship "Fast" as the animation-speed default. One-shot; the user's own choice wins
        // from then on.
        AnimationDefaults.applyOnce(this);

        // Under-display selfie camera: black out the pixels above the sensor while a third-party
        // app streams from it (stock SystemUI does this; AOSP SystemUI does not). See UdcMask.
        UdcMask.start(this);

        // Per-game trigger positions; switched by the foreground watcher started below.
        TriggerProfiles.start(this);

        // Game super-resolution / frame interpolation (Qualcomm GPP on the NPU). The live
        // vendor.gpp.* properties do not persist, so re-issue the user's choice every boot.
        GamePostProcessing.apply();
        // ...and follow the foreground task so the per-game switches (emulators off, an
        // unlisted game on) are pushed before each app draws its first frame.
        GamePostProcessing.start(this);

        // Bundled MagicDesk needs display-over-apps. Doing it here saves it asking Shizuku for
        // something we can grant directly; it is a no-op once the op has any explicit value.
        DesktopIntegration.grantOverlayOpIfUntouched(this);

        // Privacy guard: publish the per-app camera/mic/location rules (the framework patch
        // applies them at boot on its own; this re-arms the "allow for 10 min" expiry alarm)
        // and watch for blocked attempts to offer the temporary allowance.
        PrivacyGuard.start(this);
        // "Stop apps after leaving them" (user list, e.g. Stremio's always-on streaming server).
        BackgroundStop.start(this);
        // Android Auto: lift mic/location for opted-in apps while AA (car mode) is connected.
        CarModeWatcher.start(this);
        OtpSms.start(this);
        // Power-menu "Capture log" (SystemUI CaptureLogAction -> logcat snapshot + share).
        LogCapture.start(this);
        // Center notifications: re-assert our listener grant in case it was lost (e.g. a
        // settings reset); no-op when no app is chosen.
        CenterNotifListener.ensureEnabled(this);

        // Do Not Disturb => every RGB zone dark, fan-ring glow included (persist.sys.rm.lights_quiet).
        QuietLights.start(this);

        final ConnectivityManager cm = getSystemService(ConnectivityManager.class);
        if (cm == null) {
            Log.e(TAG, "no ConnectivityManager; offline-doze will not track network changes");
            return;
        }
        try {
            cm.registerDefaultNetworkCallback(mNetCallback);
        } catch (Throwable t) {
            // Leave whatever state reapply() just set rather than risking a stuck override.
            Log.e(TAG, "registerDefaultNetworkCallback failed", t);
        }
    }
}
