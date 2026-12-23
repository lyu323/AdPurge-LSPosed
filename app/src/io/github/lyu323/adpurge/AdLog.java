package io.github.lyu323.adpurge;

import android.util.Log;

import io.github.libxposed.api.XposedModule;

/** 统一 TAG，日志在 LSPosed 管理器的「日志」页看，搜索 [AdPurge]。 */
public final class AdLog {
    private static final String TAG = "[AdPurge] ";
    private static XposedModule m;
    private AdLog() {}

    public static void init(XposedModule x) { m = x; }

    public static void i(String s) {
        try { if (m != null) m.log(Log.INFO, TAG, s); } catch (Throwable ignored) {}
    }

    public static void d(String s) {
        if (!Cfg.on(Cfg.K_VERBOSE, false)) return;
        try { if (m != null) m.log(Log.DEBUG, TAG, s); } catch (Throwable ignored) {}
    }

    public static void e(String s, Throwable t) {
        try { if (m != null) m.log(Log.ERROR, TAG, s, t); } catch (Throwable ignored) {}
    }
}
