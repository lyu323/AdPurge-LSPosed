package io.github.lyu323.adpurge;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;

import de.robv.android.xposed.IXposedHookLoadPackage;
import de.robv.android.xposed.XC_MethodReplacement;
import de.robv.android.xposed.XposedHelpers;
import de.robv.android.xposed.callbacks.XC_LoadPackage;

/** xposed_init 指定的入口：按包名分流，五层拦截逐一安装。 */
public class MainHook implements IXposedHookLoadPackage {

    private static final Set<String> NEVER = new HashSet<String>(Arrays.asList(
            "android", "com.android.systemui", "com.android.settings",
            "org.lsposed.manager", "de.robv.android.xposed.installer",
            "com.android.phone", "com.android.server.telecom"));

    @Override
    public void handleLoadPackage(final XC_LoadPackage.LoadPackageParam lp) throws Throwable {
        final String pkg = lp.packageName;
        if (pkg == null) return;

        // 模块自身：把 isModuleActive() 替换成 true，设置页据此显示"已激活"
        if (Cfg.PKG.equals(pkg)) {
            try {
                XposedHelpers.findAndHookMethod(Cfg.PKG + ".SettingsActivity", lp.classLoader,
                        "isModuleActive", XC_MethodReplacement.returnConstant(true));
                AdLog.i("self hook ok (module active)");
            } catch (Throwable t) { AdLog.d("self hook skipped: " + t); }
            return;
        }
        if (NEVER.contains(pkg)) return;
        // 非本包进程（如系统 sharedUserId 进程）不注入
        String proc = lp.processName;
        if (proc != null && !proc.equals(pkg) && !proc.startsWith(pkg + ":")) return;

        Cfg.warnOnce();
        if (!Cfg.enabledFor(pkg)) {
            AdLog.d("skip pkg=" + pkg + " by " + Cfg.mode());
            return;
        }

        AdLog.i("install begin pkg=" + pkg + " proc=" + proc + " mode=" + Cfg.mode());
        int hits = 0;
        try { hits += SdkBlocker.install(lp, pkg); } catch (Throwable t) { AdLog.e("sdk layer", t); }
        try { hits += ViewBlocker.install(lp, pkg); } catch (Throwable t) { AdLog.e("view layer", t); }
        try { hits += NetBlocker.install(lp, pkg); } catch (Throwable t) { AdLog.e("net layer", t); }
        try { hits += SplashHelper.install(lp, pkg); } catch (Throwable t) { AdLog.e("splash layer", t); }
        try { hits += ShakeBlocker.install(lp, pkg); } catch (Throwable t) { AdLog.e("shake layer", t); }
        AdLog.i("install done pkg=" + pkg + " hooks=" + hits +
                " rules=" + Matcher.stats());
    }
}
