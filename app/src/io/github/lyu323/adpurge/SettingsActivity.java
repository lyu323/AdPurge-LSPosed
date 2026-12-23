package io.github.lyu323.adpurge;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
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
import android.widget.Toast;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

import io.github.libxposed.service.XposedService;

/** v2.2 设置页：配置写本地暂存 + 尽力同步 Remote Preferences；框架没连上也能生效。 */
public class SettingsActivity extends PreferenceActivity {

    /** v2.3：避免 onResume 每次全量重建屏幕（枚举 400 个应用是设置页卡顿的主因）。 */
    private String lastKey;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        LocalCfg.init(this);
        getPreferenceManager().setSharedPreferencesName("ui_state");
        App.addListener(refresh);
        rebuild(true);
    }

    @Override protected void onResume() {
        super.onResume();
        rebuild(false); // 框架 binder 常在页面打开后才送达，重进页面要刷新状态
    }

    @Override protected void onDestroy() {
        App.removeListener(refresh);
        super.onDestroy();
    }

    private final Runnable refresh = () -> runOnUiThread(() -> rebuild(true));

    private void rebuild(boolean force) {
        String key = App.service() == null ? "0" : "1";
        if (!force && key.equals(lastKey)) return;
        lastKey = key;
        setPreferenceScreen(buildScreen(App.service()));
    }

    private PreferenceScreen buildScreen(XposedService s) {
        PreferenceManager pm = getPreferenceManager();
        PreferenceScreen root = pm.createPreferenceScreen(this);

        PreferenceCategory status = cat(root, "状态");
        if (s == null) {
            status.addPreference(info("模块状态", "框架服务未连接（不影响拦截）\n" +
                    "钩子侧由框架直接注入，只要 LSPosed 里已启用模块并勾选作用域就正常工作。\n" +
                    "想让状态变绿：① 强制停止「净广 AdPurge」再打开 ② 仍不行则重启手机/框架。"));
        } else {
            status.addPreference(info("模块状态", FrameworkInfo.describe(s)));
            int scope = 0;
            try { scope = s.getScope().size(); } catch (Throwable ignored) {}
            status.addPreference(info("框架内作用域", scope > 0 ? scope + " 个应用" :
                    "由 LSPosed 管理器维护（本接口返回空列表，以管理器里勾选的为准）"));
            status.addPreference(info("框架能力", FrameworkInfo.remoteCapable(s) ?
                    "Remote Preferences 可用" : "框架未声明 remote 能力（仍走本地兜底）"));
        }
        status.addPreference(info("配置通道", s != null ?
                "Remote Preferences（已连接）+ 本地兜底双写" :
                "本地 Provider 兜底已生效：开关写入设备保护存储，钩子经 GetConfig 读取，无需框架 binder"));
        status.addPreference(info("规则库", Matcher.stats() + " · 规则版本 " + Rules.VERSION));
        status.addPreference(info("稳定性", "SafeHooker 类型安全拦截（不再对返回对象的方法返回 null）· " +
                Rules.profileCount() + " 个应用档位 · 判定结果有界缓存 · 配置异步加载不阻塞启动"));
        status.addPreference(info("使用顺序", "启用模块 → 勾选作用域 → 强制停止目标 App 重开 → " +
                "日志搜 [AdPurge] install begin / install done"));
        status.addPreference(info("反检测", "⑨ 层覆盖 " + Rules.SECURITY_ACTIVITIES.length + " 类安全检测页 / " +
                Rules.DETECT_CLASS_KEYWORDS.length + " 个框架类名线索 / " +
                Rules.DETECT_PATH_KEYWORDS.length + " 个路径线索；默认只给 " +
                Rules.profileCount() + " 个档位中标记 hide 的 App 启用"));
        Preference diag = info("一键复制诊断信息", "反馈问题时把这段一起带上（框架信息、规则规模、档位、通道）");
        diag.setOnPreferenceClickListener(p -> {
            try {
                ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
                cm.setPrimaryClip(ClipData.newPlainText("AdPurge 诊断", FrameworkInfo.diagnostic(App.service())));
                Toast.makeText(this, "已复制诊断信息", Toast.LENGTH_SHORT).show();
            } catch (Throwable t) { Toast.makeText(this, "复制失败", Toast.LENGTH_SHORT).show(); }
            return true;
        });
        status.addPreference(diag);

        PreferenceCategory layers = cat(root, "拦截层（逐层可关）");
        layers.addPreference(check(Cfg.K_MASTER, "总开关", "关闭后所有拦截立即停用", true));
        layers.addPreference(check(Cfg.K_SAFE_MODE, "安全模式（推荐）",
                "默认开：只装类型安全的低风险层，加固 App 也不闪退；关掉后启用数据层反射/隐私键/落地页等深度层，可能卡顿",
                true));
        layers.addPreference(check(Cfg.K_SDK, "① 广告 SDK 入口", "拦加载/展示，返回类型安全空值", true));
        layers.addPreference(check(Cfg.K_VIEW, "② 广告视图", "addView 后折叠为 GONE（不再阻断 addView）", true));
        layers.addPreference(check(Cfg.K_NET, "③ 广告域名", "WebView / X5 / OkHttp / 空响应拦截", true));
        layers.addPreference(check(Cfg.K_SPLASH, "④ 开屏跳过", "倒计时数字 / 跳过按钮 id / 扭一摇引导 / 延迟重扫", true));
        layers.addPreference(check(Cfg.K_SHAKE, "⑤ 摇一摇广告", "补 hook SystemSensorManager，开屏窗口内按调用栈拦", true));
        layers.addPreference(check(Cfg.K_DIALOG, "⑥ 弹窗广告", "营销词判定，基础服务弹窗一律放行", true));
        layers.addPreference(check(Cfg.K_DATA, "⑦ 数据层（应用内信息流）",
                "Gson/fastjson/Moshi/Jackson 解析结果剔除 ad 标记项；安全模式下自动关闭", true));
        layers.addPreference(check(Cfg.K_INAPP, "⑧ 应用内广告（核心）",
                "列表/适配器广告条目折叠 + 应用内广告位", true));
        layers.addPreference(check(Cfg.K_PRIVACY, "附带：关个性化广告开关",
                "收紧后的 35 个键，排除 adapter/load/version 等基础配置；安全模式下关闭", true));
        layers.addPreference(check(Cfg.K_FEED, "附带：旧信息流开关（兼容）",
                "与⑦数据层共用同一实现，保留兼容", true));
        layers.addPreference(check(Cfg.K_LANDING, "附带：拦广告落地页",
                "默认关，拦截跳转广告 Activity / 广告链接，可能误伤", false));
        layers.addPreference(check(Cfg.K_TOAST, "附带：广告 Toast",
                "默认关，只清文案不改参数", false));
        layers.addPreference(check(Cfg.K_TRACKING, "附带：统计域名",
                "默认关；可能与推送/统计共用域名", false));
        layers.addPreference(check(Cfg.K_AGGRESSIVE, "激进模式",
                "默认关；开启后启用更激进的应用内判定", false));
        layers.addPreference(check(Cfg.K_ANTIDETECT, "⑨ 反检测 / 安全提示页",
                "拦「当前版本不安全」类检测页 + 隐藏框架痕迹；默认只对 hide 档 App 启用", true));
        layers.addPreference(check(Cfg.K_ANTIDETECT_ALL, "附带：对所有应用启用反检测",
                "默认关。开启后所有作用域内 App 都装 ⑨ 层，覆盖更广但会增加高频 hook 开销", false));
        layers.addPreference(check(Cfg.K_VERBOSE, "详细日志", "逐条打印命中，排障用；平时会刷屏", false));

        ListPreference mode = new ListPreference(this);
        mode.setKey(Cfg.K_MODE);
        mode.setTitle("生效模式");
        mode.setSummary("自动 / 黑名单 / 白名单（切换后强制停止目标 App）");
        mode.setEntries(new CharSequence[]{"自动（作用域内全部）", "黑名单（勾选的不拦）", "白名单（只拦勾选的）"});
        mode.setEntryValues(new CharSequence[]{"auto", "blacklist", "whitelist"});
        mode.setDefaultValue("auto");
        mode.setValue(LocalCfg.getString(this, Cfg.K_MODE, "auto"));
        mode.setOnPreferenceChangeListener((p, v) -> {
            LocalCfg.put(this, Cfg.K_MODE, String.valueOf(v));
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
            if (++n > 400) break;
            apps.addPreference(check(Cfg.appKey(row[0]), row[1], row[0], false));
        }
        apps.addPreference(info("已列出", Math.min(rows.size(), 400) + " 个用户应用"));

        PreferenceCategory profile = cat(root, "按应用档位（v2.2 防闪退）");
        int off = 0, safe = 0;
        for (String[] p : Rules.APP_PROFILES) {
            if ("off".equals(p[1])) off++;
            if ("safe".equals(p[1])) safe++;
        }
        int hid = 0;
        for (String[] p : Rules.APP_PROFILES) if ("hide".equals(p[1])) hid++;
        profile.addPreference(info("档位说明", "off=" + off + "（系统/支付/风控类完全不注入）· safe=" + safe +
                "（大厂加固 App 只用低风险层）· hide=" + hid +
                "（有完整性/环境检测，启用 ⑨ 反检测）· 其余跟随安全模式开关"));
        int shown = 0;
        for (String[] p : Rules.APP_PROFILES) {
            if (shown++ >= 12) break;
            profile.addPreference(info(p[0], "档位 " + p[1]));
        }

        PreferenceCategory scope = cat(root, "推荐作用域（管理器可见）");
        scope.addPreference(info("推荐应用", Rules.scopeCount() +
                " 个，写在 META-INF/xposed/scope.list；staticScope=false，可自行增减"));
        scope.addPreference(info("按应用定制", Rules.appRuleCount() +
                " 个应用有私有广告位类名规则"));
        scope.addPreference(info("开屏按钮 id", Rules.splashIdCount() +
                " 个跳过按钮资源 id 关键字（参考 GKD 社区快照）"));
        for (int i = 0; i < Math.min(20, Rules.SCOPE_PACKAGES.length); i++)
            scope.addPreference(info(Rules.SCOPE_PACKAGES[i], "推荐项 " + (i + 1)));

        PreferenceCategory about = cat(root, "边界与排查");
        about.addPreference(info("卡在「当前版本不安全」页 / 进不去 App",
                "① 确认目标 App 在 hide 档或开启「对所有应用启用反检测」 ② 强制停止目标 App 重开 " +
                "③ ⑨ 层会拦检测页启动并隐藏框架痕迹；若仍卡，打开详细日志搜 antidetect " +
                "④ 检测页若是 task root，只做视图降级不 finish，避免把 App 直接关掉"));
        about.addPreference(info("卡在启动界面（黑屏/白屏）",
                "v2.3 已把配置读取移出 Application.onCreate 主线程；若仍卡，先把安全模式打开、" +
                "关闭「对所有应用启用反检测」，再强制停止目标 App 重开"));
        about.addPreference(info("勾了作用域还是没效果", "① 强制停止目标 App 重开 ② 日志搜 install begin / install done pkg= " +
                "③ 64 位设备 + NeoZygisk v2.2 起不注入纯 32 位应用（静默失败，换 Zygisk Next/ReZygisk）" +
                "④ 部分加固 App 自带注入防护，属档位 off 范围"));
        about.addPreference(info("建议不要勾选", "银行 / 支付 / 系统框架 / 桌面 / 系统 UI；已列入 off 档"));
        about.addPreference(info("覆盖安装后", "强制停止模块 App 再打开；框架 binder 会在进程启动时重新送达"));
        about.addPreference(info("许可证", "GPL-3.0 · 仅供学习研究；规则来源见 docs/调研记录_v2.md"));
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
        c.setChecked(LocalCfg.get(this, key, def));
        c.setOnPreferenceChangeListener((p, v) -> {
            LocalCfg.put(this, key, Boolean.TRUE.equals(v));
            return true;
        });
        return c;
    }
}
