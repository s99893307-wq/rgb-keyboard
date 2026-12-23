package com.example.rgbkeyboard;

import android.app.Activity;
import android.content.*;
import android.os.Bundle;
import android.provider.Settings;
import android.view.View;
import android.view.inputmethod.InputMethodManager;
import android.widget.*;

public class SettingsActivity extends Activity {
    private SharedPreferences prefs;
    private LinearLayout box;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        prefs = getSharedPreferences("settings", MODE_PRIVATE);
        box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        int pad = (int) (20 * getResources().getDisplayMetrics().density);
        box.setPadding(pad, pad, pad, pad);

        button("1. Включить клавиатуру", v -> startActivity(new Intent(Settings.ACTION_INPUT_METHOD_SETTINGS)));
        button("2. Выбрать клавиатуру", v ->
                ((InputMethodManager) getSystemService(INPUT_METHOD_SERVICE)).showInputMethodPicker());
        EditText test = new EditText(this);
        test.setHint("3. Попробуйте здесь. Настройки применятся при следующем открытии клавиатуры");
        box.addView(test);

        choice("Режим подсветки", "mode", 1, "Постоянный", "Волна", "Дыхание", "Нажатая клавиша",
                "Весь ряд", "Круги от нажатия", "Выключена");
        choice("Цвет", "colorMode", 1, "Один цвет", "Разноцветная");
        slider("Оттенок (для одного цвета)", "hue", 190, 359);
        slider("Яркость", "bright", 90, 100);
        slider("Скорость", "speed", 50, 100);
        toggle("Снег", "snow", false);
        toggle("Дождь", "rain", false);
        toggle("Блики", "glint", true);
        toggle("Ряд цифр", "numbers", true);
        toggle("Ввод свайпом", "glide", true);
        toggle("Плавные анимации", "anim", true);
        toggle("Подсказки слов", "suggest", true);
        toggle("Заглавные автоматически", "autocap", true);
        toggle("Вибрация", "vibrate", true);
        toggle("Звук", "sound", false);
        button("Забыть выученные слова", v -> {
            getSharedPreferences("words", MODE_PRIVATE).edit().clear().apply();
            getSharedPreferences("pairs", MODE_PRIVATE).edit().clear().apply();
        });

        ScrollView scroll = new ScrollView(this);
        scroll.setFitsSystemWindows(true);
        scroll.addView(box);
        setContentView(scroll);
    }

    private void label(String text) {
        TextView t = new TextView(this);
        t.setText(text);
        t.setPadding(0, 24, 0, 8);
        box.addView(t);
    }

    private void button(String text, View.OnClickListener click) {
        Button b = new Button(this);
        b.setText(text);
        b.setOnClickListener(click);
        box.addView(b);
    }

    private void toggle(String text, String key, boolean def) {
        Switch s = new Switch(this);
        s.setText(text);
        s.setPadding(0, 20, 0, 20);
        s.setChecked(prefs.getBoolean(key, def));
        s.setOnCheckedChangeListener((b, on) -> prefs.edit().putBoolean(key, on).apply());
        box.addView(s);
    }

    private void slider(String text, String key, int def, int max) {
        label(text);
        SeekBar s = new SeekBar(this);
        s.setMax(max);
        s.setProgress(prefs.getInt(key, def));
        s.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            public void onProgressChanged(SeekBar b, int v, boolean user) { prefs.edit().putInt(key, v).apply(); }
            public void onStartTrackingTouch(SeekBar b) { }
            public void onStopTrackingTouch(SeekBar b) { }
        });
        box.addView(s);
    }

    private void choice(String text, String key, int def, String... items) {
        label(text);
        Spinner s = new Spinner(this);
        s.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item, items));
        s.setSelection(prefs.getInt(key, def));
        s.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            public void onItemSelected(AdapterView<?> a, View v, int pos, long id) { prefs.edit().putInt(key, pos).apply(); }
            public void onNothingSelected(AdapterView<?> a) { }
        });
        box.addView(s);
    }
}
