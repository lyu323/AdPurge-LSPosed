package io.github.lyu323.adpurge;

import android.app.Dialog;
import android.view.View;
import android.view.ViewGroup;
import android.widget.PopupWindow;
import android.widget.TextView;

/**
 * ⑥ 弹窗广告层（v2 新增）：Dialog.show / PopupWindow 三个 show 方法。
 * 强营销词命中即拦；弱信号要求"推广/活动"+动作词；登录/验证/权限/协议/更新/支付等一律放行。
 * 判定异常一律放行，绝不把异常抛回宿主。
 */
public final class DialogBlocker {

    private DialogBlocker() {}

    /** 收集视图树里的文案，最多 40 个 TextView、12 层深。 */
    private static String textOf(View v, int depth, int[] count) {
        if (v == null || depth > 12 || count[0] > 40) return "";
        StringBuilder sb = new StringBuilder();
        try {
            if (v instanceof TextView) {
                count[0]++;
                CharSequence t = ((TextView) v).getText();
                if (t != null) sb.append(t.toString()).append('\n');
            }
            if (v instanceof ViewGroup) {
                ViewGroup g = (ViewGroup) v;
                for (int i = 0; i < g.getChildCount(); i++)
                    sb.append(textOf(g.getChildAt(i), depth + 1, count));
            }
        } catch (Throwable ignored) {}
        return sb.toString();
    }

    private static boolean block(HookKit k, String what, String text) {
        if (!Cfg.on(Cfg.K_DIALOG, true)) return false;
        if (!Matcher.isMarketingText(text)) return false;
        k.hit("popup blocked " + what + " [" +
                text.replace('\n', ' ').substring(0, Math.min(48, text.length())) + "]");
        return true;
    }

    public static int install(final HookKit k, ClassLoader cl) {
        if (!Cfg.on(Cfg.K_DIALOG, true)) return 0;
        int before = k.hooks();
        k.hookAll(Dialog.class, "show", chain -> {
            try {
                Object o = chain.getThisObject();
                if (o instanceof Dialog) {
                    View d = ((Dialog) o).getWindow() == null ? null :
                            ((Dialog) o).getWindow().getDecorView();
                    if (d != null && block(k, "Dialog", textOf(d, 0, new int[]{0}))) {
                        ((Dialog) o).dismiss();
                        return null; // 不 proceed：弹窗不展示
                    }
                }
            } catch (Throwable ignored) {}
            return chain.proceed();
        });
        {
            for (String mn : new String[]{"showAtLocation", "showAsDropDown"}) {
                k.hookAll(PopupWindow.class, mn, chain -> {
                    try {
                        Object o = chain.getThisObject();
                        if (o instanceof PopupWindow) {
                            View v = ((PopupWindow) o).getContentView();
                            if (v != null && block(k, "PopupWindow." + mn,
                                    textOf(v, 0, new int[]{0}))) {
                                ((PopupWindow) o).dismiss();
                                return null;
                            }
                        }
                    } catch (Throwable ignored) {}
                    return chain.proceed();
                });
            }
        }
        return k.hooks() - before;
    }
}
