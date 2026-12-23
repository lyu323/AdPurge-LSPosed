package io.github.lyu323.adpurge;

import android.view.View;
import android.view.ViewGroup;

import java.util.Set;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.callbacks.XC_LoadPackage;

/**
 * 第二层：名称层拦截（MinMinGuard 的 name-based blocking）。
 * 只 hook 框架公开 API：ViewGroup.addView 与 View.setVisibility，
 * 按视图类名 + 资源 id 名判定广告 View，不碰广告 SDK 内部实现。
 * 好处：SDK 换版本、插件化动态加载、混淆都不影响；且 GONE 会连带折叠空白占位。
 */
public final class ViewBlocker {

    private ViewBlocker() {}

    private static boolean isAdView(View v) {
        if (v == null) return false;
        if (Matcher.isAdViewClass(v.getClass().getName())) return true;
        try {
            int id = v.getId();
            if (id != View.NO_ID)
                return Matcher.isAdIdName(v.getResources().getResourceEntryName(id));
        } catch (Throwable ignored) {}
        return false;
    }

    public static int install(final XC_LoadPackage.LoadPackageParam lp, final String pkg) {
        if (!Cfg.on(Cfg.K_VIEW, true)) return 0;
        int hits = 0;
        // addView 的所有重载：拦住广告 View 被挂进视图树
        try {
            Set<XC_MethodHook.Unhook> hs = XposedBridge.hookAllMethods(ViewGroup.class, "addView",
                    new XC_MethodHook() {
                        @Override protected void beforeHookedMethod(MethodHookParam p) {
                            try {
                                if (p.args == null) return;
                                for (Object a : p.args) {
                                    if (!(a instanceof View)) continue;
                                    View v = (View) a;
                                    if (isAdView(v)) {
                                        v.setVisibility(View.GONE);
                                        p.setResult(null);
                                        AdLog.d("view blocked " + v.getClass().getName());
                                        return;
                                    }
                                }
                            } catch (Throwable ignored) {}
                        }
                    });
            if (hs != null) hits += hs.size();
        } catch (Throwable t) { AdLog.d("addView hook failed: " + t); }

        // SDK 之后把广告 View 重新设成 VISIBLE 时，强制保持 GONE
        try {
            Set<XC_MethodHook.Unhook> hs = XposedBridge.hookAllMethods(View.class, "setVisibility",
                    new XC_MethodHook() {
                        @Override protected void beforeHookedMethod(MethodHookParam p) {
                            try {
                                if (!(p.thisObject instanceof View)) return;
                                if (!isAdView((View) p.thisObject)) return;
                                if (p.args != null && p.args.length > 0 &&
                                        !Integer.valueOf(View.GONE).equals(p.args[0]))
                                    p.args[0] = Integer.valueOf(View.GONE);
                            } catch (Throwable ignored) {}
                        }
                    });
            if (hs != null) hits += hs.size();
        } catch (Throwable t) { AdLog.d("setVisibility hook failed: " + t); }
        return hits;
    }
}
