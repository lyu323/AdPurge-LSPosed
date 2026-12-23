package io.github.lyu323.adpurge;

import android.animation.AnimatorSet;
import android.animation.ObjectAnimator;
import android.content.Context;
import android.content.res.Configuration;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.StateListDrawable;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.Switch;
import android.widget.TextView;

/** v2.4 卡片式 UI 的配色与组件工厂：纯原生 View，不依赖 AndroidX / Material 库。 */
public final class Ui {

    private Ui() {}

    public static final class P {
        public final boolean dark;
        public final int bgA, bgB, card, card2, text, sub, accent, accentPale, line,
                status, chip, chipText, swOn, swOff, nav;
        P(boolean dark, int bgA, int bgB, int card, int card2, int text, int sub,
          int accent, int accentPale, int line, int status, int chip, int chipText,
          int swOn, int swOff, int nav) {
            this.dark = dark; this.bgA = bgA; this.bgB = bgB; this.card = card;
            this.card2 = card2; this.text = text; this.sub = sub; this.accent = accent;
            this.accentPale = accentPale; this.line = line; this.status = status;
            this.chip = chip; this.chipText = chipText; this.swOn = swOn;
            this.swOff = swOff; this.nav = nav;
        }
    }

    private static int accent(String key) {
        if ("blue".equals(key)) return Color.parseColor("#FF4C8DF6");
        if ("violet".equals(key)) return Color.parseColor("#FF9B7BF0");
        if ("coral".equals(key)) return Color.parseColor("#FFFF806E");
        if ("lime".equals(key)) return Color.parseColor("#FF7DD66E");
        return Color.parseColor("#FF28C7A8"); // teal 默认
    }

    public static boolean isDark(Context ctx, String mode) {
        if ("dark".equals(mode)) return true;
        if ("light".equals(mode)) return false;
        try {
            int m = ctx.getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK;
            return m == Configuration.UI_MODE_NIGHT_YES;
        } catch (Throwable t) { return false; }
    }

    public static P palette(Context ctx, String theme, String accentKey) {
        boolean d = isDark(ctx, theme);
        int a = accent(accentKey);
        int pale = Color.argb(38, Color.red(a), Color.green(a), Color.blue(a));
        if (d) return new P(true,
                Color.parseColor("#FF0E1220"), Color.parseColor("#FF16223A"),
                Color.parseColor("#FF1C2434"), Color.parseColor("#FF232C40"),
                Color.parseColor("#FFF1F5FA"), Color.parseColor("#FF9AA6BC"),
                a, pale, Color.parseColor("#FF313C52"),
                Color.parseColor("#FF0E1220"), Color.parseColor("#FF2A3549"),
                Color.parseColor("#FFC8D3E6"), a, Color.parseColor("#FF4A566C"),
                Color.parseColor("#CC161F31"));
        return new P(false,
                Color.parseColor("#FFEFF6F5"), Color.parseColor("#FFE6EEFB"),
                Color.parseColor("#FFFFFFFF"), Color.parseColor("#FFF5F8FC"),
                Color.parseColor("#FF1B2434"), Color.parseColor("#FF6B7789"),
                a, pale, Color.parseColor("#FFE3E9F1"),
                Color.parseColor("#FFEFF6F5"), Color.parseColor("#FFE7EDF6"),
                Color.parseColor("#FF54627A"), a, Color.parseColor("#FFC9D2DF"),
                Color.parseColor("#EEFFFFFF"));
    }

