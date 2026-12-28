package com.example.rgbkeyboard;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.*;
import java.io.File;

/** The user's own picture placed anywhere on the keyboard, at any size. */
final class Sticker {
    static File file(Context c) { return new File(c.getFilesDir(), "sticker.png"); }

    private Bitmap picture;
    private long stamp = -1;
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final RectF area = new RectF();

    float x = 0.5f, y = 0.6f;          // centre, as shares of the keyboard's width and height
    float size = 0.4f;                 // width, as a share of the keyboard's width
    float alpha = 1;
    boolean above;                     // drawn over the letters rather than under them

    void load(Context c, SharedPreferences prefs) {
        x = prefs.getFloat("stickerX", 0.5f);
        y = prefs.getFloat("stickerY", 0.6f);
        size = prefs.getFloat("stickerSize", 0.4f);
        alpha = prefs.getInt("stickerAlpha", 100) / 100f;
        above = prefs.getBoolean("stickerAbove", false);
        File f = file(c);
        long now = f.exists() ? f.lastModified() : 0;
        if (now != stamp) {
            stamp = now;
            picture = now == 0 ? null : BitmapFactory.decodeFile(f.getPath());
        }
    }

    boolean present() { return picture != null; }

    void draw(Canvas c, float width, float height) {
        if (picture == null) return;
        float w = size * width, h = w * picture.getHeight() / picture.getWidth();
        area.set(x * width - w / 2, y * height - h / 2, x * width + w / 2, y * height + h / 2);
        p.setAlpha((int) (255 * alpha));
        c.drawBitmap(picture, null, area, p);
    }
}
