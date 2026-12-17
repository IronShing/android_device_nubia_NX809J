/*
 * SPDX-License-Identifier: Apache-2.0
 * Call waiting for WhatsApp. WhatsApp is not a Telecom PhoneAccount, so a WhatsApp call that
 * arrives during a cellular call gets no call-waiting tone: once WhatsApp can read the phone
 * state it answers the caller "busy" and only drops a missed-call message. While a cellular call
 * is up (audio mode IN_CALL -- WhatsApp's own calls use IN_COMMUNICATION), any WhatsApp call or
 * missed-call notification plays the standard call-waiting beep in the earpiece/headset and posts
 * a clear "WhatsApp call while you were on a call" notification with a Call back button.
 * Settings.Secure rm_wa_call_waiting=0 turns it off.
 */
package com.nubia.rmcontrol;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.media.AudioManager;
import android.media.ToneGenerator;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.service.notification.StatusBarNotification;
import android.util.Log;

import java.util.Locale;

final class WaCallWaiting {
    private static final String TAG = "RMControl.WaCallWait";
    private static final String KEY = "rm_wa_call_waiting";
    private static final String CHANNEL = "wa_call_waiting";
    private static final int NOTIF_ID = 0x57414357;          // "WACW"
    private static final long BEEP_GAP_MS = 3000;             // retries arrive ~10 s apart
    private static final int TONE_MS = 1000;                  // covers the double beep

    private static long sLastBeep;

    private WaCallWaiting() {}

    static boolean enabled(Context c) {
        return Settings.Secure.getInt(c.getContentResolver(), KEY, 1) != 0;
    }

    private static boolean isWhatsApp(String pkg) {
        return "com.whatsapp".equals(pkg) || "com.whatsapp.w4b".equals(pkg);
    }

    /** Called from CenterNotifListener for every posted notification. */
    static void onPosted(Context c, StatusBarNotification sbn) {
        if (sbn == null || !isWhatsApp(sbn.getPackageName()) || !enabled(c)) return;
        final Notification n = sbn.getNotification();
        if (n == null || (n.flags & Notification.FLAG_GROUP_SUMMARY) != 0) return;
        final AudioManager am = c.getSystemService(AudioManager.class);
        if (am == null || am.getMode() != AudioManager.MODE_IN_CALL) return;   // no cellular call
        final CharSequence title = n.extras.getCharSequence(Notification.EXTRA_TITLE);
        final CharSequence text = n.extras.getCharSequence(Notification.EXTRA_TEXT);
        final boolean call = Notification.CATEGORY_CALL.equals(n.category)
                || n.extras.containsKey(Notification.EXTRA_CALL_TYPE);
        final boolean missed = Notification.CATEGORY_MISSED_CALL.equals(n.category)
                || looksMissedCall(text) || looksMissedCall(n.tickerText);
        Log.i(TAG, "wa notif in cellular call: cat=" + n.category + " ch=" + n.getChannelId()
                + " call=" + call + " missed=" + missed);
        if (!call && !missed) return;
        beep();
        notifyUser(c, sbn.getPackageName(), title, findCallBack(n));
    }

    private static boolean looksMissedCall(CharSequence s) {
        if (s == null) return false;
        final String t = s.toString().toLowerCase(Locale.ROOT);
        return t.contains("missed") && t.contains("call");
    }

    /** WhatsApp's own "Call back" action if it has one, else the notification's tap target. */
    private static PendingIntent findCallBack(Notification n) {
        if (n.actions != null) {
            for (Notification.Action a : n.actions) {
                if (a != null && a.title != null && a.actionIntent != null
                        && a.title.toString().toLowerCase(Locale.ROOT).contains("call")) {
                    return a.actionIntent;
                }
            }
        }
        return n.contentIntent;
    }

    private static synchronized void beep() {
        final long now = android.os.SystemClock.elapsedRealtime();
        if (now - sLastBeep < BEEP_GAP_MS) return;
        sLastBeep = now;
        try {
            final ToneGenerator tg = new ToneGenerator(AudioManager.STREAM_VOICE_CALL, 80);
            tg.startTone(ToneGenerator.TONE_SUP_CALL_WAITING, TONE_MS);
            new Handler(Looper.getMainLooper()).postDelayed(tg::release, TONE_MS + 500);
        } catch (Throwable t) { Log.w(TAG, "tone failed", t); }
    }

    private static void notifyUser(Context c, String pkg, CharSequence who, PendingIntent callBack) {
        final NotificationManager nm = c.getSystemService(NotificationManager.class);
        nm.createNotificationChannel(new NotificationChannel(CHANNEL, "WhatsApp call waiting",
                NotificationManager.IMPORTANCE_HIGH));
        final String name = (who == null || who.length() == 0) ? "someone" : who.toString();
        final Notification.Builder nb = new Notification.Builder(c, CHANNEL)
                .setSmallIcon(android.R.drawable.stat_notify_missed_call)
                .setContentTitle("WhatsApp call from " + name)
                .setContentText("You were on a call, so they heard busy")
                .setAutoCancel(true)
                .setCategory(Notification.CATEGORY_MISSED_CALL)
                .setVisibility(Notification.VISIBILITY_PRIVATE)
                .setSilent(true);                              // the call-waiting tone is the sound
        if (callBack != null) {
            nb.setContentIntent(callBack)
              .addAction(new Notification.Action.Builder(null, "Call back", callBack).build());
        }
        nm.notify(pkg, NOTIF_ID, nb.build());
    }
}
