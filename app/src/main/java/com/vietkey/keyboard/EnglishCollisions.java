package com.vietkey.keyboard;

import android.content.res.AssetManager;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.util.HashSet;

/**
 * Các từ tiếng Anh mà bộ gõ Telex dễ đụng vào (lấy từ file assets/en_words.txt):
 *  - từ khi gõ Telex tình cờ ra một âm tiết tiếng Việt hợp lệ (is -> ì, as -> á, six -> sĩ, cos -> có...);
 *  - từ mà thuật toán tự sửa lỗi gõ sai có thể sửa nhầm (tries -> trí...).
 * Từ nằm trong danh sách này được coi là tiếng Anh thật: không tự sửa, và chỉ bị trả về phím gốc khi
 * đang gõ giữa câu tiếng Anh.
 */
final class EnglishCollisions {
    private EnglishCollisions() {}

    private static final HashSet<String> SET = new HashSet<>();

    /** Nạp danh sách từ assets. Lỗi đọc thì bỏ qua, bộ gõ vẫn chạy (chỉ kém thông minh hơn). */
    static void load(AssetManager assets) {
        if (!SET.isEmpty()) return;
        try {
            load(assets.open("en_words.txt"));
        } catch (IOException ignored) {
        }
    }

    /** Dùng cho kiểm thử và cho load(AssetManager). */
    static void load(InputStream in) throws IOException {
        BufferedReader r = new BufferedReader(new InputStreamReader(in, "UTF-8"));
        String line;
        while ((line = r.readLine()) != null) {
            line = line.trim();
            if (!line.isEmpty()) SET.add(line);
        }
        r.close();
    }

    static boolean contains(String rawLower) {
        return SET.contains(rawLower);
    }
}
