package io.github.lyu323.adpurge;

import android.view.View;
import android.view.ViewGroup;

/**
 * ② 视图层：广告 View 一律折叠为 GONE。
 * v2.2 关键修复：不再"跳过 addView"。v2.1 拦截 addView 后宿主继续访问该 view 的
 * parent / LayoutParams 会 NPE 闪退；现在先让 view 正常进视图树，再立刻设 GONE，
 * 视觉上等效且不会破坏宿主的引用链。
 */
public final class ViewBlocker {

    private ViewBlocker() {}

    private static boolean isAdView(View v) {
        if (v == null) return false;
        if (Matcher.isAdViewClass(v.getClass().getName())) return true;
        try {
            int id = v.getId();
            if (id != View.NO_ID)
                return Matcher.isAdIdName(v.getResources().getResourceEntryName(id));
        } catch (Throwable ignored) {}
        return false;
    }

    public static int install(final HookKit k, ClassLoader cl) {
        if (!Cfg.on(Cfg.K_VIEW, true)) return 0;
        int before = k.hooks();
        k.hookAll(ViewGroup.class, "addView", chain -> {
            Object r = chain.proceed();
            try {
                if (!Cfg.on(Cfg.K_VIEW, true)) return r;
                for (Object a : chain.getArgs()) {
                    if (!(a instanceof View)) continue;
                    View v = (View) a;
                    if (isAdView(v) && v.getVisibility() != View.GONE) {
                        v.setVisibility(View.GONE);
                        k.hit("view folded " + v.getClass().getName());
                    }
                }
            } catch (Throwable ignored) {}
            return r;
        });
        k.hookAll(View.class, "setVisibility", chain -> {
            if (!Cfg.on(Cfg.K_VIEW, true)) return chain.proceed();
            try {
                Object o = chain.getThisObject();
                if (o instanceof View && isAdView((View) o)) {
                    Object[] a = chain.getArgs().toArray();
                    if (a.length > 0 && !Integer.valueOf(View.GONE).equals(a[0])) {
                        a[0] = Integer.valueOf(View.GONE);
                        k.hit("view kept GONE " + o.getClass().getName());
                        return chain.proceed(a);
                    }
                }
            } catch (Throwable ignored) {}
            return chain.proceed();
        });
        return k.hooks() - before;
    }
}
