package io.github.lyu323.adpurge;

import android.content.SharedPreferences;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageInfo;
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

import io.github.libxposed.service.XposedService;

/** v2 设置页：通过 libxposed service 的 Remote Preferences 写配置，Hook 侧实时读取。 */
public class SettingsActivity extends PreferenceActivity {

    private SharedPreferences remote;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        getPreferenceManager().setSharedPreferencesName("ui_state");
        XposedService s = App.service();
        if (s != null) {
            try { remote = s.getRemotePreferences(Cfg.GROUP); } catch (Throwable ignored) {}
        }
        setPreferenceScreen(buildScreen(s));
    }

    private PreferenceScreen buildScreen(XposedService s) {
        PreferenceManager pm = getPreferenceManager();
        PreferenceScreen root = pm.createPreferenceScreen(this);

        PreferenceCategory status = cat(root, "状态");
        if (s == null) {
            status.addPreference(info("模块状态", "未连接框架：请在 LSPosed 管理器启用模块，" +
                    "勾选作用域后重新打开本页；Hook 侧会以默认配置（自动模式 / 全层开启）工作"));
        } else {
            status.addPreference(info("模块状态", "已连接 " + s.getFrameworkName() + " " +
                    s.getFrameworkVersion() + " · 框架 API " + s.getApiVersion()));
            int scope = 0;
            try { scope = s.getScope().size(); } catch (Throwable ignored) {}
            status.addPreference(info("框架内作用域", scope + " 个应用（可在管理器里继续增减）"));
        }
        status.addPreference(info("配置通道", remote != null ?
                "Remote Preferences 正常（开关实时生效）" :
                "远程偏好暂不可用：确认模块已启用；本页仍可浏览与记录开关"));
        status.addPreference(info("规则库", Matcher.stats() + " · 规则版本 " + Rules.VERSION));
        status.addPreference(info("使用顺序", "启用模块 → 勾选作用域 → 强制停止目标 App 重开 → " +
                "日志搜 [AdPurge] install begin"));

        PreferenceCategory layers = cat(root, "拦截层（逐层可关）");
        layers.addPreference(check(Cfg.K_MASTER, "总开关", "关闭后所有拦截立即停用", true));
        layers.addPreference(check(Cfg.K_SDK, "① 广告 SDK 入口", "拦加载/展示方法，App 走无广告分支", true));
        layers.addPreference(check(Cfg.K_VIEW, "② 广告视图", "按类名与资源 id 摘除广告 View 并折叠空位", true));
        layers.addPreference(check(Cfg.K_NET, "③ 广告域名", "WebView / X5 / OkHttp 请求改写，不掐断调用链", true));
        layers.addPreference(check(Cfg.K_SPLASH, "④ 开屏跳过", "启动 6 秒窗口内点跳过按钮 / 隐藏广告层", true));
        layers.addPreference(check(Cfg.K_SHAKE, "⑤ 摇一摇广告", "仅当调用栈含广告 SDK 时拦传感器注册", true));
        layers.addPreference(check(Cfg.K_DIALOG, "⑥ 弹窗广告", "营销词判定，基础服务弹窗一律放行", true));
        layers.addPreference(check(Cfg.K_FEED, "⑦ 信息流数据层", "从 Gson/fastjson 解析结果剔除 ad 标记项，默认关", false));
        layers.addPreference(check(Cfg.K_TRACKING, "附带：统计域名", "默认关；可能与推送/统计共用域名", false));
        layers.addPreference(check(Cfg.K_VERBOSE, "详细日志", "逐条打印命中，排障用；平时会刷屏", false));

        ListPreference mode = new ListPreference(this);
        mode.setKey(Cfg.K_MODE);
        mode.setTitle("生效模式");
        mode.setSummary("自动 / 黑名单 / 白名单（切换后强制停止目标 App）");
        mode.setEntries(new CharSequence[]{"自动（作用域内全部）", "黑名单（勾选的不拦）", "白名单（只拦勾选的）"});
        mode.setEntryValues(new CharSequence[]{"auto", "blacklist", "whitelist"});
        mode.setDefaultValue("auto");
        final SharedPreferences rp = remote;
        if (rp != null) mode.setValue(rp.getString(Cfg.K_MODE, "auto"));
        mode.setOnPreferenceChangeListener((p, v) -> {
            if (rp != null) rp.edit().putString(Cfg.K_MODE, String.valueOf(v)).commit();
            return true;
        });
        root.addPreference(mode);

        PreferenceCategory apps = cat(root, "应用黑白名单（非自动模式时生效）");
        apps.addPreference(info("说明", "名单按包名记录；在 LSPosed 里勾选的作用域决定本模块能否进入该进程"));
        List<String[]> rows = new ArrayList<>();
        try {
            for (PackageInfo pi : getPackageManager().getInstalledPackages(0)) {
                if ((pi.applicationInfo.flags & ApplicationInfo.FLAG_SYSTEM) != 0) continue;
                if (Cfg.PKG.equals(pi.packageName)) continue;
                rows.add(new String[]{pi.packageName,
                        pi.applicationInfo.loadLabel(getPackageManager()).toString()});
            }
        } catch (Throwable ignored) {}
        Collections.sort(rows, (a, b2) -> a[1].compareToIgnoreCase(b2[1]));
        int n = 0;
        for (String[] row : rows) {
            if (++n > 300) break;
            CheckBoxPreference c = check(Cfg.appKey(row[0]), row[1], row[0], false);
            apps.addPreference(c);
        }
        apps.addPreference(info("已列出", Math.min(rows.size(), 300) + " 个用户应用"));

        PreferenceCategory scope = cat(root, "推荐作用域（管理器可见）");
        scope.addPreference(info("推荐应用", Rules.scopeCount() +
                " 个，写在 META-INF/xposed/scope.list；staticScope=false，可自行增减"));
        for (int i = 0; i < Math.min(24, Rules.SCOPE_PACKAGES.length); i++)
            scope.addPreference(info(Rules.SCOPE_PACKAGES[i], "推荐项 " + (i + 1)));

        PreferenceCategory about = cat(root, "边界");
        about.addPreference(info("建议不要勾选", "银行 / 支付 / 系统框架 / 桌面 / 系统 UI；" +
                "白名单已排除验证、播放器与裂图域"));
        about.addPreference(info("许可证", "GPL-3.0 · 仅供学习研究；规则来源见 docs/调研记录.md"));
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
        if (remote != null) c.setChecked(remote.getBoolean(key, def));
        c.setOnPreferenceChangeListener((p, v) -> {
            if (remote != null)
                remote.edit().putBoolean(key, Boolean.TRUE.equals(v)).commit();
            return true;
        });
        return c;
    }
}
