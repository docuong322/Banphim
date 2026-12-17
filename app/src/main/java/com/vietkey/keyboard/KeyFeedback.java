package com.vietkey.keyboard;

import android.content.Context;
import android.content.SharedPreferences;
import android.media.AudioAttributes;
import android.media.AudioManager;
import android.os.Build;
import android.os.VibrationEffect;
import android.os.Vibrator;
import android.provider.Settings;
import android.view.HapticFeedbackConstants;
import android.view.View;

/** Chỉ phát âm khi nhấn phím, không phát lặp khi giữ phím hoặc kéo con trỏ. */
final class KeyFeedback {
    private final SharedPreferences prefs;
    private final Vibrator vibrator;
    private final AudioManager audio;
    private final AudioAttributes touch = new AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build();

    KeyFeedback(Context context, SharedPreferences prefs) {
        this.prefs = prefs;
        Context app = context.getApplicationContext();
        vibrator = app.getSystemService(Vibrator.class);
        audio = app.getSystemService(AudioManager.class);
    }

    void tap(View view, String id) {
        vibrate(view);
        sound(id);
    }

    void sound(String id) {
        if (audio == null || !prefs.getBoolean(Cfg.K_SOUND, false)
                || audio.getRingerMode() != AudioManager.RINGER_MODE_NORMAL) return;
        int sound;
        switch (id) {
            case "SPACE": sound = AudioManager.FX_KEYPRESS_SPACEBAR; break;
            case "DEL": sound = AudioManager.FX_KEYPRESS_DELETE; break;
            case "ENTER": sound = AudioManager.FX_KEYPRESS_RETURN; break;
            default: sound = AudioManager.FX_KEYPRESS_STANDARD;
        }
        float volume = KeySettings.volume(prefs.getInt(Cfg.K_VOLUME, KeySettings.DEFAULT_VOLUME));
        if (volume > 0) audio.playSoundEffect(sound, volume);
    }

    @SuppressWarnings("deprecation")
    void vibrate(View view) {
        if (!prefs.getBoolean(Cfg.K_HAPTIC, true) || vibrator == null || !vibrator.hasVibrator()) return;
        if (Settings.System.getInt(view.getContext().getContentResolver(),
                Settings.System.HAPTIC_FEEDBACK_ENABLED, 1) == 0) return;
        int strength = prefs.getInt(Cfg.K_STRENGTH, KeySettings.DEFAULT_STRENGTH);
        if (strength <= 0) return;
        try {
            if (Build.VERSION.SDK_INT >= 26) {
                boolean adjustable = vibrator.hasAmplitudeControl();
                int amplitude = adjustable ? KeySettings.amplitude(strength) : VibrationEffect.DEFAULT_AMPLITUDE;
                vibrator.vibrate(VibrationEffect.createOneShot(
                        KeySettings.durationMs(strength, adjustable), amplitude), touch);
            } else {
                vibrator.vibrate(KeySettings.durationMs(strength, false), touch);
            }
        } catch (SecurityException ignored) {
            view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
        }
    }
}
