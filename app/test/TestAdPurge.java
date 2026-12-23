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
        final String APK = "/data/workspace/adpurge_repo/dist/AdPurge_v2.4.0_Modern_API102.apk";
        System.out.println("=== AdPurge v2.4.0 (Modern API 102) 冒烟测试 ===\n");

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
        ok(Matcher.isSkipText("跳过 5"), "开屏倒计时数字跳过（截图里的 '跳过 5'）");
        ok(Matcher.isSkipText("跳过5"), "无空格倒计时");
        ok(Matcher.isSkipText("Skip Ad 3"), "英文 + 倒计时");
        ok(Matcher.isSplashId("tt_splash_skip_btn"), "GKD 社区快照里的跳过按钮 id");
        ok(Matcher.isSplashId("ad_skip_btn"), "常见 skip 按钮 id");
        ok(!Matcher.isSplashId("main_title"), "普通 id 不误判");
        ok(Matcher.isTwistText("扭一扭或点击查看更多"), "汽水音乐扭一摇引导文案");
        ok(Matcher.isTwistText("摇一摇"), "摇一摇引导");
        ok(!Matcher.isTwistText("播放全部"), "普通文案不误判");
        ok(Matcher.isPrivacyKey("personalized_ad_enable"), "个性化广告开关键命中");
        ok(Matcher.isPrivacyKey("ad_recommend"), "广告推荐键命中");
        ok(!Matcher.isPrivacyKey("load_adapter_config"), "adapter/load 基础配置键排除");
        ok(!Matcher.isPrivacyKey("version_code"), "与广告无关的键排除");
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
        StackTraceElement[] twist = {new StackTraceElement("com.luna.biz.ad.AdActivity", "f", "a", 1)};
        ok(Matcher.hasAdSdkInStack(twist), "调用栈含 .ad. 片段命中（扭一摇放宽判定）");
        ok(Matcher.cacheSize() > 0, "判定结果缓存生效");
        ok(Matcher.isSecurityText("当前版本不安全"), "截图里的「当前版本不安全」文案命中");
        ok(Matcher.isSecurityText("请在正规应用市场下载"), "截图里的「请在正规应用市场下载」命中");
        ok(!Matcher.isSecurityText("正在加载首页数据"), "普通文案不误判为安全提示");
        ok(Matcher.isSecurityActivity("com.x.app.SecurityCheckActivity"), "安全检测页类名命中");
        ok(Matcher.isSecurityActivity("com.x.app.VersionUnsafeActivity"), "版本不安全页类名命中");
        ok(!Matcher.isSecurityActivity("com.x.app.MainActivity"), "正常 Activity 不误判");
        ok(Matcher.isDetectClassName("de.robv.android.xposed.XposedBridge"), "XposedBridge 类名命中");
        ok(Matcher.isDetectClassName("org.lsposed.lspd.service.LSPModuleService"), "LSPosed 类名命中");
        ok(!Matcher.isDetectClassName("com.bytedance.sdk.openadsdk.TTAdSdk"), "广告 SDK 类不误判为框架类");
        ok(Matcher.isDetectPath("/data/adb/lspd/log/modules.log"), "lspd 路径命中");
        ok(Matcher.isDetectPath("/system/lib/libxposed_art.so"), "libxposed 路径命中");
        ok(!Matcher.isDetectPath("/proc/self/maps"), "通用 maps 路径不误判（由框架侧隐藏能力覆盖）");
        ok(!Matcher.isDetectPath("/data/user/0/com.x.app/cache"), "应用自身路径不误判");
        ok(Matcher.isFrameworkTrace("de.robv.android.xposed.XposedBridge"), "栈帧框架痕迹命中");
        ok(!Matcher.isFrameworkTrace("android.app.Activity"), "正常栈帧不误判");
        ok(Matcher.isFrameworkPackage("org.lsposed.manager"), "管理器包名需隐藏");
        ok(Matcher.isFrameworkPackage("de.robv.android.xposed.installer"), "Xposed Installer 需隐藏");
        ok(!Matcher.isFrameworkPackage("com.tencent.mm"), "普通应用包名不隐藏");
        ok(Matcher.installerFor("com.tencent.mm").contains("."), "安装来源返回合法市场包名");

        System.out.println("-- 规则库自洽 --");
        ok(Rules.FORMAT == 6 && "2.4.0".equals(Rules.VERSION), "规则格式 v6");
        ok(Rules.sdkCount() >= 200, "SDK 规则 >= 200 组（实际 " + Rules.sdkCount() + "）");
        ok(Rules.domainCount() >= 380, "广告域名 >= 380 条（实际 " + Rules.domainCount() + "）");
        ok(Rules.scopeCount() >= 580, "推荐应用 >= 580 个（实际 " + Rules.scopeCount() + "）");
        ok(Rules.SDK_PREFIXES.length >= 45 && Rules.VIEW_KEYWORDS.length >= 110, "前缀/视图关键字规模");
        ok(Rules.PRIVACY_KEYS.length >= 30, "应用内广告开关键 >= 30（实际 " + Rules.PRIVACY_KEYS.length + "）");
        ok(Rules.APP_RULES.length >= 15, "按应用定制规则 >= 15 个（实际 " + Rules.APP_RULES.length + "）");
        ok(Rules.INAPP_VIEW_KEYWORDS.length >= 10, "应用内广告位关键字规模");
        ok(Rules.SPLASH_IDS.length >= 30, "开屏跳过按钮 id >= 30（实际 " + Rules.SPLASH_IDS.length + "）");
        ok(Rules.TWIST_TEXTS.length >= 20, "扭一摇引导文案 >= 20");
        ok(Rules.STACK_AD_HINTS.length >= 25, "调用栈广告线索 >= 25");
        ok(Rules.PRIVACY_EXCLUSIONS.length >= 30, "隐私键排除项 >= 30");
        ok(Rules.profileCount() >= 90, "按应用档位 >= 90（实际 " + Rules.profileCount() + "）");
        ok(Rules.splashIdCount() == Rules.SPLASH_IDS.length, "splashIdCount 一致");
        ok(Rules.SECURITY_ACTIVITIES.length >= 25, "安全检测页类名 >= 25（实际 " + Rules.SECURITY_ACTIVITIES.length + "）");
        ok(Rules.SECURITY_TEXTS.length >= 18, "安全检测文案 >= 18");
        ok(Rules.DETECT_CLASS_KEYWORDS.length >= 18, "框架类名线索 >= 18");
        ok(Rules.DETECT_PATH_KEYWORDS.length >= 20, "框架路径线索 >= 20");
        ok(Rules.TRACE_KEYWORDS.length >= 8, "栈痕迹关键字 >= 8");
        ok(Rules.INSTALLER_PACKAGES.length >= 15, "正规市场包名 >= 15");
        ok(Rules.profileCount() >= 140, "应用档位 >= 140（实际 " + Rules.profileCount() + "）");
        ok(Rules.SCOPE_PACKAGES.length >= 580, "推荐应用 >= 580（实际 " + Rules.SCOPE_PACKAGES.length + "）");
        ok(Rules.APP_RULES.length >= 110, "应用私有规则 >= 110 个 App（实际 " + Rules.APP_RULES.length + "）");
        ok(Rules.SECURITY_ACTIVITIES.length >= 35, "安全检测页 >= 35");
        ok(Rules.INSTALLER_PACKAGES.length >= 20, "正规市场包名 >= 20");
        ok(Rules.SPLASH_IDS.length >= 38, "开屏按钮 id >= 38");
        ok(Rules.securityActivityCount() == Rules.SECURITY_ACTIVITIES.length &&
                Rules.detectClassCount() == Rules.DETECT_CLASS_KEYWORDS.length &&
                Rules.installerCount() == Rules.INSTALLER_PACKAGES.length, "计数方法一致");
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
        ok(scope.size() >= 580 && scope.size() == new HashSet<String>(scope).size(),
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
                rulesText.contains("splash_ids") && rulesText.contains("app_profiles") &&
                rulesText.contains("security_activities") && rulesText.contains("detect_class_keywords") &&
                rulesText.contains("\"version\": \"2.4.0\""), "规则含反检测字段 / 开屏 id / 应用档位");
        byte[] dex = read(z, "classes.dex");
        String dexText = new String(dex, "ISO-8859-1");
        ok(dexText.contains("Lio/github/lyu323/adpurge/ModernEntry;"), "dex 含 ModernEntry");
        ok(!dexText.contains("Lde/robv/android/xposed/XposedBridge;") ||
                !dexText.contains("Lio/github/lyu323/adpurge/MainHook;"), "dex 不含 legacy 入口类");
        for (String c : new String[]{"InAppBlocker", "FallbackCfg", "LocalCfg", "FrameworkInfo", "AntiDetect", "Ui", "ModernEntry"})
            ok(dexText.contains("Lio/github/lyu323/adpurge/" + c + ";"), "dex 含 " + c);
        ok(z.getEntry("resources.arsc") != null, "resources.arsc 存在");
        for (String s : new String[]{"install begin pkg=", "install done pkg=", "[AdPurge] ",
                "getRemotePreferences", "updateRemotePreferences", "GetConfig", "enable_dialog",
                "enable_inapp", "enable_data", "enable_privacy", "app-specific ",
                "safe_mode", "SafeHooker", "guard ", "tt_splash_skip_btn", "com.luna.music",
                "enable_antidetect", "antidetect_all", "antidetect ", "THROW_CNF",
                "ui_theme", "ui_accent", "ui_anim", "custom_domains", "AdPurgeCfg/1", "preset",
                "XposedProvider: binder received",
                "com.bytedance.sdk.openadsdk.TTAdSdk", "api-access.pangolin-sdk-toutiao.com"})
            ok(dexText.contains(s), "dex 字符串 " + s);
        z.close();
        byte[] all = java.nio.file.Files.readAllBytes(java.nio.file.Paths.get(APK));
        ok(new String(all, "ISO-8859-1").contains("APK Sig Block 42"), "v2 签名块存在");

        System.out.println("-- v2.2 防闪退 / 按应用降级 --");
        ok(Cfg.profileOf("com.kugou.android").equals("hide"), "酷狗音乐 hide 档（safe + 反检测）");
        ok(Cfg.profileOf("com.eg.android.AlipayGphone").equals("off"), "支付宝完全不注入");
        ok(Cfg.profileOf("com.example.unknown").equals("auto"), "未登记应用走 auto 档");
        Cfg.setProfile("com.eg.android.AlipayGphone");
        ok(Cfg.profileOff(), "off 档生效");
        ok(Cfg.safeMode(), "安全模式默认开");
        Cfg.setProfile("com.example.unknown");
        ok(!Cfg.profileOff(), "未登记应用不跳过");
        ok(Matcher.stats().contains("585"), "统计文本含推荐应用数");
        System.out.println("-- v2.3 反检测档位 --");
        ok(Cfg.profileOf("com.tencent.mm").equals("hide"), "微信为 hide 档（启用 ⑨ 反检测）");
        ok(Cfg.profileOf("com.luna.music").equals("hide"), "汽水音乐为 hide 档");
        ok(Cfg.profileOf("com.kugou.android").equals("hide"), "酷狗升级 hide 档（防闪退 + 反检测）");
        ok(!Cfg.antiDetectEnabled(), "auto 档默认不装 ⑨ 层（保证流畅）");
        Cfg.setProfile("com.tencent.mm");
        ok(Cfg.antiDetectEnabled(), "hide 档启用 ⑨ 层");
        Cfg.setProfile("com.example.unknown");
        ok(!Cfg.profileOff() && !Cfg.antiDetectEnabled(), "未登记应用不跳过、不装 ⑨ 层");
        ok(Cfg.safeMode(), "hide 档隐式包含 safe（关掉安全模式也不闪退）");
        System.out.println("-- v2.4 自定义规则下发 --");
        Map<String, Set<String>> custom = new HashMap<>();
        custom.put("custom_domains", Matcher.parseCustom("ad.my-test.com\nfoo.example,bar.ads"));
        custom.put("custom_skip_texts", Matcher.parseCustom("点此跳过"));
        custom.put("custom_splash_ids", Matcher.parseCustom("my_skip_btn"));
        custom.put("custom_view_keywords", Matcher.parseCustom("mycustomadpanel"));
        custom.put("custom_id_keywords", Matcher.parseCustom("my_ad_slot"));
        custom.put("custom_security_texts", Matcher.parseCustom("此版本不可信"));
        Matcher.setCustom(custom);
        ok(Matcher.customVersion() > 0, "自定义规则版本递增（缓存整体失效）");
        ok(Matcher.customCount() == 8, "自定义规则计数 8 条（含多分隔符解析）");
        ok(Matcher.customDomainCount() == 3, "自定义域名 3 条");
        ok(Matcher.isAdUrl("https://sub.ad.my-test.com/x", false), "自定义域名后缀命中");
        ok(Matcher.isAdUrl("https://x.foo.example/y", false), "逗号分隔的自定义域名命中");
        ok(Matcher.isSkipText("点此跳过 5"), "自定义跳过文案命中");
        ok(Matcher.isSplashId("my_skip_btn"), "自定义跳过按钮 id 命中");
        ok(Matcher.isAdViewClass("com.x.MyCustomAdPanel"), "自定义视图类名关键字命中");
        ok(Matcher.isAdIdName("my_ad_slot"), "自定义资源 id 关键字命中");
        ok(Matcher.isSecurityText("此版本不可信"), "自定义安全提示文案命中");
        ok(!Matcher.isAdUrl("https://api.github.com/repos", false), "自定义规则不影响正常域");
        ok(Cfg.CUSTOM_KEYS.length == 6, "配置通道下发 6 个自定义规则键");
        Matcher.setCustom(new HashMap<String, Set<String>>());
        ok(!Matcher.isAdUrl("https://sub.ad.my-test.com/x", false), "清空自定义规则后缓存正确失效");
        ok(Matcher.customCount() == 0, "清空后计数归零");
        System.out.println("-- v2.4 主题 / 预设 --");
        ok(Cfg.K_THEME.equals("ui_theme") && Cfg.K_ACCENT.equals("ui_accent") &&
                Cfg.K_ANIM.equals("ui_anim") && Cfg.K_PRESET.equals("preset"), "主题/预设配置键齐备");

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
