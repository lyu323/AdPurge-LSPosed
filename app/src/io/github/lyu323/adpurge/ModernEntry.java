package io.github.lyu323.adpurge;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;

import io.github.libxposed.api.XposedModule;
import io.github.libxposed.api.XposedModuleInterface;

/**
 * Modern Xposed API 102 入口（META-INF/xposed/java_init.list 登记）。
 * v2.2：
 *  - 去掉 v2.1 的「进程名必须等于包名」过滤（很多 App 用自定义/私有进程名，是"没效果"主因）
 *  - 按应用档位降级：加固/支付/系统类 off，大厂 App 强制 safe，其余跟随全局安全模式
 *  - 每次注入打印一行自检汇总（applied / guarded / profile），便于定位"没效果"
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
        Cfg.setProfile(pkg);
        if (Cfg.profileOff()) {
            AdLog.i("skip pkg=" + pkg + " (profile=off: 系统/支付/风控类不注入)");
            return;
        }
        if (!Cfg.enabledFor(pkg)) {
            AdLog.d("skip pkg=" + pkg + " by " + Cfg.mode());
            return;
        }
        final ClassLoader cl = param.getClassLoader();
        if (cl == null) return;
        final String profile = Cfg.profileOf(pkg);
        AdLog.i("install begin pkg=" + pkg + " proc=" + process + " profile=" + profile +
                " safe=" + Cfg.safeMode() + " mode=" + Cfg.mode());
        final HookKit k = new HookKit(this);

        // 配置兜底通道独立于任何层开关：Application 就绪后从模块 Provider 拉本地暂存配置。
        // 用进程/包级一次性标记，避免多进程 App 每个进程都做跨进程 call。
        Class<?> appClass = HookKit.find("android.app.Application", cl);
        if (appClass != null) k.hookAll(appClass, "onCreate", chain -> {
            Object r = chain.proceed();
            try {
                Object o = chain.getThisObject();
                if (o instanceof android.content.Context) FallbackCfg.load((android.content.Context) o);
            } catch (Throwable ignored) {}
            return r;
        });

        // 低风险六层：类型安全拦截，任何 App 都可装
        layer("sdk", () -> SdkBlocker.install(k, cl, pkg));
        layer("view", () -> ViewBlocker.install(k, cl));
        layer("net", () -> NetBlocker.install(k, cl));
        layer("splash", () -> SplashHelper.install(k, cl));
        layer("shake", () -> ShakeBlocker.install(k, cl));
        layer("dialog", () -> DialogBlocker.install(k, cl));
        // 高风险层内部会按 safeMode 自行降级
        layer("data", () -> FeedBlocker.install(k, cl));
        layer("inapp", () -> InAppBlocker.install(k, cl));
        // ⑨ 反检测：只对 hide 档（或用户显式开"对所有应用"）启用，避免高频 hook 拖慢全局
        layer("antidetect", () -> AntiDetect.install(k, cl, pkg));

        AdLog.i("install done pkg=" + pkg + " hooks=" + k.hooks() + " guarded=" + k.guards() +
                " antidetect=" + Cfg.antiDetectEnabled() + " rules=" + Rules.VERSION + " " + Matcher.stats());
    }

    private interface Layer { int run(); }

    /** 每层独立失败隔离：某一层挂了，其余层照常工作。 */
    private void layer(String name, Layer l) {
        try { AdLog.d("layer " + name + " -> " + l.run() + " hooks"); }
        catch (Throwable t) { AdLog.e("layer " + name + " failed (isolated)", t); }
    }
}
