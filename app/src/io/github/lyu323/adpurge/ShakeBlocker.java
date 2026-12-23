package io.github.lyu323.adpurge;

import android.hardware.SensorManager;

import io.github.libxposed.api.XposedInterface;

/**
 * ⑤ 摇一摇 / 扭一扭（v2.2 重写）：
 *  - 补 hook 真实实现类 {@code android.hardware.SystemSensorManager.registerListenerImpl}
 *    （v2.1 只 hook 抽象 SensorManager.registerListener，很多机型根本没命中 → "没效果"）
 *  - 只在进程启动 12 秒的开屏窗口内做调用栈分析，之后直接放行，不再拖慢计步/横竖屏
 *  - 返回 BLOCK 由 SafeHooker 按 boolean/void 生成安全值
 */
public final class ShakeBlocker {

    private static final long WINDOW_MS = 12000;
    private static final long START = System.currentTimeMillis();

    private ShakeBlocker() {}

    public static int install(final HookKit k, ClassLoader cl) {
        if (!Cfg.on(Cfg.K_SHAKE, true)) return 0;
        int before = k.hooks();
        XposedInterface.Hooker h = chain -> {
            if (!Cfg.on(Cfg.K_SHAKE, true)) return chain.proceed();
            if (System.currentTimeMillis() - START > WINDOW_MS) return chain.proceed();
            try {
                if (Matcher.hasAdSdkInStack(Thread.currentThread().getStackTrace())) {
                    k.hit("shake listener blocked (ad sdk in stack)");
                    return HookKit.BLOCK;
                }
            } catch (Throwable ignored) {}
            return chain.proceed();
        };
        k.hookAll(SensorManager.class, "registerListener", h);
        Class<?> impl = HookKit.find("android.hardware.SystemSensorManager", cl);
        if (impl != null) {
            k.hookAll(impl, "registerListenerImpl", h);
            k.hookAll(impl, "registerListener", h);
        }
        Class<?> legacy = HookKit.find("android.hardware.LegacySensorManager", cl);
        if (legacy != null) k.hookAll(legacy, "registerListener", h);
        return k.hooks() - before;
    }
}
