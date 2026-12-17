package com.vietkey.keyboard;

import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.ColorStateList;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.LayerDrawable;
import android.graphics.drawable.InsetDrawable;
import android.graphics.drawable.RippleDrawable;
import android.graphics.drawable.StateListDrawable;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import static com.vietkey.keyboard.KeyLayout.*;
import static com.vietkey.keyboard.KeySettings.alpha;

/** Cùng một lớp nền, kiểu phím và phản hồi chạm cho bản xem trước và IME. */
final class KeyboardPanel extends FrameLayout {
    private final boolean mini;
    private final SharedPreferences prefs;
    private final Paint imagePaint = new Paint(Paint.FILTER_BITMAP_FLAG);
    private final RectF crop = new RectF();
    final KeyFeedback feedback;
    private long loaded = Long.MIN_VALUE;
    private Bitmap photo;
    private boolean effect, outline;
    private int shade, opacity, key, special, text;
    private static final int ACTION = 0xFFA4F1D9, INK = 0xFF063C39;

    KeyboardPanel(Context context, SharedPreferences prefs, boolean mini) {
        super(context);
        this.prefs = prefs;
        this.mini = mini;
        setWillNotDraw(false);
        feedback = new KeyFeedback(context, prefs);
        refresh();
    }

    void refresh() {
        key = Cfg.color(prefs, 1);
        special = Cfg.color(prefs, 2);
        text = Cfg.color(prefs, 3);
        long id = prefs.getLong(Cfg.K_IMG, 0);
        if (loaded != id) {
            loaded = id;
            BitmapFactory.Options opt = new BitmapFactory.Options();
            opt.inSampleSize = mini ? 2 : 1;
            if (id < 0 && id >= -Cfg.WALLS.length) {
                photo = BitmapFactory.decodeResource(getResources(), Cfg.WALLS[(int) -id - 1], opt);
            } else if (id > 0) {
                photo = BitmapFactory.decodeFile(Cfg.bgFile(getContext()).getPath(), opt);
            } else photo = null;
            centerCrop();
        }
        outline = prefs.getBoolean(Cfg.K_OUTLINE, false);
        effect = photo != null && prefs.getBoolean(Cfg.K_GLOW, true);
        opacity = photo == null ? prefs.getInt(Cfg.K_ALPHA, 90) : prefs.getInt(Cfg.K_PHOTO_ALPHA, 32);
        boolean darkText = Color.luminance(text) < .35;
        shade = alpha(darkText ? Color.WHITE : Color.BLACK, prefs.getInt(Cfg.K_DIM, 25));
        if (mini) buildPreview();
        invalidate();
    }

    @Override protected void onSizeChanged(int w, int h, int oldW, int oldH) {
        super.onSizeChanged(w, h, oldW, oldH);
        centerCrop();
    }

    private void centerCrop() {
        if (photo == null) return;
        float scale = Math.max(getWidth() / (float) photo.getWidth(), getHeight() / (float) photo.getHeight());
        float x = (getWidth() - photo.getWidth() * scale) / 2;
        float y = (getHeight() - photo.getHeight() * scale) / 2;
        crop.set(x, y, getWidth() - x, getHeight() - y);
    }

