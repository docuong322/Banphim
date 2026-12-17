package com.vietkey.keyboard;

import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.ColorStateList;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.InsetDrawable;
import android.graphics.drawable.RippleDrawable;
import android.graphics.drawable.StateListDrawable;
import android.os.SystemClock;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import static com.vietkey.keyboard.KeyLayout.*;

/** Cùng một lớp nền, kiểu phím và phản hồi chạm cho bản xem trước và IME. */
final class KeyboardPanel extends FrameLayout {
    private final boolean mini;
    private final SharedPreferences prefs;
    private final Paint imagePaint = new Paint(Paint.FILTER_BITMAP_FLAG);
    private final Paint glow = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint ring = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF crop = new RectF();
    private final float[] xs = new float[6], ys = new float[6];
    private final long[] starts = new long[6];
    private int pointer;
    private long loaded = Long.MIN_VALUE;
    private Bitmap photo;
    private boolean effect;
    private int shade, opacity, key, special, text;
    private static final int ACTION = 0xFFA4F1D9, INK = 0xFF063C39;
    private static final int DURATION = 390;

    KeyboardPanel(Context context, SharedPreferences prefs, boolean mini) {
        super(context);
        this.prefs = prefs;
        this.mini = mini;
        setWillNotDraw(false);
        glow.setShader(new RadialGradient(0, 0, 1,
                new int[]{0xFFF0FFFC, 0xAA7BFFE0, 0x0058D8FF}, null, Shader.TileMode.CLAMP));
        ring.setStyle(Paint.Style.STROKE);
        ring.setColor(0xFFCCFFF1);
        ring.setStrokeWidth(dp(1));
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

    // Vẽ dưới các phím, không chặn thao tác giữ, vuốt hay gõ nhiều ngón.
    @Override public boolean dispatchTouchEvent(MotionEvent e) {
        int a = e.getActionMasked();
        if (effect && (a == MotionEvent.ACTION_DOWN || a == MotionEvent.ACTION_POINTER_DOWN)) {
            int i = e.getActionIndex();
            xs[pointer] = e.getX(i);
            ys[pointer] = e.getY(i);
            starts[pointer] = SystemClock.uptimeMillis();
            pointer = (pointer + 1) % starts.length;
            invalidate();
        }
        return super.dispatchTouchEvent(e);
    }

    @Override protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        if (photo == null) {
            canvas.drawColor(Cfg.color(prefs, 0));
            return;
        }
        canvas.drawBitmap(photo, null, crop, imagePaint);
        canvas.drawColor(shade);
        if (!effect) return;
        long now = SystemClock.uptimeMillis();
        boolean animating = false;
        for (int i = 0; i < starts.length; i++) {
            float t = (now - starts[i]) / (float) DURATION;
            if (t >= 1 || starts[i] == 0) continue;
            float fade = 1 - t;
            float radius = dp(mini ? 59 : 92) * (1 - .74f * fade * fade);
            glow.setAlpha((int) (210 * fade));
            canvas.save();
            canvas.translate(xs[i], ys[i]);
            canvas.scale(radius, radius);
            canvas.drawCircle(0, 0, 1, glow);
            canvas.restore();
            ring.setAlpha((int) (166 * fade * fade));
            canvas.drawCircle(xs[i], ys[i], radius * .76f, ring);
            animating = true;
        }
        if (animating) postInvalidateOnAnimation();
    }

    private int dp(float n) {
        return Math.round(n * getResources().getDisplayMetrics().density);
    }

    private static int alpha(int color, int percent) {
        return (color & 0xFFFFFF) | ((255 * percent / 100) << 24);
    }

    private GradientDrawable shape(int color, int stroke) {
        GradientDrawable g = new GradientDrawable();
        g.setCornerRadius(dp(mini ? 6 : 9));
        g.setColor(color);
        if (stroke != 0) g.setStroke(Math.max(1, dp(.7f)), stroke);
        return g;
    }

    View keyView(String id, String label, float weight, int icon) {
        boolean action = "ENTER".equals(id);
        boolean fn = isSpecial(id);
        boolean space = "SPACE".equals(id);
        int fg = action ? INK : text;
        int base = action ? ACTION : fn ? special : key;
        int normal = alpha(base, action ? 96 : fn ? Math.min(100, opacity + 14) : opacity);
        int border = photo != null || opacity < 70 ? alpha(fg, 28) : 0;
        StateListDrawable states = new StateListDrawable();
        states.addState(new int[]{android.R.attr.state_pressed}, shape(Cfg.pressColor(base), alpha(fg, 70)));
        states.addState(new int[]{}, shape(normal, border));
        RippleDrawable ripple = new RippleDrawable(ColorStateList.valueOf(alpha(fg, 21)), states,
                shape(Color.WHITE, 0));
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
        v.setBackground(new InsetDrawable(ripple, x, y, x, y));
        if (icon != 0) {
            int inset = dp(mini ? 7 : 10);
            v.setPadding(inset, inset, inset, inset);
        } else v.setPadding(0, 0, 0, 0);
        v.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, weight));
        v.setTag(id);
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
                        left.setClickable(true);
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
                key.setClickable(true);
                row.addView(key);
            }
            if (pad) spacer(row, .5f);
        }
    }

    private void spacer(LinearLayout row, float weight) {
        row.addView(new View(getContext()), new LinearLayout.LayoutParams(0, -1, weight));
    }
}
