/*
 * SPDX-License-Identifier: Apache-2.0
 * NX809J shoulder-trigger touch-position picker.
 *
 * Positions are kept per game, plus a default set: see TriggerProfiles.
 *
 * Full-screen positioner for the L/R targets the trigger_map daemon taps when a
 * shoulder trigger is pressed. Two draggable markers.
 *
 * Landscape + portrait: a given on-screen button sits at a DIFFERENT physical panel
 * point depending on device rotation (the panel is physically portrait; the compositor
 * rotates it). So we store TWO coordinate sets, each in the panel's OWN (native/portrait)
 * per-mille space:
 *     portrait :  persist.sys.rm.trig_{l,r}_{x,y}
 *     landscape:  persist.sys.rm.trig_{l,r}_{x,y}_land
 * The landscape set is always stored as the panel point for ROTATION_90, and the portrait
 * set for ROTATION_0, whichever way round the phone is held here. The daemon reads the
 * real rotation from sys.rm.trig_rot and mirrors the point for 270 / 180, so one saved
 * set works in both landscape directions.
 *
 * A full-screen picker (not a floating overlay) keeps this permission-free.
 */
package com.nubia.rmcontrol;

import android.app.Activity;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.os.Bundle;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.Surface;
import android.view.View;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.List;

public class TriggerMapperActivity extends Activity {

    private PickerView picker;

    private static final String STATE_PKG = "pkg";

    /** Whose positions are being edited: a game's package, or TriggerProfiles.DEFAULT. */
    private String pkg = TriggerProfiles.DEFAULT;

