package io.github.lyu323.adpurge;

import android.hardware.SensorManager;

/** ⑤ 摇一摇：只在调用栈含广告 SDK 前缀时拦传感器注册，不影响计步与横竖屏。 */
public final class ShakeBlocker {

    private ShakeBlocker() {}

    public static int install(final HookKit k, ClassLoader cl) {
        if (!Cfg.on(Cfg.K_SHAKE, true)) return 0;
        int before = k.hooks();
        k.hookAll(SensorManager.class, "registerListener", chain -> {
            if (!Cfg.on(Cfg.K_SHAKE, true)) return chain.proceed();
            try {
                if (Matcher.hasAdSdkInStack(Thread.currentThread().getStackTrace())) {
                    k.hit("shake listener blocked (ad sdk in stack)");
                    return Boolean.FALSE;
                }
            } catch (Throwable ignored) {}
            return chain.proceed();
        });
        return k.hooks() - before;
    }
}
