/*
 * SPDX-License-Identifier: Apache-2.0
 * Per-game shoulder-trigger positions. Every game from Game Space can have its own
 * portrait and landscape L/R positions; games without any use the default set.
 *
 * The trigger_map daemon only knows ONE set, persist.sys.rm.trig_{l,r}_{x,y}[_land], and
 * re-reads it on each press. The sets themselves live in SharedPreferences here, and the
 * one for a game is copied to those properties when the game comes to the front.
 */
package com.nubia.rmcontrol;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.UserHandle;
import android.provider.Settings;
import android.util.Log;

import java.util.ArrayList;
import java.util.List;

final class TriggerProfiles {
    private static final String TAG = "RMControl.Trig";
    private static final String PREFS = "trigger_profiles";
    private static final String KEY_MIGRATED = "migrated";
    private static final String KEY_LAST_GAME = "last_game";
    private static final String GAME_LIST = "gamespace_game_list";   // pkg=mode;pkg=mode

    /** The set used by every game that has none of its own. */
    static final String DEFAULT = "";

    private static final String[] AXES = {"l_x", "l_y", "r_x", "r_y"};

    /** Call before the foreground watcher starts. */
    static void start(Context ctx) {
        final SharedPreferences p = prefs(ctx);
        if (p.getBoolean(KEY_MIGRATED, false)) return;
        // Positions saved before there were per-game sets become the default set.
        final SharedPreferences.Editor e = p.edit().putBoolean(KEY_MIGRATED, true);
        for (boolean land : new boolean[]{false, true}) {
            final int[] v = new int[AXES.length];
            boolean ok = true;
            for (int i = 0; i < AXES.length; i++) {
                v[i] = Prop.getInt(prop(i, land), -1);
                ok &= v[i] >= 0;
            }
            if (ok) e.putString(key(DEFAULT, land), join(v));
        }
        e.apply();
    }

    /** A package came to the front. Anything that is not a game leaves the positions alone. */
    static void onForeground(Context ctx, String pkg) {
        if (!games(ctx).contains(pkg)) return;
        if (!pkg.equals(lastGame(ctx))) prefs(ctx).edit().putString(KEY_LAST_GAME, pkg).apply();
        push(ctx, pkg);
    }

    /** The game that was in front most recently, or null. */
    static String lastGame(Context ctx) {
        return prefs(ctx).getString(KEY_LAST_GAME, null);
    }

    /** Packages on the Game Space list. */
    static List<String> games(Context ctx) {
        final List<String> out = new ArrayList<>();
        final String raw = Settings.System.getStringForUser(ctx.getContentResolver(), GAME_LIST,
                UserHandle.USER_CURRENT);
        if (raw == null) return out;
        for (String e : raw.split(";")) {
            final String pkg = e.split("=")[0].trim();
            if (!pkg.isEmpty() && !out.contains(pkg)) out.add(pkg);
        }
        return out;
    }

    /** {lx, ly, rx, ry} in the panel's own per-mille, or null when this set was never saved. */
    static int[] get(Context ctx, String pkg, boolean land) {
        final String s = prefs(ctx).getString(key(pkg, land), null);
        if (s == null) return null;
        final String[] f = s.split(",");
        if (f.length != AXES.length) return null;
        final int[] v = new int[f.length];
        try {
            for (int i = 0; i < f.length; i++) v[i] = Integer.parseInt(f[i]);
        } catch (NumberFormatException e) {
            return null;
        }
        return v;
    }

    static boolean hasOwn(Context ctx, String pkg) {
        return get(ctx, pkg, false) != null || get(ctx, pkg, true) != null;
    }

    static void save(Context ctx, String pkg, boolean land, int[] v) {
        prefs(ctx).edit().putString(key(pkg, land), join(v)).apply();
        push(ctx, current(ctx, pkg));
    }

    /** Forget a game's own positions, so it uses the default set again. */
    static void clear(Context ctx, String pkg) {
        prefs(ctx).edit().remove(key(pkg, false)).remove(key(pkg, true)).apply();
        push(ctx, current(ctx, pkg));
    }

    /** True once any set has been saved. */
    static boolean anySaved(Context ctx) {
        if (hasOwn(ctx, DEFAULT)) return true;
        for (String g : games(ctx)) if (hasOwn(ctx, g)) return true;
        return false;
    }

    private static String current(Context ctx, String fallback) {
        final String last = lastGame(ctx);
        return last != null ? last : fallback;
    }

    /**
     * Hand a game's set to the daemon. A game with only one orientation saved keeps the other
     * one empty rather than mixing in the default: the daemon then works landscape out from
     * the game's own portrait positions.
     */
    private static void push(Context ctx, String pkg) {
        final String from = hasOwn(ctx, pkg) ? pkg : DEFAULT;
        for (boolean land : new boolean[]{false, true}) {
            final int[] v = get(ctx, from, land);
            for (int i = 0; i < AXES.length; i++) {
                final int want = v == null ? -1 : v[i];
                // persist.*: only write what changed.
                if (Prop.getInt(prop(i, land), -1) != want) {
                    Prop.set(prop(i, land), Integer.toString(want));
                }
            }
        }
        Log.i(TAG, pkg + " uses " + (from.equals(DEFAULT) ? "the default" : "its own")
                + " trigger positions");
    }

    private static String prop(int axis, boolean land) {
        return "persist.sys.rm.trig_" + AXES[axis] + (land ? "_land" : "");
    }

    private static String key(String pkg, boolean land) {
        return "pos:" + pkg + (land ? ":land" : ":port");
    }

    private static String join(int[] v) {
        return v[0] + "," + v[1] + "," + v[2] + "," + v[3];
    }

    private static SharedPreferences prefs(Context ctx) {
        return ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    private TriggerProfiles() {}
}
