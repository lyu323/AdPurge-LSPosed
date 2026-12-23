package io.github.lyu323.adpurge;

import android.webkit.WebResourceResponse;
import android.webkit.WebView;

import java.io.ByteArrayInputStream;

/** ③ 域名层（v2.1 增强）：WebView / WebViewClient / X5 / OkHttp 请求改写，不掐断调用链。
 *  新增 shouldInterceptRequest（应用内 WebView 广告资源直接返回空响应）与 loadDataWithBaseURL 改写。 */
public final class NetBlocker {

    private static final String SINK = "http://127.0.0.1:1/";
    private NetBlocker() {}

    /** 把参数里的广告 URL 改写掉再 proceed；没有命中就原样放行。 */
    private static io.github.libxposed.api.XposedInterface.Hooker rewrite(
            final HookKit k, final String api, final String sink, final boolean tracking) {
        return chain -> {
            if (!Cfg.on(Cfg.K_NET, true)) return chain.proceed();
            try {
                Object[] a = chain.getArgs().toArray();
                for (int i = 0; i < a.length; i++) {
                    if (!(a[i] instanceof String)) continue;
                    String u = (String) a[i];
                    if (!Matcher.isAdUrl(u, tracking)) continue;
                    a[i] = sink;
                    k.hit("net " + api + " " + Matcher.hostOf(u) + " -> " + sink);
                    return chain.proceed(a);
                }
            } catch (Throwable ignored) {}
            return chain.proceed();
        };
    }

    private static boolean argsHit(Object[] args, boolean tracking) {
        for (Object a : args) {
            if (a instanceof String && Matcher.isAdUrl((String) a, tracking)) return true;
            if (a != null) {
                try {
                    Object u = a.getClass().getMethod("getUrl").invoke(a);
                    if (u != null && Matcher.isAdUrl(String.valueOf(u), tracking)) return true;
                } catch (Throwable ignored) {}
                try {
                    Object u = a.getClass().getMethod("url").invoke(a);
                    if (u != null && Matcher.isAdUrl(String.valueOf(u), tracking)) return true;
                } catch (Throwable ignored) {}
            }
        }
        return false;
    }

    public static int install(final HookKit k, ClassLoader cl) {
        if (!Cfg.on(Cfg.K_NET, true)) return 0;
        final boolean tracking = Cfg.on(Cfg.K_TRACKING, false);
        int before = k.hooks();
        k.hookAll(WebView.class, "loadUrl", rewrite(k, "WebView.loadUrl", "about:blank", tracking));
        k.hookAll(WebView.class, "postUrl", rewrite(k, "WebView.postUrl", "about:blank", tracking));
        k.hookAll(WebView.class, "loadDataWithBaseURL",
                rewrite(k, "WebView.loadDataWithBaseURL", "about:blank", tracking));

        Class<?> client = HookKit.find("android.webkit.WebViewClient", cl);
        if (client != null) {
            k.hookAll(client, "shouldOverrideUrlLoading", chain -> {
                if (!Cfg.on(Cfg.K_NET, true)) return chain.proceed();
                try {
                    if (argsHit(chain.getArgs().toArray(), tracking)) {
                        k.hit("net WebViewClient blocked " + chain.getArgs());
                        return Boolean.TRUE;
                    }
                } catch (Throwable ignored) {}
                return chain.proceed();
            });
            // 应用内 WebView 广告资源：直接返回空响应，请求根本不出去
            k.hookAll(client, "shouldInterceptRequest", chain -> {
                if (!Cfg.on(Cfg.K_NET, true)) return chain.proceed();
                try {
                    if (argsHit(chain.getArgs().toArray(), tracking)) {
                        k.hit("net WebView resource blocked " + chain.getArgs());
                        return new WebResourceResponse("text/plain", "utf-8",
                                new ByteArrayInputStream(new byte[0]));
                    }
                } catch (Throwable ignored) {}
                return chain.proceed();
            });
        }
        // 腾讯 X5 内核
        Class<?> x5 = HookKit.find("com.tencent.smtt.sdk.WebView", cl);
        if (x5 != null) {
            k.hookAll(x5, "loadUrl", rewrite(k, "X5.loadUrl", "about:blank", tracking));
            k.hookAll(x5, "postUrl", rewrite(k, "X5.postUrl", "about:blank", tracking));
            k.hookAll(x5, "loadDataWithBaseURL",
                    rewrite(k, "X5.loadDataWithBaseURL", "about:blank", tracking));
        }
        Class<?> x5c = HookKit.find("com.tencent.smtt.sdk.WebViewClient", cl);
        if (x5c != null) k.hookAll(x5c, "shouldOverrideUrlLoading", chain -> {
            if (!Cfg.on(Cfg.K_NET, true)) return chain.proceed();
            try {
                if (argsHit(chain.getArgs().toArray(), tracking)) {
                    k.hit("net X5 WebViewClient blocked");
                    return Boolean.TRUE;
                }
            } catch (Throwable ignored) {}
            return chain.proceed();
        });
        // OkHttp3 / OkHttp 旧版 / HttpUrlConnection 的 URL 构造入口
        Class<?> b = HookKit.find("okhttp3.Request$Builder", cl);
        if (b != null) k.hookAll(b, "url", rewrite(k, "okhttp3.Request.Builder.url", SINK, tracking));
        Class<?> b2 = HookKit.find("com.squareup.okhttp.Request$Builder", cl);
        if (b2 != null) k.hookAll(b2, "url", rewrite(k, "okhttp2.Request.Builder.url", SINK, tracking));
        return k.hooks() - before;
    }
}
