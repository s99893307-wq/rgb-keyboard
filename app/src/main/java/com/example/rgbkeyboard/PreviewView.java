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
    private final float[][] drops = new float[45][3];
    private final float d = getResources().getDisplayMetrics().density;
    private final RectF r = new RectF();
    private float rippleX, rippleY;
    private long last, pressed;

    PreviewView(Context c, SharedPreferences prefs) {
        super(c);
        this.prefs = prefs;
        for (float[] f : drops) for (int i = 0; i < 3; i++) f[i] = random.nextFloat();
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
        boolean multi = prefs.getInt("colorMode", 1) == 1;
        float power = prefs.getInt("bright", 90) / 100f, t = now * (speed + 10) / 1000f;
        float w = getWidth(), h = getHeight();
        p.setTextAlign(Paint.Align.CENTER);
        p.setTextSize(18 * d);
        for (int row = 0; row < 3; row++)
            for (int col = 0; col < 8; col++) {
                r.set(col * w / 8 + 3 * d, row * h / 3 + 4 * d, (col + 1) * w / 8 - 3 * d, (row + 1) * h / 3 - 4 * d);
                heat[row][col] = Math.max(0, heat[row][col] - dt * (0.5f + speed / 50f));
                float hue = multi ? (r.centerX() / w * 300 + r.centerY() / h * 60 + t * 2) % 360 : prefs.getInt("hue", 190);
                float v;
                if (mode == 0) v = 1;
                else if (mode == 1) v = 0.6f + 0.4f * (float) Math.sin(r.centerX() / (55 * d) - t / 9);
                else if (mode == 2) v = 0.55f + 0.45f * (float) Math.sin(t / 18);
                else if (mode < 5) v = 0.08f + 0.92f * heat[row][col];
                else if (mode == 5) {
                    float radius = (now - pressed) * d * (0.25f + speed / 200f);
                    float away = Math.abs((float) Math.hypot(r.centerX() - rippleX, r.centerY() - rippleY) - radius);
                    v = 0.08f + Math.max(0, 1 - away / (45 * d));
                } else v = 0;
                v = Math.max(0, Math.min(1, v * power));
                int color = Color.HSVToColor(new float[]{hue, 0.9f, 1}) & 0xFFFFFF;
                if (prefs.getBoolean("flat", true)) {          // only the letter is lit
                    int lit = Color.HSVToColor(new float[]{hue, 0.9f * v, 1});
                    p.setStyle(Paint.Style.FILL);
                    p.setColor(lit);
                    c.drawText(ROWS[row].substring(col, col + 1), r.centerX(), r.centerY() + 6 * d, p);
                    continue;
                }
                p.setStyle(Paint.Style.STROKE);
                for (int i = 3; i >= 1; i--) {
                    p.setStrokeWidth(i * 2 * d);
                    p.setColor((int) (v * 56) << 24 | color);
                    c.drawRoundRect(r, 9 * d, 9 * d, p);
                }
                p.setStyle(Paint.Style.FILL);
                p.setColor(0xFF1C1E27);
                c.drawRoundRect(r, 9 * d, 9 * d, p);
                p.setColor((int) (v * 46) << 24 | color);
                c.drawRoundRect(r, 9 * d, 9 * d, p);
                p.setColor(0xFFF2F4FF);
                c.drawText(ROWS[row].substring(col, col + 1), r.centerX(), r.centerY() + 6 * d, p);
            }
        boolean snow = prefs.getBoolean("snow", false), rain = prefs.getBoolean("rain", false);
        for (float[] f : drops) {
            if (!snow && !rain) break;
            f[1] = (f[1] + dt * (rain ? 0.9f + f[2] : 0.1f + f[2] * 0.15f)) % 1;
            p.setColor(0x88CFE8FF);
            if (snow) c.drawCircle(f[0] * w, f[1] * h, (1 + f[2] * 2) * d, p);
            if (rain) {
                p.setStrokeWidth(1.3f * d);
                c.drawLine(f[0] * w, f[1] * h, f[0] * w - 3 * d, f[1] * h + 14 * d, p);
            }
        }
        if (prefs.getBoolean("glint", true)) {
            float x = (now % 3500) / 3500f * w * 2 - w * 0.5f;
            p.setShader(new LinearGradient(x, 0, x + 90 * d, 40 * d,
                    new int[]{0x00FFFFFF, 0x30FFFFFF, 0x00FFFFFF}, null, Shader.TileMode.CLAMP));
            c.drawRect(0, 0, w, h, p);
            p.setShader(null);
        }
        if (isShown()) postInvalidateOnAnimation();
    }

    @Override public void onWindowVisibilityChanged(int visibility) {
        super.onWindowVisibilityChanged(visibility);
        if (visibility == VISIBLE) invalidate();
    }
}
