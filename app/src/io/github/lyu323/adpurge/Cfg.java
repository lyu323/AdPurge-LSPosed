package io.github.lyu323.adpurge;

import de.robv.android.xposed.XSharedPreferences;

/**
 * Hook 侧配置通道：LSPosed 93+ 的 New XSharedPreferences。
 * 模块设置页以 MODE_WORLD_READABLE 写 config.xml，目标进程用 XSharedPreferences 读。
 * 读不到时退回"自动模式 + 全层开启"的安全默认值，绝不因此崩溃。
 */
public final class Cfg {

    public static final String PKG = "io.github.lyu323.adpurge";
    public static final String PREF = "config";

    public static final String K_MASTER = "enable_master";
    public static final String K_SDK = "enable_sdk";
    public static final String K_VIEW = "enable_view";
    public static final String K_NET = "enable_net";
    public static final String K_SPLASH = "enable_splash";
    public static final String K_SHAKE = "enable_shake";
    public static final String K_TRACKING = "enable_tracking";
    public static final String K_VERBOSE = "verbose";
    public static final String K_MODE = "mode";

    private static XSharedPreferences xsp;
    private static boolean warned;

    private Cfg() {}

    private static XSharedPreferences pref() {
        if (xsp == null) {
            try { xsp = new XSharedPreferences(PKG, PREF); }
            catch (Throwable t) { xsp = null; }
        }
        return xsp;
    }

    private static boolean raw(String key, boolean def) {
        XSharedPreferences p = pref();
        if (p == null) return def;
        try { p.reload(); return p.getBoolean(key, def); }
        catch (Throwable t) { return def; }
    }

    /** 总开关优先：关闭时所有层一律不启用。 */
    public static boolean on(String key, boolean def) {
        if (!raw(K_MASTER, true)) return false;
        return raw(key, def);
    }

    public static String mode() {
        XSharedPreferences p = pref();
        if (p == null) return "auto";
        try {
            p.reload();
            String m = p.getString(K_MODE, "auto");
            return "blacklist".equals(m) || "whitelist".equals(m) ? m : "auto";
        } catch (Throwable t) { return "auto"; }
    }

    public static String appKey(String pkg) {
        return "app_" + pkg.replace('.', '_');
    }

    /** auto=全部；blacklist=勾选的不拦；whitelist=只拦勾选的。 */
    public static boolean enabledFor(String pkg) {
        String m = mode();
        if ("auto".equals(m)) return true;
        boolean checked = raw(appKey(pkg), false);
        return "whitelist".equals(m) ? checked : !checked;
    }

    public static boolean prefReadable() {
        XSharedPreferences p = pref();
        if (p == null) return false;
        try { return p.getAll() != null || p.getBoolean(K_MASTER, true); }
        catch (Throwable t) { return false; }
    }

    public static void warnOnce() {
        if (warned) return;
        warned = true;
        if (!prefReadable()) AdLog.i("配置通道未就绪，使用默认配置（自动模式 / 全层开启）");
    }
}
