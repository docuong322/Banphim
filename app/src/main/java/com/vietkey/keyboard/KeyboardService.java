package com.vietkey.keyboard;

import android.content.SharedPreferences;
import android.content.res.Configuration;
import android.graphics.drawable.GradientDrawable;
import android.inputmethodservice.InputMethodService;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.text.InputType;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputConnection;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.HashMap;

import static com.vietkey.keyboard.KeyLayout.*;

/**
 * Bàn phím tiếng Việt (Telex).
 *
 *  - "uow" / "uwow" luôn ra "ươ" (đủ cả hai dấu móc): xử lý trong TelexEngine.
 *  - Không tự chuyển sang EN: chế độ VI/EN chỉ đổi khi bấm phím VI/EN và được nhớ lại.
 *  - Từ tiếng Anh gõ giữa câu tự khôi phục khi nhấn cách (xem LangContext).
 *  - Gõ trực tiếp (xóa và chèn lại) để chạy được ở mọi ô nhập, kể cả ô tìm kiếm và trình duyệt.
 *  - Quay lại sửa từ cũ: dựng lại từ trước con trỏ rồi gõ tiếp vẫn ghép được dấu.
 *  - Hàng số, bong bóng phóng to phím, giữ phím để chọn chữ hoa hoặc số/ký tự, vuốt phím cách để di chuyển con trỏ.
 */
public class KeyboardService extends InputMethodService {

    /** Giữ phím chữ thì ngoài chữ hoa còn có số hoặc ký tự này (t: T, 5   a: A, @). */
    private static final HashMap<String, String> ALT = new HashMap<>();

    static {
        String top = "qwertyuiop", digits = "1234567890";
        for (int i = 0; i < top.length(); i++) ALT.put(String.valueOf(top.charAt(i)), String.valueOf(digits.charAt(i)));
        String r2 = "asdfghjkl", s2 = "@#$%&-+()";
        for (int i = 0; i < r2.length(); i++) ALT.put(String.valueOf(r2.charAt(i)), String.valueOf(s2.charAt(i)));
        String r3 = "zxcvbnm", s3 = "*\"':;!?";
        for (int i = 0; i < r3.length(); i++) ALT.put(String.valueOf(r3.charAt(i)), String.valueOf(s3.charAt(i)));
    }

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final TelexEngine engine = new TelexEngine();
    private final LangContext lang = new LangContext();
    private final ArrayList<TextView> letterViews = new ArrayList<>();

    private SharedPreferences prefs;
    private FrameLayout root;
    private LinearLayout keysBox;
    private ImageView shiftView;

    private KeyboardPanel panel;         // vùng bàn phím (nền + phím), nằm dưới dải trống dành cho bong bóng
    private boolean previewShown;      // bong bóng phóng to phím đang nhấn (vẽ ngay trong view bàn phím)
    private TextView previewTv;
    private View previewOwner;
    private View altPopup;       // bảng chọn khi giữ phím
    private TextView[] altViews = new TextView[0];
    private int altSel = 0;
    private int altLeft = 0;
    private int altItemW = 0;
    private String[] altOpts = new String[0];

    private boolean viMode = true;
    private EditorPolicy editor;
    private String fieldPackage;
    private int fieldId;
    private boolean useDeleteKey;
    private String displayed = "";
    private boolean symbols = false;
    private int shift = 0;              // 0 tắt, 1 một lần, 2 khóa
    private long lastShiftTap = 0;
    private long lastEdit = 0;
    private String builtSig = "";

    private int cKey, cPress, cText;
    private int rowHeightDp;
    private boolean splitNow;
    private float gapWeight;

    // ------------------------------------------------------------------ vòng đời

    @Override
    public void onCreate() {
        super.onCreate();
        prefs = Cfg.prefs(this);
        viMode = prefs.getBoolean(Cfg.K_VI, true);
        EnglishCollisions.load(getAssets());
    }

    @Override
    public void onDestroy() {
        handler.removeCallbacksAndMessages(null);
        hidePreview(null);
        hideAlt();
        super.onDestroy();
    }

