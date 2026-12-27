package com.example.rgbkeyboard;

import android.content.SharedPreferences;
import android.graphics.*;
import java.util.Random;

/** Particles drifting over the keyboard. Any number of kinds can be on at once. */
final class Effects {
    static final String[] KEYS = {"snow", "flakes", "sakura", "leaves", "rain", "bubbles", "stars",
            "fireflies", "hearts", "glint"};
    static final String[] NAMES = {"Снег", "Снежинки", "Лепестки сакуры", "Осенние листья", "Дождь", "Пузыри",
            "Звёзды", "Светлячки", "Сердечки", "Блики"};
    private static final int[] COUNT = {55, 16, 20, 14, 45, 16, 30, 18, 12, 0};

    private final boolean[] on = new boolean[KEYS.length];
    private final float[][][] particles = new float[KEYS.length][][];   // x, y, size, phase
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path shape = new Path();
    private final float d;

    Effects(float density) {
        d = density;
        Random r = new Random();
        for (int k = 0; k < KEYS.length; k++) {
            particles[k] = new float[COUNT[k]][4];
            for (float[] q : particles[k]) for (int i = 0; i < 4; i++) q[i] = r.nextFloat();
        }
    }

    void load(SharedPreferences prefs) {
        for (int k = 0; k < KEYS.length; k++) on[k] = prefs.getBoolean(KEYS[k], KEYS[k].equals("glint"));
    }

    void draw(Canvas c, float w, float h, float dt, long now) {
        float seconds = (now % 1000000) / 1000f;
        for (int k = 0; k < KEYS.length - 1; k++) {
            if (!on[k]) continue;
            for (float[] q : particles[k]) one(c, k, q, w, h, dt, seconds);
        }
        if (on[KEYS.length - 1]) {                          // glint: a slow soft band of light
            float x = (now % 5000) / 5000f * (w * 2) - w * 0.5f;
            p.setStyle(Paint.Style.FILL);
            p.setShader(new LinearGradient(x, 0, x + 120 * d, 50 * d,
                    new int[]{0x00FFFFFF, 0x22FFFFFF, 0x00FFFFFF}, null, Shader.TileMode.CLAMP));
            c.drawRect(0, 0, w, h, p);
            p.setShader(null);
        }
    }

