package com.example.rgbkeyboard;

import android.content.Context;
import android.content.SharedPreferences;
import android.media.AudioAttributes;
import android.media.SoundPool;
import android.os.VibrationEffect;
import android.os.Vibrator;
import java.io.File;
import java.io.IOException;
import java.util.Random;

/** Vibration and sound of a key press. Sound follows the media volume. */
final class Feedback {
    private final SharedPreferences prefs;
    private final Vibrator vibrator;
    private final SoundPool pool;
    private final int[] ids = new int[Synth.NAMES.length];
    private final Random random = new Random();

    Feedback(Context c, SharedPreferences prefs) {
        this.prefs = prefs;
        vibrator = (Vibrator) c.getSystemService(Context.VIBRATOR_SERVICE);
        pool = new SoundPool.Builder().setMaxStreams(6).setAudioAttributes(new AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_GAME)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build()).build();
        for (int i = 0; i < ids.length; i++) {
            try {
                File f = new File(c.getCacheDir(), "key" + i + ".wav");
                Synth.writeWav(i, f);
                ids[i] = pool.load(f.getPath(), 1);
            } catch (IOException ignored) { }
        }
    }

    void vibrate() {
        if (vibrator != null && vibrator.hasVibrator())
            vibrator.vibrate(VibrationEffect.createOneShot(Math.max(5, prefs.getInt("vibrateMs", 25)),
                    VibrationEffect.DEFAULT_AMPLITUDE));
    }

    void sound() {
        int kind = Math.max(0, Math.min(ids.length - 1, prefs.getInt("soundType", 0)));
        float volume = prefs.getInt("volume", 60) / 100f;
        float pitch = 0.96f + random.nextFloat() * 0.08f;      // tiny variation sounds less mechanical
        pool.play(ids[kind], volume, volume, 1, 0, pitch);
    }

    void key() {
        if (prefs.getBoolean("vibrate", true)) vibrate();
        if (prefs.getBoolean("sound", true)) sound();
    }

    void release() { pool.release(); }
}
