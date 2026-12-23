package io.github.lyu323.adpurge;

import android.app.Activity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

/** ④ 开屏：启动 6 秒窗口内，在 onResume 后 post 扫描视图树，点跳过 / 隐藏广告层。 */
public final class SplashHelper {

    private static final long WINDOW_MS = 6000;
    private static final int MAX_SCAN = 12;
    private static final int MAX_DEPTH = 14;
    private static final long START = System.currentTimeMillis();
    private static int scans;

    private SplashHelper() {}

    public static int install(final HookKit k, ClassLoader cl) {
        if (!Cfg.on(Cfg.K_SPLASH, true)) return 0;
        int before = k.hooks();
        Class<?> act = HookKit.find("android.app.Activity", cl);
        if (act != null) {
            k.hookAll(act, "onResume", chain -> {
                Object r = chain.proceed();
                try {
                    if (System.currentTimeMillis() - START > WINDOW_MS || ++scans > MAX_SCAN) return r;
                    Object o = chain.getThisObject();
                    if (o instanceof Activity) {
                        final View root = ((Activity) o).getWindow().getDecorView();
                        root.post(() -> scan(root, 0, k));
                    }
                } catch (Throwable ignored) {}
                return r;
            });
        }
        return k.hooks() - before;
    }

    private static void scan(View v, int depth, HookKit k) {
        if (v == null || depth > MAX_DEPTH || !Cfg.on(Cfg.K_SPLASH, true)) return;
        try {
            if (v instanceof TextView && v.getVisibility() == View.VISIBLE &&
                    Matcher.isSkipText(((TextView) v).getText())) {
                ((TextView) v).performClick();
                k.hit("splash skip clicked: " + ((TextView) v).getText());
            } else if (Matcher.isAdViewClass(v.getClass().getName()) &&
                    v.getVisibility() != View.GONE) {
                v.setVisibility(View.GONE);
                k.hit("splash view hidden: " + v.getClass().getName());
            }
            if (v instanceof ViewGroup) {
                ViewGroup g = (ViewGroup) v;
                for (int i = 0; i < g.getChildCount(); i++) scan(g.getChildAt(i), depth + 1, k);
            }
        } catch (Throwable ignored) {}
    }
}