    @Override
    public View onCreateInputView() {
        loadStyle();
        root = new FrameLayout(this);
        previewTv = null;
        altPopup = null;
        previewShown = false;
        // Dải trong suốt phía trên bàn phím để vẽ bong bóng phóng to phím (không bị cắt ở hàng trên cùng)
        panel = new KeyboardPanel(this, prefs, false);
        FrameLayout.LayoutParams plp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        plp.topMargin = stripH();
        root.addView(panel, plp);

        keysBox = new LinearLayout(this);
        keysBox.setOrientation(LinearLayout.VERTICAL);
        keysBox.setPadding(dp(0.5f), dp(1), dp(0.5f), dp(5));
        panel.addView(keysBox, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        buildKeys();
        builtSig = signature();
        return root;
    }

    @Override
    public void onStartInputView(EditorInfo info, boolean restarting) {
        super.onStartInputView(info, restarting);
        hidePreview(null);
        hideAlt();
        EditorPolicy next = new EditorPolicy(info.packageName, info.inputType, info.imeOptions,
                prefs.getBoolean(Cfg.K_COMPAT, true), prefs.getBoolean(Cfg.K_URI_VI, true),
                prefs.getBoolean(Cfg.K_VPASS, true));
        viMode = prefs.getBoolean(Cfg.K_VI, true);
        // Khi ứng dụng cập nhật gợi ý, Android có thể khởi động lại cùng ô giữa từ.
        boolean resume = restarting && editor != null && editor.direct && editor.telex
                && next.direct && next.telex && viMode && fieldId == info.fieldId
                && info.packageName != null && info.packageName.equals(fieldPackage)
                && info.initialSelStart == info.initialSelEnd && info.initialSelStart != 0;
        editor = next;
        fieldPackage = info.packageName;
        fieldId = info.fieldId;
        useDeleteKey = editor.limited || (editor.shopee && prefs.getBoolean(Cfg.K_SHOPEE_DEL, false));
        if (!resume || !compositionIntact(getCurrentInputConnection())) resetWord(null);
        engine.setModernTone(prefs.getBoolean(Cfg.K_MODERN, false));
        symbols = editor.numeric;

        shift = 0;
        if (!signature().equals(builtSig)) {
            setInputView(onCreateInputView());
        } else {
            buildKeys();
        }
        autoCaps();
    }

    @Override
    public void onFinishInput() {
        super.onFinishInput();
        resetWord(null);
        editor = null;
    }

    @Override
    public void onFinishInputView(boolean finishingInput) {
        handler.removeCallbacksAndMessages(null);
        hidePreview(null);
        hideAlt();
        finishComposing(); // đóng bàn phím giữa chừng: chốt từ đang gõ
        super.onFinishInputView(finishingInput);
    }

    @Override
    public void onConfigurationChanged(Configuration newConfig) {
        super.onConfigurationChanged(newConfig);
        hidePreview(null);
        hideAlt();
        setInputView(onCreateInputView());
    }

    private int stripH() {
        return dp(76);
    }

    /** Dải trong suốt phía trên không nhận chạm và không đẩy ứng dụng lên: chỉ để vẽ bong bóng. */
    @Override
    public void onComputeInsets(InputMethodService.Insets outInsets) {
        super.onComputeInsets(outInsets);
        if (panel != null) {
            int top = stripH();
            outInsets.contentTopInsets = top;
            outInsets.visibleTopInsets = top;
            outInsets.touchableInsets = InputMethodService.Insets.TOUCHABLE_INSETS_VISIBLE;
        }
    }

    @Override
    public boolean onEvaluateFullscreenMode() {
        return false; // không dùng ô soạn thảo toàn màn hình khi xoay ngang
    }

    @Override
    public void onUpdateSelection(int oldSelStart, int oldSelEnd, int newSelStart, int newSelEnd,
                                  int candStart, int candEnd) {
        super.onUpdateSelection(oldSelStart, oldSelEnd, newSelStart, newSelEnd, candStart, candEnd);
        if (engine.isEmpty() || editor == null) return;
        InputConnection ic = getCurrentInputConnection();
        if (newSelStart != newSelEnd || (newSelStart == 0 && oldSelStart > 0)
                || (SystemClock.uptimeMillis() - lastEdit >= 300 && !compositionIntact(ic))) {
            resetWord(ic);
        }
    }

    private boolean compositionIntact(InputConnection ic) {
        if (ic == null || editor == null) return false;
        return displayed.isEmpty() || editor.limited || DirectEdit.matches(ic, displayed, editor.shopee || editor.search);
    }

    private void resetWord(InputConnection ic) {
        engine.clear();
        lang.clear();
        displayed = "";
        if (ic != null && editor != null && !editor.direct) ic.finishComposingText();
    }

    // ------------------------------------------------------------------ dựng bàn phím

    private String signature() {
        StringBuilder sb = new StringBuilder();
        sb.append(getResources().getConfiguration().orientation);
        java.util.Map<String, ?> settings = prefs.getAll();
        for (String k : new String[]{Cfg.K_ALPHA, Cfg.K_PHOTO_ALPHA, Cfg.K_OUTLINE, Cfg.K_GLOW, Cfg.K_DIM,
                Cfg.K_HEIGHT, Cfg.K_SPLIT, Cfg.K_GAP, Cfg.K_IMG,
                Cfg.K_C_BG, Cfg.K_C_KEY, Cfg.K_C_SPECIAL, Cfg.K_C_TEXT}) {
            sb.append('|').append(String.valueOf(settings.get(k)));
        }
        return sb.toString();
    }

    private void loadStyle() {
        cKey = Cfg.color(prefs, 1);
        cText = Cfg.color(prefs, 3);
        cPress = Cfg.pressColor(cKey);
        boolean landscape = getResources().getConfiguration().orientation == Configuration.ORIENTATION_LANDSCAPE;
        float h = Math.max(36, Math.min(70, prefs.getInt(Cfg.K_HEIGHT, 50)));
        rowHeightDp = Math.round(landscape ? h * 0.8f : h);
        splitNow = landscape && prefs.getBoolean(Cfg.K_SPLIT, true);
        gapWeight = Math.max(10, Math.min(50, prefs.getInt(Cfg.K_GAP, 25))) / 10f;
    }

    private void buildKeys() {
        if (keysBox == null) return;
        handler.removeCallbacksAndMessages(null);
        keysBox.removeAllViews();
        letterViews.clear();
        shiftView = null;
        for (String[] ids : layoutRows(prefs, symbols)) keysBox.addView(buildRow(ids));
        refreshLetters();
    }

    private LinearLayout buildRow(String[] ids) {
        boolean bottom = false;
        for (String id : ids) if (id.equals("SPACE")) bottom = true;
        boolean numRow = ids == NUM_ROW;
        int heightDp = numRow ? Math.round(rowHeightDp * 0.78f) : rowHeightDp;

        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(heightDp)));

