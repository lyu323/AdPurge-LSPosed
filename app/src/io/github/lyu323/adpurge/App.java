package io.github.lyu323.adpurge;

import android.app.Application;

import io.github.libxposed.service.XposedService;
import io.github.libxposed.service.XposedServiceHelper;

/** 框架推送的 service 连接；设置页据此显示激活状态与框架信息。 */
public class App extends Application implements XposedServiceHelper.OnServiceListener {

    private static volatile XposedService service;

    public static XposedService service() { return service; }

    @Override public void onCreate() {
        super.onCreate();
        XposedServiceHelper.registerListener(this);
    }

    @Override public void onServiceBind(XposedService s) { service = s; }
    @Override public void onServiceDied(XposedService s) { service = null; }
}
