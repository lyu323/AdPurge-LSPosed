package io.github.lyu323.adpurge;

import android.app.Application;
import android.util.Log;

import java.util.concurrent.CopyOnWriteArraySet;

import io.github.libxposed.service.XposedService;
import io.github.libxposed.service.XposedServiceHelper;

/**
 * 框架推送的 service 连接；设置页据此显示激活状态与框架信息。
 * Direct Boot 安全：不在此处访问 credential-protected 存储（LocalCfg 走 DE 上下文）。
 */
public class App extends Application implements XposedServiceHelper.OnServiceListener {

    private static volatile XposedService service;
    private static final CopyOnWriteArraySet<Runnable> listeners = new CopyOnWriteArraySet<>();

    public static XposedService service() { return service; }
    public static void addListener(Runnable r) { listeners.add(r); }
    public static void removeListener(Runnable r) { listeners.remove(r); }

    private static void notifyChanged() {
        for (Runnable r : listeners) {
            try { r.run(); } catch (Throwable t) { Log.e("[AdPurge]", "listener", t); }
        }
    }

    @Override public void onCreate() {
        super.onCreate();
        LocalCfg.init(this);
        XposedServiceHelper.registerListener(this);
    }

    @Override public void onServiceBind(XposedService s) {
        service = s;
        LocalCfg.migrateToRemote(this);
        notifyChanged();
    }
    @Override public void onServiceDied(XposedService s) {
        service = null;
        notifyChanged();
    }
}