        int splitAt = (splitNow && !bottom) ? (ids.length + 1) / 2 : -1;
        boolean pad = !symbols && ids[0].equals("a");
        if (pad) row.addView(spacer(0.5f));

        for (int i = 0; i < ids.length; i++) {
            if (i == splitAt) row.addView(spacer(gapWeight));
            String id = ids[i];
            if (id.equals("SPACE")) {
                if (splitNow) {
                    row.addView(makeKey(id, "", 3f));
                    row.addView(spacer(gapWeight));
                    row.addView(makeKey(id, "", 3f));
                } else {
                    row.addView(makeKey(id, spaceLabel(), 6f));
                }
                continue;
            }
            if (id.equals("SHIFT") || id.equals("ENTER") || id.equals("DEL")) {
                row.addView(makeIconKey(id, weightFor(id)));
                continue;
            }
            row.addView(makeKey(id, labelFor(id), weightFor(id)));
        }
        if (pad) row.addView(spacer(0.5f));
        return row;
    }

    private String spaceLabel() {
        return splitNow ? "" : (viMode ? "Tiếng Việt" : "English");
    }

    private View spacer(float weight) {
        View v = new View(this);
        v.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, weight));
        return v;
    }

    private String labelFor(String id) {
        switch (id) {
            case "SYM": return symbols ? "ABC" : "?123";
            case "LANG": return viMode ? "VI" : "EN";
            default: return id;
        }
    }

    private TextView makeKey(String id, String label, float weight) {
        TextView tv = (TextView) panel.keyView(id, label, weight, 0);
        tv.setOnTouchListener(new KeyTouch(id));
        if (id.length() == 1 && Character.isLetter(id.charAt(0))) letterViews.add(tv);
        return tv;
    }

    private ImageView makeIconKey(String id, float weight) {
        boolean search = editor != null && editor.search;
        int icon = id.equals("SHIFT") ? shiftIcon() : id.equals("DEL") ? R.drawable.ic_delete
                : search ? R.drawable.ic_search : R.drawable.ic_enter;
        String label = id.equals("SHIFT") ? "Viết hoa" : id.equals("DEL") ? "Xóa"
                : search ? "Tìm kiếm" : "Enter";
        ImageView iv = (ImageView) panel.keyView(id, label, weight, icon);
        iv.setOnTouchListener(new KeyTouch(id));
        if (id.equals("SHIFT")) shiftView = iv;
        return iv;
    }

    private int shiftIcon() {
        return shift == 2 ? R.drawable.ic_caps : shift == 1 ? R.drawable.ic_shift_on : R.drawable.ic_shift;
    }

    private int dp(float v) {
        return (int) (v * getResources().getDisplayMetrics().density + 0.5f);
    }

    private void refreshLetters() {
        boolean up = shift != 0;
        for (TextView tv : letterViews) {
            String id = (String) tv.getTag();
            tv.setText(up ? id.toUpperCase() : id);
        }
        if (shiftView != null) {
            shiftView.setImageResource(shiftIcon());
        }
    }

    // ------------------------------------------------------------------ bong bóng phóng to phím

    private String previewText(String id) {
        return (Character.isLetter(id.charAt(0)) && shift != 0) ? id.toUpperCase() : id;
    }

    /** Đặt view con của root tại vị trí (tính theo màn hình) của phím. */
    private void placeInRoot(View v, int screenX, int screenY, int w, int h) {
        int[] rl = new int[2];
        root.getLocationOnScreen(rl);
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(w, h);
        lp.gravity = Gravity.TOP | Gravity.START;
        lp.leftMargin = screenX - rl[0];
        lp.topMargin = Math.max(0, screenY - rl[1]);
        if (v.getParent() == null) root.addView(v, lp);
        else v.setLayoutParams(lp);
    }

    private void showPreview(View key, String text) {
        if (!prefs.getBoolean(Cfg.K_PREVIEW, true) || root == null) return;
        try {
            if (previewTv == null) {
                previewTv = new TextView(this) {
                    private final int[] pos = new int[2];

                    @Override protected void onDraw(android.graphics.Canvas canvas) {
                        View owner = previewOwner;
                        if (owner != null && panel != null && owner.getWidth() > 0 && owner.getHeight() > 0) {
                            panel.getLocationInWindow(pos);
                            int left = pos[0], top = pos[1];
                            owner.getLocationInWindow(pos);
                            // Zoom only the keyboard background under the pressed key.
                            int save = canvas.save();
                            canvas.scale((float) getWidth() / owner.getWidth(),
                                    (float) getHeight() / owner.getHeight());
                            canvas.translate(left - pos[0], top - pos[1]);
                            panel.onDraw(canvas);
                            canvas.restoreToCount(save);
                        }
                        super.onDraw(canvas);
                    }
                };
                previewTv.setClipToOutline(true);
                previewTv.setGravity(Gravity.CENTER);
                previewTv.setSingleLine(true);
                previewTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 30);
                previewTv.setElevation(dp(8));
            }
            GradientDrawable g = new GradientDrawable();
            g.setColor(Cfg.color(prefs, 0));
            g.setCornerRadius(dp(10));
            previewTv.setBackground(g);
            GradientDrawable border = new GradientDrawable();
            border.setColor(0);
            border.setCornerRadius(dp(10));
            border.setStroke(dp(1), cPress);
            previewTv.setForeground(border);
            previewTv.setTextColor(cText);
            previewTv.setText(text);

            int w = Math.max(key.getWidth() + dp(16), dp(52));
            int h = key.getHeight() + dp(24);
            int[] loc = new int[2];
            key.getLocationOnScreen(loc);
            int[] rl = new int[2];
            root.getLocationOnScreen(rl);
            int x = Math.max(rl[0] + dp(2), Math.min(rl[0] + root.getWidth() - w - dp(2),
                    loc[0] + key.getWidth() / 2 - w / 2));
            int y = loc[1] - h + dp(10);
            previewOwner = key;
            placeInRoot(previewTv, x, y, w, h);
            previewTv.setVisibility(View.VISIBLE);
            previewTv.bringToFront();
            previewShown = true;
        } catch (Exception ignored) {
            // Không hiện được bong bóng thì vẫn gõ bình thường
        }
    }

    /** owner == null: ẩn bất kể phím nào. */
    private void hidePreview(View owner) {
        try {
            if (previewShown && previewTv != null && (owner == null || owner == previewOwner)) {
                previewTv.setVisibility(View.GONE);
                previewShown = false;
            }
        } catch (Exception ignored) {
        }
    }

    // ------------------------------------------------------------------ bảng chọn khi giữ phím

    /** Các lựa chọn khi giữ phím chữ: chữ hoa (hoặc thường nếu đang bật Shift) và số/ký tự. */
    private String[] altOptions(String id) {
        if (symbols || id.length() != 1) return null;
        String alt = ALT.get(id);
        if (alt == null) return null;
        return new String[]{shift != 0 ? id : id.toUpperCase(), alt};
    }

    private void showAlt(View key, String[] opts) {
        try {
            hideAlt();
            altOpts = opts;
            altSel = 0;
            altItemW = dp(48);
            int itemH = dp(56);
            LinearLayout strip = new LinearLayout(this);
            strip.setOrientation(LinearLayout.HORIZONTAL);
            GradientDrawable bg = new GradientDrawable();
            bg.setColor(cKey | 0xFF000000);
            bg.setCornerRadius(dp(10));
            bg.setStroke(dp(1), cPress);
            strip.setBackground(bg);
            altViews = new TextView[opts.length];
            for (int i = 0; i < opts.length; i++) {
                TextView t = new TextView(this);
                t.setText(opts[i]);
                t.setGravity(Gravity.CENTER);
                t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 24);
                t.setTextColor(cText);
                strip.addView(t, new LinearLayout.LayoutParams(altItemW, itemH));
                altViews[i] = t;
            }
            paintAlt();

            int w = altItemW * opts.length;
            int[] loc = new int[2];
            key.getLocationOnScreen(loc);
            int[] rl = new int[2];
            root.getLocationOnScreen(rl);
            altLeft = Math.max(rl[0] + dp(4), Math.min(rl[0] + root.getWidth() - w - dp(4),
                    loc[0] + key.getWidth() / 2 - w / 2));
            int y = loc[1] - itemH - dp(6);
            strip.setElevation(dp(8));
            altPopup = strip;
            placeInRoot(strip, altLeft, y, w, itemH);
            strip.bringToFront();
        } catch (Exception e) {
            altPopup = null;
        }
    }

    private void paintAlt() {
        for (int i = 0; i < altViews.length; i++) {
            GradientDrawable g = new GradientDrawable();
            g.setCornerRadius(dp(8));
            g.setColor(i == altSel ? cPress | 0xFF000000 : 0x00000000);
            altViews[i].setBackground(g);
        }
    }

    private void highlightAlt(float rawX) {
        if (altPopup == null || altOpts.length == 0) return;
        int idx = (int) ((rawX - altLeft) / altItemW);
        idx = Math.max(0, Math.min(altOpts.length - 1, idx));
        if (idx != altSel) {
            altSel = idx;
            paintAlt();
        }
    }

    private String currentAlt() {
        return (altPopup != null && altSel < altOpts.length) ? altOpts[altSel] : null;
    }

    private void hideAlt() {
        try {
            if (altPopup != null && root != null) root.removeView(altPopup);
        } catch (Exception ignored) {
        }
        altPopup = null;
    }

    // ------------------------------------------------------------------ xử lý phím

    private final class KeyTouch implements View.OnTouchListener {
        private final String id;
        private View keyView;
        private boolean longFired = false;  // đã hiện bảng chọn hoặc đã vào chế độ di chuyển con trỏ
        private boolean cursorMode = false;
        private boolean altShown = false;
        private float downX, downY, lastX, lastY;

        private final Runnable longRun = new Runnable() {
            @Override public void run() {
                if (id.equals("SPACE")) {
                    cursorMode = true;
                    longFired = true;
                    finishComposing();
                    lang.clear();
                    setSpaceHint(keyView, true);
                    panel.feedback.vibrate(keyView);
                } else {
                    String[] opts = altOptions(id);
                    if (opts != null) {
                        longFired = true;
                        altShown = true;
                        hidePreview(null);
                        showAlt(keyView, opts);
                        panel.feedback.vibrate(keyView);
                    }
                }
            }
        };
        private final Runnable repeatRun = new Runnable() {
            @Override public void run() {
                handleDelete();
                handler.postDelayed(this, 55);
            }
        };

        KeyTouch(String id) { this.id = id; }

        private void cancelAll() {
            handler.removeCallbacks(longRun);
            handler.removeCallbacks(repeatRun);
        }

        /** Vuốt ngang để di chuyển trái phải, vuốt dọc để lên xuống dòng. */
        private void moveCursor(MotionEvent e) {
            float stepX = dp(11), stepY = dp(30);
            int nx = (int) ((e.getRawX() - lastX) / stepX);
            if (nx != 0) {
                nx = Math.max(-12, Math.min(12, nx));
                int code = nx > 0 ? KeyEvent.KEYCODE_DPAD_RIGHT : KeyEvent.KEYCODE_DPAD_LEFT;
                for (int i = 0; i < Math.abs(nx); i++) sendDownUpKeyEvents(code);
                lastX += nx * stepX;
                panel.feedback.vibrate(keyView);
            }
            int ny = (int) ((e.getRawY() - lastY) / stepY);
            if (ny != 0) {
                ny = Math.max(-6, Math.min(6, ny));
                int code = ny > 0 ? KeyEvent.KEYCODE_DPAD_DOWN : KeyEvent.KEYCODE_DPAD_UP;
                for (int i = 0; i < Math.abs(ny); i++) sendDownUpKeyEvents(code);
                lastY += ny * stepY;
                panel.feedback.vibrate(keyView);
            }
        }

        @Override
        public boolean onTouch(View v, MotionEvent e) {
            switch (e.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    keyView = v;
                    v.drawableHotspotChanged(e.getX(), e.getY());
                    v.setPressed(true);
                    panel.feedback.tap(v, id);
                    longFired = false;
                    cursorMode = false;
                    altShown = false;
                    downX = lastX = e.getRawX();
                    downY = lastY = e.getRawY();
                    if (id.equals("DEL")) {
                        handleDelete();
                        handler.postDelayed(repeatRun, 400);
                    } else if (id.equals("SPACE")) {
                        handler.postDelayed(longRun, 320);
                    } else if (id.length() == 1) {
                        showPreview(v, previewText(id));
                        if (altOptions(id) != null) handler.postDelayed(longRun, 380);
                    }
                    return true;
                case MotionEvent.ACTION_MOVE:
                    if (cursorMode) {
                        moveCursor(e);
                    } else if (altShown) {
                        highlightAlt(e.getRawX());
                    } else if (id.equals("SPACE") && !longFired
                            && Math.abs(e.getRawX() - downX) + Math.abs(e.getRawY() - downY) > dp(14)) {
                        handler.removeCallbacks(longRun); // vuốt khi chưa giữ đủ lâu: chỉ là gõ cách
                    }
                    return true;
                case MotionEvent.ACTION_UP:
                    v.setPressed(false);
                    cancelAll();
                    hidePreview(v);
                    if (altShown) {
                        String s = currentAlt();
                        hideAlt();
                        if (s != null) typeExact(s);
                        return true;
                    }
                    if (cursorMode) {
                        setSpaceHint(v, false);
                        return true;
                    }
                    if (!id.equals("DEL") && !longFired) onKey(id);
                    return true;
                case MotionEvent.ACTION_CANCEL:
                    v.setPressed(false);
                    cancelAll();
                    hidePreview(v);
                    hideAlt();
                    if (cursorMode) setSpaceHint(v, false);
                    return true;
                default:
                    return true;
            }
        }
    }

    private void setSpaceHint(View v, boolean active) {
        if (!(v instanceof TextView)) return;
        ((TextView) v).setText(active ? (splitNow ? "‹  ›" : "‹  kéo để di chuyển con trỏ  ›")
                : spaceLabel());
    }

    private void onKey(String id) {
        switch (id) {
            case "SHIFT": {
                long now = SystemClock.uptimeMillis();
                if (now - lastShiftTap < 350) shift = 2;
                else shift = (shift == 0) ? 1 : 0;
                lastShiftTap = now;
                refreshLetters();
                break;
            }
            case "SPACE":
                finishComposing();
                commit(" ");
                autoCaps();
                break;
            case "ENTER":
                doEnter();
                break;
            case "SYM":
                finishComposing();
                symbols = !symbols;
                buildKeys();
                break;
            case "LANG":
                finishComposing();
                lang.clear();
                viMode = !viMode;
                prefs.edit().putBoolean(Cfg.K_VI, viMode).apply();
                buildKeys();
                break;
            case "DEL":
                handleDelete();
                break;
            default:
                handleChar(id);
        }
    }

    /** Phím thường: áp dụng Shift rồi gõ. */
    private void handleChar(String s) {
        InputConnection ic = getCurrentInputConnection();
        if (ic == null) return;
        char c = s.charAt(0);
        boolean letter = c < 128 && Character.isLetter(c);
        if (!letter) {
            finishComposing();
            commit(s);
            return;
        }
        if (shift != 0) c = Character.toUpperCase(c);
        if (shift == 1) {
            shift = 0;
            refreshLetters();
        }
        typeLetter(ic, c);
    }

    /** Ký tự chọn từ bảng giữ phím: dùng đúng như đã chọn, không đổi theo Shift. */
    private void typeExact(String s) {
        InputConnection ic = getCurrentInputConnection();
        if (ic == null) return;
        char c = s.charAt(0);
        if (c < 128 && Character.isLetter(c)) {
            typeLetter(ic, c);
        } else {
            finishComposing();
            commit(s);
        }
    }

    private void typeLetter(InputConnection ic, char c) {
        if (viMode && editor != null && editor.telex) {
            // Chạm sang chỗ khác từ lần gõ trước: bỏ từ cũ
            if (!engine.isEmpty() && SystemClock.uptimeMillis() - lastEdit > 100 && !compositionIntact(ic)) {
                resetWord(ic);
            }
            // Quay lại sửa từ cũ: dựng lại từ đang nằm trước con trỏ để gõ tiếp vẫn ghép được dấu
            if (engine.isEmpty() && !editor.limited) trySeed(ic);
            showComposition(ic, engine.type(c));
        } else {
            commit(String.valueOf(c));
        }
    }

    /** Nếu ngay trước con trỏ là một từ, nạp từ đó vào bộ gõ. */
    private void trySeed(InputConnection ic) {
        CharSequence sel = ic.getSelectedText(0);
        if (sel != null && sel.length() > 0) return;         // đang bôi đen: gõ sẽ thay phần bôi đen
        CharSequence before = ic.getTextBeforeCursor(14, 0);
        if (before == null || before.length() == 0) return;
        String b = before.toString();
        int i = b.length();
        while (i > 0 && Character.isLetter(b.charAt(i - 1))) i--;
        String word = b.substring(i);
        if (word.isEmpty() || word.length() > 12) return;
        if (i == 0 && b.length() >= 14) return;              // chuỗi chữ quá dài: không phải một âm tiết
        if (!engine.seed(word)) return;
        if (editor.direct) {
            displayed = word;
        } else if (!ic.deleteSurroundingText(word.length(), 0)) {
            engine.clear();
        }
    }

    private void showComposition(InputConnection ic, String text) {
        lastEdit = SystemClock.uptimeMillis();
        boolean ok = editor.direct
                ? DirectEdit.replace(ic, displayed, text, useDeleteKey,
                        () -> sendDownUpKeyEvents(KeyEvent.KEYCODE_DEL))
                : ic.setComposingText(text, 1);
        if (ok) displayed = text;
        else resetWord(ic);
    }

    private void handleDelete() {
        InputConnection ic = getCurrentInputConnection();
        if (ic == null) return;
        if (!engine.isEmpty() && !compositionIntact(ic)) resetWord(ic);
        lastEdit = SystemClock.uptimeMillis();
        if (!engine.isEmpty()) {
            showComposition(ic, engine.backspace());
            if (engine.isEmpty() && !editor.direct) ic.finishComposingText();
        } else {
            // Đang xóa chữ đã gõ xong: bỏ ngữ cảnh ngôn ngữ cũ, để từ gõ nhầm rồi xóa không làm lệch các từ sau
            lang.clear();
            sendDownUpKeyEvents(KeyEvent.KEYCODE_DEL);
        }
    }

    private void doEnter() {
        finishComposing();
        lang.clear();
        InputConnection ic = getCurrentInputConnection();
        EditorInfo ei = getCurrentInputEditorInfo();
        if (ic == null) return;
        int action = ei != null ? (ei.imeOptions & EditorInfo.IME_MASK_ACTION) : 0;
        if (ei != null && (ei.imeOptions & EditorInfo.IME_FLAG_NO_ENTER_ACTION) == 0
                && action != EditorInfo.IME_ACTION_NONE
                && action != EditorInfo.IME_ACTION_UNSPECIFIED) {
            ic.performEditorAction(action);
        } else {
            sendDownUpKeyEvents(KeyEvent.KEYCODE_ENTER);
        }
        autoCaps();
    }

    private void commit(String s) {
        InputConnection ic = getCurrentInputConnection();
        if (ic == null) return;
        lastEdit = SystemClock.uptimeMillis();
        if (editor != null && editor.limited && !editor.telex) {
            for (int i = 0; i < s.length(); i++) sendKeyChar(s.charAt(i));
        } else {
            ic.commitText(s, 1);
        }
    }

    /** Chốt từ đang soạn. LangContext quyết định giữ tiếng Việt hay trả về phím tiếng Anh. */
    private void finishComposing() {
        if (engine.isEmpty()) return;
        InputConnection ic = getCurrentInputConnection();
        if (!compositionIntact(ic)) {
            resetWord(ic);
            return;
        }
        String out = lang.decide(engine, prefs.getBoolean(Cfg.K_RESTORE, true),
                prefs.getBoolean(Cfg.K_AUTOFIX, true));
        if (!out.equals(displayed)) showComposition(ic, out);
        if (!editor.direct) ic.finishComposingText();
        engine.clear();
        displayed = "";
    }

    /** Tự viết hoa đầu câu nếu ô nhập yêu cầu. */
    private void autoCaps() {
        if (shift == 2) return;
        InputConnection ic = getCurrentInputConnection();
        EditorInfo ei = getCurrentInputEditorInfo();
        if (ic == null || ei == null || ei.inputType == InputType.TYPE_NULL) return;
        int ns = ic.getCursorCapsMode(ei.inputType) != 0 ? 1 : 0;
        if (ns != shift) {
            shift = ns;
            refreshLetters();
        }
    }
}
