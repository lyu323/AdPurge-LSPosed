package io.github.lyu323.adpurge;

import android.app.Activity;
import android.view.View;

import io.github.libxposed.api.XposedInterface;

/**
 * ① SDK 层：拦广告 SDK 加载/展示入口。
 * v2.2：一律返回 {@link HookKit#BLOCK}，由 SafeHooker 按方法返回类型生成安全空值；
 * 对 build()/getInstance() 这类返回自定义对象的方法自动改为放行，杜绝 null 解引用闪退。
 */
public final class SdkBlocker {

    private SdkBlocker() {}

    public static int install(final HookKit k, ClassLoader cl, String pkg) {
        if (!Cfg.on(Cfg.K_SDK, true)) return 0;
        int before = k.hooks();
        for (final String[] r : Rules.SDK) {
            Class<?> c = HookKit.find(r[1], cl);
            if (c == null) continue;
            for (int i = 3; i < r.length; i++) {
                final String mn = r[i];
                int got = k.hookAll(c, mn, chain -> {
                    if (!Cfg.on(Cfg.K_SDK, true)) return chain.proceed();
                    k.hit("sdk " + r[0] + "." + mn);
                    return HookKit.BLOCK;
                });
                if (got > 0) AdLog.d("sdk hit " + r[0] + "." + mn + " (" + got + " overloads)");
            }
            // 就绪态只 hook 返回 boolean 的方法，避免对 void/对象方法返回错误类型
            for (final String ready : Rules.SDK_READY_METHODS) {
                k.hookAllReturning(c, ready, Boolean.class, chain -> {
                    if (!Cfg.on(Cfg.K_SDK, true)) return chain.proceed();
                    k.hit("sdk ready=false " + r[0] + "." + ready);
                    return HookKit.BLOCK;
                });
            }
        }
        // 按应用定制：私有广告位类名（通用 SDK 规则之外的精准补充）
        if (!Cfg.safeMode()) {
            for (final String[] ar : Rules.APP_RULES) {
                if (!ar[0].equals(pkg)) continue;
                for (int i = 1; i < ar.length; i++) {
                    final String cn = ar[i];
                    Class<?> c = HookKit.find(cn, cl);
                    if (c == null) continue;
                    for (final String mn : new String[]{"loadAd", "showAd", "load", "show",
                            "setAdListener", "init", "initialize", "bindAd", "requestAd"}) {
                        int got = k.hookAll(c, mn, chain -> {
                            if (!Cfg.on(Cfg.K_SDK, true)) return chain.proceed();
                            k.hit("app-specific " + pkg + " " + cn + "." + mn);
                            return HookKit.BLOCK;
                        });
                        if (got > 0) AdLog.d("app-specific hit " + pkg + " " + cn + "." + mn);
                    }
                    // 私有广告 View：proceed 之后设 GONE，不改参数、不返回 null
                    Class<?> vc = c;
                    if (View.class.isAssignableFrom(vc)) {
                        k.hookAll(vc, "setVisibility", chain -> {
                            Object r = chain.proceed();
                            try {
                                Object o = chain.getThisObject();
                                if (o instanceof View && ((View) o).getVisibility() != View.GONE)
                                    ((View) o).setVisibility(View.GONE);
                            } catch (Throwable ignored) {}
                            return r;
                        });
                    }
                }
            }
        }
        // 广告 SDK 全屏 Activity：onCreate 之后立刻 finish（不改返回值、不改参数）
        Class<?> act = HookKit.find("android.app.Activity", cl);
        if (act != null) {
            k.hookAll(act, "onCreate",
                    (XposedInterface.Hooker) chain -> {
                        Object r = chain.proceed();
                        try {
                            if (!Cfg.on(Cfg.K_SDK, true)) return r;
                            Object o = chain.getThisObject();
                            if (o instanceof Activity && Matcher.isAdActivity(o.getClass().getName())) {
                                ((Activity) o).finish();
                                k.hit("ad activity finished " + o.getClass().getName());
                            }
                        } catch (Throwable ignored) {}
                        return r;
                    });
        }
        return k.hooks() - before;
    }
}
