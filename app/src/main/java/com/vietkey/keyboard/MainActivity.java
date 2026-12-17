package com.vietkey.keyboard;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ComponentName;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.res.ColorStateList;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.provider.Settings;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;

/** Ba trang cài đặt. Mọi lựa chọn được lưu ngay vào cấu hình chung với IME. */
public class MainActivity extends Activity {
    private static final int REQ_IMAGE = 101, FULL = -1, WRAP = -2;
    private static final int INK = 0xFF142F32, MUTED = 0xFF536D70, TEAL = 0xFF006D63,
            MINT = 0xFFD7F5E9, LINE = 0xFFDFEAE6, PAPER = Color.WHITE;
    private static final String[] PAGES = {"Giao diện", "Bố cục", "Bộ gõ"};
    private static final int[] ICONS = {R.drawable.ic_palette, R.drawable.ic_keyboard, R.drawable.ic_tune};

    private SharedPreferences prefs;
    private InputMethodManager imm;
    private LinearLayout content, navigation;
    private ScrollView scroll;
    private KeyboardPanel preview;
    private TextView status;
    private EditText test;
    private int tab;
    private boolean enabled, active;
    private final View[] tiles = new View[Cfg.WALLS.length];
    private final View[] themes = new View[Cfg.THEMES.length];
    private final View[] swatches = new View[Cfg.COLOR_KEYS.length];
    private LinearLayout photoOptions;
    private TextView solid, themeName, album;
    private final Runnable repaint = () -> preview.refresh();

    @Override protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        prefs = Cfg.prefs(this);
        imm = getSystemService(InputMethodManager.class);
        LinearLayout page = column();
        page.setFocusableInTouchMode(true);
        LinearLayout header = row();
        pad(header, 18, 10, 18, 10);
        ImageView mark = new ImageView(this);
        mark.setImageResource(R.drawable.ic_vietkey);
        header.addView(mark, lp(36,36));
        TextView brand = label("VietKey", 25, INK, true);
        pad(brand, 9, 0, 0, 0);
        header.addView(brand, fill());
        status = label("", 13, PAPER, true);
        status.setGravity(Gravity.CENTER);
        pad(status, 13, 0, 13, 0);
        status.setOnClickListener(v -> openSetup());
        header.addView(status, lp(WRAP, 44));
        page.addView(header);

        scroll = new ScrollView(this);
        scroll.setVerticalScrollBarEnabled(false);
        LinearLayout body = column();
        int inset = Math.max(dp(16), (getResources().getDisplayMetrics().widthPixels - dp(620)) / 2);
        body.setPadding(inset, dp(5), inset, dp(24));
        preview = new KeyboardPanel(this, prefs, true);
        preview.setBackground(shape(INK, 20, 0));
        preview.setClipToOutline(true);
        preview.setContentDescription("Xem trước bàn phím. Chạm để thử hiệu ứng.");
        body.addView(preview, lp(FULL, WRAP));
        test = new EditText(this);
        test.setHint("Thử gõ tiếng Việt…");
        test.setSingleLine(true);
        test.setInputType(InputType.TYPE_CLASS_TEXT);
        test.setImeOptions(EditorInfo.IME_ACTION_SEARCH);
        test.setTextColor(INK);
        test.setTextSize(15);
        test.setHintTextColor(MUTED);
        test.setBackground(shape(PAPER, 15, LINE));
        test.setCompoundDrawables(icon(R.drawable.ic_pen, TEAL, 19), null, null, null);
        test.setCompoundDrawablePadding(dp(10));
        pad(test, 15, 0, 15, 0);
        test.setOnEditorActionListener((v, action, event) -> {
            if (action != EditorInfo.IME_ACTION_SEARCH) return false;
            imm.hideSoftInputFromWindow(v.getWindowToken(), 0);
            v.clearFocus();
            return true;
        });
        body.addView(test, top(FULL, 50, 10));
        content = column();
        body.addView(content);
        scroll.addView(body);
        page.addView(scroll, new LinearLayout.LayoutParams(FULL, 0, 1));

