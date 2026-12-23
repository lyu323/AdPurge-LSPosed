package io.github.lyu323.adpurge;

import java.util.Locale;

/**
 * 纯逻辑匹配层：不依赖 Android / Xposed，可在 JVM 上直接跑单测。
 * 三层判据对应上游 MinMinGuard 的三种 blocking 策略，再加一层网络域名判据。
 */
public final class Matcher {

    private Matcher() {}

    /** 从 URL 里取 host（小写，去端口/路径），不是合法 URL 时返回空串。 */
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

    public static boolean isAdHost(String host, boolean blockTracking) {
        if (host.isEmpty() || isWhitelistedHost(host)) return false;
        for (String d : Rules.AD_DOMAINS) if (suffix(host, d)) return true;
        for (String k : Rules.AD_DOMAIN_KEYWORDS) if (host.contains(k)) return true;
        if (blockTracking) for (String d : Rules.TRACKING_DOMAINS) if (suffix(host, d)) return true;
        return false;
    }

    public static boolean isAdUrl(String url, boolean blockTracking) {
        return isAdHost(hostOf(url), blockTracking);
    }

    /** 视图类名：命中广告关键字且不含白名单片段（Adapter/Shadow/Header...）。 */
    public static boolean isAdViewClass(String className) {
        if (className == null || className.isEmpty()) return false;
        String s = className.toLowerCase(Locale.US);
        for (String w : Rules.VIEW_WHITELIST) if (s.contains(w.toLowerCase(Locale.US))) return false;
        for (String k : Rules.VIEW_KEYWORDS) if (s.contains(k.toLowerCase(Locale.US))) return true;
        return false;
    }

    /** 资源 id 名：id_keywords 子串 + ad_/ads_ 前缀、_ad/_ads 后缀。 */
    public static boolean isAdIdName(String idName) {
        if (idName == null || idName.isEmpty()) return false;
        String s = idName.toLowerCase(Locale.US);
        for (String k : Rules.ID_KEYWORDS) if (s.contains(k)) return true;
        return s.startsWith("ad_") || s.startsWith("ads_") ||
                s.endsWith("_ad") || s.endsWith("_ads");
    }

    /** 跳过按钮文案：短文本 + 跳过类词，排除基础服务弹窗用词。 */
    public static boolean isSkipText(CharSequence t) {
        if (t == null) return false;
        String s = t.toString().trim();
        if (s.isEmpty() || s.length() > 16) return false;
        for (String bad : new String[]{"登录", "验证", "支付", "更新", "协议", "权限", "确定", "取消", "下一步"})
            if (s.contains(bad)) return false;
        for (String k : Rules.SKIP_TEXTS) if (s.contains(k.trim()) || k.trim().contains(s)) return true;
        return false;
    }

    public static boolean isAdActivity(String className) {
        if (className == null) return false;
        for (String k : Rules.AD_ACTIVITIES) if (className.contains(k)) return true;
        return false;
    }

    /** 摇一摇拦截只在调用栈里出现广告 SDK 前缀时触发，不影响计步/横竖屏。 */
    public static boolean hasAdSdkInStack(StackTraceElement[] st) {
        if (st == null) return false;
        int n = Math.min(st.length, 24);
        for (int i = 0; i < n; i++) {
            String c = st[i].getClassName();
            for (String p : Rules.SDK_PREFIXES) if (c.startsWith(p)) return true;
        }
        return false;
    }

    /** 规则表统计，设置页展示用。 */
    public static String stats() {
        return "SDK 规则 " + Rules.sdkCount() + " 组 / 广告域名 " + Rules.domainCount() +
                " 条 / 视图关键字 " + Rules.VIEW_KEYWORDS.length + " 个 / 跳过文案 " +
                Rules.SKIP_TEXTS.length + " 条";
    }
}
