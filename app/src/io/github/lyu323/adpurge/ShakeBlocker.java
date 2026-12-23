package io.github.lyu323.adpurge;

import android.hardware.SensorManager;

import java.util.Set;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.callbacks.XC_LoadPackage;

/**
 * 摇一摇广告：只在调用栈出现广告 SDK 前缀时拦掉传感器注册。
 * 正常计步、横竖屏、游戏体感的注册调用栈里没有那些前缀，一律放行。
 */
public final class ShakeBlocker {

    private ShakeBlocker() {}

    public static int install(final XC_LoadPackage.LoadPackageParam lp, final String pkg) {
        if (!Cfg.on(Cfg.K_SHAKE, true)) return 0;
        try {
            Set<XC_MethodHook.Unhook> hs = XposedBridge.hookAllMethods(
                    SensorManager.class, "registerListener", new XC_MethodHook() {
                        @Override protected void beforeHookedMethod(MethodHookParam p) {
                            try {
                                if (Matcher.hasAdSdkInStack(Thread.currentThread().getStackTrace())) {
                                    p.setResult(Boolean.FALSE);
                                    AdLog.d("shake listener blocked (ad sdk in stack)");
                                }
                            } catch (Throwable ignored) {}
                        }
                    });
            return hs == null ? 0 : hs.size();
        } catch (Throwable t) { AdLog.d("sensor hook failed: " + t); return 0; }
    }
}
