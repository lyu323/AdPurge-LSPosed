package io.github.lyu323.adpurge;

import android.webkit.WebView;

/** ③ 域名层：WebView / WebViewClient / X5 / OkHttp 请求改写，不掐断调用链。 */
public final class NetBlocker {

    private static final String SINK = "http://127.0.0.1:1/";
    private NetBlocker() {}

    /** 把参数里的广告 URL 改写掉再 proceed；没有命中就原样放行。 */
    private static io.github.libxposed.api.XposedInterface.Hooker rewrite(
            final HookKit k, final String api, final String sink, final boolean tracking) {
        return chain -> {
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

    public static int install(final HookKit k, ClassLoader cl) {
        if (!Cfg.on(Cfg.K_NET, true)) return 0;
        final boolean tracking = Cfg.on(Cfg.K_TRACKING, false);
        int before = k.hooks();
        k.hookAll(WebView.class, "loadUrl", rewrite(k, "WebView.loadUrl", "about:blank", tracking));
        k.hookAll(WebView.class, "postUrl", rewrite(k, "WebView.postUrl", "about:blank", tracking));

        // shouldOverrideUrlLoading：命中广告 URL 直接返回 true（已处理），不再往下加载
        Class<?> client = HookKit.find("android.webkit.WebViewClient", cl);
        if (client != null) {
            k.hookAll(client, "shouldOverrideUrlLoading", chain -> {
                try {
                    for (Object a : chain.getArgs()) {
                        if (!(a instanceof String)) continue;
                        if (Matcher.isAdUrl((String) a, tracking)) {
                            k.hit("net WebViewClient blocked " + Matcher.hostOf((String) a));
                            return Boolean.TRUE;
                        }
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
        }
        // OkHttp3：Request.Builder.url(String)
        Class<?> b = HookKit.find("okhttp3.Request$Builder", cl);
        if (b != null) k.hookAll(b, "url", rewrite(k, "okhttp3.Request.Builder.url", SINK, tracking));
        return k.hooks() - before;
    }
}
