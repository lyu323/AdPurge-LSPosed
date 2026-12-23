package io.github.lyu323.adpurge;

import android.app.Activity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedHelpers;
import de.robv.android.xposed.callbacks.XC_LoadPackage;

/**
 * 开屏广告辅助：进程启动 6 秒窗口内，在 Activity.onResume 之后 post 一次视图树扫描。
 * 优先点掉"跳过/关闭广告"按钮；对已判定的广告 View 直接 GONE。
 * 有次数上限（12 次）与深度上限（14 层），不会长期占用主线程。
 * 与 Ads Kill 的"6 秒窗口 + 文案识别 + 大尺寸广告 View"是同一套思路。
 */
public final class SplashHelper {

    private static final long WINDOW_MS = 6000;
    private static final int MAX_SCAN = 12;
    private static final int MAX_DEPTH = 14;
    private static final long START = System.currentTimeMillis();
    private static int scans;

    private SplashHelper() {}

    public static int install(final XC_LoadPackage.LoadPackageParam lp, final String pkg) {
        if (!Cfg.on(Cfg.K_SPLASH, true)) return 0;
        try {
            XposedHelpers.findAndHookMethod("android.app.Activity", lp.classLoader,
                    "onResume", new XC_MethodHook() {
                        @Override protected void afterHookedMethod(MethodHookParam p) {
                            try {
                                if (System.currentTimeMillis() - START > WINDOW_MS) return;
                                if (++scans > MAX_SCAN) return;
                                if (!(p.thisObject instanceof Activity)) return;
                                final View root = ((Activity) p.thisObject).getWindow().getDecorView();
                                root.post(new Runnable() {
                                    public void run() { scan(root, 0); }
                                });
                            } catch (Throwable ignored) {}
                        }
                    });
            return 1;
        } catch (Throwable t) { AdLog.d("splash hook failed: " + t); return 0; }
    }

    private static void scan(View v, int depth) {
        if (v == null || depth > MAX_DEPTH) return;
        try {
            if (v instanceof TextView && v.getVisibility() == View.VISIBLE &&
                    Matcher.isSkipText(((TextView) v).getText())) {
                ((TextView) v).performClick();
                AdLog.d("splash skip clicked: " + ((TextView) v).getText());
            } else if (Matcher.isAdViewClass(v.getClass().getName()) &&
                    v.getVisibility() != View.GONE) {
                v.setVisibility(View.GONE);
                AdLog.d("splash view hidden: " + v.getClass().getName());
            }
            if (v instanceof ViewGroup) {
                ViewGroup g = (ViewGroup) v;
                for (int i = 0; i < g.getChildCount(); i++) scan(g.getChildAt(i), depth + 1);
            }
        } catch (Throwable ignored) {}
    }
}