    private void one(Canvas c, int kind, float[] q, float w, float h, float dt, float t) {
        float size = q[2], phase = q[3] * 6.283f;
        float speed;
        switch (kind) {                                      // screen heights per second, down is positive
            case 0: speed = 0.06f + size * 0.1f; break;
            case 1: speed = 0.05f + size * 0.07f; break;
            case 2: case 3: speed = 0.08f + size * 0.09f; break;
            case 4: speed = 0.9f + size; break;
            case 5: speed = -(0.07f + size * 0.1f); break;
            case 8: speed = -(0.05f + size * 0.08f); break;
            default: speed = 0;
        }
        q[1] = (q[1] + speed * dt + 1) % 1;
        float x = q[0] * w, y = q[1] * (h + 30 * d) - 15 * d;
        if (kind != 4 && kind != 6) x += (float) Math.sin(t * (0.6f + size) + phase) * (kind == 2 || kind == 3 ? 18 : 9) * d;
        p.setStyle(Paint.Style.FILL);
        switch (kind) {
            case 0:
                p.setColor(0xFFFFFF | (int) (70 + 100 * size) << 24);
                c.drawCircle(x, y, (1 + size * 2) * d, p);
                break;
            case 1: {                                        // six arms with small branches
                float r = (5 + size * 6) * d;
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeWidth(1.2f * d);
                p.setColor(0xB0E6F4FF);
                c.save();
                c.translate(x, y);
                c.rotate(t * 25 * (q[3] - 0.5f) + q[3] * 60);
                for (int i = 0; i < 6; i++) {
                    c.drawLine(0, 0, 0, -r, p);
                    c.drawLine(0, -r * 0.55f, -r * 0.28f, -r * 0.8f, p);
                    c.drawLine(0, -r * 0.55f, r * 0.28f, -r * 0.8f, p);
                    c.rotate(60);
                }
                c.restore();
                break;
            }
            case 2: case 3: {                                // a petal or a leaf, turning as it falls
                float r = (kind == 2 ? 5 + size * 4 : 7 + size * 5) * d;
                shape.reset();
                shape.moveTo(0, r);
                if (kind == 2) {
                    shape.cubicTo(-r, r * 0.3f, -r * 0.8f, -r, -r * 0.2f, -r * 0.8f);
                    shape.lineTo(0, -r * 0.55f);             // the notch of a sakura petal
                    shape.lineTo(r * 0.2f, -r * 0.8f);
                    shape.cubicTo(r * 0.8f, -r, r, r * 0.3f, 0, r);
                    p.setColor(q[3] < 0.5f ? 0xD0FFB7CF : 0xD0FFD6E4);
                } else {
                    shape.quadTo(-r, 0, 0, -r);
                    shape.quadTo(r, 0, 0, r);
                    p.setColor(q[3] < 0.33f ? 0xD0FFA24A : q[3] < 0.66f ? 0xD0E8603C : 0xD0F2C14E);
                }
                c.save();
                c.translate(x, y);
                c.rotate(t * 60 * (q[3] - 0.5f) + q[0] * 360);
                c.scale((float) Math.cos(t * (1 + size) + phase) * 0.6f + 0.4f, 1);
                c.drawPath(shape, p);
                c.restore();
                break;
            }
            case 4:
                p.setStrokeWidth(1.2f * d);
                p.setColor(0x709FD4FF);
                c.drawLine(x, y, x - 3 * d, y + 14 * d, p);
                break;
            case 5: {
                float r = (4 + size * 8) * d;
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeWidth(1.1f * d);
                p.setColor(0x80CDEBFF);
                c.drawCircle(x, y, r, p);
                c.drawArc(x - r * 0.6f, y - r * 0.6f, x + r * 0.6f, y + r * 0.6f, 200, 60, false, p);
                break;
            }
            case 6: {                                        // twinkling four-point stars
                float glow = (float) Math.pow(0.5 + 0.5 * Math.sin(t * (1 + size * 2) + phase), 3);
                float r = (3 + size * 5) * d * (0.5f + glow * 0.5f);
                shape.reset();
                shape.moveTo(x, y - r);
                shape.quadTo(x, y, x + r, y);
                shape.quadTo(x, y, x, y + r);
                shape.quadTo(x, y, x - r, y);
                shape.quadTo(x, y, x, y - r);
                p.setColor(0xFFF4C8 | (int) (40 + 200 * glow) << 24);
                c.drawPath(shape, p);
                break;
            }
            case 7: {
                y = (q[1] + 0.06f * (float) Math.sin(t * 0.7f + phase * 2)) * h;
                float glow = 0.5f + 0.5f * (float) Math.sin(t * (0.8f + size) + phase);
                p.setColor(0xE8FF8A | (int) (30 * glow) << 24);
                c.drawCircle(x, y, 8 * d, p);
                p.setColor(0xF4FFB0 | (int) (60 + 180 * glow) << 24);
                c.drawCircle(x, y, 2 * d, p);
                break;
            }
            case 8: {
                float r = (4 + size * 5) * d;
                shape.reset();
                shape.moveTo(x, y + r);
                shape.cubicTo(x - r * 1.7f, y - r * 0.2f, x - r * 0.6f, y - r * 1.3f, x, y - r * 0.35f);
                shape.cubicTo(x + r * 0.6f, y - r * 1.3f, x + r * 1.7f, y - r * 0.2f, x, y + r);
                p.setColor(0x90FF8FAB);
                c.drawPath(shape, p);
                break;
            }
        }
        p.setStyle(Paint.Style.FILL);
    }
}
