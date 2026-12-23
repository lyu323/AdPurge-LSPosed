package io.github.lyu323.adpurge;

import android.content.Context;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.preference.CheckBoxPreference;
import android.preference.ListPreference;
import android.preference.Preference;
import android.preference.PreferenceActivity;
import android.preference.PreferenceCategory;
import android.preference.PreferenceManager;
import android.preference.PreferenceScreen;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

/** 模块设置页：开关、模式、应用黑白名单；配置写入 world-readable 的 config.xml。 */
public class SettingsActivity extends PreferenceActivity {

    /** 被 MainHook 在模块自身进程替换成 returnConstant(true)。 */
    public static boolean isModuleActive() { return false; }

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        boolean world = false;
        try {
            getPreferenceManager().setSharedPreferencesName(Cfg.PREF);
            getPreferenceManager().setSharedPreferencesMode(Context.MODE_WORLD_READABLE);
            world = true;
        } catch (Throwable ignored) {}
        final boolean worldReadable = world;
        try {
            setPreferenceScreen(buildScreen(worldReadable));
        } catch (Throwable t) {
            // 未激活 LSPosed / 老框架：checkMode 没被 hook，MODE_WORLD_READABLE 会抛
            try {
                getPreferenceManager().setSharedPreferencesMode(Context.MODE_PRIVATE);
                setPreferenceScreen(buildScreen(false));
            } catch (Throwable t2) { finish(); }
        }
    }

    private PreferenceScreen buildScreen(boolean worldReadable) {
        PreferenceManager pm = getPreferenceManager();
        PreferenceScreen root = pm.createPreferenceScreen(this);

        PreferenceCategory status = cat(root, "状态");
        status.addPreference(info("模块状态", isModuleActive() ?
                "已激活（LSPosed 已注入本模块）" :
                "未激活：请在 LSPosed 管理器启用本模块，并把本模块也加入作用域，然后重启"));
        status.addPreference(info("规则库", Matcher.stats() + "  ·  规则版本 " + Rules.VERSION));
        status.addPreference(info("配置通道", worldReadable ?
                "XSharedPreferences 可用（world-readable）" :
                "配置暂不可跨进程读取：先启用模块再打开本页；Hook 侧会用默认配置"));
        status.addPreference(info("使用顺序", "启用模块 → 勾选作用域（建议只勾需要去广告的 App）" +
                " → 强制停止目标 App → 重新打开 → 在 LSPosed 日志搜 [AdPurge]"));

        PreferenceCategory layers = cat(root, "拦截层（逐层可关）");
        layers.addPreference(check(Cfg.K_MASTER, "总开关", "关闭后所有拦截立即停用", true));
        layers.addPreference(check(Cfg.K_SDK, "① 广告 SDK 入口", "拦加载/展示方法，App 走无广告分支", true));
        layers.addPreference(check(Cfg.K_VIEW, "② 广告视图", "按类名与资源 id 摘除广告 View 并折叠空位", true));
        layers.addPreference(check(Cfg.K_NET, "③ 广告域名", "WebView / OkHttp 请求改写，不掐断调用链", true));
        layers.addPreference(check(Cfg.K_SPLASH, "④ 开屏跳过", "启动 6 秒窗口内点跳过按钮 / 隐藏广告层", true));
        layers.addPreference(check(Cfg.K_SHAKE, "⑤ 摇一摇广告", "仅当调用栈含广告 SDK 时拦传感器注册", true));
        layers.addPreference(check(Cfg.K_TRACKING, "附带：统计域名", "默认关；可能与推送/统计共用域名", false));
        layers.addPreference(check(Cfg.K_VERBOSE, "详细日志", "逐条打印命中，排障用；平时会刷屏", false));

        ListPreference mode = new ListPreference(this);
        mode.setKey(Cfg.K_MODE);
        mode.setTitle("生效模式");
        mode.setSummary("自动 / 黑名单 / 白名单（切换后强制停止目标 App）");
        mode.setEntries(new CharSequence[]{"自动（作用域内全部）", "黑名单（勾选的不拦）", "白名单（只拦勾选的）"});
        mode.setEntryValues(new CharSequence[]{"auto", "blacklist", "whitelist"});
        mode.setDefaultValue("auto");
        root.addPreference(mode);

        PreferenceCategory apps = cat(root, "应用黑白名单（非自动模式时生效）");
        apps.addPreference(info("说明", "名单按包名记录；在 LSPosed 里勾选的作用域决定本模块能否进入该进程"));
        List<PackageInfo> list = getPackageManager().getInstalledPackages(0);
        List<String[]> rows = new ArrayList<String[]>();
        for (PackageInfo pi : list) {
            if ((pi.applicationInfo.flags & ApplicationInfo.FLAG_SYSTEM) != 0) continue;
            if (Cfg.PKG.equals(pi.packageName)) continue;
            String label = pi.applicationInfo.loadLabel(getPackageManager()).toString();
            rows.add(new String[]{pi.packageName, label});
        }
        Collections.sort(rows, new Comparator<String[]>() {
            public int compare(String[] a, String[] b) { return a[1].compareToIgnoreCase(b[1]); }
        });
        int n = 0;
        for (String[] row : rows) {
            if (++n > 300) break;
            CheckBoxPreference c = new CheckBoxPreference(this);
            c.setKey(Cfg.appKey(row[0]));
            c.setTitle(row[1]);
            c.setSummary(row[0]);
            c.setDefaultValue(false);
            apps.addPreference(c);
        }
        apps.addPreference(info("已列出", Math.min(rows.size(), 300) + " 个用户应用"));

        PreferenceCategory about = cat(root, "边界");
        about.addPreference(info("建议不要勾选", "银行 / 支付 / 系统框架 / 桌面 / 系统 UI；" +
                "误拦基础服务域名可能导致功能异常，白名单已排除验证、播放器与裂图域"));
        about.addPreference(info("规则来源", "公开 SDK 文档、AdGuard / BanAD 等公开规则清单，" +
                "以及 LSPosed 模块仓库里同类模块的实现思路，见仓库 docs/调研记录.md"));
        about.addPreference(info("许可证", "GPL-3.0（与 MinMinGuard 生态一致）；仅供学习研究"));
        return root;
    }

    private PreferenceCategory cat(PreferenceScreen root, String title) {
        PreferenceCategory c = new PreferenceCategory(this);
        c.setTitle(title);
        root.addPreference(c);
        return c;
    }

    private Preference info(String title, String summary) {
        Preference p = new Preference(this);
        p.setTitle(title);
        p.setSummary(summary);
        return p;
    }

    private CheckBoxPreference check(String key, String title, String summary, boolean def) {
        CheckBoxPreference c = new CheckBoxPreference(this);
        c.setKey(key);
        c.setTitle(title);
        c.setSummary(summary);
        c.setDefaultValue(def);
        return c;
    }
}
