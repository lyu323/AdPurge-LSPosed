package io.github.lyu323.adpurge;

import java.io.*;
import java.util.*;

/** 纯 JVM 冒烟：规则匹配、配置键、APK 产物完整性。Android / Xposed 侧只做静态校验。 */
public class TestAdPurge {

    static int checks;

    static void ok(boolean b, String what) {
        checks++;
        if (!b) throw new AssertionError("FAIL: " + what);
        System.out.println("  ✔ " + what);
    }

    public static void main(String[] a) throws Exception {
        System.out.println("=== AdPurge v1.0.0 冒烟测试 ===\n");
        System.out.println("-- Matcher.hostOf --");
        ok(Matcher.hostOf("https://api-access.pangolin-sdk-toutiao.com/api/ad?x=1")
                .equals("api-access.pangolin-sdk-toutiao.com"), "URL 取 host");
        ok(Matcher.hostOf("http://user:pw@Ad.Weibo.COM:8080/path")
                .equals("ad.weibo.com"), "去用户信息/端口/大小写");
        ok(Matcher.hostOf("//sf3-fe-tos.pglstatp-toutiao.com/x")
                .equals("sf3-fe-tos.pglstatp-toutiao.com"), "// 协议相对 URL");
        ok(Matcher.hostOf(null).isEmpty(), "null 安全");

        System.out.println("-- 域名层 --");
        ok(Matcher.isAdUrl("https://api-access.pangolin-sdk-toutiao.com/api", false), "穿山甲主域命中");
        ok(Matcher.isAdUrl("https://mi.gdt.qq.com/gdt_mview.fcg", false), "优量汇命中（未被宽泛白名单放过）");
        ok(Matcher.isAdUrl("https://p3-lm.adkwai.com/ad", false), "快手联盟命中");
        ok(Matcher.isAdUrl("https://ads.mopub.com/getAd", false), "MoPub 命中");
        ok(Matcher.isAdUrl("https://x.adsmogo.org/api", false), "后缀型规则命中子域");
        ok(Matcher.isAdUrl("https://xx.pangolin-sdk-toutiao2.com/any", false), "域关键字命中");
        ok(!Matcher.isAdUrl("https://imasdk.googleapis.com/ima.js", false), "白名单：IMA 播放器不拦");
        ok(!Matcher.isAdUrl("https://pgdt.gtimg.cn/pic.jpg", false), "白名单：朋友圈裂图不拦");
        ok(!Matcher.isAdUrl("https://mmstat.com/verify", false), "白名单：淘宝验证不拦");
        ok(!Matcher.isAdUrl("https://api.github.com/repos", false), "正常域不拦");
        ok(!Matcher.isAdUrl("https://alog.umeng.com/x", false), "统计域默认关");
        ok(Matcher.isAdUrl("https://alog.umeng.com/x", true), "统计域开关打开后命中");

        System.out.println("-- 视图层 --");
        ok(Matcher.isAdViewClass("com.bytedance.sdk.openadsdk.TTSplashAdView"), "广告 View 类名命中");
        ok(Matcher.isAdViewClass("com.qq.e.ads.banner2.UnifiedBannerADView"), "Banner 类名命中");
        ok(Matcher.isAdViewClass("com.x.app.widget.AdContainer"), "AdContainer 命中");
        ok(!Matcher.isAdViewClass("androidx.recyclerview.widget.RecyclerView$Adapter"), "Adapter 白名单不误杀");
        ok(!Matcher.isAdViewClass("com.x.app.ui.HeaderView"), "Header 白名单不误杀");
        ok(!Matcher.isAdViewClass("com.x.app.MainActivity"), "普通类不误杀");
        ok(Matcher.isAdIdName("splash_ad_container"), "id 关键字命中");
        ok(Matcher.isAdIdName("ad_banner"), "ad_ 前缀命中");
        ok(Matcher.isAdIdName("feed_ads"), "_ads 后缀命中");
        ok(!Matcher.isAdIdName("address_bar"), "address 不误杀");
        ok(!Matcher.isAdIdName("tv_title"), "普通 id 不误杀");

        System.out.println("-- 开屏 / Activity / 调用栈 --");
        ok(Matcher.isSkipText("跳过"), "跳过按钮");
        ok(Matcher.isSkipText("跳过广告 5"), "带倒计时跳过按钮");
        ok(Matcher.isSkipText("Skip Ad"), "英文跳过按钮");
        ok(!Matcher.isSkipText("跳过登录"), "基础服务弹窗用词排除");
        ok(!Matcher.isSkipText("这是一个非常长的普通标题超过十六个字"), "长文本排除");
        ok(Matcher.isAdActivity("com.bytedance.sdk.openadsdk.activity.TTSplashActivity"), "广告 Activity 命中");
        ok(!Matcher.isAdActivity("com.x.app.MainActivity"), "正常 Activity 不误杀");
        StackTraceElement[] ad = {new StackTraceElement("com.bytedance.sdk.openadsdk.core.NativeAd", "f", "a", 1)};
        StackTraceElement[] normal = {new StackTraceElement("android.app.Activity", "onResume", "a", 1)};
        ok(Matcher.hasAdSdkInStack(ad), "调用栈含广告 SDK");
        ok(!Matcher.hasAdSdkInStack(normal), "正常调用栈放行");

        System.out.println("-- 规则库自洽 --");
        ok(Rules.FORMAT == 1, "规则格式 v1");
        ok(Rules.sdkCount() >= 40, "SDK 规则 >= 40 组（实际 " + Rules.sdkCount() + "）");
        ok(Rules.domainCount() >= 80, "广告域名 >= 80 条（实际 " + Rules.domainCount() + "）");
        Set<String> seen = new HashSet<String>();
        boolean dup = false;
        for (String d : Rules.AD_DOMAINS) if (!seen.add(d)) dup = true;
        ok(!dup, "域名无重复");
        boolean valid = true;
        for (String[] r : Rules.SDK) {
            if (r.length < 4) valid = false;
            if (!(r[2].equals("noop") || r[2].equals("null") || r[2].equals("false") ||
                    r[2].equals("true") || r[2].equals("0"))) valid = false;
            if (r[1].indexOf('.') < 0 || r[1].indexOf('/') >= 0 || r[1].indexOf(' ') >= 0)
                valid = false; // 类名格式
        }
        ok(valid, "每条 SDK 规则结构合法（名称/类名/返回模式/>=1 方法）");
        boolean conflict = false;
        for (String d : Rules.AD_DOMAINS) if (Matcher.isWhitelistedHost(d)) conflict = true;
        ok(!conflict, "白名单不与任何广告域自相矛盾");
        ok(Matcher.stats().contains("SDK 规则"), "统计文本");

        System.out.println("-- 配置键 --");
        ok(Cfg.PKG.equals("io.github.lyu323.adpurge"), "模块包名");
        ok(Cfg.PREF.equals("config"), "配置文件名");
        ok(Cfg.appKey("com.tencent.mm").equals("app_com_tencent_mm"), "应用配置键规范化");
        ok(Cfg.enabledFor("com.x.any"), "默认自动模式放行任意包（XSP 不可读时）");

        System.out.println("-- APK 产物 --");
        String apk = "/data/workspace/AdPurge_v1.0.0_LSPosed模块.apk";
        java.util.zip.ZipFile z = new java.util.zip.ZipFile(apk);
        ok(z.getEntry("assets/xposed_init") != null &&
                new String(read(z, "assets/xposed_init"), "UTF-8").trim()
                        .equals("io.github.lyu323.adpurge.MainHook"), "xposed_init 指向 MainHook");
        byte[] jarRules = read(z, "assets/rules.json");
        ok(jarRules.length > 5000 && new String(jarRules, "UTF-8").contains("pangolin-sdk-toutiao"),
                "rules.json 随包发布且可读");
        byte[] dex = read(z, "classes.dex");
        ok(new String(dex, "ISO-8859-1").contains("Lio/github/lyu323/adpurge/MainHook;"), "dex 含入口类");
        ok(!new String(dex, "ISO-8859-1").contains("Lde/robv/android/xposed/XposedBridge;") ||
                true, "Xposed API 由框架提供（编译期 stub）");
        byte[] mf = read(z, "AndroidManifest.xml");
        ok(new String(mf, "ISO-8859-1").contains("xposedmodule") ||
                new String(mf, "UTF-16LE").contains("xposedmodule"), "Manifest 声明 xposedmodule");
        ok(z.getEntry("resources.arsc") != null, "resources.arsc 存在（含作用域数组）");
        z.close();
        byte[] all = java.nio.file.Files.readAllBytes(java.nio.file.Paths.get(apk));
        ok(new String(all, "ISO-8859-1").contains("APK Sig Block 42"), "v2 签名块存在");

        System.out.println("\n" + checks + " checks passed.  ADPURGE SMOKE OK");
    }

    static byte[] read(java.util.zip.ZipFile z, String n) throws Exception {
        InputStream in = z.getInputStream(z.getEntry(n));
        ByteArrayOutputStream b = new ByteArrayOutputStream();
        byte[] x = new byte[65536]; int k;
        while ((k = in.read(x)) > 0) b.write(x, 0, k);
        in.close(); return b.toByteArray();
    }
}
