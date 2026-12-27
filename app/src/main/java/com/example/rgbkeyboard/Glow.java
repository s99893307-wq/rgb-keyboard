package com.example.rgbkeyboard;

import android.graphics.*;
import java.util.*;

/** Light spilling from under a key, and the sparks thrown out by a press. */
final class Glow {
    private static final class Spark { float x, y, vx, vy, life; int color; }

    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final Bitmap blob = Bitmap.createBitmap(64, 64, Bitmap.Config.ALPHA_8);   // tinted by the paint
    private final RectF area = new RectF();
    private final List<Spark> sparks = new ArrayList<>();
    private final Random random = new Random();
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

    void burst(float x, float y, int color) {
        for (int i = 0; i < 16 && sparks.size() < 160; i++) {
            Spark s = new Spark();
            double angle = random.nextDouble() * Math.PI * 2;
            float speed = (90 + random.nextFloat() * 190) * d;
            s.x = x;
            s.y = y;
            s.vx = (float) Math.cos(angle) * speed;
            s.vy = (float) Math.sin(angle) * speed - 80 * d;
            s.life = 0.45f + random.nextFloat() * 0.35f;
            s.color = i % 4 == 0 ? 0xFFFFFF : color & 0xFFFFFF;
            sparks.add(s);
        }
    }

    void sparks(Canvas c, float dt) {
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeCap(Paint.Cap.ROUND);
        p.setStrokeWidth(2.4f * d);
        for (Iterator<Spark> it = sparks.iterator(); it.hasNext(); ) {
            Spark s = it.next();
            s.life -= dt;
            if (s.life <= 0) { it.remove(); continue; }
            s.vy += 420 * d * dt;                                    // they fall as they fade
            s.x += s.vx * dt;
            s.y += s.vy * dt;
            p.setColor(s.color | (int) (255 * Math.min(1, s.life * 2.5f)) << 24);
            c.drawLine(s.x, s.y, s.x - s.vx * 0.025f, s.y - s.vy * 0.025f, p);
        }
        p.setStrokeCap(Paint.Cap.BUTT);
        p.setStyle(Paint.Style.FILL);
    }
}
