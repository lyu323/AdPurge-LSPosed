package io.github.lyu323.adpurge;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;

import io.github.libxposed.api.XposedModule;
import io.github.libxposed.api.XposedModuleInterface;

/**
 * Modern Xposed API 102 入口（META-INF/xposed/java_init.list 登记）。
 * 取代 legacy 的 assets/xposed_init + IXposedHookLoadPackage，管理器不再标 legacy / 废弃警告。
 * v2.1：八层拦截，新增应用内层与数据层；配置支持本地 Provider 兜底。
 */
public class ModernEntry extends XposedModule {

    private static final Set<String> NEVER = new HashSet<String>(Arrays.asList(
            "android", "system", "com.android.systemui", "com.android.settings",
            "com.android.phone", "com.android.server.telecom",
            "org.lsposed.manager", "de.robv.android.xposed.installer"));

    private String process;

    @Override
    public void onModuleLoaded(XposedModuleInterface.ModuleLoadedParam param) {
        AdLog.init(this);
        Cfg.init(this);
        process = param.getProcessName();
        try {
            AdLog.i("framework " + getFrameworkName() + " " + getFrameworkVersion() +
                    " API " + getApiVersion() + " proc=" + process);
        } catch (Throwable t) { AdLog.i("module loaded proc=" + process); }
    }

    @Override
    public void onPackageReady(XposedModuleInterface.PackageReadyParam param) {
        final String pkg = param.getPackageName();
        if (pkg == null || NEVER.contains(pkg) || Cfg.PKG.equals(pkg)) return;
        if (process != null && !process.equals(pkg) && !process.startsWith(pkg + ":")) return;
        if (!Cfg.enabledFor(pkg)) {
            AdLog.d("skip pkg=" + pkg + " by " + Cfg.mode());
            return;
        }
        final ClassLoader cl = param.getClassLoader();
        if (cl == null) return;
        AdLog.i("install begin pkg=" + pkg + " proc=" + process + " mode=" + Cfg.mode());
        final HookKit k = new HookKit(this);
        // 配置兜底通道独立于任何层开关：Application 就绪后从模块 Provider 拉本地暂存配置
        Class<?> appClass = HookKit.find("android.app.Application", cl);
        if (appClass != null) k.hookAll(appClass, "onCreate", chain -> {
            Object r = chain.proceed();
            try {
                Object o = chain.getThisObject();
                if (o instanceof android.content.Context) FallbackCfg.load((android.content.Context) o);
            } catch (Throwable ignored) {}
            return r;
        });
        layer("sdk", () -> SdkBlocker.install(k, cl, pkg));
        layer("view", () -> ViewBlocker.install(k, cl));
        layer("net", () -> NetBlocker.install(k, cl));
        layer("splash", () -> SplashHelper.install(k, cl));
        layer("shake", () -> ShakeBlocker.install(k, cl));
        layer("dialog", () -> DialogBlocker.install(k, cl));
        layer("data", () -> FeedBlocker.install(k, cl));
        layer("inapp", () -> InAppBlocker.install(k, cl));
        AdLog.i("install done pkg=" + pkg + " hooks=" + k.hooks() + " rules=" + Matcher.stats());
    }

    private interface Layer { int run(); }

    /** 每层独立失败隔离：某一层挂了，其余七层照常工作。 */
    private void layer(String name, Layer l) {
        try { AdLog.d("layer " + name + " -> " + l.run() + " hooks"); }
        catch (Throwable t) { AdLog.e("layer " + name + " failed (isolated)", t); }
    }
}
