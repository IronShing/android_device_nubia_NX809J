/*
 * SPDX-License-Identifier: Apache-2.0
 * Who asked for speech recognition. Recognition services (Speech Services by Google) open the
 * microphone under their own identity, so the privacy indicator and app ops only ever name the
 * engine. The framework (RemoteSpeechRecognitionService, NX809J) now sends us the requesting app
 * and what it asked for on every startListening; each one gets a log line and a silent
 * notification, which lands in notification history. A mic use by an engine with no request
 * behind it (Live Caption, an app that went around the framework) is reported as well, naming
 * the app that was in front.
 */
package com.nubia.rmcontrol;

import android.app.AppOpsManager;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.content.BroadcastReceiver;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.util.ArrayMap;
import android.util.Log;

import java.util.Locale;
import java.util.Set;

final class SpeechWatch {
    private static final String TAG = "RMControl.Speech";
    private static final String ACTION = "com.nubia.rmcontrol.SPEECH_REQUEST";
    private static final String CHANNEL = "speech_recognition";
    private static final String NOTIF_TAG = "speech";
    /** Packages that host recognizers and open the mic on other apps' behalf. */
    private static final Set<String> ENGINES = Set.of(
            "com.google.android.tts", "com.google.android.as");
    /** A request this close to the engine's mic start explains it. */
    private static final long MATCH_MS = 5000;
    /** Let a request that races the mic start arrive before calling the use unattributed. */
    private static final long SETTLE_MS = 1500;
    /** Keep the shade tidy; notification history keeps the entry. */
    private static final long TIMEOUT_MS = 60 * 60 * 1000L;

    private static final ArrayMap<String, Long> sLastRequest = new ArrayMap<>();
    private static final Handler sHandler = new Handler(Looper.getMainLooper());
    private static int sNextId = 1;

    private SpeechWatch() {}

    static void start(Context ctx) {
        final Context app = ctx.getApplicationContext();
        // Runtime registration: the process is persistent, and only a sender holding
        // INTERACT_ACROSS_USERS_FULL (system_server) can reach it.
        app.registerReceiver(new BroadcastReceiver() {
            @Override
            public void onReceive(Context c, Intent i) {
                try { onRequest(app, i); } catch (Throwable t) { Log.w(TAG, "request", t); }
            }
        }, new IntentFilter(ACTION), android.Manifest.permission.INTERACT_ACROSS_USERS_FULL,
                null, Context.RECEIVER_EXPORTED);
        try {
            final AppOpsManager aom = app.getSystemService(AppOpsManager.class);
            aom.startWatchingActive(new String[] { AppOpsManager.OPSTR_RECORD_AUDIO },
                    app.getMainExecutor(), (op, uid, pkg, active) -> {
                        if (active && pkg != null && ENGINES.contains(pkg)) onEngineMic(app, pkg);
                    });
        } catch (Throwable t) {
            Log.w(TAG, "startWatchingActive", t);
        }
    }

    private static void onRequest(Context ctx, Intent i) {
        final String pkg = i.getStringExtra("pkg");
        final String engine = i.getStringExtra("service");
        final boolean supplied = i.getBooleanExtra("supplied_audio", false);
        final String model = i.getStringExtra("model");
        final String language = i.getStringExtra("language");
        final String callingPkg = i.getStringExtra("calling_pkg");
        if (engine != null) {
            synchronized (sLastRequest) { sLastRequest.put(engine, SystemClock.elapsedRealtime()); }
        }
        final String top = topLabel(ctx);
        Log.i(TAG, "request: " + pkg + " uid=" + i.getIntExtra("uid", -1)
                + " tag=" + i.getStringExtra("tag") + " engine=" + engine
                + " source=" + (supplied ? "supplied-audio" : "microphone")
                + " model=" + model + " lang=" + language + " callingPkg=" + callingPkg
                + " action=" + i.getStringExtra("action") + " top=" + top);

        final StringBuilder what = new StringBuilder(supplied ? "Audio it supplied (no mic)" : "Microphone");
        if (language != null) what.append(" · ").append(languageName(language));
        if (model != null) what.append(" · ").append(modelName(model));
        if (callingPkg != null && !callingPkg.equals(pkg)) {
            what.append(" · for ").append(PrivacyGuard.label(ctx, callingPkg));
        }
        final String detail = "Engine: " + (engine == null ? "unknown" : PrivacyGuard.label(ctx, engine))
                + (top == null ? "" : " · On screen: " + top);
        post(ctx, "🎙 " + PrivacyGuard.label(ctx, pkg) + " used speech recognition",
                what.toString(), detail);
    }

    private static void onEngineMic(Context ctx, String engine) {
        final long at = SystemClock.elapsedRealtime();
        final String top = topLabel(ctx);       // what was in front when the mic opened
        sHandler.postDelayed(() -> {
            final Long req;
            synchronized (sLastRequest) { req = sLastRequest.get(engine); }
            if (req != null && Math.abs(req - at) <= MATCH_MS) return;     // explained
            Log.i(TAG, "engine mic without a request: " + engine + " top=" + top);
            post(ctx, "🎙 " + PrivacyGuard.label(ctx, engine) + " used the microphone",
                    "No app request recorded",
                    top == null ? "On screen: unknown" : "On screen: " + top);
        }, SETTLE_MS);
    }

    private static String topLabel(Context ctx) {
        final ComponentName top = PrivacyGuard.top();
        return top == null ? null : PrivacyGuard.label(ctx, top.getPackageName());
    }

    private static String languageName(String tag) {
        final String n = Locale.forLanguageTag(tag).getDisplayName();
        return n == null || n.isEmpty() ? tag : n;
    }

    private static String modelName(String model) {
        switch (model) {
            case "free_form": return "dictation";
            case "web_search": return "search";
            default: return model;
        }
    }

    private static void post(Context ctx, String title, String text, String detail) {
        final NotificationManager nm = ctx.getSystemService(NotificationManager.class);
        nm.createNotificationChannel(new NotificationChannel(CHANNEL, "Speech recognition",
                NotificationManager.IMPORTANCE_LOW));
        final Notification n = new Notification.Builder(ctx, CHANNEL)
                .setSmallIcon(R.drawable.ic_privacy)
                .setContentTitle(title)
                .setContentText(text)
                .setSubText(detail)
                .setStyle(new Notification.BigTextStyle().bigText(text + "\n" + detail))
                .setShowWhen(true)
                .setSilent(true)
                .setTimeoutAfter(TIMEOUT_MS)
                .setGroup(CHANNEL)
                .build();
        final int id;
        synchronized (SpeechWatch.class) { id = sNextId++; }
        nm.notify(NOTIF_TAG, id, n);
    }
}