    public static int dp(Context c, float v) {
        return (int) TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v,
                c.getResources().getDisplayMetrics());
    }

    /** radius 单位为像素（调用方传 Ui.dp 的结果）。 */
    public static GradientDrawable round(int color, int radius) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(radius);
        return g;
    }

    public static GradientDrawable card(Context c, P p) {
        GradientDrawable g = round(p.card, dp(c, 20));
        g.setStroke(1, p.line);
        return g;
    }

    public static GradientDrawable background(P p) {
        GradientDrawable g = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{p.bgA, p.bgB});
        g.setCornerRadius(0f);
        return g;
    }

    public static TextView tv(Context c, String s, float sp, int color, boolean bold) {
        TextView t = new TextView(c);
        t.setText(s);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        t.setTextColor(color);
        if (bold) t.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        return t;
    }

    public static TextView title(Context c, P p, String s) {
        TextView t = tv(c, s, 15, p.text, true);
        t.setPadding(0, 0, dp(c, 10), 0);
        return t;
    }

    public static TextView sub(Context c, P p, String s) {
        TextView t = tv(c, s, 11.5f, p.sub, false);
        t.setLineSpacing(dp(c, 2), 1f);
        return t;
    }

    public static View line(Context c, P p) {
        View v = new View(c);
        v.setBackgroundColor(p.line);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 1);
        lp.topMargin = dp(c, 8); lp.bottomMargin = dp(c, 8);
        v.setLayoutParams(lp);
        return v;
    }

    public static LinearLayout cardBox(Context c, P p) {
        LinearLayout b = new LinearLayout(c);
        b.setOrientation(LinearLayout.VERTICAL);
        b.setBackground(card(c, p));
        int pad = dp(c, 16);
        b.setPadding(pad, dp(c, 14), pad, dp(c, 14));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(c, 12);
        b.setLayoutParams(lp);
        try { b.setElevation(dp(c, 2)); } catch (Throwable ignored) {}
        return b;
    }

    /** 左标题/副标题 + 右侧控件（Switch / chip / 箭头）。 */
    public static LinearLayout row(Context c, P p, String t, String s, View right) {
        LinearLayout r = new LinearLayout(c);
        r.setOrientation(LinearLayout.HORIZONTAL);
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.setPadding(0, dp(c, 7), 0, dp(c, 7));
        LinearLayout left = new LinearLayout(c);
        left.setOrientation(LinearLayout.VERTICAL);
        left.setLayoutParams(new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        left.addView(title(c, p, t));
        if (s != null && !s.isEmpty()) left.addView(sub(c, p, s));
        r.addView(left);
        if (right != null) r.addView(right);
        return r;
    }

    public static Switch sw(Context c, P p, boolean checked,
                            android.widget.CompoundButton.OnCheckedChangeListener l) {
        Switch s = new Switch(c);
        s.setChecked(checked);
        s.setOnCheckedChangeListener(l);
        try {
            StateListDrawable thumb = new StateListDrawable();
            thumb.addState(new int[]{android.R.attr.state_checked}, round(p.swOn, dp(c, 14)));
            thumb.addState(new int[]{}, round(p.dark ? Color.parseColor("#FF8C98AC")
                    : Color.parseColor("#FFFFFFFF"), dp(c, 14)));
            // setThumbDrawable 需要 API16+，minSdk24；失败不影响功能
            s.setThumbDrawable(thumb);
            s.setTrackDrawable(round(p.swOff, dp(c, 16)));
        } catch (Throwable ignored) {}
        return s;
    }

    public static TextView chip(Context c, P p, String s, boolean active) {
        TextView t = tv(c, s, 11, active ? Color.WHITE : p.chipText, true);
        t.setBackground(round(active ? p.accent : p.chip, dp(c, 14)));
        int x = dp(c, 12), y = dp(c, 6);
        t.setPadding(x, y, x, y);
        t.setGravity(Gravity.CENTER);
        return t;
    }

    public static TextView dot(Context c, int color) {
        TextView t = new TextView(c);
        t.setBackground(round(color, dp(c, 7)));
        t.setLayoutParams(new LinearLayout.LayoutParams(dp(c, 8), dp(c, 8)));
        return t;
    }

    /** 卡片内容淡入 + 轻微上移；关掉动效时直接显示。 */
    public static void animate(View v, boolean enabled) {
        if (!enabled) return;
        try {
            ObjectAnimator a = ObjectAnimator.ofFloat(v, "alpha", 0f, 1f);
            ObjectAnimator b = ObjectAnimator.ofFloat(v, "translationY", dp(v.getContext(), 18), 0f);
            AnimatorSet set = new AnimatorSet();
            set.playTogether(a, b);
            set.setDuration(320);
            set.start();
        } catch (Throwable ignored) {}
    }

    public static int dialogTheme(P p) {
        return p.dark ? android.R.style.Theme_Material_Dialog
                : android.R.style.Theme_Material_Light_Dialog;
    }
}
