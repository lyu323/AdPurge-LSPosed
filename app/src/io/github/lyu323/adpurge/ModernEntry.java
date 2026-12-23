package io.github.lyu323.adpurge;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;

import io.github.libxposed.api.XposedModule;
import io.github.libxposed.api.XposedModuleInterface;

/**
 * Modern Xposed API 102 入口（META-INF/xposed/java_init.list 登记）。
 * 取代 legacy 的 assets/xposed_init + IXposedHookLoadPackage，管理器不再标 legacy / 废弃警告。
 * 只使用 API 101 就有的能力，minApiVersion=101 的框架同样能加载。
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
        layer("sdk", k, () -> SdkBlocker.install(k, cl));
        layer("view", k, () -> ViewBlocker.install(k, cl));
        layer("net", k, () -> NetBlocker.install(k, cl));
        layer("splash", k, () -> SplashHelper.install(k, cl));
        layer("shake", k, () -> ShakeBlocker.install(k, cl));
        layer("dialog", k, () -> DialogBlocker.install(k, cl));
        layer("feed", k, () -> FeedBlocker.install(k, cl));
        AdLog.i("install done pkg=" + pkg + " hooks=" + k.hooks() + " rules=" + Matcher.stats());
    }

    private interface Layer { int run(); }

    /** 每层独立失败隔离：某一层挂了，其余六层照常工作。 */
    private void layer(String name, HookKit k, Layer l) {
        try { AdLog.d("layer " + name + " -> " + l.run() + " hooks"); }
        catch (Throwable t) { AdLog.e("layer " + name + " failed (isolated)", t); }
    }
}
