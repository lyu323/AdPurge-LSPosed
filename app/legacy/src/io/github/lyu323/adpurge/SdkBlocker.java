package io.github.lyu323.adpurge;

import android.app.Activity;
import android.os.Bundle;

import java.util.Set;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;
import de.robv.android.xposed.callbacks.XC_LoadPackage;

/**
 * 第一层：API 层拦截（MinMinGuard 的 api-based blocking）。
 * 只在类真实存在时 hook；对目标类同名方法的所有重载生效；
 * 返回值按规则给 null/false，让 App 走"无广告"分支而不是等待广告回调。
 */
public final class SdkBlocker {

    private SdkBlocker() {}

    private static Object retOf(String mode) {
        if ("false".equals(mode)) return Boolean.FALSE;
        if ("true".equals(mode)) return Boolean.TRUE;
        if ("0".equals(mode)) return Integer.valueOf(0);
        return null;
    }

    public static int install(final XC_LoadPackage.LoadPackageParam lp, final String pkg) {
        if (!Cfg.on(Cfg.K_SDK, true)) return 0;
        int hits = 0;
        for (String[] r : Rules.SDK) {
            final String cls = r[1], mode = r[2];
            final Object result = retOf(mode);
            Class<?> c;
            try { c = XposedHelpers.findClassIfExists(cls, lp.classLoader); }
            catch (Throwable t) { continue; }
            if (c == null) continue;
            for (int i = 3; i < r.length; i++) {
                final String mn = r[i];
                try {
                    Set<XC_MethodHook.Unhook> hs = XposedBridge.hookAllMethods(c, mn,
                            new XC_MethodHook() {
                                @Override protected void beforeHookedMethod(MethodHookParam p) {
                                    p.setResult(result);
                                    AdLog.d("sdk " + r[0] + "." + mn + " <- " + mode);
                                }
                            });
                    if (hs != null && !hs.isEmpty()) {
                        hits += hs.size();
                        AdLog.d("sdk hit " + r[0] + "." + mn + " (" + hs.size() + " overloads)");
                    }
                } catch (Throwable t) { AdLog.d("sdk miss " + r[0] + "." + mn + ": " + t); }
            }
        }
        // 广告 SDK 的全屏 Activity：onCreate 之后立刻 finish，不破坏 Activity 生命周期。
        try {
            XposedHelpers.findAndHookMethod("android.app.Activity", lp.classLoader,
                    "onCreate", "android.os.Bundle", new XC_MethodHook() {
                        @Override protected void afterHookedMethod(MethodHookParam p) {
                            try {
                                if (!(p.thisObject instanceof Activity)) return;
                                String n = p.thisObject.getClass().getName();
                                if (Matcher.isAdActivity(n)) {
                                    ((Activity) p.thisObject).finish();
                                    AdLog.d("ad activity finished " + n);
                                }
                            } catch (Throwable ignored) {}
                        }
                    });
        } catch (Throwable t) { AdLog.d("activity hook unavailable: " + t); }
        return hits;
    }
}
