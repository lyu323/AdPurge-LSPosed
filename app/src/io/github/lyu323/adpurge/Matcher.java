package io.github.lyu323.adpurge;

import java.lang.reflect.Field;
import java.util.Collections;
import java.util.HashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 纯逻辑匹配层：不依赖 Android / Xposed，可在 JVM 上直接跑单测。
 * v2.2：判定结果缓存（有界，避免每次 hook 调用遍历数百条规则）+ 开屏文案/按钮 id 新判据。
 */
public final class Matcher {

    private static final int CACHE_MAX = 4096;
    private static final Map<String, Boolean> CACHE = new ConcurrentHashMap<>();

    /** v2.4 自定义规则：UI 里可编辑，经 GetConfig / Remote Preferences 下发到 Hook 进程。 */
    private static volatile int customVersion;
    private static volatile Set<String> customDomains = Collections.emptySet();
    private static volatile Set<String> customSkipTexts = Collections.emptySet();
    private static volatile Set<String> customSplashIds = Collections.emptySet();
    private static volatile Set<String> customViewKeywords = Collections.emptySet();
    private static volatile Set<String> customIdKeywords = Collections.emptySet();
    private static volatile Set<String> customSecurityTexts = Collections.emptySet();

    private Matcher() {}

    private static boolean cached(String key, java.util.function.Predicate<String> fn, String v) {
        if (v == null) return false;
        String k = customVersion + key;
        Boolean b = CACHE.get(k);
        if (b != null) return b;
        boolean r = fn.test(v);
        if (CACHE.size() < CACHE_MAX) CACHE.put(k, r);
        return r;
    }

    /** 换行 / 逗号 / 分号分隔；小写归一、去空、限长，避免用户误贴大段文本。 */
    public static Set<String> parseCustom(String raw) {
        Set<String> out = new HashSet<>();
        if (raw == null) return out;
        for (String s : raw.split("[\\n,;，；]+")) {
            String t = s.trim().toLowerCase(Locale.US);
            if (!t.isEmpty() && t.length() <= 120) out.add(t);
        }
        return out;
    }

    /** Cfg 在配置到达时调用；递增版本使判定缓存整体失效。 */
    public static void setCustom(Map<String, Set<String>> m) {
        customDomains = set(m, "custom_domains");
        customSkipTexts = set(m, "custom_skip_texts");
        customSplashIds = set(m, "custom_splash_ids");
        customViewKeywords = set(m, "custom_view_keywords");
        customIdKeywords = set(m, "custom_id_keywords");
        customSecurityTexts = set(m, "custom_security_texts");
        customVersion++;
        CACHE.clear();
    }

    private static Set<String> set(Map<String, Set<String>> m, String k) {
        Set<String> s = m == null ? null : m.get(k);
        return s == null ? Collections.<String>emptySet() : Collections.unmodifiableSet(new HashSet<String>(s));
    }

    public static int customVersion() { return customVersion; }
    public static int customCount() {
        return customDomains.size() + customSkipTexts.size() + customSplashIds.size() +
                customViewKeywords.size() + customIdKeywords.size() + customSecurityTexts.size();
    }
    public static int customDomainCount() { return customDomains.size(); }

    public static void clearCache() { CACHE.clear(); }
    public static int cacheSize() { return CACHE.size(); }

