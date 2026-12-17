package com.vietkey.keyboard;

import android.content.Context;
import android.content.SharedPreferences;

import java.io.File;

/** Hằng số và cài đặt dùng chung giữa màn hình cài đặt và bàn phím. */
final class Cfg {
    private Cfg() {}

    static final String FILE = "vk";
    static final String K_ALPHA = "alpha";     // int 20..100: độ đậm phím (%)
    static final String K_DIM = "dim";         // int 0..80: độ tối ảnh nền (%)
    static final String K_HEIGHT = "height";   // int 36..70: chiều cao mỗi hàng phím (dp)
    static final String K_SPLIT = "split";     // boolean: tách đôi khi xoay ngang
    static final String K_GAP = "gap";         // int 10..50: độ rộng khoảng trống ở giữa (%)
    static final String K_MODERN = "modern";   // boolean: hoà/thuý (kiểu mới)
    static final String K_HAPTIC = "haptic";   // boolean: rung khi gõ
    static final String K_STRENGTH = "strength";
    static final String K_SOUND = "sound";
    static final String K_VOLUME = "volume";
    static final String K_OUTLINE = "outline";
    static final String K_URI_VI = "uri_vi";   // boolean: gõ tiếng Việt trong ô URL / thanh địa chỉ
    static final String K_RESTORE = "restore"; // boolean: tự nhận diện và khôi phục từ tiếng Anh
    static final String K_AUTOFIX = "autofix"; // boolean: tự sửa lỗi gõ sai (dandg -> đang)
    static final String K_VPASS = "vpass";     // boolean: gõ tiếng Việt trong ô mật khẩu hiện (ô đặt tên tệp hay dùng kiểu này)
    static final String K_COMPAT = "compat";   // boolean: gõ trực tiếp (xóa và chèn lại), mặc định bật
    static final String K_NUMROW = "numrow";   // boolean: hiện hàng số phía trên
    static final String K_PREVIEW = "preview"; // boolean: bong bóng phóng to phím khi gõ
    static final String K_IMG = "img"; // 0 nền trơn, -1..-4 ảnh mẫu, số dương là mốc lưu ảnh riêng
    static final String K_PHOTO_ALPHA = "photo_alpha";
    static final String K_GLOW = "glow";
    static final String K_SHOPEE_DEL = "shopee_del";
    static final int[] WALLS = {R.drawable.wall_mist, R.drawable.wall_peach,
            R.drawable.wall_aurora, R.drawable.wall_tea};
    static final String[] WALL_NAMES = {"Hạ Long", "Chiều hồng", "Cực quang", "Mùa lúa"};
    static final String K_VI = "vi";           // boolean: đang ở chế độ tiếng Việt

    static final String K_C_BG = "c_bg";
    static final String K_C_KEY = "c_key";
    static final String K_C_SPECIAL = "c_special";
    static final String K_C_TEXT = "c_text";

    /** Thứ tự: 0 nền, 1 phím thường, 2 phím chức năng, 3 chữ. */
    static final String[] COLOR_KEYS = {K_C_BG, K_C_KEY, K_C_SPECIAL, K_C_TEXT};
    static final String[] COLOR_LABELS = {"Màu nền", "Màu phím", "Màu phím chức năng", "Màu chữ"};
    /** Vị trí tương ứng trong mảng THEMES. */
    private static final int[] COLOR_THEME_IDX = {0, 1, 2, 4};

    static final String[] THEME_NAMES = {
            "Đêm biển", "Sương", "Đại dương", "Hoa đào", "Rừng", "Oải hương", "Mơ", "AMOLED", "Đỏ rượu"};

    /** nền, phím thường, phím chức năng, (không dùng), màu chữ */
    static final int[][] THEMES = {
            {0xFF10232C, 0xFF304957, 0xFF1C3541, 0, 0xFFFFFFFF},
            {0xFFE2EAEF, 0xFFFFFFFF, 0xFFC3D6DF, 0, 0xFF152938},
            {0xFF0B3D5C, 0xFF1F6F9F, 0xFF155578, 0, 0xFFFFFFFF},
            {0xFFFCE4EC, 0xFFFFFFFF, 0xFFF8BBD0, 0, 0xFF4A1A2C},
            {0xFF143D2B, 0xFF2E7D5B, 0xFF1F5C42, 0, 0xFFFFFFFF},
            {0xFF2A1B3D, 0xFF5B3F8C, 0xFF43306A, 0, 0xFFFFFFFF},
            {0xFFFFF3E0, 0xFFFFFFFF, 0xFFFFCC80, 0, 0xFF3E2723},
            {0xFF000000, 0xFF202020, 0xFF101010, 0, 0xFFFFFFFF},
            {0xFF3B0A14, 0xFF7A1F33, 0xFF5A1526, 0, 0xFFFFE9ED},
    };

    static int themeColor(int theme, int colorIdx) {
        return THEMES[theme][COLOR_THEME_IDX[colorIdx]];
    }

    static int color(SharedPreferences p, int colorIdx) {
        return p.getInt(COLOR_KEYS[colorIdx], themeColor(0, colorIdx));
    }

    /** Màu phím khi đang nhấn: sáng hơn nếu phím tối, tối hơn nếu phím sáng. */
    static int pressColor(int key) {
        int r = (key >> 16) & 0xFF, g = (key >> 8) & 0xFF, b = key & 0xFF;
        double lum = 0.299 * r + 0.587 * g + 0.114 * b;
        int target = lum < 128 ? 255 : 0;
        float t = lum < 128 ? 0.30f : 0.22f;
        r += (int) ((target - r) * t);
        g += (int) ((target - g) * t);
        b += (int) ((target - b) * t);
        return 0xFF000000 | (r << 16) | (g << 8) | b;
    }

    static SharedPreferences prefs(Context c) {
        SharedPreferences p = c.getSharedPreferences(FILE, Context.MODE_PRIVATE);
        if (!p.contains(K_IMG)) p.edit().putLong(K_IMG, p.getAll().isEmpty() ? -1L : 0L).apply();
        if (p.getLong(K_IMG, 0) > 0 && !p.contains(K_PHOTO_ALPHA)) {
            p.edit().putInt(K_PHOTO_ALPHA, p.getInt(K_ALPHA, 32)).apply();
        }
        return p;
    }

    static File bgFile(Context c) {
        return new File(c.getFilesDir(), "bg.jpg");
    }
}