        navigation = row();
        navigation.setBackgroundColor(PAPER);
        navigation.setElevation(dp(5));
        pad(navigation, 10, 7, 10, 7);
        page.addView(navigation);
        setContentView(page);
        switchPage(saved == null ? 0 : saved.getInt("page", 0));
        if (saved != null) {
            test.setText(saved.getString("test", ""));
            scroll.post(() -> scroll.scrollTo(0, saved.getInt("scroll")));
        }
    }

    @Override protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        out.putInt("page", tab);
        out.putInt("scroll", scroll.getScrollY());
        out.putString("test", test.getText().toString());
    }

    @Override protected void onResume() {
        super.onResume();
        refreshSetup();
    }

    @Override public void onWindowFocusChanged(boolean focus) {
        super.onWindowFocusChanged(focus);
        if (focus && status != null) refreshSetup();
    }

    private void refreshSetup() {
        ComponentName service = new ComponentName(this, KeyboardService.class);
        enabled = false;
        for (InputMethodInfo i : imm.getEnabledInputMethodList()) {
            if (service.equals(i.getComponent())) enabled = true;
        }
        String current = Settings.Secure.getString(getContentResolver(), Settings.Secure.DEFAULT_INPUT_METHOD);
        active = service.flattenToShortString().equals(current) || service.flattenToString().equals(current);
        status.setText(active ? "Đang dùng" : enabled ? "Chọn VietKey" : "Bật VietKey");
        status.setTextColor(active ? TEAL : PAPER);
        status.setBackground(button(active ? MINT : TEAL, 22));
        status.setCompoundDrawables(active ? icon(R.drawable.ic_check, TEAL, 17) : null, null,
                active ? null : icon(R.drawable.ic_next, PAPER, 14), null);
        status.setCompoundDrawablePadding(dp(5));
    }

    private void openSetup() {
        if (!enabled && !active) startActivity(new Intent(Settings.ACTION_INPUT_METHOD_SETTINGS));
        else imm.showInputMethodPicker();
    }

    private void switchPage(int page) {
        tab = page;
        test.clearFocus();
        if (test.isAttachedToWindow()) imm.hideSoftInputFromWindow(test.getWindowToken(), 0);
        navigation.removeAllViews();
        for (int i = 0; i < PAGES.length; i++) {
            final int idx = i;
            int tint = tab == i ? TEAL : MUTED;
            TextView t = label(PAGES[i], 13, tint, tab == i);
            t.setGravity(Gravity.CENTER);
            t.setCompoundDrawables(null, icon(ICONS[i], tint, 23), null, null);
            t.setCompoundDrawablePadding(dp(3));
            t.setBackground(button(tab == i ? MINT : PAPER, 18));
            pad(t, 0, 7, 0, 7);
            t.setSelected(tab == i);
            t.setOnClickListener(v -> switchPage(idx));
            navigation.addView(t, fill());
        }
        content.removeAllViews();
        preview.setVisibility(tab == 2 ? View.GONE : View.VISIBLE);
        if (tab == 0) appearance();
        else if (tab == 1) {
            preview.refresh();
            layoutSettings();
        }
        else typingSettings();
        scroll.scrollTo(0, 0);
    }

    private void appearance() {
        LinearLayout title = heading("Ảnh nền");
        album = action("Ảnh của tôi", R.drawable.ic_photo);
        album.setOnClickListener(v -> choosePhoto());
        title.addView(album, lp(WRAP, 44));

        LinearLayout gallery = carousel();
        BitmapFactory.Options opts = new BitmapFactory.Options();
        opts.inSampleSize = 4;
        for (int i = 0; i < tiles.length; i++) {
            int idx = i;
            FrameLayout tile = new FrameLayout(this);
            pad(tile, 4, 4, 4, 4);
            FrameLayout picture = new FrameLayout(this);
            picture.setBackground(shape(INK, 13, 0));
            picture.setClipToOutline(true);
            ImageView img = new ImageView(this);
            img.setScaleType(ImageView.ScaleType.CENTER_CROP);
            img.setImageBitmap(BitmapFactory.decodeResource(getResources(), Cfg.WALLS[i], opts));
            picture.addView(img, new FrameLayout.LayoutParams(FULL, FULL));
            TextView name = label(Cfg.WALL_NAMES[i], 13, PAPER, true);
            name.setBackground(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                    new int[]{0, 0xD2102026}));
            name.setGravity(Gravity.BOTTOM);
            pad(name, 10, 15, 4, 8);
            picture.addView(name, new FrameLayout.LayoutParams(FULL, WRAP, Gravity.BOTTOM));
            tile.addView(picture);
            ImageView check = new ImageView(this);
            check.setImageDrawable(icon(R.drawable.ic_check, TEAL, 16));
            check.setBackground(shape(PAPER, 14, 0));
            pad(check, 3, 3, 3, 3);
            FrameLayout.LayoutParams mark = new FrameLayout.LayoutParams(dp(22), dp(22), Gravity.END | Gravity.TOP);
            mark.setMargins(0, dp(7), dp(7), 0);
            tile.addView(check, mark);
            tiles[i] = tile;
            tile.setTag(check);
            tile.setOnClickListener(v -> setPhoto(-1L - idx));
            LinearLayout.LayoutParams params = lp(121, 99);
            params.rightMargin = dp(6);
            gallery.addView(tile, params);
        }
        solid = action("Dùng nền trơn", 0);
        solid.setOnClickListener(v -> setPhoto(0));
        content.addView(solid, top(FULL, 44, 6));

        LinearLayout colors = heading("Bảng màu");
        themeName = label("", 14, TEAL, true);
        colors.addView(themeName);
        LinearLayout palette = carousel();
        for (int i = 0; i < themes.length; i++) {
            int idx = i;
            FrameLayout outer = new FrameLayout(this);
            pad(outer, 4, 4, 4, 4);
            TextView sample = label("Aa", 16, Cfg.themeColor(i, 3), true);
            sample.setGravity(Gravity.CENTER);
            GradientDrawable split = new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                    new int[]{Cfg.themeColor(i, 1), Cfg.themeColor(i, 1), Cfg.themeColor(i, 2)});
            split.setShape(GradientDrawable.OVAL);
            split.setStroke(dp(2), Cfg.themeColor(i, 0));
            sample.setBackground(split);
            outer.addView(sample);
            outer.setContentDescription(Cfg.THEME_NAMES[i]);
            outer.setOnClickListener(v -> applyPreset(idx));
            themes[i] = outer;
            LinearLayout.LayoutParams params = lp(52,52);
            params.rightMargin = dp(6);
            palette.addView(outer, params);
        }
        heading("Phím & hiệu ứng");
        LinearLayout effects = card();
        toggle(effects, "Trong suốt", "Chỉ giữ viền, chữ và biểu tượng trên mọi phím.", Cfg.K_OUTLINE, false);
        photoOptions = column();
        effects.addView(photoOptions);
        LinearLayout customTitle = heading("Tùy chỉnh màu");
        TextView reset = action("Đặt lại", 0);
        reset.setOnClickListener(v -> applyPreset(0));
        customTitle.addView(reset, lp(WRAP,44));
        LinearLayout custom = card();
        for (int i = 0; i < swatches.length; i++) {
            int idx = i;
            LinearLayout line = row();
            line.addView(label(Cfg.COLOR_LABELS[i], 15, INK, false), fill());
            View swatch = new View(this);
            swatches[i] = swatch;
            line.addView(swatch, lp(54, 30));
            line.setBackground(button(PAPER, 12));
            line.setOnClickListener(v -> pickColor(Cfg.COLOR_LABELS[idx], Cfg.color(prefs, idx), color -> {
                prefs.edit().putInt(Cfg.COLOR_KEYS[idx], color).apply();
                refreshColors();
            }));
            custom.addView(line, lp(FULL, 50));
        }
        refreshPhoto();
        refreshColors();
    }

    private void setPhoto(long id) {
        prefs.edit().putLong(Cfg.K_IMG, id).apply();
        refreshPhoto();
        preview.refresh();
    }

    private void refreshPhoto() {
        long current = prefs.getLong(Cfg.K_IMG, 0);
        for (int i = 0; i < tiles.length; i++) {
            boolean on = current == -1L - i;
            View tile = tiles[i];
            tile.setSelected(on);
            tile.setBackground(shape(0, 17, on ? TEAL : 0));
            ((View) tile.getTag()).setVisibility(on ? View.VISIBLE : View.GONE);
        }
        album.setText(current > 0 ? "Đổi ảnh riêng" : "Ảnh của tôi");
        solid.setText(current == 0 ? "Đang dùng nền trơn" : "Dùng nền trơn");
        solid.setCompoundDrawables(current == 0 ? icon(R.drawable.ic_check, TEAL, 18) : null, null, null, null);
        solid.setBackground(button(current == 0 ? MINT : PAPER, 14));
        photoOptions.removeAllViews();
        boolean outline = prefs.getBoolean(Cfg.K_OUTLINE, false);
        for (int i = 1; i <= 2; i++) {
            ((View) swatches[i].getParent()).setVisibility(outline ? View.GONE : View.VISIBLE);
        }
        if (current != 0) {
            toggle(photoOptions, "Nháy sáng khi chạm", "Chỉ làm sáng phím vừa nhấn.", Cfg.K_GLOW, true);
            slider(photoOptions, "Độ phủ trên ảnh", Cfg.K_DIM, 0, 80, 25, "%");
        }
        if (!outline) {
            boolean photo = current != 0;
            slider(photoOptions, "Độ đậm của phím", photo ? Cfg.K_PHOTO_ALPHA : Cfg.K_ALPHA,
                    20, 100, photo ? 32 : 90, "%");
        }
        if (Cfg.bgFile(this).isFile()) {
            if (current <= 0) {
                TextView reuse = action("Dùng lại ảnh riêng", R.drawable.ic_photo);
                reuse.setOnClickListener(v -> setPhoto(System.currentTimeMillis()));
                photoOptions.addView(reuse, lp(FULL, 48));
            }
            TextView remove = action("Xóa ảnh riêng đã lưu", 0);
            remove.setOnClickListener(v -> {
                if (!Cfg.bgFile(this).delete()) { toast("Chưa xóa được ảnh"); return; }
                setPhoto(current > 0 ? 0 : current);
            });
            photoOptions.addView(remove, lp(FULL, 48));
        }
    }

    private void applyPreset(int idx) {
        SharedPreferences.Editor edit = prefs.edit();
        for (int i = 0; i < 4; i++) edit.putInt(Cfg.COLOR_KEYS[i], Cfg.themeColor(idx, i));
        edit.apply();
        refreshColors();
    }

    private void refreshColors() {
        themeName.setText("Tùy chỉnh");
        for (int i = 0; i < themes.length; i++) {
            boolean on = true;
            for (int c = 0; c < 4; c++) on &= Cfg.color(prefs, c) == Cfg.themeColor(i, c);
            themes[i].setSelected(on);
            themes[i].setBackground(shape(0, 28, on ? TEAL : 0));
            if (on) themeName.setText(Cfg.THEME_NAMES[i]);
        }
        for (int i = 0; i < 4; i++) swatches[i].setBackground(shape(Cfg.color(prefs, i), 10, LINE));
        preview.refresh();
    }

    private void layoutSettings() {
        feedbackSettings();
        heading("Kích thước phím");
        LinearLayout size = card();
        toggle(size, "Hàng số", "Hiện dãy 1–0 phía trên hàng chữ", Cfg.K_NUMROW, true);
        slider(size, "Chiều cao mỗi hàng", Cfg.K_HEIGHT, 36, 70, 50, " dp");
        heading("Khi xoay ngang");
        LinearLayout landscape = card();
        toggle(landscape, "Tách đôi bàn phím", "Đưa phím về gần hai ngón cái", Cfg.K_SPLIT, true);
        slider(landscape, "Khoảng trống ở giữa", Cfg.K_GAP, 10, 50, 25, "%");
    }

    private void feedbackSettings() {
        heading("Phản hồi khi gõ");
        LinearLayout touch = card();
        LinearLayout strength = column();
        toggle(touch, "Rung khi nhấn", "Chạm phím mẫu để thử độ rung.", Cfg.K_HAPTIC, true, strength);
        slider(strength, "Độ rung", Cfg.K_STRENGTH, 1, 100, KeySettings.DEFAULT_STRENGTH, "%");
        touch.addView(strength);
        LinearLayout volume = column();
        toggle(touch, "Âm thanh phím", "Tự tắt khi điện thoại ở chế độ rung hoặc im lặng.",
                Cfg.K_SOUND, false, volume);
        slider(volume, "Âm lượng", Cfg.K_VOLUME, 1, 100, KeySettings.DEFAULT_VOLUME, "%");
        touch.addView(volume);
        toggle(touch, "Phóng to chữ", "Hiện chữ vừa chạm phía trên phím", Cfg.K_PREVIEW, true);
    }

    private void typingSettings() {
        heading("Tiếng Việt · Telex");
        LinearLayout viet = card();
        toggle(viet, "Đặt dấu kiểu mới", "Bật để gõ hoà, thuý. Tắt để gõ hòa, thúy.", Cfg.K_MODERN, false);
        toggle(viet, "Khôi phục từ tiếng Anh", "Nhận diện từ khi nhấn phím cách", Cfg.K_RESTORE, true);
        toggle(viet, "Sửa lỗi gõ sai", "Ví dụ, dandg thành đang", Cfg.K_AUTOFIX, true);
        heading("Ô nhập & tìm kiếm");
        LinearLayout compat = card();
        toggle(compat, "Gõ trực tiếp", "Luôn bật trong ô tìm kiếm và Shopee", Cfg.K_COMPAT, true);
        toggle(compat, "Phím xóa trong Shopee", "Bật nếu Shopee vẫn lặp chữ hoặc mất dấu khi tìm kiếm.",
                Cfg.K_SHOPEE_DEL, false);
        toggle(compat, "Thanh địa chỉ", "Gõ tiếng Việt trong ô nhập đường dẫn", Cfg.K_URI_VI, true);
        toggle(compat, "Ô mật khẩu hiện", "Một số ứng dụng dùng kiểu này để đặt tên tệp.", Cfg.K_VPASS, true);
        heading("Mẹo gõ nhanh");
        LinearLayout help = card();
        TextView t = label("Gõ tieengs Vieetj để viết “tiếng Việt”. Chạm VI hoặc EN để đổi ngôn ngữ.\n\n"
                + "Giữ một chữ rồi trượt để chọn chữ hoa hoặc ký hiệu. Giữ phím cách rồi vuốt để di chuyển con trỏ.",
                15, INK, false);
        t.setLineSpacing(dp(3), 1);
        pad(t, 0, 10, 0, 10);
        help.addView(t);
        TextView setup = action("Quản lý bàn phím", R.drawable.ic_keyboard);
        setup.setOnClickListener(v -> startActivity(new Intent(Settings.ACTION_INPUT_METHOD_SETTINGS)));
        content.addView(setup, top(FULL, 48, 18));
    }

    private void toggle(LinearLayout parent, String name, String detail, String key, boolean def) {
        toggle(parent, name, detail, key, def, null);
    }

    private void toggle(LinearLayout parent, String name, String detail, String key, boolean def, View controls) {
        LinearLayout line = row();
        pad(line, 0, 11, 0, 11);
        LinearLayout info = column();
        pad(info, 0, 0, 10, 0);
        info.addView(label(name, 16, INK, true));
        info.addView(label(detail, 13, MUTED, false), top(FULL, WRAP, 2));
        line.addView(info, fill());
        Switch sw = new Switch(this);
        sw.setChecked(prefs.getBoolean(key, def));
        sw.setContentDescription(name);
        if (controls != null) controls.setVisibility(sw.isChecked() ? View.VISIBLE : View.GONE);
        sw.setOnCheckedChangeListener((v, checked) -> {
            prefs.edit().putBoolean(key, checked).apply();
            if (controls != null) {
                controls.setVisibility(checked ? View.VISIBLE : View.GONE);
                if (checked && key.equals(Cfg.K_HAPTIC)) preview.feedback.vibrate(v);
                if (checked && key.equals(Cfg.K_SOUND)) preview.feedback.sound("a");
                return;
            }
            if (key.equals(Cfg.K_OUTLINE)) refreshPhoto();
            if (tab != 2) preview.refresh();
        });
        line.addView(sw);
        line.setOnClickListener(v -> sw.toggle());
        parent.addView(line);
    }

    private void slider(LinearLayout parent, String name, String key, int min, int max, int def, String unit) {
        boolean vibration = key.equals(Cfg.K_STRENGTH);
        boolean sound = key.equals(Cfg.K_VOLUME);
        int cur = prefs.getInt(key, def);
        LinearLayout title = row();
        title.addView(label(name, 15, INK, true), fill());
        TextView amount = label(cur + unit, 14, TEAL, true);
        title.addView(amount);
        parent.addView(title, top(FULL, WRAP, 10));
        SeekBar bar = new SeekBar(this);
        bar.setMax(max - min);
        bar.setProgress(cur - min);
        bar.setContentDescription(name);
        bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar sb, int p, boolean user) {
                if (!user) return;
                prefs.edit().putInt(key, p + min).apply();
                amount.setText((p + min) + unit);
                if (sound || vibration) return;
                preview.removeCallbacks(repaint);
                preview.postDelayed(repaint, 60);
            }
            @Override public void onStartTrackingTouch(SeekBar sb) {}
            @Override public void onStopTrackingTouch(SeekBar sb) {
                if (vibration) preview.feedback.vibrate(sb);
                else if (sound) preview.feedback.sound("a");
                else {
                    preview.removeCallbacks(repaint);
                    preview.refresh();
                }
            }
        });
        parent.addView(bar, lp(FULL, 44));
    }

    private void choosePhoto() {
        Intent pick = new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
                .setType("image/*");
        startActivityForResult(pick, REQ_IMAGE);
    }

    @Override protected void onActivityResult(int req, int result, Intent data) {
        super.onActivityResult(req, result, data);
        if (req != REQ_IMAGE || result != RESULT_OK || data == null || data.getData() == null) return;
        Uri uri = data.getData();
        File temp = new File(getFilesDir(), "bg.tmp");
        try {
            BitmapFactory.Options opt = new BitmapFactory.Options();
            opt.inJustDecodeBounds = true;
            try (InputStream in = getContentResolver().openInputStream(uri)) {
                BitmapFactory.decodeStream(in, null, opt);
            }
            opt.inJustDecodeBounds = false;
            opt.inSampleSize = 1;
            while (Math.max(opt.outWidth, opt.outHeight) / opt.inSampleSize > 1800) opt.inSampleSize *= 2;
            try (InputStream in = getContentResolver().openInputStream(uri);
                 FileOutputStream out = new FileOutputStream(temp)) {
                Bitmap image = BitmapFactory.decodeStream(in, null, opt);
                if (image == null || !image.compress(Bitmap.CompressFormat.JPEG, 92, out))
                    throw new java.io.IOException("image");
            }
            if (!temp.renameTo(Cfg.bgFile(this))) throw new java.io.IOException("file");
            setPhoto(System.currentTimeMillis());
        } catch (Exception e) {
            temp.delete();
            toast("Không đọc được ảnh này");
        }
    }

    private interface ColorCallback {
        void onColor(int color);
    }

    /** Bảng màu: lưới màu có sẵn kèm 3 thanh trượt Đỏ / Xanh lá / Xanh dương để tinh chỉnh. */
    private void pickColor(String title, int initial, final ColorCallback cb) {
        final int[] cur = {initial | 0xFF000000};

        LinearLayout lay = new LinearLayout(this);
        lay.setOrientation(LinearLayout.VERTICAL);
        lay.setPadding(dp(16), dp(8), dp(16), dp(8));

        final View pv = new View(this);
        pv.setBackgroundColor(cur[0]);
        lay.addView(pv, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(44)));

        final SeekBar[] bars = new SeekBar[3];
        final SeekBar.OnSeekBarChangeListener listener = new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar s, int p, boolean user) {
                cur[0] = Color.rgb(bars[0].getProgress(), bars[1].getProgress(), bars[2].getProgress());
                pv.setBackgroundColor(cur[0]);
            }
            @Override public void onStartTrackingTouch(SeekBar s) {}
            @Override public void onStopTrackingTouch(SeekBar s) {}
        };

        // Lưới màu: hàng đầu là các mức xám, các hàng sau là 12 sắc độ ở các mức đậm nhạt khác nhau.
        final int cols = 12;
        float[][] sv = {{1f, 1f}, {0.55f, 1f}, {1f, 0.7f}, {0.7f, 0.45f}, {0.4f, 0.25f}};
        LinearLayout grid = new LinearLayout(this);
        grid.setOrientation(LinearLayout.VERTICAL);
        grid.setPadding(0, dp(10), 0, dp(6));
        for (int r = 0; r < sv.length + 1; r++) {
            LinearLayout line = new LinearLayout(this);
            line.setOrientation(LinearLayout.HORIZONTAL);
            for (int c = 0; c < cols; c++) {
                final int color;
                if (r == 0) {
                    int v = c * 255 / (cols - 1);
                    color = Color.rgb(v, v, v);
                } else {
                    color = Color.HSVToColor(new float[]{c * 30f, sv[r - 1][0], sv[r - 1][1]});
                }
                View cell = new View(this);
                cell.setBackgroundColor(color);
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, dp(28), 1f);
                lp.setMargins(dp(1), dp(1), dp(1), dp(1));
                line.addView(cell, lp);
                cell.setOnClickListener(new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        bars[0].setProgress(Color.red(color));
                        bars[1].setProgress(Color.green(color));
                        bars[2].setProgress(Color.blue(color));
                    }
                });
            }
            grid.addView(line);
        }
        lay.addView(grid);

        String[] names = {"Đỏ", "Xanh lá", "Xanh dương"};
        int[] init = {Color.red(cur[0]), Color.green(cur[0]), Color.blue(cur[0])};
        for (int i = 0; i < 3; i++) {
            TextView t = new TextView(this);
            t.setText(names[i]);
            lay.addView(t);
            SeekBar sb = new SeekBar(this);
            sb.setMax(255);
            sb.setProgress(init[i]);
            bars[i] = sb;
            lay.addView(sb);
        }
        for (SeekBar sb : bars) sb.setOnSeekBarChangeListener(listener);

        ScrollView scroll = new ScrollView(this);
        scroll.addView(lay);
        new AlertDialog.Builder(this)
                .setTitle(title)
                .setView(scroll)
                .setPositiveButton("Chọn", new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int w) { cb.onColor(cur[0]); }
                })
                .setNegativeButton("Hủy", null)
                .show();
    }

    private LinearLayout column() {
        LinearLayout group = new LinearLayout(this);
        group.setOrientation(LinearLayout.VERTICAL);
        return group;
    }

    private LinearLayout row() {
        LinearLayout group = new LinearLayout(this);
        group.setGravity(Gravity.CENTER_VERTICAL);
        return group;
    }

    private LinearLayout heading(String title) {
        LinearLayout line = row();
        line.setMinimumHeight(dp(44));
        line.addView(label(title, 19, INK, true), fill());
        content.addView(line, top(FULL, WRAP, 12));
        return line;
    }

    private LinearLayout card() {
        LinearLayout box = column();
        pad(box, 16, 5, 16, 5);
        box.setBackground(shape(PAPER, 18, LINE));
        content.addView(box);
        return box;
    }

    private LinearLayout carousel() {
        HorizontalScrollView scroller = new HorizontalScrollView(this);
        scroller.setHorizontalScrollBarEnabled(false);
        LinearLayout strip = row();
        scroller.addView(strip);
        content.addView(scroller, top(FULL, WRAP, 4));
        return strip;
    }

    private TextView label(String title, int size, int color, boolean medium) {
        TextView v = new TextView(this);
        v.setText(title);
        v.setTextSize(size);
        v.setTextColor(color);
        if (medium) v.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        return v;
    }

    private TextView action(String title, int res) {
        TextView v = label(title, 14, TEAL, true);
        v.setGravity(Gravity.CENTER);
        pad(v, 10, 0, 10, 0);
        v.setBackground(button(0, 12));
        if (res != 0) {
            v.setCompoundDrawables(icon(res, TEAL, 18), null, null, null);
            v.setCompoundDrawablePadding(dp(6));
        }
        return v;
    }

    private Drawable icon(int id, int color, int size) {
        Drawable d = getDrawable(id).mutate();
        d.setTint(color);
        d.setBounds(0, 0, dp(size), dp(size));
        return d;
    }

    private GradientDrawable shape(int color, int radius, int border) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(dp(radius));
        if (border != 0) g.setStroke(dp(border == TEAL ? 2 : 1), border);
        return g;
    }

    private Drawable button(int color, int radius) {
        return new RippleDrawable(ColorStateList.valueOf(0x28009680), shape(color, radius, 0),
                shape(PAPER, radius, 0));
    }

    private void pad(View v, int l, int t, int r, int b) {
        v.setPadding(dp(l), dp(t), dp(r), dp(b));
    }

    private LinearLayout.LayoutParams fill() {
        return new LinearLayout.LayoutParams(0, WRAP, 1);
    }

    private LinearLayout.LayoutParams lp(int w, int h) {
        return new LinearLayout.LayoutParams(w > 0 ? dp(w) : w, h > 0 ? dp(h) : h);
    }

    private LinearLayout.LayoutParams top(int w, int h, int margin) {
        LinearLayout.LayoutParams p = lp(w, h);
        p.topMargin = dp(margin);
        return p;
    }

    private void toast(String s) {
        Toast.makeText(this, s, Toast.LENGTH_SHORT).show();
    }

    private int dp(float v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }
}