    @Override protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        if (photo == null) {
            canvas.drawColor(Cfg.color(prefs, 0));
            return;
        }
        canvas.drawBitmap(photo, null, crop, imagePaint);
        canvas.drawColor(shade);
    }

    private int dp(float n) {
        return Math.round(n * getResources().getDisplayMetrics().density);
    }

    private GradientDrawable shape(int color, int stroke) {
        GradientDrawable g = new GradientDrawable();
        g.setCornerRadius(dp(mini ? 6 : 9));
        g.setColor(color);
        if (stroke != 0) g.setStroke(Math.max(1, dp(.7f)), stroke);
        return g;
    }

    private Drawable background(int base, int fg, boolean action, boolean fn) {
        int fill = KeySettings.fill(base, outline, action, fn, opacity);
        int border = KeySettings.stroke(fg, outline, photo != null, opacity);
        GradientDrawable normal = shape(fill, border);
        StateListDrawable press = new StateListDrawable();
        int[] down = {android.R.attr.state_pressed};
        if (photo != null || outline) {
            // Lớp sáng chỉ nằm trong viền của phím, không vẽ lại ảnh và các phím bên cạnh.
            GradientDrawable flash = shape(KeySettings.flashFill(fg, outline, effect), 0);
            flash.setStroke(dp(effect ? 1.6f : 1.1f), alpha(fg, effect ? 95 : 72));
            press.addState(down, flash);
            press.addState(new int[]{}, new ColorDrawable(Color.TRANSPARENT));
            if (effect) press.setExitFadeDuration(KeySettings.FLASH_MS);
            return new LayerDrawable(new Drawable[]{normal, press});
        }
        press.addState(down, shape(Cfg.pressColor(base), alpha(fg, 70)));
        press.addState(new int[]{}, normal);
        return new RippleDrawable(ColorStateList.valueOf(alpha(fg, 21)), press, shape(Color.WHITE, 0));
    }

    View keyView(String id, String label, float weight, int icon) {
        boolean action = "ENTER".equals(id);
        boolean fn = isSpecial(id);
        boolean space = "SPACE".equals(id);
        int fg = action && !outline ? INK : text;
        int base = action ? ACTION : fn ? special : key;
        View v;
        if (icon != 0) {
            ImageView image = new ImageView(getContext());
            image.setImageResource(icon);
            image.setColorFilter(fg);
            image.setScaleType(ImageView.ScaleType.FIT_CENTER);
            image.setContentDescription(label);
            v = image;
        } else {
            TextView tv = new TextView(getContext());
            tv.setGravity(Gravity.CENTER);
            tv.setTextColor(fg);
            tv.setSingleLine();
            tv.setIncludeFontPadding(false);
            boolean digit = id.length() == 1 && Character.isDigit(id.charAt(0));
            int size = fn || space ? 14 : digit ? 17 : 21;
            tv.setTextSize(TypedValue.COMPLEX_UNIT_DIP, mini ? size * .72f : size);
            tv.setText(label);
            if (photo != null) tv.setShadowLayer(dp(1.5f), 0, 1, alpha(shade, 70));
            v = tv;
        }
        int x = dp(mini ? 1.6f : 2.3f), y = dp(mini ? 2 : 3);
        v.setBackground(new InsetDrawable(background(base, fg, action, fn), x, y, x, y));
        if (icon != 0) {
            int inset = dp(mini ? 7 : 10);
            v.setPadding(inset, inset, inset, inset);
        } else v.setPadding(0, 0, 0, 0);
        v.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, weight));
        v.setTag(id);
        v.setSoundEffectsEnabled(false);
        if (mini) v.setOnClickListener(keyView -> feedback.tap(keyView, id));
        return v;
    }

    private void buildPreview() {
        removeAllViews();
        LinearLayout grid = new LinearLayout(getContext());
        grid.setOrientation(LinearLayout.VERTICAL);
        grid.setPadding(dp(6), dp(7), dp(6), dp(7));
        addView(grid, new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT));
        boolean vi = prefs.getBoolean(Cfg.K_VI, true);
        boolean split = getResources().getConfiguration().orientation == android.content.res.Configuration.ORIENTATION_LANDSCAPE
                && prefs.getBoolean(Cfg.K_SPLIT, true);
        int h = Math.round(prefs.getInt(Cfg.K_HEIGHT, 50) * (split ? .56f : .68f));
        for (String[] ids : layoutRows(prefs, false)) {
            LinearLayout row = new LinearLayout(getContext());
            grid.addView(row, new LinearLayout.LayoutParams(-1, dp(ids == NUM_ROW ? h * .78f : h)));
            boolean pad = ids == LETTER_ROWS[1];
            if (pad) spacer(row, .5f);
            for (int i = 0; i < ids.length; i++) {
                String id = ids[i];
                int icon = 0;
                String label = id;
                float weight = weightFor(id);
                if (split && i == (ids.length + 1) / 2) {
                    if (ids == BOTTOM) {
                        View left = keyView("SPACE", "", 3, 0);
                        row.addView(left);
                    }
                    spacer(row, prefs.getInt(Cfg.K_GAP, 25) / 10f);
                }
                switch (id) {
                    case "SHIFT": icon = R.drawable.ic_shift; break;
                    case "DEL": icon = R.drawable.ic_delete; break;
                    case "ENTER": icon = R.drawable.ic_enter; break;
                    case "LANG": label = vi ? "VI" : "EN"; break;
                    case "SYM": label = "?123"; break;
                    case "SPACE": label = split ? "" : vi ? "Tiếng Việt" : "English";
                        weight = split ? 3 : 6; break;
                }
                View key = keyView(id, label, weight, icon);
                row.addView(key);
            }
            if (pad) spacer(row, .5f);
        }
    }

    private void spacer(LinearLayout row, float weight) {
        row.addView(new View(getContext()), new LinearLayout.LayoutParams(0, -1, weight));
    }
}
