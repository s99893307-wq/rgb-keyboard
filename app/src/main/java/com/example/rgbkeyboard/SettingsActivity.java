package com.example.rgbkeyboard;

import android.animation.ArgbEvaluator;
import android.animation.LayoutTransition;
import android.animation.ValueAnimator;
import android.app.Activity;
import android.content.*;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.provider.Settings;
import android.view.*;
import android.view.animation.DecelerateInterpolator;
import android.view.inputmethod.InputMethodManager;
import android.widget.*;

public class SettingsActivity extends Activity {
    private static final int PAGE = 0xFF0E0F14, CARD = 0xFF171923, TEXT = 0xFFF2F4FF, MUTED = 0xFF9298AD;
    private SharedPreferences prefs;
    private LinearLayout page, card;
    private Feedback feedback;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        prefs = getSharedPreferences("settings", MODE_PRIVATE);
        feedback = new Feedback(this, prefs);
        setVolumeControlStream(android.media.AudioManager.STREAM_MUSIC);
        getWindow().setStatusBarColor(PAGE);
        getWindow().setNavigationBarColor(PAGE);

        LinearLayout root = column();
        root.setBackgroundColor(PAGE);
        root.setFitsSystemWindows(true);
        TextView title = text("RGB Клавиатура", 26, TEXT);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        title.setPadding(dp(20), dp(18), dp(20), dp(10));
        root.addView(title);
        PreviewView preview = new PreviewView(this, prefs);      // stays in sight while scrolling
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, dp(150));
        lp.setMargins(dp(12), 0, dp(12), dp(8));
        root.addView(preview, lp);
        page = column();
        page.setPadding(dp(14), 0, dp(14), dp(24));
        ScrollView scroll = new ScrollView(this);
        scroll.addView(page);
        root.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));

        section("Подключение");
        button("1. Включить клавиатуру", () -> startActivity(new Intent(Settings.ACTION_INPUT_METHOD_SETTINGS)));
        button("2. Выбрать клавиатуру",
                () -> ((InputMethodManager) getSystemService(INPUT_METHOD_SERVICE)).showInputMethodPicker());
        EditText test = new EditText(this);
        test.setHint("3. Попробуйте здесь");
        test.setTextColor(TEXT);
        test.setHintTextColor(MUTED);
        test.setBackground(round(Controls.TRACK, 14));
        test.setPadding(dp(14), dp(12), dp(14), dp(12));
        card.addView(test, spaced());

        section("Внешний вид");
        toggle("Буквы без рамок", "flat", true);
        button("Выбрать фото на фон", () -> startActivityForResult(
                new Intent(Intent.ACTION_GET_CONTENT).setType("image/*").addCategory(Intent.CATEGORY_OPENABLE), 1));
        button("Убрать фото", () -> {
            Background.file(this).delete();
            Toast.makeText(this, "Фото убрано", Toast.LENGTH_SHORT).show();
        });
        label("Затемнение фото");
        slider("dim", 55, 85, false);

        section("Режим подсветки");
        chips("mode", 1, 2, "Постоянный", "Волна", "Дыхание", "Клавиша", "Весь ряд", "Круги", "Выключена");
        section("Цвет");
        View[] hue = new View[2];
        chips("colorMode", 1, 2, () -> showHue(hue), "Один цвет", "Разноцветная");
        hue[0] = label("Оттенок");
        hue[1] = slider("hue", 190, 359, true);
        showHue(hue);
        label("Яркость");
        slider("bright", 90, 100, false);
        label("Скорость");
        slider("speed", 50, 100, false);

        section("Эффекты");
        toggle("Снег", "snow", false);
        toggle("Дождь", "rain", false);
        toggle("Блики", "glint", true);
        toggle("Плавные анимации", "anim", true);

        section("Набор текста");
        toggle("Ввод свайпом", "glide", true);
        toggle("Подсказки слов", "suggest", true);
        toggle("Заглавные автоматически", "autocap", true);
        toggle("Ряд цифр", "numbers", true);

        section("Вибрация");
        toggle("Вибрация", "vibrate", true);
        chips("vibrateType", 1, 2, () -> feedback.vibrate(), Feedback.VIBRATIONS);
        label("Длительность");
        slider("vibrateMs", 25, 60, false);
        button("Проверить вибрацию", () -> feedback.vibrate());

        section("Звук клавиш");
        toggle("Звук", "sound", true);
        chips("soundType", 0, 2, () -> feedback.sound(), Synth.NAMES);
        label("Громкость (зависит и от громкости мультимедиа)");
        slider("volume", 60, 100, false);

        section("Память");
        button("Забыть выученные слова", () -> {
            getSharedPreferences("words", MODE_PRIVATE).edit().clear().apply();
            getSharedPreferences("pairs", MODE_PRIVATE).edit().clear().apply();
            Toast.makeText(this, "Слова забыты", Toast.LENGTH_SHORT).show();
        });
        TextView note = text("Изменения применятся при следующем открытии клавиатуры", 13, MUTED);
        note.setGravity(Gravity.CENTER);
        note.setPadding(0, dp(18), 0, 0);
        page.addView(note);
        setContentView(root);

        // cards rise into place one after another
        int shown = 0;
        for (int i = 0; i < page.getChildCount(); i++) {
            View v = page.getChildAt(i);
            v.setAlpha(0);
            v.setTranslationY(dp(30));
            v.animate().alpha(1).translationY(0).setStartDelay(Math.min(shown++, 8) * 50L)
                    .setDuration(350).setInterpolator(new DecelerateInterpolator());
        }
    }

    @Override protected void onActivityResult(int request, int result, Intent data) {
        super.onActivityResult(request, result, data);
        if (request != 1 || result != RESULT_OK || data == null || data.getData() == null) return;
        boolean ok = Background.save(this, data.getData());
        Toast.makeText(this, ok ? "Фото установлено" : "Не удалось открыть фото", Toast.LENGTH_SHORT).show();
    }

    @Override protected void onDestroy() {
        feedback.release();
        super.onDestroy();
    }

    private int dp(int v) { return (int) (v * getResources().getDisplayMetrics().density); }

    private LinearLayout column() {
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.VERTICAL);
        return l;
    }

    private TextView text(String s, int size, int color) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(size);
        t.setTextColor(color);
        return t;
    }

    private GradientDrawable round(int color, int radius) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(dp(radius));
        return g;
    }

    private LinearLayout.LayoutParams spaced() {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.setMargins(0, dp(5), 0, dp(5));
        return lp;
    }

    private void section(String name) {
        card = column();
        card.setBackground(round(CARD, 20));
        card.setPadding(dp(14), dp(12), dp(14), dp(12));
        card.setLayoutTransition(new LayoutTransition());
        TextView t = text(name, 17, TEXT);
        t.setTypeface(Typeface.DEFAULT_BOLD);
        t.setPadding(dp(2), 0, 0, dp(6));
        card.addView(t);
        page.addView(card, spaced());
    }

    private View label(String s) {
        TextView t = text(s, 14, MUTED);
        t.setPadding(dp(2), dp(10), 0, 0);
        card.addView(t);
        return t;
    }

    /* A short shrink and bounce on touch, like the keys. */
    private void springy(View v) {
        v.setOnTouchListener((x, e) -> {
            int a = e.getActionMasked();
            if (a == MotionEvent.ACTION_DOWN) x.animate().scaleX(0.95f).scaleY(0.95f).setDuration(90);
            if (a == MotionEvent.ACTION_UP || a == MotionEvent.ACTION_CANCEL)
                x.animate().scaleX(1).scaleY(1).setDuration(180);
            return false;
        });
    }

    private TextView pill(String s) {
        TextView t = text(s, 15, TEXT);
        t.setGravity(Gravity.CENTER);
        t.setPadding(dp(8), dp(13), dp(8), dp(13));
        t.setClickable(true);
        t.setFocusable(true);
        springy(t);
        return t;
    }

    private void button(String s, Runnable click) {
        TextView t = pill(s);
        t.setBackground(round(Controls.ACCENT, 14));
        t.setOnClickListener(v -> click.run());
        card.addView(t, spaced());
    }

    private void chips(String key, int def, int columns, String... items) {
        chips(key, def, columns, () -> { }, items);
    }

    private void chips(String key, int def, int columns, Runnable after, String... items) {
        TextView[] all = new TextView[items.length];
        LinearLayout row = null;
        for (int i = 0; i < items.length; i++) {
            if (i % columns == 0) {
                row = new LinearLayout(this);
                card.addView(row);
            }
            int index = i;
            all[i] = pill(items[i]);
            all[i].setBackground(round(prefs.getInt(key, def) == i ? Controls.ACCENT : Controls.TRACK, 14));
            all[i].setOnClickListener(v -> {
                int old = prefs.getInt(key, def);
                if (old == index) return;
                prefs.edit().putInt(key, index).apply();
                fade(all[old], Controls.ACCENT, Controls.TRACK);
                fade(all[index], Controls.TRACK, Controls.ACCENT);
                after.run();
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -2, 1);
            lp.setMargins(dp(4), dp(4), dp(4), dp(4));
            row.addView(all[i], lp);
        }
    }

    private void fade(View v, int from, int to) {
        ValueAnimator a = ValueAnimator.ofObject(new ArgbEvaluator(), from, to).setDuration(220);
        a.addUpdateListener(x -> ((GradientDrawable) v.getBackground()).setColor((int) x.getAnimatedValue()));
        a.start();
    }

    private void showHue(View[] views) {
        for (View v : views)
            if (v != null) v.setVisibility(prefs.getInt("colorMode", 1) == 0 ? View.VISIBLE : View.GONE);
    }

    private View slider(String key, int def, int max, boolean rainbow) {
        View v = new Controls.Slider(this, prefs.getInt(key, def), max, rainbow,
                value -> prefs.edit().putInt(key, value).apply());
        card.addView(v);
        return v;
    }

    private void toggle(String s, String key, boolean def) {
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(2), dp(9), dp(2), dp(9));
        row.addView(text(s, 16, TEXT), new LinearLayout.LayoutParams(0, -2, 1));
        Controls.Toggle t = new Controls.Toggle(this, prefs.getBoolean(key, def),
                on -> prefs.edit().putBoolean(key, on).apply());
        t.setContentDescription(s);
        row.addView(t);
        row.setOnClickListener(v -> t.performClick());
        card.addView(row);
    }
}
