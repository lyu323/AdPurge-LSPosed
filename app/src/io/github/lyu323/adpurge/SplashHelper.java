package io.github.lyu323.adpurge;

import android.app.Activity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import java.util.Collections;
import java.util.Map;
import java.util.WeakHashMap;

/**
 * ④ 开屏层（v2.2 重写）：
 *  - 窗口按「每个 Activity 首次 onResume」计时 10 秒，不再用模块加载时刻（冷启动慢就不生效）
 *  - 跳过按钮：文案正则（"跳过 5"）、资源 id（tt_splash_skip_btn / skip_btn …）、英文 Skip
 *  - 点击失败时向上找 clickable 父 View；再不行把广告根容器设 GONE
 *  - "扭一扭 / 摇一摇 / 点击查看更多"引导文案与容器一并隐藏
 *  - 异步广告：250ms 间隔延迟重扫最多 8 次；全程不改返回值、不改参数
 */
public final class SplashHelper {

    private static final long WINDOW_MS = 10000;
    private static final long RETRY_MS = 250;
    private static final int MAX_RETRY = 8;
    private static final int MAX_DEPTH = 16;
    private static final Map<Activity, Long> START = Collections.synchronizedMap(new WeakHashMap<Activity, Long>());

    private SplashHelper() {}

    public static int install(final HookKit k, ClassLoader cl) {
        if (!Cfg.on(Cfg.K_SPLASH, true)) return 0;
        int before = k.hooks();
        Class<?> act = HookKit.find("android.app.Activity", cl);
        if (act != null) {
            k.hookAll(act, "onResume", chain -> {
                Object r = chain.proceed();
                try {
                    if (!Cfg.on(Cfg.K_SPLASH, true)) return r;
                    Object o = chain.getThisObject();
                    if (!(o instanceof Activity)) return r;
                    final Activity a = (Activity) o;
                    Long first = START.get(a);
                    if (first == null) { first = System.currentTimeMillis(); START.put(a, first); }
                    if (System.currentTimeMillis() - first > WINDOW_MS) return r;
                    final View root = a.getWindow() == null ? null : a.getWindow().getDecorView();
                    if (root != null) root.post(() -> scan(root, 0, k, 0));
                } catch (Throwable ignored) {}
                return r;
            });
        }
        return k.hooks() - before;
    }

    private static String idOf(View v) {
        try {
            int id = v.getId();
            return id == View.NO_ID ? "" : v.getResources().getResourceEntryName(id);
        } catch (Throwable t) { return ""; }
    }

    /** 返回 true 表示已成功点掉跳过按钮，无需再重扫。 */
    private static boolean scan(View v, int depth, HookKit k, int retry) {
        if (v == null || depth > MAX_DEPTH || !Cfg.on(Cfg.K_SPLASH, true)) return false;
        boolean clicked = false;
        try {
            if (v.getVisibility() == View.VISIBLE) {
                String id = idOf(v);
                boolean skipId = Matcher.isSplashId(id);
                boolean skipText = v instanceof TextView && Matcher.isSkipText(((TextView) v).getText());
                boolean twist = v instanceof TextView && Matcher.isTwistText(((TextView) v).getText());

                if (skipId || skipText) {
                    if (v.performClick()) {
                        k.hit("splash skip clicked " + (skipId ? id : ((TextView) v).getText()));
                        clicked = true;
                    } else {
                        View p = v.getParent() instanceof View ? (View) v.getParent() : null;
                        for (int i = 0; i < 3 && p != null; i++, p = p.getParent() instanceof View ? (View) p.getParent() : null) {
                            if (p.isClickable() && p.performClick()) {
                                k.hit("splash skip via parent " + p.getClass().getName());
                                clicked = true;
                                break;
                            }
                        }
                    }
                    if (!clicked) {
                        hideWithParent(v);
                        k.hit("splash skip view hidden " + (skipId ? id : "text"));
                    }
                } else if (twist) {
                    hideWithParent(v);
                    k.hit("splash twist hidden");
                } else if (Matcher.isAdViewClass(v.getClass().getName())) {
                    v.setVisibility(View.GONE);
                    k.hit("splash view hidden " + v.getClass().getName());
                }
            }
            if (v instanceof ViewGroup) {
                ViewGroup g = (ViewGroup) v;
                for (int i = 0; i < g.getChildCount(); i++) {
                    if (scan(g.getChildAt(i), depth + 1, k, retry)) clicked = true;
                }
            }
        } catch (Throwable ignored) {}
        if (!clicked && depth == 0 && retry < MAX_RETRY && v != null) {
            try { v.postDelayed(() -> scan(v, 0, k, retry + 1), RETRY_MS); }
            catch (Throwable ignored) {}
        }
        return clicked;
    }

    private static void hideWithParent(View v) {
        try { v.setVisibility(View.GONE); } catch (Throwable ignored) {}
        try {
            View p = v.getParent() instanceof View ? (View) v.getParent() : null;
            if (p instanceof ViewGroup && Matcher.isAdViewClass(p.getClass().getName()))
                p.setVisibility(View.GONE);
        } catch (Throwable ignored) {}
    }
}
