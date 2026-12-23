package io.github.lyu323.adpurge;

import java.io.*;
import java.util.*;
import java.util.zip.ZipFile;

/** v2 纯 JVM 冒烟：规则匹配、配置键、Modern 三件套与零 legacy 标记、APK 产物。 */
public class TestAdPurge {

    static int checks;
    static void ok(boolean b, String what) {
        checks++;
        if (!b) throw new AssertionError("FAIL: " + what);
        System.out.println("  ✔ " + what);
    }

    static class AdItem { boolean is_ad; String ad_type; }
    static class NormalItem { String title; long id; }

    public static void main(String[] a) throws Exception {
        final String APK = "/data/workspace/adpurge_repo/dist/AdPurge_v2.1.0_Modern_API102.apk";
        System.out.println("=== AdPurge v2.1.0 (Modern API 102) 冒烟测试 ===\n");

        System.out.println("-- 域名层 --");
        ok(Matcher.hostOf("https://api-access.pangolin-sdk-toutiao.com/api?x=1")
                .equals("api-access.pangolin-sdk-toutiao.com"), "URL 取 host");
        ok(Matcher.hostOf("http://user:pw@Ad.Weibo.COM:8080/path").equals("ad.weibo.com"),
                "去用户信息/端口/大小写");
        ok(Matcher.isAdUrl("https://api-access.pangolin-sdk-toutiao.com/api", false), "穿山甲主域");
        ok(Matcher.isAdUrl("https://mi.gdt.qq.com/gdt_mview.fcg", false), "优量汇（未被宽泛白名单放过）");
        ok(Matcher.isAdUrl("https://p3-lm.adkwai.com/ad", false), "快手联盟");
        ok(Matcher.isAdUrl("https://x.adsmogo.org/api", false), "后缀型子域");
        ok(Matcher.isAdUrl("https://xx.pangolin-sdk-toutiao2.com/any", false), "域关键字");
        ok(!Matcher.isAdUrl("https://imasdk.googleapis.com/ima.js", false), "白名单：IMA 播放器");
        ok(!Matcher.isAdUrl("https://pgdt.gtimg.cn/pic.jpg", false), "白名单：朋友圈裂图");
        ok(!Matcher.isAdUrl("https://mmstat.com/verify", false), "白名单：淘宝验证");
        ok(!Matcher.isAdUrl("https://api.github.com/repos", false), "正常域不拦");
        ok(!Matcher.isAdUrl("https://alog.umeng.com/x", false), "统计域默认关");
        ok(Matcher.isAdUrl("https://alog.umeng.com/x", true), "统计域开关打开后命中");

        System.out.println("-- 视图 / id / 文案 --");
        ok(Matcher.isAdViewClass("com.bytedance.sdk.openadsdk.TTSplashAdView"), "广告 View 类名");
        ok(Matcher.isAdViewClass("com.qq.e.ads.banner2.UnifiedBannerADView"), "Banner 类名大小写不敏感");
        ok(Matcher.isAdViewClass("com.x.app.widget.AdContainer"), "AdContainer");
        ok(Matcher.isAdViewClass("com.x.app.widget.PromotionCard"), "v2 视图关键字 PromotionCard");
        ok(!Matcher.isAdViewClass("androidx.recyclerview.widget.RecyclerView$Adapter"), "Adapter 白名单");
        ok(!Matcher.isAdViewClass("com.x.app.ui.HeaderView"), "Header 白名单");
        ok(Matcher.isAdIdName("splash_ad_container"), "id 关键字");
        ok(Matcher.isAdIdName("ad_countdown"), "v2 id 关键字");
        ok(Matcher.isAdIdName("feed_ads"), "_ads 后缀");
        ok(!Matcher.isAdIdName("address_bar"), "address 不误杀");
        ok(Matcher.isSkipText("跳过"), "跳过按钮");
        ok(Matcher.isSkipText("Skip Ads"), "v2 英文跳过文案");
        ok(!Matcher.isSkipText("跳过登录"), "基础服务词排除");
        ok(!Matcher.isSkipText("这是一个非常长的普通标题超过十六个字"), "长文本排除");
        ok(Matcher.isAdActivity("com.bytedance.sdk.openadsdk.activity.TTSplashActivity"), "广告 Activity");
        ok(!Matcher.isAdActivity("com.x.app.MainActivity"), "正常 Activity");

        System.out.println("-- v2 新增：营销词 / 弹窗 / 信息流 / 调用栈 --");
        ok(Matcher.isMarketingText("限时秒杀 立即抢购"), "强营销词命中");
        ok(Matcher.isMarketingText("广告 立即去看看"), "弱信号 + 动作词命中");
        ok(!Matcher.isMarketingText("请完成登录验证"), "基础服务弹窗放行");
        ok(!Matcher.isMarketingText("确定要删除这条记录吗"), "删除确认放行");
        ok(Matcher.isBasicServiceText("需要存储权限"), "基础服务词判定");
        ok(Matcher.isPopupAdText("Splash Promo"), "popup 关键字");
        ok(!Matcher.isPopupAdText("消息列表"), "普通文本");
        ok(Matcher.isFeedAdObject(new AdItem()), "信息流 ad 字段对象命中");
        ok(!Matcher.isFeedAdObject(new NormalItem()), "普通信息流对象放行");
        Map<String,Object> adMap = new HashMap<>(); adMap.put("is_ad", Boolean.TRUE); adMap.put("title", "广告");
        Map<String,Object> okMap = new HashMap<>(); okMap.put("title", "正常帖子");
        ok(Matcher.isFeedAdObject(adMap), "Map 带 is_ad=true 命中（应用内数据层）");
        ok(!Matcher.isFeedAdObject(okMap), "普通 Map 放行");
        ok(Matcher.isFeedAdObject("{\"is_ad\":true}"), "JSON 串 ad 标记命中");
        StackTraceElement[] ad = {new StackTraceElement("com.bytedance.sdk.openadsdk.core.NativeAd", "f", "a", 1)};
        StackTraceElement[] normal = {new StackTraceElement("android.app.Activity", "onResume", "a", 1)};
        ok(Matcher.hasAdSdkInStack(ad), "调用栈含广告 SDK");
        ok(!Matcher.hasAdSdkInStack(normal), "正常调用栈放行");

        System.out.println("-- 规则库自洽 --");
        ok(Rules.FORMAT == 3 && "2.1.0".equals(Rules.VERSION), "规则格式 v3");
        ok(Rules.sdkCount() >= 160, "SDK 规则 >= 160 组（实际 " + Rules.sdkCount() + "）");
        ok(Rules.domainCount() >= 290, "广告域名 >= 290 条（实际 " + Rules.domainCount() + "）");
        ok(Rules.scopeCount() >= 330, "推荐应用 >= 330 个（实际 " + Rules.scopeCount() + "）");
        ok(Rules.SDK_PREFIXES.length >= 45 && Rules.VIEW_KEYWORDS.length >= 110, "前缀/视图关键字规模");
        ok(Rules.PRIVACY_KEYS.length >= 30, "应用内广告开关键 >= 30（实际 " + Rules.PRIVACY_KEYS.length + "）");
        ok(Rules.APP_RULES.length >= 15, "按应用定制规则 >= 15 个（实际 " + Rules.APP_RULES.length + "）");
        ok(Rules.INAPP_VIEW_KEYWORDS.length >= 10, "应用内广告位关键字规模");
        ok(Rules.MARKETING_WORDS.length >= 25 && Rules.SDK_READY_METHODS.length >= 10, "营销词/就绪方法规模");
        Set<String> seen = new HashSet<String>();
        boolean dup = false, conflict = false, valid = true;
        for (String d : Rules.AD_DOMAINS) { if (!seen.add(d)) dup = true; if (Matcher.isWhitelistedHost(d)) conflict = true; }
        for (String[] r : Rules.SDK) {
            if (r.length < 4) valid = false;
            if (!(r[2].equals("noop") || r[2].equals("null") || r[2].equals("false") ||
                    r[2].equals("true") || r[2].equals("0"))) valid = false;
            if (r[1].indexOf('.') < 0 || r[1].indexOf(' ') >= 0) valid = false;
        }
        ok(!dup, "域名无重复");
        ok(!conflict, "白名单不与任何广告域自相矛盾");
        ok(valid, "每条 SDK 规则结构合法");
        ok(Matcher.stats().contains("API") || Matcher.stats().contains("SDK"), "统计文本");
        ok(Cfg.GROUP.equals("config") && Cfg.PKG.equals("io.github.lyu323.adpurge"), "配置 group / 包名");
        ok(Cfg.appKey("com.tencent.mm").equals("app_com_tencent_mm"), "应用配置键规范化");
        ok(Cfg.enabledFor("com.x.any"), "默认自动模式放行任意包（远程偏好不可读时）");

        System.out.println("-- APK：Modern 三件套 / 零 legacy --");
        ZipFile z = new ZipFile(APK);
        ok(z.getEntry("META-INF/xposed/java_init.list") != null &&
                new String(read(z, "META-INF/xposed/java_init.list"), "UTF-8").trim()
                        .equals("io.github.lyu323.adpurge.ModernEntry"), "java_init.list 指向 ModernEntry");
        String prop = new String(read(z, "META-INF/xposed/module.prop"), "UTF-8");
        ok(prop.contains("minApiVersion=101") && prop.contains("targetApiVersion=102"), "module.prop min101/target102");
        ok(prop.contains("staticScope=false") && prop.contains("exceptionMode=protective"), "module.prop 可扩作用域/保护模式");
        List<String> scope = Arrays.asList(new String(read(z, "META-INF/xposed/scope.list"), "UTF-8")
                .trim().split("\\r?\\n"));
        ok(scope.size() >= 330 && scope.size() == new HashSet<String>(scope).size(),
                "scope.list " + scope.size() + " 个且不重复");
        ok(scope.contains("io.github.lyu323.adpurge") && scope.contains("com.tencent.mm") &&
                scope.contains("com.ss.android.ugc.aweme"), "scope.list 含模块自身与常见应用");
        ok(z.getEntry("assets/xposed_init") == null, "ZERO legacy：没有 assets/xposed_init");
        byte[] mf = read(z, "AndroidManifest.xml");
        String mfText = new String(mf, "ISO-8859-1") + new String(mf, "UTF-16LE");
        ok(!mfText.contains("xposedmodule") && !mfText.contains("xposeddescription") &&
                !mfText.contains("xposedminversion") && !mfText.contains("xposedscope") &&
                !mfText.contains("xposedsharedprefs"), "ZERO legacy：Manifest 无任何 xposed* meta-data");
        ok(mfText.contains("directBootAware"), "XposedService Provider 声明 directBootAware（对齐官方）");
        ok(mfText.contains("XposedProvider") && mfText.contains("XposedService"), "声明 service Provider");
        byte[] rules = read(z, "assets/rules.json");
        String rulesText = new String(rules, "UTF-8");
        ok(rules.length > 25000 && rulesText.contains("pangolin-sdk-toutiao"),
                "rules.json 随包发布且可读");
        ok(rulesText.contains("privacy_keys") && rulesText.contains("app_rules") &&
                rulesText.contains("\"version\": \"2.1.0\""), "规则含应用内开关键与按应用定制");
        byte[] dex = read(z, "classes.dex");
        String dexText = new String(dex, "ISO-8859-1");
        ok(dexText.contains("Lio/github/lyu323/adpurge/ModernEntry;"), "dex 含 ModernEntry");
        ok(!dexText.contains("Lde/robv/android/xposed/XposedBridge;") ||
                !dexText.contains("Lio/github/lyu323/adpurge/MainHook;"), "dex 不含 legacy 入口类");
        for (String c : new String[]{"InAppBlocker", "FallbackCfg", "LocalCfg", "ModernEntry"})
            ok(dexText.contains("Lio/github/lyu323/adpurge/" + c + ";"), "dex 含 " + c);
        ok(z.getEntry("resources.arsc") != null, "resources.arsc 存在");
        for (String s : new String[]{"install begin pkg=", "install done pkg=", "[AdPurge] ",
                "getRemotePreferences", "updateRemotePreferences", "GetConfig", "enable_dialog",
                "enable_inapp", "enable_data", "enable_privacy", "app-specific ",
                "XposedProvider: binder received",
                "com.bytedance.sdk.openadsdk.TTAdSdk", "api-access.pangolin-sdk-toutiao.com"})
            ok(dexText.contains(s), "dex 字符串 " + s);
        z.close();
        byte[] all = java.nio.file.Files.readAllBytes(java.nio.file.Paths.get(APK));
        ok(new String(all, "ISO-8859-1").contains("APK Sig Block 42"), "v2 签名块存在");

        System.out.println("\n" + checks + " checks passed.  ADPURGE v2 SMOKE OK");
    }

    static byte[] read(ZipFile z, String n) throws Exception {
        InputStream in = z.getInputStream(z.getEntry(n));
        ByteArrayOutputStream b = new ByteArrayOutputStream();
        byte[] x = new byte[65536]; int k;
        while ((k = in.read(x)) > 0) b.write(x, 0, k);
        in.close(); return b.toByteArray();
    }
}
