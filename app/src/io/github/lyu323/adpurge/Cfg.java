package io.github.lyu323.adpurge;

import android.content.SharedPreferences;

import java.util.Map;

import io.github.libxposed.api.XposedModule;

/**
 * Hook 侧配置：Modern API 102 的 Remote Preferences（框架数据库，目标进程只读）+ 本地 Provider 兜底。
 * v2.1：框架 service binder 没送达时，FallbackCfg 从模块 App 的 GetConfig 通道取本地暂存值，
 * 设置页开关依然生效；优先级 = 远端已写入的值 > 本地暂存 > 安全默认值。
 * 不再使用已废弃的 XSharedPreferences。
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

    // v2.1 新增：应用内广告（不止开屏）
    public static final String K_INAPP = "enable_inapp";        // 应用内视图/列表/落地页
    public static final String K_DATA = "enable_data";          // 数据层剔除广告项
    public static final String K_PRIVACY = "enable_privacy";    // 关闭个性化广告开关
    public static final String K_LANDING = "enable_landing";    // 拦广告落地页跳转（默认关）
    public static final String K_TOAST = "enable_toast";        // 广告 Toast / Snackbar
    public static final String K_AGGRESSIVE = "aggressive";    // 激进模式（默认关）
    public static final String K_SAFE_MODE = "safe_mode";      // 安全模式（默认开，v2.2）
    // v2.3：⑨ 反检测层
    public static final String K_ANTIDETECT = "enable_antidetect";   // 反检测总开关（默认开）
    public static final String K_ANTIDETECT_ALL = "antidetect_all";  // 对所有应用启用（默认关，避免高频 hook）
    // v2.4：UI 主题 / 预设 / 自定义规则（前三项仅模块 App 读取，后六项经配置通道下发到 Hook 进程）
    public static final String K_THEME = "ui_theme";
    public static final String K_ACCENT = "ui_accent";
    public static final String K_ANIM = "ui_anim";
    public static final String K_PRESET = "preset";
    public static final String[] CUSTOM_KEYS = {
            "custom_domains", "custom_skip_texts", "custom_splash_ids",
            "custom_view_keywords", "custom_id_keywords", "custom_security_texts"
    };

    private static SharedPreferences prefs;
    private static volatile Map<String, Object> fallback;
    private static volatile boolean profileSafe;
    private static volatile boolean profileOff;
    private static volatile boolean profileHide;
    private static boolean warned;

    private Cfg() {}

    public static void init(XposedModule m) {
        try { prefs = m.getRemotePreferences(GROUP); }
        catch (Throwable t) { prefs = null; }
        applyCustom();
        warnOnce();
    }

    public static void setFallback(Map<String, Object> m) {
        fallback = m;
        applyCustom();
        AdLog.i("配置兜底通道就绪，" + (m == null ? 0 : m.size()) + " 项，自定义规则 " +
                Matcher.customCount() + " 条");
    }

    /** v2.4：把 UI 里编辑的自定义规则推给纯逻辑匹配层（缓存随之失效）。 */
    public static void applyCustom() {
        try {
            Map<String, java.util.Set<String>> m = new java.util.HashMap<>();
            for (String k : CUSTOM_KEYS) {
                Object v = remote(k);
                if (v instanceof String) m.put(k, Matcher.parseCustom((String) v));
            }
            Matcher.setCustom(m);
        } catch (Throwable ignored) {}
    }

    private static Object remote(String key) {
        if (prefs != null) {
            try { if (prefs.contains(key)) return prefs.getAll().get(key); }
            catch (Throwable ignored) {}
        }
        Map<String, Object> f = fallback;
        return f == null ? null : f.get(key);
    }

    private static boolean raw(String key, boolean def) {
        Object v = remote(key);
        return v instanceof Boolean ? (Boolean) v : def;
    }

    private static String rawString(String key, String def) {
        Object v = remote(key);
        return v instanceof String ? (String) v : def;
    }

    public static boolean on(String key, boolean def) {
        if (!raw(K_MASTER, true)) return false;
        return raw(key, def);
    }

    public static boolean aggressive() { return on(K_AGGRESSIVE, false); }

    /** 按应用档位：safe = 只装低风险层；hide = 启用反检测；off = 完全不注入（加固/支付/风控类）。 */
    public static void setProfile(String pkg) {
        profileSafe = false;
        profileOff = false;
        profileHide = false;
        if (pkg == null) return;
        for (String[] p : Rules.APP_PROFILES) {
            if (p[0].equals(pkg)) {
                profileSafe = "safe".equals(p[1]) || "hide".equals(p[1]);
                profileOff = "off".equals(p[1]);
                profileHide = "hide".equals(p[1]);
                return;
            }
        }
    }

    public static boolean safeMode() { return raw(K_SAFE_MODE, true) || profileSafe; }
    public static boolean profileOff() { return profileOff; }

    /** ⑨ 层默认只给 hide 档（已知有完整性/环境检测的 App）装，避免高频 hook 拖慢所有应用。 */
    public static boolean antiDetectEnabled() {
        return on(K_ANTIDETECT, true) && (profileHide || on(K_ANTIDETECT_ALL, false));
    }
    public static String profileOf(String pkg) {
        for (String[] p : Rules.APP_PROFILES) if (p[0].equals(pkg)) return p[1];
        return "auto";
    }

    public static String mode() {
        String m = rawString(K_MODE, "auto");
        return "blacklist".equals(m) || "whitelist".equals(m) ? m : "auto";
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

    public static boolean fallbackReady() { return fallback != null; }

    public static void warnOnce() {
        if (warned) return;
        warned = true;
        if (!prefReadable()) AdLog.i("远程偏好未就绪，等待本地配置兜底通道");
    }
}
