package io.github.lyu323.adpurge;

import io.github.libxposed.service.XposedService;

/**
 * 框架信息防御式显示（v2.2）：
 * 部分 LSPosed 分支/修改版的 IXposedService getter 返回值会错位或为空
 * （用户截图里出现过 "已连接 null LSPosed · 框架 API 0"），
 * 这里统一做合理性校验与错位修正，界面绝不显示 null / 0 / ? 这种尴尬文本。
 */
public final class FrameworkInfo {

    private FrameworkInfo() {}

    private static String clean(String s) {
        if (s == null) return null;
        String t = s.trim();
        if (t.isEmpty() || "null".equalsIgnoreCase(t) || "?".equals(t)) return null;
        return t;
    }

    private static boolean looksLikeName(String s) {
        if (s == null) return false;
        String l = s.toLowerCase(java.util.Locale.US);
        return l.contains("lsposed") || l.contains("xposed") || l.contains("vector") ||
                l.contains("lspatch") || l.contains("zygisk") || l.contains("shattered");
    }

    public static String describe(XposedService s) {
        if (s == null) return "未连接";
        String name = clean(s.getFrameworkName());
        String ver = clean(s.getFrameworkVersion());
        int api = s.getApiVersion();
        long code = s.getFrameworkVersionCode();
        // 错位修正：version 槽里装的是框架名
        if (name == null && looksLikeName(ver)) { name = ver; ver = null; }
        if (name != null && name.equals(ver)) ver = null;
        if (api < 100 || api > 1000) api = 0;   // 0 / 越界都视为不可信

        StringBuilder sb = new StringBuilder("已连接 ");
        sb.append(name == null ? "Xposed 框架" : name);
        if (ver != null) sb.append(' ').append(ver);
        if (code > 0 && code < 100000) sb.append(" (").append(code).append(')');
        if (api > 0) sb.append(" · 框架 API ").append(api);
        else sb.append(" · 框架 API 暂不可用（不影响拦截）");
        return sb.toString();
    }

    public static boolean remoteCapable(XposedService s) {
        if (s == null) return false;
        try { return (s.getFrameworkProperties() & 2L) != 0; }
        catch (Throwable t) { return false; }
    }

    /** 诊断信息（一键复制用）。 */
    public static String diagnostic(XposedService s) {
        StringBuilder sb = new StringBuilder();
        sb.append("净广 AdPurge ").append(Rules.VERSION).append('\n');
        sb.append("规则格式 v").append(Rules.FORMAT).append('\n');
        sb.append(describe(s)).append('\n');
        sb.append(Matcher.stats()).append('\n');
        sb.append("应用档位：off=");
        int off = 0, safe = 0, hide = 0;
        for (String[] p : Rules.APP_PROFILES) {
            if ("off".equals(p[1])) off++;
            if ("safe".equals(p[1])) safe++;
            if ("hide".equals(p[1])) hide++;
        }
        sb.append(off).append(" / safe=").append(safe).append(" / hide=").append(hide)
          .append(" / 共 ").append(Rules.profileCount()).append('\n');
        sb.append("反检测：").append(Rules.securityActivityCount()).append(" 类检测页 / ")
          .append(Rules.detectClassCount()).append(" 个类名线索\n");
        int n = 0;
        try { n = s == null ? 0 : s.getScope().size(); } catch (Throwable ignored) {}
        sb.append("接口返回作用域：").append(n).append(" 个（0 不代表未勾选）\n");
        sb.append("配置通道：LocalCfg 本地暂存 + GetConfig 兜底");
        if (s != null) sb.append(" + Remote Preferences 双写");
        return sb.toString();
    }
}
