package com.example.rgbkeyboard;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.*;
import android.os.SystemClock;
import android.view.MotionEvent;
import android.view.View;
import java.util.Random;

/** A small live picture of the lighting, updated as settings change. */
final class PreviewView extends View {
    private static final String[] ROWS = {"йцукенгш", "фывапрол", "ячсмитьб"};
    private final SharedPreferences prefs;
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Random random = new Random();
    private final float[][] heat = new float[3][8];
    private final Effects effects;
    private final Glow glow;
    private final float d = getResources().getDisplayMetrics().density;
    private final RectF r = new RectF();
    private float rippleX, rippleY;
    private long last, pressed;

    PreviewView(Context c, SharedPreferences prefs) {
        super(c);
        this.prefs = prefs;
        effects = new Effects(d);
        glow = new Glow(d);
    }

    private void press(int row, int col) {
        int mode = prefs.getInt("mode", 1);
        for (int i = 0; i < 8; i++) if (i == col || mode == 4) heat[row][i] = 1;
        rippleX = (col + 0.5f) * getWidth() / 8f;
        rippleY = (row + 0.5f) * getHeight() / 3f;
        pressed = SystemClock.uptimeMillis();
    }

    @Override public boolean onTouchEvent(MotionEvent e) {
        if (e.getActionMasked() == MotionEvent.ACTION_DOWN && getWidth() > 0)
            press(Math.max(0, Math.min(2, (int) (e.getY() * 3 / getHeight()))),
                    Math.max(0, Math.min(7, (int) (e.getX() * 8 / getWidth()))));
        return true;
    }

    @Override protected void onDraw(Canvas c) {
        long now = SystemClock.uptimeMillis();
        float dt = Math.min(50, now - last) / 1000f;
        last = now;
        if (now - pressed > 900) press(random.nextInt(3), random.nextInt(8));
        int mode = prefs.getInt("mode", 1), speed = prefs.getInt("speed", 50);
        float power = prefs.getInt("bright", 100) / 100f, t = (now % 3600000) * (speed + 10) / 1000f;
        float w = getWidth(), h = getHeight();
        float sweep = 0;
        Shader ink = null;
        if (mode == 7) {
            sweep = Glow.center(w, h, now, speed);
            int palette = prefs.getInt("colorMode", 1), hue = prefs.getInt("hue", 190);
            float shift = t / 250;
            int first = Palette.color(palette, hue, 0.12f + shift), middle = Palette.color(palette, hue, 0.4f + shift),
                    last = Palette.color(palette, hue, 0.68f + shift);
            if (prefs.getBoolean("underglow", true)) glow.band(c, w, 0, h, sweep, first, middle, last);
            ink = Glow.wave(sweep, w, 0xFFFFFFFF, first, middle, last);
        }
        p.setTextAlign(Paint.Align.CENTER);
        p.setTextSize(18 * d);
        for (int row = 0; row < 3; row++)
            for (int col = 0; col < 8; col++) {
                r.set(col * w / 8 + 3 * d, row * h / 3 + 4 * d, (col + 1) * w / 8 - 3 * d, (row + 1) * h / 3 - 4 * d);
                heat[row][col] = Math.max(0, heat[row][col] - dt * (0.5f + speed / 50f));
                float v;
                if (mode == 0) v = 1;
                else if (mode == 1) v = 0.72f + 0.28f * (float) Math.sin(r.centerX() / (55 * d) - t / 9);
                else if (mode == 2) v = 0.62f + 0.38f * (float) Math.sin(t / 18);
                else if (mode == 7) v = 0.1f + 0.9f * Glow.strength(r.centerX(), r.centerY(), sweep, w);
                else if (mode < 5) v = 0.22f + 0.78f * heat[row][col];
                else if (mode == 5) {
                    float radius = (now - pressed) * d * (0.25f + speed / 200f);
                    float away = Math.abs((float) Math.hypot(r.centerX() - rippleX, r.centerY() - rippleY) - radius);
                    v = 0.22f + Math.max(0, 1 - away / (45 * d));
                } else v = 0;
                v = Math.max(0, Math.min(1, v * power));
                int solid = Palette.color(prefs.getInt("colorMode", 1), prefs.getInt("hue", 190),
                        r.centerX() / w * 0.8f + r.centerY() / h * 0.2f + t / 250);
                int color = solid & 0xFFFFFF;
                if (mode != 7 && prefs.getBoolean("underglow", true)) glow.under(c, r, solid | 0xFF000000, v);
                if (prefs.getBoolean("flat", true)) {          // only the letter is lit
                    float mix = Math.min(1, v * 1.15f);
                    int lit = Color.rgb((int) (255 + (Color.red(solid) - 255) * mix),
                            (int) (255 + (Color.green(solid) - 255) * mix), (int) (255 + (Color.blue(solid) - 255) * mix));
                    p.setStyle(Paint.Style.FILL);
                    p.setColor(ink == null ? lit : 0xFFFFFFFF);
                    p.setShader(ink);
                    c.drawText(ROWS[row].substring(col, col + 1), r.centerX(), r.centerY() + 6 * d, p);
                    p.setShader(null);
                    continue;
                }
                p.setStyle(Paint.Style.STROKE);
                for (int i = 3; i >= 1; i--) {
                    p.setStrokeWidth(i * 2 * d);
                    p.setColor((int) (v * 76) << 24 | color);
                    c.drawRoundRect(r, 9 * d, 9 * d, p);
                }
                p.setStyle(Paint.Style.FILL);
                p.setColor(0xFF1C1E27);
                c.drawRoundRect(r, 9 * d, 9 * d, p);
                p.setColor((int) (v * 71) << 24 | color);
                c.drawRoundRect(r, 9 * d, 9 * d, p);
                p.setColor(0xFFF2F4FF);
                c.drawText(ROWS[row].substring(col, col + 1), r.centerX(), r.centerY() + 6 * d, p);
            }
        effects.load(prefs);
        effects.draw(c, w, h, dt, now);
        if (isShown()) postInvalidateOnAnimation();
    }

    @Override public void onWindowVisibilityChanged(int visibility) {
        super.onWindowVisibilityChanged(visibility);
        if (visibility == VISIBLE) invalidate();
    }
}
