package com.nubia.rmcontrol;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.provider.Settings;
import android.text.TextUtils;
import android.view.View;
import android.widget.RemoteViews;

import java.util.TimeZone;

/**
 * Home clock widget: big local time + date, and one "⌂ Kuwait  1:14 PM" line while the phone's
 * time zone differs from the home zone. The same Secure settings drive the status bar and lock
 * screen home clock in SystemUI (statusbar/policy/HomeClock.java):
 *   rm_home_clock_tz  home zone id (empty = off)
 *   rm_home_clock_sb  status bar line (default 1)
 *   rm_home_clock_ls  lock screen line (default 1)
 * TextClock ticks by itself; this provider only re-decides the home line on update, on a time
 * zone change (TIMEZONE_CHANGED is exempt from the implicit-broadcast limits) and when the home
 * zone is changed in Settings ({@link #updateAll}).
 */
public class HomeClockWidget extends AppWidgetProvider {
    static final String KEY_TZ = "rm_home_clock_tz";
    static final String KEY_STATUS_BAR = "rm_home_clock_sb";
    static final String KEY_LOCK_SCREEN = "rm_home_clock_ls";

    @Override
    public void onUpdate(Context context, AppWidgetManager mgr, int[] ids) {
        update(context, mgr, ids);
    }

    @Override
    public void onReceive(Context context, Intent intent) {
        super.onReceive(context, intent);
        final String a = intent.getAction();
        if (Intent.ACTION_TIMEZONE_CHANGED.equals(a) || Intent.ACTION_TIME_CHANGED.equals(a)) {
            updateAll(context);
        }
    }

    /** Redraw every placed widget, e.g. after the home zone changed. */
    static void updateAll(Context context) {
        final AppWidgetManager mgr = AppWidgetManager.getInstance(context);
        final int[] ids = mgr.getAppWidgetIds(new ComponentName(context, HomeClockWidget.class));
        if (ids != null && ids.length > 0) update(context, mgr, ids);
    }

    /** The configured home zone, or null when unset or unknown. */
    static TimeZone homeZone(Context context) {
        final String id = Settings.Secure.getString(context.getContentResolver(), KEY_TZ);
        if (TextUtils.isEmpty(id)) return null;
        final TimeZone tz = TimeZone.getTimeZone(id);
        return id.equals(tz.getID()) ? tz : null;   // unknown ids fall back to GMT
    }

    /** "Asia/Kuwait" -> "Kuwait", "America/New_York" -> "New York". */
    static String cityName(TimeZone tz) {
        final String id = tz.getID();
        final int slash = id.lastIndexOf('/');
        return (slash >= 0 ? id.substring(slash + 1) : id).replace('_', ' ');
    }

    private static void update(Context context, AppWidgetManager mgr, int[] ids) {
        final TimeZone home = homeZone(context);
        final long now = System.currentTimeMillis();
        final boolean away = home != null
                && home.getOffset(now) != TimeZone.getDefault().getOffset(now);

        final RemoteViews rv = new RemoteViews(context.getPackageName(), R.layout.widget_home_clock);
        rv.setViewVisibility(R.id.hc_home_row, away ? View.VISIBLE : View.GONE);
        if (away) {
            rv.setTextViewText(R.id.hc_home_city, "⌂ " + cityName(home));
            rv.setString(R.id.hc_home_time, "setTimeZone", home.getID());
        }
        // Tap opens the Clock app, like the stock clock widget.
        final Intent clock = context.getPackageManager()
                .getLaunchIntentForPackage("com.android.deskclock");
        if (clock != null) {
            rv.setOnClickPendingIntent(R.id.hc_root, PendingIntent.getActivity(context, 0, clock,
                    PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT));
        }
        mgr.updateAppWidget(ids, rv);
    }
}
