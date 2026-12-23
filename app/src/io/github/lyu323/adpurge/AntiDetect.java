package io.github.lyu323.adpurge;

import android.app.Activity;
import android.content.Intent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import java.io.File;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

import io.github.libxposed.api.XposedInterface;

/**
 * ⑨ 反检测 / 环境净化层（v2.3 新增，针对「当前版本不安全 请在正规应用市场下载」这类拦截页）。
 *
 * <p>参照 XposedHider / AdClose / Privacy Space / SkipParip 的公开思路，覆盖五类常见检测：
 * <ol>
 *   <li>应用列表：PackageManager 结果里过滤框架/模块包名</li>
 *   <li>自造异常查栈：Throwable.getStackTrace 过滤框架痕迹帧</li>
 *   <li>ClassLoader 探测：loadClass / Class.forName 命中框架类时抛 ClassNotFoundException</li>
 *   <li>文件探测：File.exists 对 xposed/magisk/su 等路径返回 false</li>
 *   <li>安装来源：getInstallerPackageName 返回正规市场包名</li>
 * </ol>
 * 再加上「不让检测页启动」：startActivity 命中安全检测 Activity 时直接不启动；
 * 兜底条件 finish（非 task root 才 finish，绝不把 launcher 干掉）；视图层只隐藏文案容器与按钮。
 *
 * <p>只在 {@link Cfg#antiDetectEnabled()} 时安装（全局开关 + hide 档），
 * 保证绝大多数 App 不受这层高频 hook 影响 —— 这是「更流畅」的前提。
 * 全部返回值经 SafeHooker 类型安全包装，异常自动回退。
 */
public final class AntiDetect {

    private static final int MAX_SCAN = 10;

    private AntiDetect() {}

    private static String classNameOf(Object o) {
        try {
            Field f = o.getClass().getField("packageName");
            Object v = f.get(o);
            return v instanceof String ? (String) v : null;
        } catch (Throwable ignored) {}
        return null;
    }

    /** 从 PackageManager 返回的列表里剔除框架/模块/检测工具条目。 */
    private static Object filterList(Object r, HookKit k) {
        if (!(r instanceof List)) return r;
        try {
            List<?> src = (List<?>) r;
            List<Object> out = new ArrayList<Object>(src.size());
            int removed = 0;
            for (Object o : src) {
                if (o != null && Matcher.isFrameworkPackage(classNameOf(o))) { removed++; continue; }
                out.add(o);
            }
            if (removed > 0) {
                k.hit("antidetect package list filtered " + removed);
                return out;
            }
        } catch (Throwable ignored) {}
        return r;
    }

    private static boolean securityIntent(Object a) {
        if (!(a instanceof Intent)) return false;
        try {
            Intent i = (Intent) a;
            String c = i.getComponent() == null ? "" : i.getComponent().getClassName();
            return Matcher.isSecurityActivity(c);
        } catch (Throwable t) { return false; }
    }

    /** 隐藏安全提示文案所在的容器，并禁用"去下载"之类按钮；不 finish 主界面。 */
    private static void degradeView(View v, int depth, HookKit k) {
        if (v == null || depth > MAX_SCAN) return;
        try {
            if (v instanceof TextView && Matcher.isSecurityText(((TextView) v).getText())) {
                View p = v;
                for (int i = 0; i < 3 && p.getParent() instanceof View; i++)
                    p = (View) p.getParent();
                p.setVisibility(View.GONE);
                p.setEnabled(false);
                k.hit("antidetect security tip hidden");
                return;
            }
            if (v instanceof ViewGroup) {
                ViewGroup g = (ViewGroup) v;
                for (int i = 0; i < g.getChildCount(); i++)
                    degradeView(g.getChildAt(i), depth + 1, k);
            }
        } catch (Throwable ignored) {}
    }

