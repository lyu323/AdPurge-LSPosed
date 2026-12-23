package io.github.lyu323.adpurge;

import android.content.Context;
import android.net.Uri;
import android.os.Bundle;

import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * v2.1 配置兜底：从模块 App 的 ContentProvider("GetConfig") 读本地暂存配置。
 * 不依赖 LSPosed service binder —— 这是「未连接框架 / 远程偏好暂不可用」时开关仍生效的关键。
 *
 * <p>v2.3 关键修复：改为**异步线程**加载。v2.1/v2.2 在 Application.onCreate 的主线程里做
 * ContentResolver.call 跨进程调用；模块 App 进程没起来、系统繁忙或 provider 启动慢时会阻塞
 * 数秒甚至更久，表现就是「一直卡在启动界面 / 进不去 App」。现在主线程零等待。
 */
public final class FallbackCfg {

    private static final Uri URI = Uri.parse("content://" + Cfg.PKG + ".XposedService");
    private static final AtomicBoolean started = new AtomicBoolean();
    private static volatile Map<String, Object> snapshot;

    private FallbackCfg() {}

    public static void load(final Context ctx) {
        if (ctx == null || !started.compareAndSet(false, true)) return;
        Thread t = new Thread(() -> {
            try {
                Bundle b = ctx.getContentResolver().call(URI, LocalCfg.METHOD_GET_CONFIG, null, null);
                if (b == null) { AdLog.d("GetConfig returned null (fallback off)"); return; }
                b.setClassLoader(FallbackCfg.class.getClassLoader());
                Object m = b.getSerializable("map");
                if (m instanceof Map) {
                    @SuppressWarnings("unchecked")
                    Map<String, Object> map = (Map<String, Object>) m;
                    snapshot = map;
                    Cfg.setFallback(map);
                }
            } catch (Throwable t2) {
                AdLog.d("GetConfig unavailable: " + t2);
            }
        }, "[AdPurge]cfg");
        t.setDaemon(true);
        try { t.setPriority(Thread.MIN_PRIORITY); } catch (Throwable ignored) {}
        try { t.start(); } catch (Throwable t2) { AdLog.d("cfg thread start failed: " + t2); }
    }

    public static boolean loaded() { return started.get(); }
    public static Map<String, Object> snapshot() { return snapshot; }
}
