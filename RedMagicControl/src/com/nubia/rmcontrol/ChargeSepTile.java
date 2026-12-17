package com.nubia.rmcontrol;

import android.service.quicksettings.Tile;

/** QS tile for charge separation: manual switch, effective state is ChargeSeparation's. */
public class ChargeSepTile extends PropTile {
    protected String propKey() { return ChargeSeparation.PROP_MANUAL; }
    protected int iconRes() { return R.drawable.ic_chargesep; }
    protected String label() { return getString(R.string.tile_chargesep); }

    @Override
    public void onClick() {
        super.onClick();
        ChargeSeparation.reevaluate();
    }

    /**
     * Lit whenever separation is actually on, not only when the manual switch is: "Separate
     * while gaming" turns it on by itself, and a dark tile then reads as "charging normally".
     */
    @Override
    protected void refresh() {
        super.refresh();
        final Tile t = getQsTile();
        if (t == null) return;
        final boolean manual = Prop.getBool(ChargeSeparation.PROP_MANUAL, false);
        final boolean active = Prop.getBool(ChargeSeparation.PROP_ACTIVE, false);
        t.setState(manual || active ? Tile.STATE_ACTIVE : Tile.STATE_INACTIVE);
        t.setSubtitle(active && !manual ? getString(R.string.tile_chargesep_gaming) : null);
        t.updateTile();
    }
}
