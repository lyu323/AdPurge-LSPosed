package io.github.lyu323.adpurge;

import de.robv.android.xposed.XposedBridge;

/** 统一 TAG，日志在 LSPosed 管理器的「日志」页看，搜索 [AdPurge]。 */
public final class AdLog {
    private static final String TAG = "[AdPurge] ";
    private AdLog() {}

    public static void i(String s) {
        try { XposedBridge.log(TAG + s); } catch (Throwable ignored) {}
    }

    public static void d(String s) {
        if (!Cfg.on(Cfg.K_VERBOSE, false)) return;
        try { XposedBridge.log(TAG + s); } catch (Throwable ignored) {}
    }

    public static void e(String s, Throwable t) {
        try { XposedBridge.log(TAG + s + " " + t); } catch (Throwable ignored) {}
    }
}
