package com.vietkey.keyboard;

import java.util.ArrayDeque;
import java.util.LinkedHashSet;

/**
 * Quyết định một từ vừa gõ xong sẽ để lại thế nào: tiếng Việt, tiếng Anh, hay sửa lỗi gõ sai.
 *
 *  1. Gõ đôi để hủy dấu (iss -> is): giữ đúng kết quả đã hủy, không tính vào ngữ cảnh.
 *     Trừ khi phím gõ ra là một từ tiếng Anh thật (farther, pass, off): khi đó trả về đúng phím.
 *  2. Không phải âm tiết tiếng Việt:
 *       - thử sửa lỗi gõ sai (dandg -> đang) nếu từ không phải tiếng Anh thật;
 *       - không sửa được thì coi là tiếng Anh, trả về đúng phím đã gõ (console, play, farther...).
 *  3. Là âm tiết tiếng Việt nhưng cũng là từ tiếng Anh (six -> sĩ, cos -> có): giữ tiếng Việt,
 *     chỉ trả về tiếng Anh khi HAI từ liền trước đều chắc chắn là tiếng Anh ("for five six").
 *
 * Ngữ cảnh chỉ ghi nhận bằng chứng chắc chắn, và bị xóa khi người dùng xóa lùi hoặc dời con trỏ,
 * để một từ gõ nhầm rồi xóa đi không làm lệch các từ sau.
 */
final class LangContext {

    private final ArrayDeque<Boolean> history = new ArrayDeque<>(); // true = Việt, false = Anh

    void clear() {
        history.clear();
    }

    private void push(boolean vietnamese) {
        history.addLast(vietnamese);
        while (history.size() > 2) history.removeFirst();
    }

    /** Hai từ liền trước đều chắc chắn là tiếng Anh. */
    private boolean englishContext() {
        if (history.size() < 2) return false;
        for (Boolean b : history) if (b) return false;
        return true;
    }

    /** Các âm tiết tiếng Việt rất thông dụng: không bao giờ bị trả về tiếng Anh, dù ngữ cảnh đang là tiếng Anh. */
    private static final java.util.HashSet<String> COMMON_VN = new java.util.HashSet<>(java.util.Arrays.asList((
            "có là và của không được một những này cho các để với người trong khi đã thì cũng nhưng tôi bạn mình "
            + "rồi nhé nhỉ ạ ừ ơi ôi à ờ nhà đi đến ra vào lên xuống ở tại từ về sẽ đang vẫn còn lại nữa hơn rất quá "
            + "lắm nào gì sao đâu ai thế vậy nên mà nếu hay hoặc vì bởi do theo như cả mọi mỗi vài nhiều ít hết xong "
            + "làm biết nói thấy muốn cần phải thể việc công ty tiền giá mua bán gửi nhận xem đọc viết học chơi ăn "
            + "uống ngủ chạy đứng ngồi nhìn nghe hỏi trả lời tốt xấu đẹp dở lớn nhỏ nhanh chậm mới cũ sớm muộn ngày "
            + "tháng năm giờ phút hôm nay mai qua sáng trưa chiều tối đêm anh chị em ông bà cô chú bác con cháu ba "
            + "mẹ bố vợ chồng bé trẻ già bên trên dưới giữa sau trước ngoài cùng nhau đều chỉ chưa chẳng đừng hãy "
            + "xin cảm ơn vâng dạ ừm ờm thôi luôn ngay liền sắp vừa mới đủ thật đúng sai khó dễ vui buồn yêu thương "
            + "nhớ quên mở đóng bật tắt cài đặt tìm kiếm chọn gõ bấm nhấn sửa xóa thêm bớt lưu tải máy phím chữ số "
            + "má bả cá tá bá hả tả mả lá cà cạ gà mà hà sà").split(" ")));

    private static final java.util.HashSet<String> SHORT_EN = new java.util.HashSet<>(
            java.util.Arrays.asList("as", "is", "if", "of", "or", "us"));

    private static boolean strongVietnamese(String s) {
        String t = s.toLowerCase();
        if (COMMON_VN.contains(t)) return true;
        return t.contains("đ") || t.contains("ươ") || t.contains("uô")
                || t.contains("iê") || t.contains("yê");
    }

