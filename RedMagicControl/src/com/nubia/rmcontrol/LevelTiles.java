package com.nubia.rmcontrol;

import android.content.ComponentName;
import android.content.Context;
import android.service.quicksettings.TileService;
import android.util.Log;

/**
 * Refreshes the fan, cooling and charge separation tiles. They are ACTIVE_TILEs: SystemUI binds at most three
 * ordinary custom tiles at once and rotates the rest every ~5 s, which delayed and merged taps
 * (XDA #430). An active tile is only re-read when asked, so every level change must ask.
 */
final class LevelTiles {
    private static Context sCtx;
    private static String sFan = "";

    static void start(Context ctx) { sCtx = ctx.getApplicationContext(); }

    /** Called by Prop.set for every property this app writes. */
    static void onPropSet(String key) {
        switch (key) {
            case "persist.sys.fan.level":
            case FanTile.AUTO_KEY:
                request(FanTile.class);
                break;
            case "persist.sys.cooling.level":
                request(CoolingTile.class);
                break;
            case ChargeSeparation.PROP_MANUAL:
                request(ChargeSepTile.class);
                break;
        }
    }

    /** hwcontrol moves the level itself in Auto; piggyback on the battery broadcast to notice. */
    static void pollFan() {
        final String now = Prop.get(FanTile.AUTO_KEY, "1") + "/" + Prop.get("persist.sys.fan.level", "0");
        if (now.equals(sFan)) return;
        sFan = now;
        request(FanTile.class);
    }

    private static void request(Class<? extends TileService> tile) {
        if (sCtx == null) return;
        try {
            TileService.requestListeningState(sCtx, new ComponentName(sCtx, tile));
        } catch (Throwable t) {
            Log.w("RMControl", "tile refresh failed: " + tile.getSimpleName(), t);
        }
    }

    private LevelTiles() {}
}
