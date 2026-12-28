package com.example.rgbkeyboard;

import android.graphics.Color;

/** Colours of the lighting. */
final class Palette {
    static final String[] NAMES = {"Один цвет", "Радуга", "Океан", "Закат", "Аврора", "Сакура", "Лаванда", "Мята", "Белый"};
    private static final int WHITE = 8;

    private static final int[][] STOPS = {
        {0x6FC3FF, 0x5FE0D8, 0x7C9CFF},                 // ocean
        {0xFFB37A, 0xFF7FA0, 0xB68CFF},                 // sunset
        {0x6FF2B0, 0x6FD6FF, 0xB59CFF},                 // aurora
        {0xFFC2D9, 0xFF94BC, 0xFFE3EC},                 // sakura
        {0xC9B6FF, 0x9E8CFF, 0xF0C6FF},                 // lavender
        {0xB8FFD9, 0x74E8C0, 0xE4FFB8}};                // mint

    /** phase runs over the keyboard and with time; any non-negative value. */
    static int color(int palette, int hue, float phase) {
        if (palette == WHITE) return Color.WHITE;
        if (palette == 0) return Color.HSVToColor(new float[]{hue, 0.9f, 1});
        if (palette == 1) return Color.HSVToColor(new float[]{phase * 360 % 360, 0.85f, 1});
        int[] s = STOPS[Math.min(palette - 2, STOPS.length - 1)];
        float at = (phase % 1) * s.length;
        int a = s[(int) at % s.length], b = s[((int) at + 1) % s.length];
        float t = at - (int) at;
        float[] hsv = new float[3];
        Color.RGBToHSV((int) (Color.red(a) + (Color.red(b) - Color.red(a)) * t),
                (int) (Color.green(a) + (Color.green(b) - Color.green(a)) * t),
                (int) (Color.blue(a) + (Color.blue(b) - Color.blue(a)) * t), hsv);
        hsv[1] = Math.min(1, hsv[1] * 1.35f);                 // richer, so the light reads clearly
        hsv[2] = 1;
        return Color.HSVToColor(hsv);
    }
}
