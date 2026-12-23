package io.github.lyu323.adpurge;

import android.app.Application;
import android.content.Context;
import android.content.Intent;
import android.view.View;
import android.widget.Toast;

import java.lang.reflect.Field;

/**
 * ⑧ 应用内广告层（v2.1 核心新增，针对"不止跳过开屏"）：
 *  - Application.onCreate 后加载本地配置兜底通道
 *  - RecyclerView.Adapter / BaseAdapter.getView：信息流里的广告条目 View 直接折叠
 *  - SharedPreferencesImpl：把"个性化广告 / 广告推荐"开关读成关闭（应用内广告开关自动关）
 *  - Activity.startActivity：拦广告落地页跳转（默认关）
 *  - Toast.makeText：广告营销 Toast（默认关，激进模式可开）
 * 所有判定都包 try/catch，任何失败都原样 proceed，绝不把异常抛回宿主。
 */
public final class InAppBlocker {

    private InAppBlocker() {}

    private static boolean privacyKey(String key) {
        if (key == null) return false;
        String s = key.toLowerCase(java.util.Locale.US);
        for (String k : Rules.PRIVACY_KEYS) if (s.contains(k)) return true;
        return false;
    }

    private static View itemViewOf(Object holder) {
        if (holder == null) return null;
        Class<?> c = holder.getClass();
        while (c != null && c != Object.class) {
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
            if (!Matcher.isAdViewClass(v.getClass().getName()) &&
                    !Matcher.isAdIdName(v.getResources().getResourceEntryName(v.getId()))) return;
            if (v.getVisibility() != View.GONE) {
                v.setVisibility(View.GONE);
                k.hit("inapp " + what + " folded " + v.getClass().getName());
            }
        } catch (Throwable ignored) {}
    }

    public static int install(final HookKit k, ClassLoader cl) {
        if (!Cfg.on(Cfg.K_INAPP, true)) return 0;
        int before = k.hooks();

        // 1) 列表适配器：信息流 / 帖子流里的广告条目
        Class<?> adapter = HookKit.find("androidx.recyclerview.widget.RecyclerView$Adapter", cl);
        if (adapter == null) adapter = HookKit.find("androidx.recyclerview.widget.RecyclerView.Adapter", cl);
        if (adapter != null) {
            k.hookAll(adapter, "onBindViewHolder", chain -> {
                if (!Cfg.on(Cfg.K_INAPP, true)) return chain.proceed();
                Object r = chain.proceed();
                try {
                    if (chain.getArgs().size() > 0) collapse(itemViewOf(chain.getArg(0)), k, "RecyclerView");
                } catch (Throwable ignored) {}
                return r;
            });
            k.hookAll(adapter, "onCreateViewHolder", chain -> {
                if (!Cfg.on(Cfg.K_INAPP, true)) return chain.proceed();
                Object r = chain.proceed();
                try { collapse(itemViewOf(r), k, "RecyclerView.create"); }
                catch (Throwable ignored) {}
                return r;
            });
        }
        Class<?> base = HookKit.find("android.widget.BaseAdapter", cl);
        if (base != null) k.hookAll(base, "getView", chain -> {
            if (!Cfg.on(Cfg.K_INAPP, true)) return chain.proceed();
            Object r = chain.proceed();
            try { if (r instanceof View) collapse((View) r, k, "BaseAdapter"); }
            catch (Throwable ignored) {}
            return r;
        });
        // ListView 的 header/footer 广告位
        Class<?> lv = HookKit.find("android.widget.ListView", cl);
        if (lv != null) {
            k.hookAll(lv, "addHeaderView", chain -> {
                if (!Cfg.on(Cfg.K_INAPP, true)) return chain.proceed();
                try {
                    for (Object a : chain.getArgs()) if (a instanceof View && Matcher.isAdViewClass(a.getClass().getName())) {
                        k.hit("inapp ListView header blocked");
                        return null;
                    }
                } catch (Throwable ignored) {}
                return chain.proceed();
            });
            k.hookAll(lv, "addFooterView", chain -> {
                if (!Cfg.on(Cfg.K_INAPP, true)) return chain.proceed();
                try {
                    for (Object a : chain.getArgs()) if (a instanceof View && Matcher.isAdViewClass(a.getClass().getName())) {
                        k.hit("inapp ListView footer blocked");
                        return null;
                    }
                } catch (Throwable ignored) {}
                return chain.proceed();
            });
        }

        // 2) 应用内"个性化广告 / 广告推荐"开关自动关
        if (Cfg.on(Cfg.K_PRIVACY, true)) {
            Class<?> sp = HookKit.find("android.app.SharedPreferencesImpl", cl);
            if (sp != null) {
                k.hookAll(sp, "getBoolean", chain -> {
                    if (!Cfg.on(Cfg.K_PRIVACY, true)) return chain.proceed();
                    try {
                        Object a = chain.getArg(0);
                        if (a instanceof String && privacyKey((String) a)) {
                            k.hit("privacy off " + a);
                            return Boolean.FALSE;
                        }
                    } catch (Throwable ignored) {}
                    return chain.proceed();
                });
                k.hookAll(sp, "getInt", chain -> {
                    if (!Cfg.on(Cfg.K_PRIVACY, true)) return chain.proceed();
                    try {
                        Object a = chain.getArg(0);
                        if (a instanceof String && privacyKey((String) a)) {
                            k.hit("privacy int off " + a);
                            return Integer.valueOf(0);
                        }
                    } catch (Throwable ignored) {}
                    return chain.proceed();
                });
            }
        }

        // 3) 广告落地页跳转（默认关，避免误伤正常跳转）
        if (Cfg.on(Cfg.K_LANDING, false)) {
            Class<?> act = HookKit.find("android.app.Activity", cl);
            if (act != null) {
                for (String mn : new String[]{"startActivity", "startActivityForResult"}) {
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
                                    return null;
                                }
                            }
                        } catch (Throwable ignored) {}
                        return chain.proceed();
                    });
                }
            }
        }

        // 4) 广告营销 Toast（默认关，仅激进模式）
        if (Cfg.on(Cfg.K_TOAST, false) || Cfg.aggressive()) {
            k.hookAll(Toast.class, "makeText", chain -> {
                if (!(Cfg.on(Cfg.K_TOAST, false) || Cfg.aggressive())) return chain.proceed();
                try {
                    for (Object a : chain.getArgs()) {
                        if (a instanceof CharSequence && Matcher.isMarketingText(a.toString())) {
                            Object[] args = chain.getArgs().toArray();
                            for (int i = 0; i < args.length; i++)
                                if (args[i] instanceof CharSequence) args[i] = "";
                            k.hit("toast ad text suppressed");
                            return chain.proceed(args);
                        }
                    }
                } catch (Throwable ignored) {}
                return chain.proceed();
            });
        }
        return k.hooks() - before;
    }
}
