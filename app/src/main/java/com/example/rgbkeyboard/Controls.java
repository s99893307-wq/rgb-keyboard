package com.example.rgbkeyboard;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.*;
import android.view.MotionEvent;
import android.view.View;
import java.util.function.Consumer;

/** The switch and slider of the settings screen. */
final class Controls {
    static final int ACCENT = 0xFF7C6CFF, TRACK = 0xFF2C2F3D;

    static final class Toggle extends View {
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final float d = getResources().getDisplayMetrics().density;
        private boolean on;
        private float at;

        Toggle(Context c, boolean start, Consumer<Boolean> changed) {
            super(c);
            on = start;
            at = start ? 1 : 0;
            setFocusable(true);
            setOnClickListener(v -> {
                on = !on;
                changed.accept(on);
                ValueAnimator a = ValueAnimator.ofFloat(at, on ? 1 : 0).setDuration(220);
                a.addUpdateListener(x -> { at = (float) x.getAnimatedValue(); invalidate(); });
                a.start();
            });
        }

        @Override protected void onMeasure(int w, int h) { setMeasuredDimension((int) (52 * d), (int) (32 * d)); }

        @Override protected void onDraw(Canvas c) {
            float w = getWidth(), h = getHeight();
            p.setColor(TRACK);
            c.drawRoundRect(0, 0, w, h, h / 2, h / 2, p);
            p.setColor(ACCENT);
            p.setAlpha((int) (255 * at));
            c.drawRoundRect(0, 0, w, h, h / 2, h / 2, p);
            p.setColor(0xFFFFFFFF);
            c.drawCircle(h / 2 + (w - h) * at, h / 2, h / 2 - 4 * d, p);
        }
    }

    static final class Slider extends View {
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final float d = getResources().getDisplayMetrics().density;
        private final int max;
        private final boolean rainbow;
        private final Consumer<Integer> changed;
        private int value;
        private float knob = 11;

        Slider(Context c, int start, int max, boolean rainbow, Consumer<Integer> changed) {
            super(c);
            this.value = start;
            this.max = max;
            this.rainbow = rainbow;
            this.changed = changed;
        }

        @Override protected void onMeasure(int w, int h) {
            setMeasuredDimension(MeasureSpec.getSize(w), (int) (40 * d));
        }

        private void grow(float to) {
            ValueAnimator a = ValueAnimator.ofFloat(knob, to).setDuration(150);
            a.addUpdateListener(x -> { knob = (float) x.getAnimatedValue(); invalidate(); });
            a.start();
        }

        @Override public boolean onTouchEvent(MotionEvent e) {
            int action = e.getActionMasked();
            if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
                grow(11);
                return true;
            }
            if (action == MotionEvent.ACTION_DOWN) {
                getParent().requestDisallowInterceptTouchEvent(true);
                grow(15);
            }
            float pad = 16 * d;
            value = Math.round(Math.max(0, Math.min(1, (e.getX() - pad) / (getWidth() - 2 * pad))) * max);
            changed.accept(value);
            invalidate();
            return true;
        }

        @Override protected void onDraw(Canvas c) {
            float pad = 16 * d, y = getHeight() / 2f, w = getWidth() - 2 * pad, x = pad + w * value / max;
            p.setColor(TRACK);
            if (rainbow) {
                int[] colors = new int[7];
                for (int i = 0; i < 7; i++) colors[i] = Color.HSVToColor(new float[]{i * 60 % 360, 0.9f, 1});
                p.setShader(new LinearGradient(pad, 0, pad + w, 0, colors, null, Shader.TileMode.CLAMP));
                p.setColor(0xFFFFFFFF);
            }
            c.drawRoundRect(pad, y - 4 * d, pad + w, y + 4 * d, 4 * d, 4 * d, p);
            p.setShader(null);
            if (!rainbow) {
                p.setColor(ACCENT);
                c.drawRoundRect(pad, y - 4 * d, x, y + 4 * d, 4 * d, 4 * d, p);
            }
            p.setColor(0xFFFFFFFF);
            c.drawCircle(x, y, knob * d, p);
        }
    }
}
