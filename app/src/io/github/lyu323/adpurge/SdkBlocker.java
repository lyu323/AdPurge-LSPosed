package io.github.lyu323.adpurge;

import android.app.Activity;
import android.os.Bundle;

import io.github.libxposed.api.XposedInterface;

/** ① API 层：拦广告 SDK 加载/展示方法 → 返回空结果，让 App 走"无广告"分支。 */
public final class SdkBlocker {

    private SdkBlocker() {}

    private static Object retOf(String mode) {
        if ("false".equals(mode)) return Boolean.FALSE;
        if ("true".equals(mode)) return Boolean.TRUE;
        if ("0".equals(mode)) return Integer.valueOf(0);
        return null;
    }

    public static int install(final HookKit k, ClassLoader cl) {
        if (!Cfg.on(Cfg.K_SDK, true)) return 0;
        int before = k.hooks();
        for (final String[] r : Rules.SDK) {
            Class<?> c = HookKit.find(r[1], cl);
            if (c == null) continue;
            final Object result = retOf(r[2]);
            for (int i = 3; i < r.length; i++) {
                final String mn = r[i];
                int got = k.hookAll(c, mn, chain -> {
                    k.hit("sdk " + r[0] + "." + mn + " <- " + r[2]);
                    return result;
                });
                if (got > 0) AdLog.d("sdk hit " + r[0] + "." + mn + " (" + got + " overloads)");
            }
            // 可用性/就绪态一律 false：避免 App 死等广告回调（XLR8 Guard 思路）
            for (final String ready : Rules.SDK_READY_METHODS) {
                k.hookAll(c, ready, chain -> {
                    k.hit("sdk ready=false " + r[0] + "." + ready);
                    return Boolean.FALSE;
                });
            }
        }
        // 广告 SDK 的全屏 Activity：onCreate 之后立刻 finish
        Class<?> act = HookKit.find("android.app.Activity", cl);
        if (act != null) {
            k.hookAll(act, "onCreate",
                    (XposedInterface.Hooker) chain -> {
                        Object r = chain.proceed();
                        try {
                            Object o = chain.getThisObject();
                            if (o instanceof Activity && Matcher.isAdActivity(o.getClass().getName())) {
                                ((Activity) o).finish();
                                k.hit("ad activity finished " + o.getClass().getName());
                            }
                        } catch (Throwable ignored) {}
                        return r;
                    });
        }
        return k.hooks() - before;
    }
}