    /** Trả về văn bản cần để lại trong ô nhập cho từ đang soạn của bộ gõ. */
    String decide(TelexEngine e, boolean restoreEnabled, boolean autoFix) {
        String shown = e.text();
        String raw = e.raw();
        String lower = raw.toLowerCase();
        if (e.userUndid()) {
            // Từ ngắn thông dụng (as, is, if, of, or, us): gõ đôi phím dấu là cố ý ra từ này (ass -> as, off -> of)
            if (SHORT_EN.contains(shown.toLowerCase())) return shown;
            // Phím gõ ra là từ tiếng Anh thật (farther, pass, off): người dùng chỉ gõ bình thường -> trả về đúng phím.
            if (EnglishCollisions.contains(lower)) {
                push(false);
                return raw;
            }
            return shown;                                  // iss -> is: chủ động gõ đôi để hủy dấu, giữ kết quả đã hủy
        }
        boolean modified = !shown.equals(raw);
        boolean valid = e.looksVietnamese();

        if (!valid) {
            if (autoFix && !EnglishCollisions.contains(lower)) {
                String fixed = fix(raw, e.isModernTone());
                if (fixed != null) {
                    push(true);
                    return fixed;
                }
            }
            if (!restoreEnabled) return shown;
            push(false);                                   // console, play, farther...
            return raw;
        }
        if (!restoreEnabled) return shown;

        if (modified) {
            // Chỉ trả về tiếng Anh khi chắc chắn: từ có trong từ điển tiếng Anh và hai từ trước đều là tiếng Anh.
            if (!strongVietnamese(shown) && englishContext() && EnglishCollisions.contains(lower)) {
                push(false);
                return raw;
            }
            push(true);
            return shown;
        }
        return shown;                                      // ca, an, to...: dùng được cho cả hai, không tính
    }

    // ------------------------------------------------------------------ sửa lỗi gõ sai

    /**
     * Sửa lỗi gõ sai hay gặp bằng cách thử các phép sửa nhỏ rồi chọn kết quả hợp lệ:
     *  - phím d bị gõ nhầm chỗ (dandg, dangd -> ddang -> đang);
     *  - hai phím liền nhau bị đổi chỗ (trne -> tren, vieejt gõ thành vieejt...).
     * Ưu tiên kết quả có dấu; nếu có nhiều kết quả khác nhau cùng mức thì không sửa (tránh đoán bừa).
     * Trả về null nếu không có cách sửa chắc chắn.
     */
    static String fix(String raw, boolean modern) {
        int n = raw.length();
        if (n < 3 || n > 10) return null;                  // quá ngắn (ok, tv) hoặc quá dài thì không đoán

        LinkedHashSet<String> withMarks = new LinkedHashSet<>();
        LinkedHashSet<String> plain = new LinkedHashSet<>();

        // 1) phím d thừa ở sau, đáng lẽ gõ dd ở đầu từ
        if (Character.toLowerCase(raw.charAt(0)) == 'd') {
            for (int j = 2; j < n; j++) {
                if (Character.toLowerCase(raw.charAt(j)) != 'd') continue;
                String cand = raw.charAt(0) + "d" + raw.substring(1, j) + raw.substring(j + 1);
                consider(cand, modern, withMarks, plain);
            }
        }
        // 2) hai phím liền nhau bị đổi chỗ
        for (int i = 0; i + 1 < n; i++) {
            char a = raw.charAt(i), b = raw.charAt(i + 1);
            if (a == b) continue;
            String cand = raw.substring(0, i) + b + a + raw.substring(i + 2);
            consider(cand, modern, withMarks, plain);
        }

        if (withMarks.size() == 1) return withMarks.iterator().next();
        if (withMarks.size() > 1) return null;
        if (n >= 4 && plain.size() == 1) return plain.iterator().next();
        return null;
    }

    private static void consider(String cand, boolean modern,
                                 LinkedHashSet<String> withMarks, LinkedHashSet<String> plain) {
        TelexEngine t = new TelexEngine();
        t.setModernTone(modern);
        for (int i = 0; i < cand.length(); i++) t.type(cand.charAt(i));
        if (t.userUndid() || !t.looksVietnamese()) return;
        if (t.text().equals(cand)) plain.add(t.text());
        else withMarks.add(t.text());
    }
}
