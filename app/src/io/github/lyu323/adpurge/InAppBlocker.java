package io.github.lyu323.adpurge;

import android.app.Activity;
import android.content.Intent;
import android.view.View;
import android.widget.Toast;

import java.lang.reflect.Field;

/**
 * ⑧ 应用内层（v2.2 加固）：
 *  - 隐私键判定收紧（必须含 ad/advert/guanggao 且排除 load/version/login/pay 等基础配置键）
 *  - 不再用 proceed(args) 改 Toast 参数（参数数量/类型不匹配会崩），改为拿到 Toast 后清空文案
 *  - 所有"拦截"返回 BLOCK，由 SafeHooker 按 void/boolean 生成安全值
 *  - 视图只设 GONE，不改宿主返回值
 */
public final class InAppBlocker {

    private InAppBlocker() {}

    private static View itemViewOf(Object holder) {
        if (holder == null) return null;
        Class<?> c = holder.getClass();
        int d = 0;
        while (c != null && c != Object.class && d++ < 4) {
            try {
                Field f = c.getDeclaredField("itemView");
                f.setAccessible(true);
                Object v = f.get(holder);
                if (v instanceof View) return (View) v;
            } catch (Throwable ignored) {}
            c = c.getSuperclass();
        }
        return null;
    }

    private static void collapse(View v, HookKit k, String what) {
        if (v == null) return;
        try {
            String id = "";
            try {
                int i = v.getId();
                if (i != View.NO_ID) id = v.getResources().getResourceEntryName(i);
            } catch (Throwable ignored) {}
            if (!Matcher.isAdViewClass(v.getClass().getName()) && !Matcher.isAdIdName(id)) return;
            if (v.getVisibility() != View.GONE) {
                v.setVisibility(View.GONE);
                k.hit("inapp " + what + " folded");
            }
        } catch (Throwable ignored) {}
    }

    private static void clearToastText(Toast t) {
        try {
            View v = t.getView();
            if (v instanceof android.widget.TextView) ((android.widget.TextView) v).setText("");
            else if (v instanceof android.view.ViewGroup) {
                android.view.ViewGroup g = (android.view.ViewGroup) v;
                for (int i = 0; i < g.getChildCount(); i++) {
                    View c = g.getChildAt(i);
                    if (c instanceof android.widget.TextView) ((android.widget.TextView) c).setText("");
                }
            }
        } catch (Throwable ignored) {}
    }

    public static int install(final HookKit k, ClassLoader cl) {
        if (!Cfg.on(Cfg.K_INAPP, true)) return 0;
        int before = k.hooks();
        final boolean safe = Cfg.safeMode();

        // 1) 列表适配器：信息流 / 帖子流里的广告条目
        Class<?> adapter = HookKit.find("androidx.recyclerview.widget.RecyclerView$Adapter", cl);
        if (adapter != null) {
            k.hookAll(adapter, "onBindViewHolder", chain -> {
                Object r = chain.proceed();
                if (Cfg.on(Cfg.K_INAPP, true)) {
                    try { if (!chain.getArgs().isEmpty()) collapse(itemViewOf(chain.getArg(0)), k, "RecyclerView"); }
                    catch (Throwable ignored) {}
                }
                return r;
            });
            k.hookAll(adapter, "onCreateViewHolder", chain -> {
                Object r = chain.proceed();
                if (Cfg.on(Cfg.K_INAPP, true)) {
                    try { collapse(itemViewOf(r), k, "RecyclerView.create"); }
                    catch (Throwable ignored) {}
                }
                return r;
            });
        }
        Class<?> base = HookKit.find("android.widget.BaseAdapter", cl);
        if (base != null) k.hookAll(base, "getView", chain -> {
            Object r = chain.proceed();
            try { if (Cfg.on(Cfg.K_INAPP, true) && r instanceof View) collapse((View) r, k, "BaseAdapter"); }
            catch (Throwable ignored) {}
            return r;
        });
        Class<?> lv = HookKit.find("android.widget.ListView", cl);
        if (lv != null) {
            for (final String mn : new String[]{"addHeaderView", "addFooterView"}) {
                k.hookAll(lv, mn, chain -> {
                    if (!Cfg.on(Cfg.K_INAPP, true)) return chain.proceed();
                    try {
                        for (Object a : chain.getArgs())
                            if (a instanceof View && Matcher.isAdViewClass(a.getClass().getName())) {
                                k.hit("inapp ListView " + mn + " blocked");
                                return HookKit.BLOCK;
                            }
                    } catch (Throwable ignored) {}
                    return chain.proceed();
                });
            }
        }

        // 2) 应用内"个性化广告 / 广告推荐"开关自动关（安全模式下不装）
        if (!safe && Cfg.on(Cfg.K_PRIVACY, true)) {
            Class<?> sp = HookKit.find("android.app.SharedPreferencesImpl", cl);
            if (sp != null) {
                k.hookAllReturning(sp, "getBoolean", Boolean.class, chain -> {
                    if (!Cfg.on(Cfg.K_PRIVACY, true)) return chain.proceed();
                    try {
                        Object a = chain.getArg(0);
                        if (a instanceof String && Matcher.isPrivacyKey((String) a)) {
                            k.hit("privacy off " + a);
                            return HookKit.BLOCK;
                        }
                    } catch (Throwable ignored) {}
                    return chain.proceed();
                });
                k.hookAllReturning(sp, "getInt", Integer.class, chain -> {
                    if (!Cfg.on(Cfg.K_PRIVACY, true)) return chain.proceed();
                    try {
                        Object a = chain.getArg(0);
                        if (a instanceof String && Matcher.isPrivacyKey((String) a)) {
                            k.hit("privacy int off " + a);
                            return HookKit.BLOCK;
                        }
                    } catch (Throwable ignored) {}
                    return chain.proceed();
                });
            }
        }

        // 3) 广告落地页跳转（默认关）
        if (!safe && Cfg.on(Cfg.K_LANDING, false)) {
            Class<?> act = HookKit.find("android.app.Activity", cl);
            if (act != null) {
                for (final String mn : new String[]{"startActivity", "startActivityForResult"}) {
                    k.hookAll(act, mn, chain -> {
                        if (!Cfg.on(Cfg.K_LANDING, false)) return chain.proceed();
                        try {
                            for (Object a : chain.getArgs()) {
                                if (!(a instanceof Intent)) continue;
                                Intent i = (Intent) a;
                                String s = i.getComponent() == null ? "" : i.getComponent().getClassName();
                                String u = i.getDataString() == null ? "" : i.getDataString();
                                if (Matcher.isAdActivity(s) || Matcher.isAdUrl(u, false)) {
                                    k.hit("landing blocked " + (s.isEmpty() ? u : s));
                                    return HookKit.BLOCK;
                                }
                            }
                        } catch (Throwable ignored) {}
                        return chain.proceed();
                    });
                }
            }
        }

        // 4) 广告营销 Toast（默认关；不改参数，只清文案）
        if (Cfg.on(Cfg.K_TOAST, false) || Cfg.aggressive()) {
            k.hookAll(Toast.class, "makeText", chain -> {
                if (!(Cfg.on(Cfg.K_TOAST, false) || Cfg.aggressive())) return chain.proceed();
                Object r = chain.proceed();
                try {
                    for (Object a : chain.getArgs())
                        if (a instanceof CharSequence && Matcher.isMarketingText(a.toString())) {
                            if (r instanceof Toast) clearToastText((Toast) r);
                            k.hit("toast ad text cleared");
                            break;
                        }
                } catch (Throwable ignored) {}
                return r;
            });
        }
        return k.hooks() - before;
    }
}
