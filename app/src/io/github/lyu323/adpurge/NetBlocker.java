package io.github.lyu323.adpurge;

import android.webkit.WebView;

import java.util.Set;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;
import de.robv.android.xposed.callbacks.XC_LoadPackage;

/**
 * 第三层：域名层拦截（AdClose / Ads Kill 的做法）。
 * 不返回 null、不抛异常、不掐断调用链，只把广告 URL 改写掉：
 *   WebView.loadUrl/postUrl -> about:blank
 *   okhttp3.Request.Builder.url(String) -> http://127.0.0.1:1/（连接失败 = 无广告分支）
 * 这样统计/登录/播放等基础服务不会因拦截而崩。
 */
public final class NetBlocker {

    private static final String SINK = "http://127.0.0.1:1/";
    private NetBlocker() {}

    private static XC_MethodHook rewrite(final String api, final String sink, final boolean tracking) {
        return new XC_MethodHook() {
            @Override protected void beforeHookedMethod(MethodHookParam p) {
                try {
                    if (p.args == null) return;
                    for (int i = 0; i < p.args.length; i++) {
                        if (!(p.args[i] instanceof String)) continue;
                        String u = (String) p.args[i];
                        if (!Matcher.isAdUrl(u, tracking)) continue;
                        p.args[i] = sink;
                        AdLog.d("net " + api + " " + Matcher.hostOf(u) + " -> " + sink);
                        return;
                    }
                } catch (Throwable ignored) {}
            }
        };
    }

    public static int install(final XC_LoadPackage.LoadPackageParam lp, final String pkg) {
        if (!Cfg.on(Cfg.K_NET, true)) return 0;
        final boolean tracking = Cfg.on(Cfg.K_TRACKING, false);
        int hits = 0;
        try {
            Set<XC_MethodHook.Unhook> h1 = XposedBridge.hookAllMethods(WebView.class, "loadUrl",
                    rewrite("WebView.loadUrl", "about:blank", tracking));
            Set<XC_MethodHook.Unhook> h2 = XposedBridge.hookAllMethods(WebView.class, "postUrl",
                    rewrite("WebView.postUrl", "about:blank", tracking));
            if (h1 != null) hits += h1.size();
            if (h2 != null) hits += h2.size();
        } catch (Throwable t) { AdLog.d("WebView hook failed: " + t); }

        // OkHttp3：Request.Builder.url(String) 是绝大多数国内 App 的广告请求入口
        try {
            Class<?> b = XposedHelpers.findClassIfExists("okhttp3.Request$Builder", lp.classLoader);
            if (b != null) {
                Set<XC_MethodHook.Unhook> h = XposedBridge.hookAllMethods(b, "url",
                        rewrite("okhttp3.Request.Builder.url", SINK, tracking));
                if (h != null) hits += h.size();
            }
        } catch (Throwable t) { AdLog.d("okhttp3 hook failed: " + t); }
        return hits;
    }
}