    @Override protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        out.putString(STATE_PKG, pkg);   // rotating to the other set recreates the activity
    }

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(0xCC000000);

        // Start on the game played last: that is the one the user just left to come here.
        final List<String> pkgs = new ArrayList<>(TriggerProfiles.games(this));
        pkgs.add(0, TriggerProfiles.DEFAULT);
        final String want = b != null ? b.getString(STATE_PKG) : TriggerProfiles.lastGame(this);
        if (want != null && pkgs.contains(want)) pkg = want;

        picker = new PickerView(this);
        root.addView(picker, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));

        TextView hint = new TextView(this);
        hint.setText((picker.isLandscape()
                        ? "Editing LANDSCAPE positions."
                        : "Editing PORTRAIT positions.")
                + "\nDrag L and R to where each shoulder trigger should tap.\n"
                + "L = left trigger, R = right trigger.\n"
                + "Rotate the device to set the other orientation.");
        hint.setTextColor(0xFFFFFFFF);
        hint.setPadding(48, 96, 48, 0);

        final Button reset = new Button(this);
        reset.setText("Use default");
        reset.setOnClickListener(v -> {
            TriggerProfiles.clear(this, pkg);
            Toast.makeText(this, "This game uses the default positions again",
                    Toast.LENGTH_SHORT).show();
            finish();
        });

        final List<String> names = new ArrayList<>();
        for (String p : pkgs) {
            final String label = GamePostProcessing.installedLabel(this, p);
            names.add(p.equals(TriggerProfiles.DEFAULT) ? "Default (all other games)"
                    : label != null ? label : p);
        }
        final Spinner game = new Spinner(this);
        game.setAdapter(new ArrayAdapter<>(this,
                android.R.layout.simple_spinner_dropdown_item, names));
        game.setSelection(pkgs.indexOf(pkg));
        game.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override public void onItemSelected(AdapterView<?> a, View v, int pos, long id) {
                final boolean changed = !pkg.equals(pkgs.get(pos));
                pkg = pkgs.get(pos);
                reset.setVisibility(!pkg.equals(TriggerProfiles.DEFAULT)
                        && TriggerProfiles.hasOwn(TriggerMapperActivity.this, pkg)
                        ? View.VISIBLE : View.GONE);
                // The first callback is only the initial selection: keep any drag in progress.
                if (changed) picker.load();
            }
            @Override public void onNothingSelected(AdapterView<?> a) {}
        });
        final LinearLayout top = new LinearLayout(this);
        top.setOrientation(LinearLayout.VERTICAL);
        top.setGravity(Gravity.CENTER_HORIZONTAL);
        top.setPadding(0, 96, 0, 0);
        top.addView(game, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT));
        hint.setPadding(48, 0, 48, 0);
        top.addView(hint);
        FrameLayout.LayoutParams hlp = new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT);
        hlp.gravity = Gravity.TOP;
        root.addView(top, hlp);

        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setPadding(48, 24, 48, 96);
        Button cancel = new Button(this);
        cancel.setText(android.R.string.cancel);
        cancel.setOnClickListener(v -> finish());
        Button save = new Button(this);
        save.setText(android.R.string.ok);
        save.setOnClickListener(v -> { picker.save(); Toast.makeText(this,
                (picker.isLandscape() ? "Landscape" : "Portrait")
                        + " trigger positions saved"
                        + (picker.isLandscape()
                                || TriggerProfiles.get(this, pkg, true) != null ? ""
                            : ". For landscape games, set them in landscape too."), Toast.LENGTH_SHORT).show(); finish(); });
        LinearLayout.LayoutParams w = new LinearLayout.LayoutParams(0,
                LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        bar.addView(cancel, w);
        bar.addView(reset, new LinearLayout.LayoutParams(w));
        bar.addView(save, new LinearLayout.LayoutParams(w));
        FrameLayout.LayoutParams blp = new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT);
        blp.gravity = Gravity.BOTTOM;
        root.addView(bar, blp);

        setContentView(root);
    }

    /** Draws two draggable markers; loads/saves native-panel per-mille positions. */
    private final class PickerView extends View {
        private final Paint lPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint rPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint txt = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final float r = 64f;
        private final boolean land;
        // On-screen (view) per-mille (0..1000). Stored/loaded values are native-panel
        // per-mille; convert on the way in/out.
        private int lxM, lyM, rxM, ryM;
        private int dragging = 0;        // 0 none, 1 L, 2 R

        PickerView(android.content.Context c) {
            super(c);
            int rot = TriggerMapperActivity.this.getWindowManager()
                    .getDefaultDisplay().getRotation();
            land = (rot == Surface.ROTATION_90 || rot == Surface.ROTATION_270);
            lPaint.setColor(0xFFE53935); rPaint.setColor(0xFF1E63E9);
            txt.setColor(Color.WHITE); txt.setTextSize(44f); txt.setTextAlign(Paint.Align.CENTER);
            load();
        }

        /** Show the chosen game's set, else the default one, else bottom left / right. */
        void load() {
            int[] v = TriggerProfiles.get(TriggerMapperActivity.this, pkg, land);
            if (v == null) {
                v = TriggerProfiles.get(TriggerMapperActivity.this, TriggerProfiles.DEFAULT, land);
            }
            // Stored values are native-panel per-mille; edit in view space.
            int[] l = v == null ? new int[]{150, 850} : nativeToView(v[0], v[1]);
            int[] rr = v == null ? new int[]{850, 850} : nativeToView(v[2], v[3]);
            lxM = l[0]; lyM = l[1]; rxM = rr[0]; ryM = rr[1];
            dragging = 0;
            invalidate();
        }

        boolean isLandscape() { return land; }

        // --- transform between on-screen per-mille and the stored panel (portrait)
        // per-mille. InputFlinger at ROTATION_90: screenX = panelY, screenY = 1000 - panelX.
        // Only portrait/landscape matters here: the stored set is the ROTATION_0 /
        // ROTATION_90 one and the daemon mirrors it for 180 / 270.
        private int[] viewToNative(int vmx, int vmy) {
            return land ? new int[]{ 1000 - vmy, vmx } : new int[]{ vmx, vmy };
        }
        private int[] nativeToView(int nmx, int nmy) {
            return land ? new int[]{ nmy, 1000 - nmx } : new int[]{ nmx, nmy };
        }

        // Per-mille are of the whole display, not of this view: system bars or a cutout
        // may inset the view.
        private final int[] loc = new int[2];
        private final android.graphics.Rect scr = new android.graphics.Rect();
        private void measureScreen() {
            getLocationOnScreen(loc);
            scr.set(TriggerMapperActivity.this.getWindowManager()
                    .getMaximumWindowMetrics().getBounds());
        }
        private float px(int m) { return m / 1000f * scr.width() - loc[0]; }
        private float py(int m) { return m / 1000f * scr.height() - loc[1]; }

        @Override protected void onDraw(Canvas cv) {
            measureScreen();
            float lx = px(lxM), ly = py(lyM), rx = px(rxM), ry = py(ryM);
            cv.drawCircle(lx, ly, r, lPaint);
            cv.drawCircle(rx, ry, r, rPaint);
            cv.drawText("L", lx, ly + 16, txt);
            cv.drawText("R", rx, ry + 16, txt);
        }

        @Override public boolean onTouchEvent(MotionEvent e) {
            measureScreen();
            float x = e.getX(), y = e.getY();
            switch (e.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    float dl = (float) Math.hypot(x - px(lxM), y - py(lyM));
                    float dr = (float) Math.hypot(x - px(rxM), y - py(ryM));
                    dragging = (dl <= dr && dl < r * 2.5f) ? 1 : (dr < r * 2.5f ? 2 : 0);
                    return true;
                case MotionEvent.ACTION_MOVE:
                    if (dragging == 0 || scr.isEmpty()) return true;
                    int mx = clamp((int) ((x + loc[0]) / scr.width() * 1000));
                    int my = clamp((int) ((y + loc[1]) / scr.height() * 1000));
                    if (dragging == 1) { lxM = mx; lyM = my; } else if (dragging == 2) { rxM = mx; ryM = my; }
                    invalidate();
                    return true;
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL:
                    dragging = 0;
                    return true;
            }
            return super.onTouchEvent(e);
        }

        private int clamp(int v) { return v < 0 ? 0 : (v > 1000 ? 1000 : v); }

        void save() {
            int[] l = viewToNative(lxM, lyM);
            int[] rr = viewToNative(rxM, ryM);
            TriggerProfiles.save(TriggerMapperActivity.this, pkg, land,
                    new int[]{l[0], l[1], rr[0], rr[1]});
        }
    }
}