    public static int install(final HookKit k, ClassLoader cl, String pkg) {
        if (!Cfg.antiDetectEnabled()) return 0;
        int before = k.hooks();

        // --- 1) 不让安全检测页启动（最有效、最低风险） ---
        Class<?> act = HookKit.find("android.app.Activity", cl);
        if (act != null) {
            for (final String mn : new String[]{"startActivity", "startActivityForResult"}) {
                k.hookAll(act, mn, chain -> {
                    if (!Cfg.antiDetectEnabled()) return chain.proceed();
                    try {
                        for (Object a : chain.getArgs())
                            if (securityIntent(a)) {
                                k.hit("antidetect security activity blocked");
                                return HookKit.BLOCK;
                            }
                    } catch (Throwable ignored) {}
                    return chain.proceed();
                });
            }
            // 兜底：检测页已经起来时，非 task root 才 finish；task root 只做视图降级
            k.hookAll(act, "onResume", chain -> {
                Object r = chain.proceed();
                try {
                    if (!Cfg.antiDetectEnabled()) return r;
                    Object o = chain.getThisObject();
                    if (!(o instanceof Activity)) return r;
                    final Activity a = (Activity) o;
                    if (!Matcher.isSecurityActivity(a.getClass().getName())) return r;
                    if (!a.isTaskRoot()) {
                        a.finish();
                        k.hit("antidetect security activity finished (not task root)");
                    } else {
                        View root = a.getWindow() == null ? null : a.getWindow().getDecorView();
                        if (root != null) root.post(() -> degradeView(root, 0, k));
                        k.hit("antidetect task-root degraded (view only)");
                    }
                } catch (Throwable ignored) {}
                return r;
            });
        }
        Class<?> ctx = HookKit.find("android.app.ContextImpl", cl);
        if (ctx != null) k.hookAll(ctx, "startActivity", chain -> {
            if (!Cfg.antiDetectEnabled()) return chain.proceed();
            try {
                for (Object a : chain.getArgs())
                    if (securityIntent(a)) {
                        k.hit("antidetect ContextImpl security activity blocked");
                        return HookKit.BLOCK;
                    }
            } catch (Throwable ignored) {}
            return chain.proceed();
        });

        // --- 2) ClassLoader / Class.forName 探测 → 受控抛 ClassNotFoundException ---
        Class<?> loader = HookKit.find("java.lang.ClassLoader", cl);
        if (loader != null) k.hookAll(loader, "loadClass", chain -> {
            if (!Cfg.antiDetectEnabled()) return chain.proceed();
            try {
                Object a = chain.getArg(0);
                if (a instanceof String && Matcher.isDetectClassName((String) a)) {
                    k.hit("antidetect loadClass hidden " + a);
                    return HookKit.THROW_CNF;
                }
            } catch (Throwable ignored) {}
            return chain.proceed();
        });
        k.hookAll(Class.class, "forName", chain -> {
            if (!Cfg.antiDetectEnabled()) return chain.proceed();
            try {
                Object a = chain.getArg(0);
                if (a instanceof String && Matcher.isDetectClassName((String) a)) {
                    k.hit("antidetect forName hidden " + a);
                    return HookKit.THROW_CNF;
                }
            } catch (Throwable ignored) {}
            return chain.proceed();
        });

        // --- 3) 自造异常查栈 → 过滤框架痕迹帧 ---
        k.hookAll(Throwable.class, "getStackTrace", chain -> {
            if (!Cfg.antiDetectEnabled()) return chain.proceed();
            Object r = chain.proceed();
            try {
                if (!(r instanceof StackTraceElement[])) return r;
                StackTraceElement[] src = (StackTraceElement[]) r;
                List<StackTraceElement> out = new ArrayList<StackTraceElement>(src.length);
                for (StackTraceElement e : src)
                    if (e != null && !Matcher.isFrameworkTrace(e.getClassName())) out.add(e);
                if (out.size() != src.length) {
                    k.hit("antidetect stack sanitized " + (src.length - out.size()));
                    return out.toArray(new StackTraceElement[out.size()]);
                }
            } catch (Throwable ignored) {}
            return r;
        });

        // --- 4) 文件探测 → 敏感路径 exists()=false ---
        k.hookAll(File.class, "exists", chain -> {
            if (!Cfg.antiDetectEnabled()) return chain.proceed();
            try {
                Object o = chain.getThisObject();
                if (o instanceof File && Matcher.isDetectPath(((File) o).getPath())) {
                    k.hit("antidetect path hidden");
                    return HookKit.BLOCK;
                }
            } catch (Throwable ignored) {}
            return chain.proceed();
        });

        // --- 5) 应用列表 / 安装来源 ---
        Class<?> pm = HookKit.find("android.app.ApplicationPackageManager", cl);
        if (pm != null) {
            for (final String mn : new String[]{"getInstalledPackages", "getInstalledApplications"}) {
                k.hookAll(pm, mn, chain -> {
                    if (!Cfg.antiDetectEnabled()) return chain.proceed();
                    return filterList(chain.proceed(), k);
                });
            }
            k.hookAll(pm, "getInstallerPackageName", chain -> {
                if (!Cfg.antiDetectEnabled()) return chain.proceed();
                try {
                    Object a = chain.getArg(0);
                    if (a instanceof String && pkg.equals(a)) {
                        k.hit("antidetect installer normalized");
                        return Matcher.installerFor(pkg);
                    }
                } catch (Throwable ignored) {}
                return chain.proceed();
            });
        }
        return k.hooks() - before;
    }
}
