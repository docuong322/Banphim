package com.vietkey.keyboard;

import android.text.InputType;
import android.view.inputmethod.EditorInfo;

/** Xác định cách gửi chữ riêng cho mỗi ô. Không thay đổi lựa chọn VI/EN. */
final class EditorPolicy {
    final boolean telex, direct, limited, numeric, search, shopee;

    EditorPolicy(String pkg, int type, int options, boolean directPref, boolean uriVi, boolean visibleVi) {
        int cls = type & InputType.TYPE_MASK_CLASS;
        int variation = type & InputType.TYPE_MASK_VARIATION;
        limited = type == InputType.TYPE_NULL;
        numeric = cls == InputType.TYPE_CLASS_NUMBER || cls == InputType.TYPE_CLASS_PHONE
                || cls == InputType.TYPE_CLASS_DATETIME;
        shopee = "com.shopee.vn".equals(pkg);
        search = (options & EditorInfo.IME_MASK_ACTION) == EditorInfo.IME_ACTION_SEARCH;
        direct = directPref || shopee || search || limited;

        // Một số ô tìm kiếm khai báo kiểu email/URL để thay đổi bố cục bàn phím.
        // Không áp dụng ngoại lệ tìm kiếm cho mật khẩu hay trường nhập số.
        boolean password = variation == InputType.TYPE_TEXT_VARIATION_PASSWORD
                || variation == InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD;
        boolean email = variation == InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS
                || variation == InputType.TYPE_TEXT_VARIATION_WEB_EMAIL_ADDRESS;
        telex = !numeric && !password && (!limited || shopee || search)
                && (!email || search)
                && (variation != InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD || visibleVi)
                && (variation != InputType.TYPE_TEXT_VARIATION_URI || uriVi || search);
    }
}
