package com.vietkey.keyboard;

import android.view.inputmethod.InputConnection;

/** Chỉ thay đuôi từ có thay đổi. Tránh làm ô tìm kiếm rỗng khi gõ thêm một chữ. */
final class DirectEdit {
    private DirectEdit() {}

    static boolean replace(InputConnection ic, String previous, String next,
                           boolean useDeleteKey, Runnable backspace) {
        int same = 0;
        while (same < previous.length() && same < next.length()
                && previous.charAt(same) == next.charAt(same)) same++;
        int count = previous.length() - same;
        String suffix = next.substring(same);
        if (count == 0) return suffix.isEmpty() || ic.commitText(suffix, 1);

        ic.beginBatchEdit();
        try {
            if (useDeleteKey) {
                for (int i = 0; i < count; i++) backspace.run();
            } else if (!ic.deleteSurroundingText(count, 0)) {
                // Kết nối đã đóng. Không chèn thêm một bản sao của đuôi từ.
                return false;
            }
            return suffix.isEmpty() || ic.commitText(suffix, 1);
        } finally {
            ic.endBatchEdit();
        }
    }

    static boolean matches(InputConnection ic, String shown, boolean allowEmptyRead) {
        CharSequence selected = ic.getSelectedText(0);
        if (selected != null && selected.length() > 0) return false;
        CharSequence before = ic.getTextBeforeCursor(shown.length(), 0);
        // null là không cấp quyền đọc. Một số ô chỉ trả lại vài ký tự cuối.
        if (before == null) return true;
        if (before.length() == 0) return allowEmptyRead;
        return shown.endsWith(before.toString());
    }
}