    public static String hostOf(String url) {
        if (url == null) return "";
        String s = url.trim();
        int p = s.indexOf("://");
        if (p >= 0) s = s.substring(p + 3);
        else if (s.startsWith("//")) s = s.substring(2);
        int at = s.lastIndexOf('@');
        if (at >= 0) s = s.substring(at + 1);
        int e = s.length();
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c == '/' || c == '?' || c == '#' || c == '\\' || c == ':') { e = i; break; }
        }
        return s.substring(0, e).toLowerCase(Locale.US);
    }

    private static boolean suffix(String host, String rule) {
        return host.equals(rule) || host.endsWith("." + rule);
    }

    /** 白名单优先：误拦这些域会导致验证/播放器/裂图等基础功能坏掉。 */
    public static boolean isWhitelistedHost(String host) {
        if (host.isEmpty()) return false;
        for (String w : Rules.DOMAIN_WHITELIST) if (suffix(host, w)) return true;
        return false;
    }

    private static boolean adHost(String host, boolean blockTracking) {
        if (host.isEmpty() || isWhitelistedHost(host)) return false;
        for (String d : Rules.AD_DOMAINS) if (suffix(host, d)) return true;
        for (String k : Rules.AD_DOMAIN_KEYWORDS) if (host.contains(k)) return true;
        if (blockTracking) for (String d : Rules.TRACKING_DOMAINS) if (suffix(host, d)) return true;
        for (String d : customDomains) if (suffix(host, d) || host.contains(d)) return true;
        return false;
    }

    public static boolean isAdHost(String host, boolean blockTracking) {
        return cached("h" + (blockTracking ? 1 : 0) + host,
                x -> adHost(x, blockTracking), host);
    }

    public static boolean isAdUrl(String url, boolean blockTracking) {
        return isAdHost(hostOf(url), blockTracking);
    }

    private static boolean adViewClass(String className) {
        if (className == null || className.isEmpty()) return false;
        String s = className.toLowerCase(Locale.US);
        for (String w : Rules.VIEW_WHITELIST) if (s.contains(w.toLowerCase(Locale.US))) return false;
        for (String k : Rules.VIEW_KEYWORDS) if (s.contains(k.toLowerCase(Locale.US))) return true;
        for (String k : customViewKeywords) if (s.contains(k)) return true;
        return false;
    }

    public static boolean isAdViewClass(String className) {
        return cached("v" + className, Matcher::adViewClass, className);
    }

    private static boolean adIdName(String idName) {
        if (idName == null || idName.isEmpty()) return false;
        String s = idName.toLowerCase(Locale.US);
        for (String k : Rules.ID_KEYWORDS) if (s.contains(k)) return true;
        for (String k : customIdKeywords) if (s.contains(k)) return true;
        return s.startsWith("ad_") || s.startsWith("ads_") ||
                s.endsWith("_ad") || s.endsWith("_ads");
    }

    public static boolean isAdIdName(String idName) {
        return cached("i" + idName, Matcher::adIdName, idName);
    }

    /** 开屏"跳过"按钮：字面量 + 数字倒计时 + 英文 Skip。 */
    public static boolean isSkipText(CharSequence t) {
        if (t == null) return false;
        String s = t.toString().trim();
        if (s.isEmpty() || s.length() > 20) return false;
        if (isBasicServiceText(s)) return false;
        for (String k : Rules.SKIP_TEXTS) if (s.contains(k.trim()) || k.trim().contains(s)) return true;
        String low = s.toLowerCase(Locale.US);
        for (String k : customSkipTexts) if (low.contains(k)) return true;
        String l = low.replace(" ", "");
        if (l.startsWith("跳过") || l.startsWith("skip") || l.startsWith("关闭广告")) {
            // 跳过 / 跳过 5 / 跳过广告 5 / Skip Ad 5 / 跳过|5
            if (l.length() <= 12) {
                boolean ok = true;
                for (int i = 0; i < l.length(); i++) {
                    char c = l.charAt(i);
                    if (!Character.isDigit(c) && c != '|' && c != '/' && c != '>' &&
                            c != 's' && c != 'k' && c != 'i' && c != 'p' && c != 'a' && c != 'd' &&
                            c != '广' && c != '告' && c != '跳' && c != '过' && c != '关' && c != '闭' &&
                            c != ' ' && c != '.' && c != '秒') { ok = false; break; }
                }
                if (ok) return true;
            }
        }
        return false;
    }

    /** 开屏跳过按钮的资源 id（GKD 等社区规则里最常见的那一批）。 */
    public static boolean isSplashId(String id) {
        return cached("sid" + id, x -> {
            if (x == null) return false;
            String s = x.toLowerCase(Locale.US);
            for (String k : Rules.SPLASH_IDS) if (s.contains(k.toLowerCase(Locale.US))) return true;
            for (String k : customSplashIds) if (s.contains(k)) return true;
            return false;
        }, id);
    }

    /** "扭一扭 / 摇一摇 / 点击查看更多"等互动广告引导文案。 */
    public static boolean isTwistText(CharSequence t) {
        if (t == null) return false;
        String s = t.toString();
        if (s.length() > 40) return false;
        for (String k : Rules.TWIST_TEXTS) if (s.contains(k)) return true;
        return false;
    }

    /** 登录 / 验证 / 权限 / 协议 / 更新 / 支付等基础服务弹窗一律放行。 */
    public static boolean isBasicServiceText(String s) {
        if (s == null) return false;
        for (String bad : Rules.DIALOG_EXCLUSIONS) if (s.contains(bad)) return true;
        return false;
    }

    /** 弹窗广告：强营销词命中即拦；弱信号要求"推广/活动" + 动作词同时成立。 */
    public static boolean isMarketingText(String s) {
        if (s == null || s.isEmpty()) return false;
        if (isBasicServiceText(s)) return false;
        for (String k : Rules.MARKETING_WORDS) {
            if (s.contains(k)) {
                if ("广告".equals(k) || "推广".equals(k) || "赞助".equals(k) ||
                        "活动".equals(k) || "福利".equals(k)) {
                    if (s.contains("关闭") || s.contains("跳过") || s.contains("立即") ||
                            s.contains("去看看") || s.contains("了解更多") || s.contains("领取")) return true;
                } else return true;
            }
        }
        return false;
    }

    public static boolean isPopupAdText(String s) {
        if (s == null) return false;
        String l = s.toLowerCase(Locale.US);
        for (String k : Rules.POPUP_KEYWORDS) if (l.contains(k.toLowerCase(Locale.US))) return true;
        return false;
    }

    /** 数据层：对象自身带 ad/isAd/feedAd 等字段或类名特征；Map 的 ad 标记键同样命中。 */
    public static boolean isFeedAdObject(Object o) {
        if (o == null) return false;
        if (o instanceof java.util.Map) {
            java.util.Map<?, ?> m = (java.util.Map<?, ?>) o;
            for (Object k : m.keySet()) {
                String n = String.valueOf(k).toLowerCase(Locale.US);
                for (String w : Rules.FEED_KEYWORDS) if (n.contains(w.toLowerCase(Locale.US))) {
                    Object v = m.get(k);
                    if (Boolean.TRUE.equals(v) || "1".equals(String.valueOf(v)) ||
                            "ad".equals(String.valueOf(v)) || "广告".equals(String.valueOf(v))) return true;
                }
            }
            return false;
        }
        if (o instanceof CharSequence) {
            String s = o.toString().toLowerCase(Locale.US);
            return s.contains("\"is_ad\":true") || s.contains("\"ad_type\"") ||
                    s.contains("\"isad\":true") || s.contains("\"ad_flag\"");
        }
        final Class<?> cls = o.getClass();
        return cached("f" + cls.getName(), x -> feedClassHit(cls), cls.getName());
    }

    private static boolean feedClassHit(Class<?> start) {
        String l = start.getName().toLowerCase(Locale.US);
        for (String k : Rules.FEED_KEYWORDS) if (l.contains(k.toLowerCase(Locale.US))) return true;
        try {
            Class<?> c = start;
            int d = 0;
            while (c != null && c != Object.class && d++ < 3) {
                for (Field f : c.getDeclaredFields()) {
                    String n = f.getName().toLowerCase(Locale.US);
                    for (String k : Rules.FEED_KEYWORDS) if (n.contains(k.toLowerCase(Locale.US))) return true;
                }
                c = c.getSuperclass();
            }
        } catch (Throwable ignored) {}
        return false;
    }

    private static boolean adActivity(String className) {
        if (className == null) return false;
        for (String k : Rules.AD_ACTIVITIES) if (className.contains(k)) return true;
        return false;
    }

    public static boolean isAdActivity(String className) {
        return cached("a" + className, Matcher::adActivity, className);
    }

    /** 应用内广告配置键：必须是明确广告键，且排除 adapter/load/version 等基础配置。 */
    public static boolean isPrivacyKey(String key) {
        return cached("pk" + key, x -> {
            if (x == null) return false;
            String s = x.toLowerCase(Locale.US);
            if (!(s.contains("ad") || s.contains("advert") || s.contains("guanggao"))) return false;
            for (String b : Rules.PRIVACY_EXCLUSIONS) if (s.contains(b)) return false;
            for (String k : Rules.PRIVACY_KEYS) if (s.contains(k.toLowerCase(Locale.US))) return true;
            return false;
        }, key);
    }

    /** v2.3 ⑨ 反检测：安全提示页文案 / Activity 类名。 */
    private static boolean securityActivity(String className) {
        if (className == null) return false;
        for (String k : Rules.SECURITY_ACTIVITIES) if (className.contains(k)) return true;
        return false;
    }

    public static boolean isSecurityActivity(String className) {
        return cached("sa" + className, Matcher::securityActivity, className);
    }

    public static boolean isSecurityText(CharSequence t) {
        if (t == null) return false;
        String s = t.toString();
        if (s.isEmpty() || s.length() > 120) return false;
        for (String k : Rules.SECURITY_TEXTS) if (s.contains(k)) return true;
        String l = s.toLowerCase(Locale.US);
        for (String k : customSecurityTexts) if (l.contains(k)) return true;
        return false;
    }

    /** 宿主尝试加载的类是否属于 Xposed/LSPosed 框架痕迹。 */
    private static boolean detectClassName(String name) {
        if (name == null) return false;
        String l = name.toLowerCase(Locale.US);
        for (String k : Rules.DETECT_CLASS_KEYWORDS)
            if (l.contains(k.toLowerCase(Locale.US))) return true;
        return false;
    }

    public static boolean isDetectClassName(String name) {
        return cached("dc" + name, Matcher::detectClassName, name);
    }

    /** 宿主探测的文件路径是否含框架痕迹。 */
    private static boolean detectPath(String path) {
        if (path == null) return false;
        String l = path.toLowerCase(Locale.US);
        for (String k : Rules.DETECT_PATH_KEYWORDS) if (l.contains(k)) return true;
        return false;
    }

    public static boolean isDetectPath(String path) {
        return cached("dp" + path, Matcher::detectPath, path);
    }

    /** 栈帧类名是否暴露框架/注入痕迹，用于 getStackTrace 净化。 */
    public static boolean isFrameworkTrace(String className) {
        if (className == null) return false;
        String l = className.toLowerCase(Locale.US);
        for (String k : Rules.TRACE_KEYWORDS) if (l.contains(k)) return true;
        return false;
    }

    /** 应用列表里需要隐藏的框架/模块/检测工具包名。 */
    public static boolean isFrameworkPackage(String pkg) {
        if (pkg == null) return false;
        String l = pkg.toLowerCase(Locale.US);
        for (String k : Rules.TRACE_KEYWORDS) if (l.contains(k)) return true;
        return l.contains("org.lsposed") || l.contains("de.robv.android.xposed") ||
                l.contains("applistdetector") || l.contains("mahoshojo") ||
                l.contains("memorydetector") || l.equals("io.github.lyu323.adpurge");
    }

    public static String installerFor(String pkg) {
        // 按安装来源白名单返回第一个合法市场包名；由 AntiDetect 在 getInstallerPackageName 上返回
        return Rules.INSTALLER_PACKAGES.length == 0 ? "com.android.vending" : Rules.INSTALLER_PACKAGES[0];
    }

    /** 摇一摇拦截：调用栈含广告 SDK 前缀，或含 ad/splash/twist 类片段。 */
    public static boolean hasAdSdkInStack(StackTraceElement[] st) {
        if (st == null) return false;
        int n = Math.min(st.length, 24);
        for (int i = 0; i < n; i++) {
            String c = st[i].getClassName().toLowerCase(Locale.US);
            for (String p : Rules.SDK_PREFIXES) if (c.startsWith(p)) return true;
            for (String k : Rules.STACK_AD_HINTS) if (c.contains(k)) return true;
        }
        return false;
    }

    public static String stats() {
        return "SDK 规则 " + Rules.sdkCount() + " 组 / 广告域名 " + Rules.domainCount() +
                " 条 / 视图关键字 " + Rules.VIEW_KEYWORDS.length + " 个 / 应用内规则 " +
                Rules.appRuleCount() + " 个 / 推荐应用 " + Rules.scopeCount() + " 个";
    }
}
