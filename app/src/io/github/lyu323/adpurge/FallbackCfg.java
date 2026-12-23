package io.github.lyu323.adpurge;

import android.content.Context;
import android.net.Uri;
import android.os.Bundle;

import java.util.Map;

/**
 * v2.1 配置兜底：从模块 App 的 ContentProvider("GetConfig") 读本地暂存配置。
 * 不依赖 LSPosed service binder —— 这正是「未连接框架 / 远程偏好暂不可用」时开关仍生效的关键。
 * 由 InAppBlocker 在 Application.onCreate 之后异步触发，失败时静默保持默认配置。
 */
public final class FallbackCfg {

    private static final Uri URI = Uri.parse("content://" + Cfg.PKG + ".XposedService");
    private static volatile boolean done;

    private FallbackCfg() {}

    public static void load(final Context ctx) {
        if (ctx == null || done) return;
        done = true;
        try {
            Bundle b = ctx.getContentResolver().call(URI, LocalCfg.METHOD_GET_CONFIG, null, null);
            if (b == null) { AdLog.d("GetConfig returned null (fallback off)"); return; }
            b.setClassLoader(FallbackCfg.class.getClassLoader());
            Object m = b.getSerializable("map");
            if (m instanceof Map) {
                @SuppressWarnings("unchecked")
                Map<String, Object> map = (Map<String, Object>) m;
                Cfg.setFallback(map);
            }
        } catch (Throwable t) {
            AdLog.d("GetConfig unavailable: " + t);
        }
    }

    public static boolean loaded() { return done; }
}
