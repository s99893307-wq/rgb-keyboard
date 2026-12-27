package com.example.rgbkeyboard;

import android.graphics.*;

/** Light spilling from under a key, and the running light. */
final class Glow {
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final Bitmap blob = Bitmap.createBitmap(64, 64, Bitmap.Config.ALPHA_8);   // tinted by the paint
    private final RectF area = new RectF();
    private final float d;

    Glow(float density) {
        d = density;
        Paint soft = new Paint();
        soft.setShader(new RadialGradient(32, 32, 32, new int[]{0xFF000000, 0x99000000, 0x00000000},
                new float[]{0, 0.45f, 1}, Shader.TileMode.CLAMP));
        new Canvas(blob).drawRect(0, 0, 64, 64, soft);
    }

    /** strength is 0..1. */
    void under(Canvas c, RectF key, int color, float strength) {
        if (strength <= 0.01f) return;
        p.setStyle(Paint.Style.FILL);
        p.setColor(color);
        p.setAlpha((int) (230 * Math.min(1, strength)));
        area.set(key.centerX() - key.width() * 0.8f, key.centerY() - key.height() * 0.4f,
                key.centerX() + key.width() * 0.8f, key.bottom + key.height() * 0.3f);
        c.drawBitmap(blob, null, area, p);
        p.setAlpha((int) (255 * Math.min(1, strength)));            // the bright strip of the diode
        float half = Math.min(key.width() * 0.3f, 16 * d);
        c.drawRoundRect(key.centerX() - half, key.bottom - 4 * d, key.centerX() + half, key.bottom - 1.5f * d,
                2 * d, 2 * d, p);
    }

    /*
     * Running light: one continuous diagonal wave of colour. It is drawn across the whole keyboard,
     * not key by key, so it moves without steps.
     */
    private static final float SLANT = 0.3f;

    static float half(float width) { return width * 0.42f; }

    /** Where the middle of the wave is, measured along x + SLANT * y. */
    static float center(float width, float height, long now, int speed) {
        int period = 4600 - speed * 32;
        float from = -half(width), to = width + height * SLANT + half(width);
        return from + (to - from) * (now % period) / period;
    }

    /** 1 in the middle of the wave, easing to 0 at its edges. */
    static float strength(float x, float y, float center, float width) {
        float away = Math.abs(x + SLANT * y - center) / half(width);
        if (away >= 1) return 0;
        double c = Math.cos(away * Math.PI / 2);
        return (float) (c * c);
    }

    /** A gradient that follows the wave: edge colour outside it, three colours inside. */
    static Shader wave(float center, float width, int edge, int first, int middle, int last) {
        float half = half(width), k = 2 * half / (1 + SLANT * SLANT), x = center - half;
        return new LinearGradient(x, 0, x + k, k * SLANT,
                new int[]{edge, first, middle, last, edge}, new float[]{0, 0.28f, 0.5f, 0.72f, 1},
                Shader.TileMode.CLAMP);
    }

    void band(Canvas c, float width, float top, float bottom, float center, int first, int middle, int last) {
        p.setStyle(Paint.Style.FILL);
        p.setColor(0xFF000000);
        p.setShader(wave(center, width, middle & 0xFFFFFF, first & 0xFFFFFF | 0x66000000,
                middle & 0xFFFFFF | 0x99000000, last & 0xFFFFFF | 0x66000000));
        c.drawRect(0, top, width, bottom, p);
        p.setShader(null);
    }
}
