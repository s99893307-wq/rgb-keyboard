package com.example.rgbkeyboard;

import android.app.Activity;
import android.content.*;
import android.graphics.*;
import android.net.Uri;
import android.os.Bundle;
import android.view.*;
import android.widget.*;

/** Places the sticker on a full-size model of the keyboard: drag to move, pinch to resize. */
public class StickerActivity extends Activity {
    private SharedPreferences prefs;
    private final Sticker sticker = new Sticker();
    private Board board;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        prefs = getSharedPreferences("settings", MODE_PRIVATE);
        sticker.load(this, prefs);
        board = new Board(this);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(0xFF0E0F14);
        root.setFitsSystemWindows(true);

        LinearLayout controls = new LinearLayout(this);
        controls.setOrientation(LinearLayout.VERTICAL);
        controls.setPadding(dp(18), dp(14), dp(18), dp(10));
        controls.addView(text("Двигайте фото пальцем, меняйте размер двумя пальцами или ползунком", 15));
        controls.addView(button("Выбрать фото", () -> startActivityForResult(
                new Intent(Intent.ACTION_GET_CONTENT).setType("image/*").addCategory(Intent.CATEGORY_OPENABLE), 1)));
        controls.addView(button("Убрать фото", () -> {
            Sticker.file(this).delete();
            reload();
        }));
        controls.addView(text("Размер", 13));
        Controls.Slider[] size = new Controls.Slider[1];
        size[0] = new Controls.Slider(this, Math.round(sticker.size * 100), 150, false, v -> {
            sticker.size = Math.max(5, v) / 100f;
            keep();
        });
        controls.addView(size[0]);
        controls.addView(text("Непрозрачность", 13));
        controls.addView(new Controls.Slider(this, Math.round(sticker.alpha * 100), 100, false, v -> {
            prefs.edit().putInt("stickerAlpha", v).apply();
            sticker.alpha = v / 100f;
            board.invalidate();
        }));
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.addView(text("Поверх букв", 16), new LinearLayout.LayoutParams(0, -2, 1));
        row.addView(new Controls.Toggle(this, sticker.above, on -> {
            prefs.edit().putBoolean("stickerAbove", on).apply();
            sticker.above = on;
            board.invalidate();
        }));
        controls.addView(row);

        ScrollView scroll = new ScrollView(this);
        scroll.addView(controls);
        root.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));
        // the same height as the real keyboard, so what is seen here is what appears there
        int height = dp(94 + (prefs.getBoolean("numbers", true) ? 266 : 224));
        root.addView(board, new LinearLayout.LayoutParams(-1, height));
        setContentView(root);
    }

    private int dp(int v) { return (int) (v * getResources().getDisplayMetrics().density); }

    private TextView text(String s, int size) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(size);
        t.setTextColor(0xFFF2F4FF);
        t.setPadding(0, dp(6), 0, dp(4));
        return t;
    }

    private Button button(String s, Runnable click) {
        Button b = new Button(this);
        b.setText(s);
        b.setOnClickListener(v -> click.run());
        return b;
    }

    private void keep() {
        prefs.edit().putFloat("stickerX", sticker.x).putFloat("stickerY", sticker.y)
                .putFloat("stickerSize", sticker.size).apply();
        board.invalidate();
    }

    private void reload() {
        sticker.load(this, prefs);
        board.invalidate();
    }

    @Override protected void onActivityResult(int request, int result, Intent data) {
        super.onActivityResult(request, result, data);
        if (request != 1 || result != RESULT_OK || data == null || data.getData() == null) return;
        Uri uri = data.getData();
        if (!Background.save(this, uri, Sticker.file(this), Bitmap.CompressFormat.PNG))
            Toast.makeText(this, "Не удалось открыть фото", Toast.LENGTH_SHORT).show();
        reload();
    }

    /** A model of the keyboard with its background photo and letters. */
    private final class Board extends View {
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        private final ScaleGestureDetector pinch;
        private final Bitmap photo;
        private float lastX, lastY;
        private int finger = -1;

        Board(Context c) {
            super(c);
            photo = BitmapFactory.decodeFile(Background.file(c).getPath());     // null without a photo
            pinch = new ScaleGestureDetector(c, new ScaleGestureDetector.SimpleOnScaleGestureListener() {
                @Override public boolean onScale(ScaleGestureDetector g) {
                    sticker.size = Math.max(0.05f, Math.min(1.5f, sticker.size * g.getScaleFactor()));
                    keep();
                    return true;
                }
            });
        }

        @Override public boolean onTouchEvent(MotionEvent e) {
            pinch.onTouchEvent(e);
            int action = e.getActionMasked();
            if (action == MotionEvent.ACTION_DOWN) {
                finger = e.getPointerId(0);
                lastX = e.getX();
                lastY = e.getY();
            } else if (action == MotionEvent.ACTION_MOVE) {
                int i = e.findPointerIndex(finger);
                if (i < 0) return true;
                if (!pinch.isInProgress() && e.getPointerCount() == 1) {
                    sticker.x = Math.max(0, Math.min(1, sticker.x + (e.getX(i) - lastX) / getWidth()));
                    sticker.y = Math.max(0, Math.min(1, sticker.y + (e.getY(i) - lastY) / getHeight()));
                    keep();
                }
                lastX = e.getX(i);
                lastY = e.getY(i);
            } else if (action == MotionEvent.ACTION_POINTER_UP) {          // carry on with the other finger
                int i = e.getActionIndex() == 0 ? 1 : 0;
                finger = e.getPointerId(i);
                lastX = e.getX(i);
                lastY = e.getY(i);
            }
            return true;
        }

        @Override protected void onDraw(Canvas c) {
            float w = getWidth(), h = getHeight();
            c.drawColor(0xFF161821);
            if (photo != null) {
                float zoom = Math.max(w / photo.getWidth(), h / photo.getHeight());
                float left = (w - photo.getWidth() * zoom) / 2, top = (h - photo.getHeight() * zoom) / 2;
                c.drawBitmap(photo, null, new RectF(left, top, w - left, h - top), p);
                c.drawColor(Color.argb(prefs.getInt("dim", 55) * 255 / 100, 0, 0, 0));
            }
            if (!sticker.above) sticker.draw(c, w, h);
            boolean numbers = prefs.getBoolean("numbers", true);
            String[] rows = {"1234567890", "йцукенгшщзх", "фывапролджэ", "⇧ячсмитьбю⌫"};
            int first = numbers ? 0 : 1, count = rows.length - first + 1;
            float top = dp(94), rowHeight = (h - top) / count;
            p.setColor(0xFFFFFFFF);
            p.setTextAlign(Paint.Align.CENTER);
            p.setTextSize(dp(25));
            for (int r = first; r < rows.length; r++)
                for (int i = 0; i < rows[r].length(); i++)
                    c.drawText(rows[r].substring(i, i + 1), w * (i + 0.5f) / rows[r].length(),
                            top + (r - first + 0.65f) * rowHeight, p);
            p.setColor(0x66FFFFFF);
            c.drawRoundRect(w * 0.33f, h - rowHeight * 0.85f, w * 0.72f, h - rowHeight * 0.15f, dp(24), dp(24), p);
            if (sticker.above) sticker.draw(c, w, h);
        }
    }
}
