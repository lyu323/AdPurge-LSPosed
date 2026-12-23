package io.github.libxposed.service;

import android.os.IBinder;
import android.util.Log;

import java.util.HashSet;
import java.util.Set;

/** 框架把 binder 推给模块的 ContentProvider，这里缓存并转交给设置页。 */
public final class XposedServiceHelper {

    private static final String TAG = "[AdPurge]";
    private static final Set<XposedService> cache = new HashSet<>();
    private static OnServiceListener listener;

    public interface OnServiceListener {
        void onServiceBind(XposedService service);
        void onServiceDied(XposedService service);
    }

    private XposedServiceHelper() {}

    static void onBinderReceived(IBinder binder) {
        if (binder == null) return;
        synchronized (cache) {
            try {
                XposedService s = new XposedService(IXposedService.Stub.asInterface(binder));
                if (listener == null) {
                    Log.d(TAG, "binder cached (listener not ready yet)");
                    cache.add(s);
                } else {
                    binder.linkToDeath(() -> listener.onServiceDied(s), 0);
                    Log.i(TAG, "已连接框架服务: " + s.getFrameworkName() + " " + s.getFrameworkVersion());
                    listener.onServiceBind(s);
                }
            } catch (Throwable t) { Log.e(TAG, "onBinderReceived", t); }
        }
    }

    public static void registerListener(OnServiceListener l) {
        synchronized (cache) {
            listener = l;
            if (!cache.isEmpty()) {
                for (XposedService s : cache) {
                    try {
                        s.asInterface().asBinder().linkToDeath(() -> l.onServiceDied(s), 0);
                        Log.i(TAG, "已连接框架服务: " + s.getFrameworkName() + " " + s.getFrameworkVersion());
                        l.onServiceBind(s);
                    } catch (Throwable t) { Log.e(TAG, "registerListener", t); }
                }
                cache.clear();
            }
        }
    }
}
