package com.vietkey.keyboard;

/** Màu phím và mức phản hồi dùng chung cho bản xem trước và bàn phím thật. */
final class KeySettings {
    private KeySettings() {}

    static final int DEFAULT_STRENGTH = 35;
    static final int DEFAULT_VOLUME = 30;
    static final int FLASH_MS = 125;

    static int alpha(int color, int percent) {
        int bounded = Math.max(0, Math.min(100, percent));
        return (color & 0xFFFFFF) | ((255 * bounded / 100) << 24);
    }

    static int fill(int base, boolean outline, boolean action, boolean function, int opacity) {
        if (outline) return 0;
        return alpha(base, action ? 96 : function ? opacity + 14 : opacity);
    }

    static int stroke(int foreground, boolean outline, boolean photo, int opacity) {
        if (outline) return alpha(foreground, 54);
        return photo || opacity < 70 ? alpha(foreground, 28) : 0;
    }

    static int flashFill(int foreground, boolean outline, boolean effect) {
        return outline || !effect ? 0 : alpha(foreground, 12);
    }

    private static float level(int value) {
        return Math.max(0, Math.min(value, 100)) / 100f;
    }

    static int durationMs(int strength, boolean amplitudeControl) {
        return 5 + Math.round(level(strength) * (amplitudeControl ? 15 : 27));
    }

    static int amplitude(int strength) {
        return 35 + Math.round(level(strength) * 220);
    }

    static float volume(int volume) {
        return level(volume);
    }
}
