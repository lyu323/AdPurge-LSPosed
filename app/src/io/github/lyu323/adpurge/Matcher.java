package io.github.lyu323.adpurge;

import java.lang.reflect.Field;
import java.util.Locale;

/**
 * 纯逻辑匹配层：不依赖 Android / Xposed，可在 JVM 上直接跑单测。
 * v2：域名 / 视图类名 / 资源 id / 跳过文案 / 调用栈 / 营销文案 / 信息流字段 七类判据。
 */
public final class Matcher {

    private Matcher() {}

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

    public static boolean isAdViewClass(String className) {
        if (className == null || className.isEmpty()) return false;
        String s = className.toLowerCase(Locale.US);
        for (String w : Rules.VIEW_WHITELIST) if (s.contains(w.toLowerCase(Locale.US))) return false;
        for (String k : Rules.VIEW_KEYWORDS) if (s.contains(k.toLowerCase(Locale.US))) return true;
        return false;
    }

    public static boolean isAdIdName(String idName) {
        if (idName == null || idName.isEmpty()) return false;
        String s = idName.toLowerCase(Locale.US);
        for (String k : Rules.ID_KEYWORDS) if (s.contains(k)) return true;
        return s.startsWith("ad_") || s.startsWith("ads_") ||
                s.endsWith("_ad") || s.endsWith("_ads");
    }

    public static boolean isSkipText(CharSequence t) {
        if (t == null) return false;
        String s = t.toString().trim();
        if (s.isEmpty() || s.length() > 16) return false;
        if (isBasicServiceText(s)) return false;
        for (String k : Rules.SKIP_TEXTS) if (s.contains(k.trim()) || k.trim().contains(s)) return true;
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
        String cn = o.getClass().getName().toLowerCase(Locale.US);
        for (String k : Rules.FEED_KEYWORDS) {
            String l = k.toLowerCase(Locale.US);
            if (cn.contains(l)) return true;
        }
        Class<?> c = o.getClass();
        while (c != null && c != Object.class) {
            for (Field f : c.getDeclaredFields()) {
                String n = f.getName().toLowerCase(Locale.US);
                for (String k : Rules.FEED_KEYWORDS) if (n.contains(k.toLowerCase(Locale.US))) return true;
            }
            c = c.getSuperclass();
        }
        return false;
    }

    public static boolean isAdActivity(String className) {
        if (className == null) return false;
        for (String k : Rules.AD_ACTIVITIES) if (className.contains(k)) return true;
        return false;
    }

    /** 摇一摇拦截只在调用栈里出现广告 SDK 前缀时触发。 */
    public static boolean hasAdSdkInStack(StackTraceElement[] st) {
        if (st == null) return false;
        int n = Math.min(st.length, 24);
        for (int i = 0; i < n; i++) {
            String c = st[i].getClassName();
            for (String p : Rules.SDK_PREFIXES) if (c.startsWith(p)) return true;
        }
        return false;
    }

    public static String stats() {
        return "SDK 规则 " + Rules.sdkCount() + " 组 / 广告域名 " + Rules.domainCount() +
                " 条 / 视图关键字 " + Rules.VIEW_KEYWORDS.length + " 个 / 应用内规则 " +
                Rules.appRuleCount() + " 个 / 推荐应用 " + Rules.scopeCount() + " 个";
    }
}
