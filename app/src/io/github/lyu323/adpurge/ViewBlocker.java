package io.github.lyu323.adpurge;

import android.view.View;
import android.view.ViewGroup;

/** ② 名称层：addView / setVisibility 按类名与资源 id 摘除广告 View 并折叠空位。 */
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
            if (!Cfg.on(Cfg.K_VIEW, true)) return chain.proceed();
            try {
                for (Object a : chain.getArgs()) {
                    if (!(a instanceof View)) continue;
                    View v = (View) a;
                    if (isAdView(v)) {
                        v.setVisibility(View.GONE);
                        k.hit("view blocked " + v.getClass().getName());
                        return null; // 不调用 proceed：广告 View 根本不进视图树
                    }
                }
            } catch (Throwable ignored) {}
            return chain.proceed();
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
