package io.github.lyu323.adpurge;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageInfo;
import android.graphics.Color;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Map;

import io.github.libxposed.service.XposedService;

/**
 * v2.4 全新卡片式设置界面（纯原生 View，无 AndroidX 依赖）：
 *  - 主题：跟随系统 / 浅色 / 深色，5 种强调色，动态淡入动效，即时生效
 *  - 五个分页：状态 / 拦截层 / 应用 / 规则 / 关于
 *  - 新功能：自定义规则、预设方案、配置导入导出、应用搜索与档位筛选
 *  - 配置仍写 LocalCfg（设备保护存储），经 GetConfig / Remote Preferences 下发 Hook 进程
 */
public class SettingsActivity extends Activity {

    private Ui.P p;
    private String theme, accent;
    private boolean anim;
    private int tab;
    private String appQuery = "", scopeQuery = "", appFilter = "all";
    private FrameLayout host;
    private LinearLayout appListBox, scopeListBox;
    private final Runnable refresh = () -> runOnUiThread(this::softRefresh);

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        LocalCfg.init(this);
        loadUiPrefs();
        App.addListener(refresh);
        setContentView(build());
    }

    @Override protected void onResume() { super.onResume(); softRefresh(); }

    @Override protected void onDestroy() { App.removeListener(refresh); super.onDestroy(); }

    private void loadUiPrefs() {
        theme = LocalCfg.getString(this, Cfg.K_THEME, "system");
        accent = LocalCfg.getString(this, Cfg.K_ACCENT, "teal");
        anim = LocalCfg.get(this, Cfg.K_ANIM, true);
        p = Ui.palette(this, theme, accent);
        try { getWindow().setStatusBarColor(p.status); } catch (Throwable ignored) {}
        try { getWindow().setNavigationBarColor(p.nav); } catch (Throwable ignored) {}
        try {
            View d = getWindow().getDecorView();
            int f = d.getSystemUiVisibility();
            if (p.dark) f &= ~View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
            else f |= View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
            d.setSystemUiVisibility(f);
        } catch (Throwable ignored) {}
    }

    /** 框架连接变化时只刷新内容，不重建整个窗口，避免输入焦点丢失。 */
    private void softRefresh() {
        if (host != null) showTab(tab, false);
    }

    private void rebuild() { loadUiPrefs(); setContentView(build()); }

    // ---------------------------------------------------------------- 骨架

    private View build() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackground(Ui.background(p));

        root.addView(header());
        host = new FrameLayout(this);
        host.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        root.addView(host);
        root.addView(nav());
        showTab(tab, false);
        return root;
    }

    private View header() {
        LinearLayout h = new LinearLayout(this);
        h.setOrientation(LinearLayout.HORIZONTAL);
        h.setGravity(Gravity.CENTER_VERTICAL);
        int x = Ui.dp(this, 20), y = Ui.dp(this, 16);
        h.setPadding(x, y + Ui.dp(this, 10), x, y);
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.VERTICAL);
        l.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView t = Ui.tv(this, "净广 AdPurge", 23, p.text, true);
        l.addView(t);
        l.addView(Ui.sub(this, p, "通用去广告模块 · Modern Xposed API 102"));
        h.addView(l);
        TextView badge = Ui.chip(this, p, "v" + Rules.VERSION, true);
        h.addView(badge);
        return h;
    }

    private View nav() {
        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setBackground(Ui.round(p.nav, Ui.dp(this, 22)));
        int pad = Ui.dp(this, 6);
        bar.setPadding(pad, pad, pad, pad);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        int m = Ui.dp(this, 16);
        lp.setMargins(m, Ui.dp(this, 4), m, Ui.dp(this, 14));
        bar.setLayoutParams(lp);
        final String[] names = {"状态", "拦截层", "应用", "规则", "关于"};
        for (int i = 0; i < names.length; i++) {
            final int idx = i;
            TextView c = Ui.chip(this, p, names[i], tab == i);
            LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(0,
                    ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            clp.setMargins(Ui.dp(this, 3), 0, Ui.dp(this, 3), 0);
            c.setLayoutParams(clp);
            c.setOnClickListener(v -> showTab(idx, true));
            bar.addView(c);
        }
        return bar;
    }

    private void showTab(int t, boolean animated) {
        tab = t;
        if (host == null) return;
        host.removeAllViews();
        ScrollView sv = new ScrollView(this);
        sv.setFillViewport(true);
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        int x = Ui.dp(this, 16);
        box.setPadding(x, Ui.dp(this, 6), x, Ui.dp(this, 10));
        sv.addView(box);
        switch (t) {
            case 1: tabLayers(box); break;
            case 2: tabApps(box); break;
            case 3: tabRules(box); break;
            case 4: tabAbout(box); break;
            default: tabStatus(box);
        }
        host.addView(sv);
        // 重建导航选中态
        View nav = ((LinearLayout) host.getParent()).getChildAt(2);
        if (nav instanceof LinearLayout) {
            LinearLayout bar = (LinearLayout) nav;
            String[] names = {"状态", "拦截层", "应用", "规则", "关于"};
            for (int i = 0; i < bar.getChildCount() && i < names.length; i++) {
                View c = bar.getChildAt(i);
                if (c instanceof TextView) {
                    boolean active = i == t;
                    ((TextView) c).setTextColor(active ? Color.WHITE : p.chipText);
                    c.setBackground(Ui.round(active ? p.accent : p.chip, Ui.dp(this, 14)));
                }
            }
        }
        if (animated) Ui.animate(sv, anim);
    }

    // ---------------------------------------------------------------- 组件

    private LinearLayout card(String head) {
        LinearLayout c = Ui.cardBox(this, p);
        if (head != null && !head.isEmpty()) {
            c.addView(Ui.tv(this, head, 13, p.accent, true));
            View gap = new View(this);
            gap.setLayoutParams(new LinearLayout.LayoutParams(1, Ui.dp(this, 8)));
            c.addView(gap);
        }
        return c;
    }

    private void addSwitch(LinearLayout c, String key, String title, String sum, boolean def) {
        Switch s = Ui.sw(this, p, LocalCfg.get(this, key, def), (b, on) -> {
            LocalCfg.put(this, key, on);
            toast(title + (on ? " 已开启" : " 已关闭"));
        });
        c.addView(Ui.row(this, p, title, sum, s));
    }

    private void addAction(LinearLayout c, String title, String sum, String tag, Runnable r) {
        TextView go = Ui.chip(this, p, tag == null ? "›" : tag, false);
        LinearLayout row = Ui.row(this, p, title, sum, go);
        row.setOnClickListener(v -> r.run());
        go.setOnClickListener(v -> r.run());
        c.addView(row);
    }

    private void addInfo(LinearLayout c, String title, String sum) {
        c.addView(Ui.row(this, p, title, sum, null));
    }

    private void addDivider(LinearLayout c) { c.addView(Ui.line(this, p)); }

    /** kv = [数值, 说明, 数值, 说明, ...]，每行两个单元格。 */
    private void statGrid(LinearLayout c, String... kv) {
        for (int i = 0; i + 1 < kv.length; i += 4) {
            LinearLayout r = new LinearLayout(this);
            r.setOrientation(LinearLayout.HORIZONTAL);
            r.setPadding(0, Ui.dp(this, 5), 0, Ui.dp(this, 5));
            for (int j = 0; j < 2; j++) {
                int idx = i + 2 * j;
                if (idx + 1 >= kv.length) break;
                LinearLayout cell = new LinearLayout(this);
                cell.setOrientation(LinearLayout.VERTICAL);
                cell.setLayoutParams(new LinearLayout.LayoutParams(0,
                        ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
                cell.addView(Ui.tv(this, kv[idx], 17, p.text, true));
                cell.addView(Ui.sub(this, p, kv[idx + 1]));
                r.addView(cell);
            }
            c.addView(r);
        }
    }

    private void toast(String s) {
        try { Toast.makeText(this, s, Toast.LENGTH_SHORT).show(); } catch (Throwable ignored) {}
    }

    private void copy(String label, String text) {
        try {
            ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
            cm.setPrimaryClip(ClipData.newPlainText(label, text));
            toast(label + " 已复制");
        } catch (Throwable t) { toast("复制失败"); }
    }

    // ---------------------------------------------------------------- 状态页

    private void tabStatus(LinearLayout box) {
        XposedService s = App.service();
        LinearLayout c = card("运行状态");
        LinearLayout status = new LinearLayout(this);
        status.setOrientation(LinearLayout.HORIZONTAL);
        status.setGravity(Gravity.CENTER_VERTICAL);
        status.addView(Ui.dot(this, s != null ? p.accent : p.sub));
        TextView st = Ui.tv(this, s == null ? "  框架服务未连接（不影响拦截）" : "  " +
                FrameworkInfo.describe(s), 13.5f, p.text, true);
        st.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        status.addView(st);
        c.addView(status);
        int scope = 0;
        try { if (s != null) scope = s.getScope().size(); } catch (Throwable ignored) {}
        addInfo(c, "框架内作用域", scope > 0 ? scope + " 个应用" :
                "由 LSPosed 管理器维护（以实际勾选为准）");
        addInfo(c, "配置通道", s != null ? "Remote Preferences + 本地兜底双写" :
                "本地 Provider 兜底已生效（GetConfig 异步下发）");
        addInfo(c, "框架能力", FrameworkInfo.remoteCapable(s) ?
                "Remote Preferences 可用" : "框架未声明 remote 能力，走本地兜底");
        addDivider(c);
        addInfo(c, "稳定性", "SafeHooker 类型安全拦截 · ⑨ 反检测按档位启用 · 判定有界缓存");
        c.addView(Ui.line(this, p));
        addAction(c, "一键复制诊断信息", "反馈问题时把这段一起带上", "复制",
                () -> copy("AdPurge 诊断", FrameworkInfo.diagnostic(s)));
        box.addView(c);

        LinearLayout g = card("规则规模");
        statGrid(g,
                "" + Rules.sdkCount(), "组 SDK 规则",
                "" + Rules.domainCount(), "条广告域名",
                "" + Rules.scopeCount(), "个推荐应用",
                "" + Rules.appRuleCount(), "个应用私有规则",
                "" + Rules.SPLASH_IDS.length, "个开屏按钮 id",
                "" + Rules.profileCount(), "项应用档位");
        addDivider(g);
        addInfo(g, "规则版本", Rules.VERSION + " · 格式 v" + Rules.FORMAT +
                " · 自定义规则 " + Matcher.customCount() + " 条");
        box.addView(g);

        LinearLayout q = card("快捷操作");
        addAction(q, "拦截预设方案", "保守 / 均衡 / 激进，一键切换多层开关", "选择",
                this::choosePreset);
        addAction(q, "导出配置", "把全部开关与自定义规则复制到剪贴板", "导出",
                this::exportCfg);
        addAction(q, "导入配置", "从剪贴板读回 AdPurgeCfg/1 文本", "导入",
                this::importCfg);
        addAction(q, "生效模式", "当前：" + modeLabel(), "切换", this::chooseMode);
        box.addView(q);

        LinearLayout t = card("外观与主题");
        addAction(t, "主题模式", "当前：" + themeLabel(theme), "切换", this::chooseTheme);
        addAction(t, "强调色", "当前：" + accentLabel(accent), "切换", this::chooseAccent);
        addSwitch(t, Cfg.K_ANIM, "界面动效", "分页淡入 + 轻微上移；关闭后零动画", true);
        box.addView(t);
    }

    private String themeLabel(String v) {
        return "dark".equals(v) ? "深色" : "light".equals(v) ? "浅色" : "跟随系统";
    }
    private String accentLabel(String v) {
        if ("blue".equals(v)) return "晴蓝";
        if ("violet".equals(v)) return "暮紫";
        if ("coral".equals(v)) return "珊瑚";
        if ("lime".equals(v)) return "青柠";
        return "青碧";
    }
    private String modeLabel() {
        String m = LocalCfg.getString(this, Cfg.K_MODE, "auto");
        return "blacklist".equals(m) ? "黑名单" : "whitelist".equals(m) ? "白名单" : "自动（作用域内全部）";
    }

    // ---------------------------------------------------------------- 拦截层页

    private void tabLayers(LinearLayout box) {
        LinearLayout c = card("总控");
        addSwitch(c, Cfg.K_MASTER, "总开关", "关闭后所有拦截立即停用", true);
        addSwitch(c, Cfg.K_SAFE_MODE, "安全模式（推荐）",
                "只装类型安全低风险层；加固 App 也不闪退", true);
        addAction(c, "生效模式", "自动 / 黑名单 / 白名单", modeLabel(), this::chooseMode);
        box.addView(c);

        LinearLayout l = card("九层拦截（逐层可关）");
        addSwitch(l, Cfg.K_SDK, "① 广告 SDK 入口", "拦加载/展示，返回类型安全空值", true);
        addSwitch(l, Cfg.K_VIEW, "② 广告视图", "addView 后折叠 GONE，宿主引用链完整", true);
        addSwitch(l, Cfg.K_NET, "③ 广告域名", "WebView / X5 / OkHttp 请求拦截", true);
        addSwitch(l, Cfg.K_SPLASH, "④ 开屏跳过", "倒计时数字 / 按钮 id / 扭一摇 / 延迟重扫", true);
        addSwitch(l, Cfg.K_SHAKE, "⑤ 摇一摇广告", "补 hook SystemSensorManager，开屏窗口内按栈拦", true);
        addSwitch(l, Cfg.K_DIALOG, "⑥ 弹窗广告", "营销词判定，基础服务弹窗一律放行", true);
        addSwitch(l, Cfg.K_DATA, "⑦ 数据层", "顶层 JSON 解析结果剔除 ad 标记项；安全模式下关闭", true);
        addSwitch(l, Cfg.K_INAPP, "⑧ 应用内广告", "列表/适配器条目折叠 + 应用内广告位", true);
        addSwitch(l, Cfg.K_ANTIDETECT, "⑨ 反检测 / 安全提示页",
                "拦「当前版本不安全」类检测页 + 隐藏框架痕迹；默认只对 hide 档", true);
        box.addView(l);

        LinearLayout e = card("附带能力");
        addSwitch(e, Cfg.K_PRIVACY, "关个性化广告开关", "收紧后的键，排除基础配置；安全模式下关闭", true);
        addSwitch(e, Cfg.K_FEED, "旧信息流开关（兼容）", "与⑦数据层共用实现", true);
        addSwitch(e, Cfg.K_LANDING, "拦广告落地页", "默认关，可能误伤正常跳转", false);
        addSwitch(e, Cfg.K_TOAST, "广告 Toast", "默认关，只清文案不改参数", false);
        addSwitch(e, Cfg.K_TRACKING, "统计域名", "默认关，可能与推送共用域名", false);
        addSwitch(e, Cfg.K_AGGRESSIVE, "激进模式", "默认关，更激进的应用内判定", false);
        addSwitch(e, Cfg.K_ANTIDETECT_ALL, "对所有应用启用反检测", "默认关；覆盖更广但增加高频 hook 开销", false);
        addSwitch(e, Cfg.K_VERBOSE, "详细日志", "逐条打印命中，排障用；平时会刷屏", false);
        box.addView(e);
    }

    // ---------------------------------------------------------------- 应用页

    private void tabApps(LinearLayout box) {
        LinearLayout c = card("作用域与档位");
        addInfo(c, "推荐应用", Rules.scopeCount() +
                " 个，写在 META-INF/xposed/scope.list；staticScope=false，可自行增减");
        int off = 0, safe = 0, hide = 0;
        for (String[] x : Rules.APP_PROFILES) {
            if ("off".equals(x[1])) off++;
            else if ("safe".equals(x[1])) safe++;
            else if ("hide".equals(x[1])) hide++;
        }
        addInfo(c, "应用档位", "off " + off + "（不注入）/ safe " + safe +
                "（低风险层）/ hide " + hide + "（含反检测）/ 其余 auto");
        addInfo(c, "按应用定制", Rules.appRuleCount() + " 个应用登记了私有广告位类名");
        box.addView(c);

        LinearLayout f = card("筛选与搜索");
        EditText et = new EditText(this);
        et.setHint("搜索应用名或包名");
        et.setTextSize(13);
        et.setTextColor(p.text);
        et.setHintTextColor(p.sub);
        et.setSingleLine(true);
        et.setBackground(Ui.round(p.card2, Ui.dp(this, 12)));
        et.setPadding(Ui.dp(this, 12), Ui.dp(this, 9), Ui.dp(this, 12), Ui.dp(this, 9));
        et.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int a, int b, int c2) {}
            public void onTextChanged(CharSequence s, int a, int b, int c2) {
                appQuery = s.toString().trim().toLowerCase(java.util.Locale.US);
                fillAppList();
            }
            public void afterTextChanged(Editable s) {}
        });
        f.addView(et);
        LinearLayout chips = new LinearLayout(this);
        chips.setOrientation(LinearLayout.HORIZONTAL);
        chips.setPadding(0, Ui.dp(this, 10), 0, Ui.dp(this, 2));
        final String[] fs = {"all", "hide", "safe", "off", "auto"};
        final String[] fn = {"全部", "hide", "safe", "off", "auto"};
        for (int i = 0; i < fs.length; i++) {
            final String v = fs[i];
            TextView ch = Ui.chip(this, p, fn[i], appFilter.equals(v));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0,
                    ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            lp.setMargins(Ui.dp(this, 2), 0, Ui.dp(this, 2), 0);
            ch.setLayoutParams(lp);
            ch.setOnClickListener(x -> { appFilter = v; showTab(2, false); });
            chips.addView(ch);
        }
        f.addView(chips);
        box.addView(f);

        LinearLayout list = card("黑白名单（非自动模式时生效）");
        appListBox = new LinearLayout(this);
        appListBox.setOrientation(LinearLayout.VERTICAL);
        list.addView(appListBox);
        box.addView(list);
        fillAppList();
    }

    private void fillAppList() {
        if (appListBox == null) return;
        appListBox.removeAllViews();
        List<String[]> rows = new ArrayList<>();
        try {
            for (PackageInfo pi : getPackageManager().getInstalledPackages(0)) {
                if ((pi.applicationInfo.flags & ApplicationInfo.FLAG_SYSTEM) != 0) continue;
                if (Cfg.PKG.equals(pi.packageName)) continue;
                String label = pi.applicationInfo.loadLabel(getPackageManager()).toString();
                String profile = Cfg.profileOf(pi.packageName);
                if (!"all".equals(appFilter) && !appFilter.equals(profile)) continue;
                if (!appQuery.isEmpty() && !label.toLowerCase(java.util.Locale.US).contains(appQuery)
                        && !pi.packageName.toLowerCase(java.util.Locale.US).contains(appQuery)) continue;
                rows.add(new String[]{pi.packageName, label, profile});
            }
        } catch (Throwable ignored) {}
        Collections.sort(rows, new Comparator<String[]>() {
            public int compare(String[] a, String[] b2) { return a[1].compareToIgnoreCase(b2[1]); }
        });
        int shown = Math.min(rows.size(), 80);
        for (int i = 0; i < shown; i++) {
            final String[] r = rows.get(i);
            TextView tag = Ui.chip(this, p, r[2], "hide".equals(r[2]));
            tag.setTextColor("hide".equals(r[2]) ? Color.WHITE : p.chipText);
            Switch sw = Ui.sw(this, p, LocalCfg.get(this, Cfg.appKey(r[0]), false),
                    (b, on) -> LocalCfg.put(SettingsActivity.this, Cfg.appKey(r[0]), on));
            LinearLayout right = new LinearLayout(this);
            right.setOrientation(LinearLayout.HORIZONTAL);
            right.setGravity(Gravity.CENTER_VERTICAL);
            right.addView(tag);
            right.addView(sw);
            appListBox.addView(Ui.row(this, p, r[1], r[0], right));
        }
        appListBox.addView(Ui.sub(this, p, "共 " + rows.size() + " 个用户应用，已显示 " + shown +
                " 个（输入关键词可缩小范围）"));
    }

    // ---------------------------------------------------------------- 规则页

    private void tabRules(LinearLayout box) {
        LinearLayout c = card("规则库");
        statGrid(c,
                "" + Rules.sdkCount(), "组 SDK 规则",
                "" + Rules.domainCount(), "条广告域名",
                "" + Rules.VIEW_KEYWORDS.length, "个视图关键字",
                "" + Rules.ID_KEYWORDS.length, "个资源 id 关键字",
                "" + Rules.SKIP_TEXTS.length, "条跳过文案",
                "" + Rules.SPLASH_IDS.length, "个开屏按钮 id",
                "" + Rules.SECURITY_ACTIVITIES.length, "类安全检测页",
                "" + Rules.INSTALLER_PACKAGES.length, "个正规市场包名");
        addDivider(c);
        addInfo(c, "单一事实来源", "assets/rules.json → gen_rules.py → Rules.java / scope.list");
        addInfo(c, "自定义规则", Matcher.customCount() +
                " 条运行中（保存后强制停止目标 App 生效）");
        box.addView(c);

        LinearLayout u = card("自定义规则（每行/逗号分隔）");
        customRow(u, "custom_domains", "广告域名", "如 ad.example.com");
        customRow(u, "custom_skip_texts", "开屏跳过文案", "如 跳过 5");
        customRow(u, "custom_splash_ids", "跳过按钮 id", "如 tt_splash_skip_btn");
        customRow(u, "custom_view_keywords", "广告 View 类名关键字", "如 AdBanner");
        customRow(u, "custom_id_keywords", "广告资源 id 关键字", "如 ad_banner");
        customRow(u, "custom_security_texts", "安全提示页文案", "如 当前版本不安全");
        box.addView(u);

        LinearLayout s = card("推荐作用域检索");
        EditText et = new EditText(this);
        et.setHint("搜索包名，点击结果复制");
        et.setTextSize(13);
        et.setTextColor(p.text);
        et.setHintTextColor(p.sub);
        et.setSingleLine(true);
        et.setBackground(Ui.round(p.card2, Ui.dp(this, 12)));
        et.setPadding(Ui.dp(this, 12), Ui.dp(this, 9), Ui.dp(this, 12), Ui.dp(this, 9));
        et.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence a, int b, int c2, int d) {}
            public void onTextChanged(CharSequence a, int b, int c2, int d) {
                scopeQuery = a.toString().trim().toLowerCase(java.util.Locale.US);
                fillScopeList();
            }
            public void afterTextChanged(Editable e) {}
        });
        s.addView(et);
        scopeListBox = new LinearLayout(this);
        scopeListBox.setOrientation(LinearLayout.VERTICAL);
        s.addView(scopeListBox);
        box.addView(s);
        fillScopeList();
    }

    private void customRow(LinearLayout c, String key, String title, String hint) {
        int n = Matcher.parseCustom(LocalCfg.getString(this, key, "")).size();
        addAction(c, title, hint + " · 当前 " + n + " 条", "编辑", () -> editCustom(key, title, hint));
    }

    private void editCustom(String key, String title, String hint) {
        EditText et = new EditText(this);
        et.setHint(hint + "，每行一条");
        et.setText(LocalCfg.getString(this, key, ""));
        et.setTextSize(13);
        et.setTextColor(p.text);
        et.setHintTextColor(p.sub);
        et.setSingleLine(false);
        et.setMinLines(5);
        et.setGravity(Gravity.TOP);
        et.setBackground(Ui.round(p.card2, Ui.dp(this, 12)));
        int pad = Ui.dp(this, 12);
        et.setPadding(pad, pad, pad, pad);
        new AlertDialog.Builder(this, Ui.dialogTheme(p))
                .setTitle("编辑「" + title + "」")
                .setView(et)
                .setNegativeButton("取消", null)
                .setPositiveButton("保存", (d, w) -> {
                    LocalCfg.put(this, key, et.getText().toString());
                    toast("已保存，强制停止目标 App 后生效");
                    showTab(3, false);
                }).show();
    }

    private void fillScopeList() {
        if (scopeListBox == null) return;
        scopeListBox.removeAllViews();
        int n = 0;
        for (String pkg : Rules.SCOPE_PACKAGES) {
            if (!scopeQuery.isEmpty() && !pkg.toLowerCase(java.util.Locale.US).contains(scopeQuery))
                continue;
            if (++n > 30) break;
            LinearLayout t = Ui.row(this, p, pkg, n == 1 ? "点击复制包名" : null, null);
            t.setOnClickListener(v -> copy("包名", pkg));
            scopeListBox.addView(t);
        }
        scopeListBox.addView(Ui.sub(this, p, "共 " + Rules.SCOPE_PACKAGES.length +
                " 个推荐应用，已显示 " + Math.min(n, 30) + " 个"));
    }

    // ---------------------------------------------------------------- 关于页

    private void tabAbout(LinearLayout box) {
        LinearLayout c = card("使用顺序");
        addInfo(c, "1", "覆盖安装本模块，LSPosed 里启用并勾选作用域");
        addInfo(c, "2", "在本页配置开关 / 预设 / 自定义规则");
        addInfo(c, "3", "强制停止目标 App 后重新打开");
        addInfo(c, "4", "日志搜 [AdPurge] install begin / install done pkg=");
        box.addView(c);

        LinearLayout f = card("排查");
        addInfo(f, "卡在「当前版本不安全」页", "确认目标 App 在 hide 档或开启「对所有应用启用反检测」；详细日志搜 antidetect");
        addDivider(f);
        addInfo(f, "卡在启动界面", "开安全模式 + 关「对所有应用启用反检测」，强制停止重开；v2.3 起配置读取已移出主线程");
        addDivider(f);
        addInfo(f, "打开就闪退", "SafeHooker 已按返回类型生成安全空值；保持安全模式开启，反馈时附诊断信息");
        addDivider(f);
        addInfo(f, "没效果", "强制停止目标 App；64 位设备 + NeoZygisk v2.2 起不注入纯 32 位应用；日志看 install done hooks=N guarded=N");
        addDivider(f);
        addInfo(f, "状态未连接 / 作用域 0", "框架 binder 未送达或接口返回空列表，以管理器勾选为准；不影响拦截");
        box.addView(f);

        LinearLayout e = card("边界与免责");
        addInfo(e, "建议不要勾选", "银行 / 支付 / 系统框架 / 桌面 / System UI（已列入 off 档）");
        addDivider(e);
        addInfo(e, "反检测边界", "⑨ 只做 Java 层痕迹处理，不覆盖 native/ART 内存特征检测；getInstallSourceInfo 等返回对象的接口不伪造");
        addDivider(e);
        addInfo(e, "通用启发式", "广告由服务端下发、SDK 混淆后类名变化，不保证拦掉所有广告；规则需自行维护");
        addDivider(e);
        addInfo(e, "许可证", "GPL-3.0 · 仅供学习研究；规则来源见 docs/调研记录_v2.md");
        addDivider(e);
        addInfo(e, "致谢", "LSPosed / libxposed、XposedHider、AdClose、Ads Kill、李田所、HeHook、GKD、pairipfix 等开源项目与公开规则");
        box.addView(e);
    }

    // ---------------------------------------------------------------- 弹窗

    private void choose(String title, String[] labels, String[] values, String cur,
                        java.util.function.Consumer<String> on) {
        int checked = 0;
        for (int i = 0; i < values.length; i++) if (values[i].equals(cur)) checked = i;
        new AlertDialog.Builder(this, Ui.dialogTheme(p))
                .setTitle(title)
                .setSingleChoiceItems(labels, checked, (d, which) -> {
                    on.accept(values[which]);
                    d.dismiss();
                })
                .setNegativeButton("取消", null).show();
    }

    private void chooseTheme() {
        choose("主题模式", new String[]{"跟随系统", "浅色", "深色"},
                new String[]{"system", "light", "dark"}, theme, v -> {
                    LocalCfg.put(this, Cfg.K_THEME, v);
                    theme = v; rebuild();
                });
    }

    private void chooseAccent() {
        choose("强调色", new String[]{"青碧（默认）", "晴蓝", "暮紫", "珊瑚", "青柠"},
                new String[]{"teal", "blue", "violet", "coral", "lime"}, accent, v -> {
                    LocalCfg.put(this, Cfg.K_ACCENT, v);
                    accent = v; rebuild();
                });
    }

    private void chooseMode() {
        String cur = LocalCfg.getString(this, Cfg.K_MODE, "auto");
        choose("生效模式", new String[]{"自动（作用域内全部）", "黑名单（勾选的不拦）", "白名单（只拦勾选的）"},
                new String[]{"auto", "blacklist", "whitelist"}, cur, v -> {
                    LocalCfg.put(this, Cfg.K_MODE, v);
                    toast("已切换：" + modeLabel());
                    showTab(tab, false);
                });
    }

    private void choosePreset() {
        String[] labels = {"保守（只装低风险六层）", "均衡（推荐，默认全开）", "激进（全部层 + 深度判定）"};
        String[] values = {"conservative", "balanced", "aggressive"};
        new AlertDialog.Builder(this, Ui.dialogTheme(p))
                .setTitle("拦截预设方案")
                .setItems(labels, (d, which) -> {
                    applyPreset(values[which]);
                    toast("已应用「" + labels[which] + "」，强制停止目标 App 后生效");
                    showTab(tab, false);
                }).setNegativeButton("取消", null).show();
    }

    private void applyPreset(String name) {
        boolean aggressive = "aggressive".equals(name);
        boolean conservative = "conservative".equals(name);
        put(Cfg.K_MASTER, true);
        put(Cfg.K_SAFE_MODE, !aggressive);
        put(Cfg.K_SDK, true); put(Cfg.K_VIEW, true); put(Cfg.K_NET, true);
        put(Cfg.K_SPLASH, true); put(Cfg.K_SHAKE, true); put(Cfg.K_DIALOG, true);
        put(Cfg.K_DATA, !conservative);
        put(Cfg.K_INAPP, !conservative);
        put(Cfg.K_FEED, !conservative);
        put(Cfg.K_PRIVACY, !conservative);
        put(Cfg.K_ANTIDETECT, true);
        put(Cfg.K_ANTIDETECT_ALL, aggressive);
        put(Cfg.K_LANDING, aggressive);
        put(Cfg.K_TOAST, aggressive);
        put(Cfg.K_TRACKING, aggressive);
        put(Cfg.K_AGGRESSIVE, aggressive);
        put(Cfg.K_VERBOSE, false);
        LocalCfg.put(this, Cfg.K_PRESET, name);
    }

    private void put(String k, boolean v) { LocalCfg.put(this, k, v); }

    // ---------------------------------------------------------------- 导入导出

    private void exportCfg() {
        StringBuilder sb = new StringBuilder("AdPurgeCfg/1\n");
        try {
            Object m = LocalCfg.dump(this).getSerializable("map");
            if (m instanceof Map) {
                @SuppressWarnings("unchecked")
                Map<String, Object> map = (Map<String, Object>) m;
                List<String> keys = new ArrayList<String>(map.keySet());
                Collections.sort(keys);
                for (String k : keys) {
                    Object v = map.get(k);
                    if (v instanceof Boolean || v instanceof String)
                        sb.append(k).append('=').append(String.valueOf(v).replace('\n', ' ')).append('\n');
                }
            }
        } catch (Throwable ignored) {}
        copy("AdPurge 配置", sb.toString());
    }

    private void importCfg() {
        try {
            ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
            ClipData cd = cm.getPrimaryClip();
            if (cd == null || cd.getItemCount() == 0) { toast("剪贴板为空"); return; }
            CharSequence cs = cd.getItemAt(0).getText();
            if (cs == null || !cs.toString().startsWith("AdPurgeCfg/1")) {
                toast("剪贴板不是 AdPurge 配置文本"); return;
            }
            String[] lines = cs.toString().split("\n");
            int n = 0;
            for (int i = 1; i < lines.length && n < 500; i++) {
                String line = lines[i].trim();
                int eq = line.indexOf('=');
                if (eq <= 0) continue;
                String k = line.substring(0, eq), v = line.substring(eq + 1);
                if (!k.matches("[a-z0-9_]+") || k.length() > 80 || v.length() > 8000) continue;
                if ("true".equals(v)) LocalCfg.put(this, k, true);
                else if ("false".equals(v)) LocalCfg.put(this, k, false);
                else LocalCfg.put(this, k, v);
                n++;
            }
            toast("已导入 " + n + " 项配置");
            rebuild();
        } catch (Throwable t) { toast("导入失败"); }
    }
}
