package io.github.lyu323.adpurge;

import android.content.SharedPreferences;

import io.github.libxposed.api.XposedModule;

/**
 * Hook 侧配置：Modern API 102 的 Remote Preferences（框架数据库，目标进程只读）。
 * 设置页通过 libxposed service 写同一 group；读不到时退回"自动模式 + 全层开启"的安全默认值。
 * 不再使用已废弃的 XSharedPreferences —— 这正是迁移到现代 API 要修掉的东西。
 */
public final class Cfg {

    public static final String PKG = "io.github.lyu323.adpurge";
    public static final String GROUP = "config";

    public static final String K_MASTER = "enable_master";
    public static final String K_SDK = "enable_sdk";
    public static final String K_VIEW = "enable_view";
    public static final String K_NET = "enable_net";
    public static final String K_SPLASH = "enable_splash";
    public static final String K_SHAKE = "enable_shake";
    public static final String K_DIALOG = "enable_dialog";
    public static final String K_FEED = "enable_feed";
    public static final String K_TRACKING = "enable_tracking";
    public static final String K_VERBOSE = "verbose";
    public static final String K_MODE = "mode";

    private static SharedPreferences prefs;
    private static boolean warned;

    private Cfg() {}

    public static void init(XposedModule m) {
        try { prefs = m.getRemotePreferences(GROUP); }
        catch (Throwable t) { prefs = null; }
        warnOnce();
    }

    private static boolean raw(String key, boolean def) {
        if (prefs == null) return def;
        try { return prefs.getBoolean(key, def); }
        catch (Throwable t) { return def; }
    }

    public static boolean on(String key, boolean def) {
        if (!raw(K_MASTER, true)) return false;
        return raw(key, def);
    }

    public static String mode() {
        if (prefs == null) return "auto";
        try {
            String m = prefs.getString(K_MODE, "auto");
            return "blacklist".equals(m) || "whitelist".equals(m) ? m : "auto";
        } catch (Throwable t) { return "auto"; }
    }

    public static String appKey(String pkg) { return "app_" + pkg.replace('.', '_'); }

    public static boolean enabledFor(String pkg) {
        String m = mode();
        if ("auto".equals(m)) return true;
        boolean checked = raw(appKey(pkg), false);
        return "whitelist".equals(m) ? checked : !checked;
    }

    public static boolean prefReadable() {
        if (prefs == null) return false;
        try { return prefs.getAll() != null; } catch (Throwable t) { return false; }
    }

    public static void warnOnce() {
        if (warned) return;
        warned = true;
        if (!prefReadable()) AdLog.i("远程偏好未就绪，使用默认配置（自动模式 / 全层开启）");
    }
}
