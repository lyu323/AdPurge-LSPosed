package io.github.libxposed.api;

import android.content.SharedPreferences;
import android.content.pm.ApplicationInfo;
import java.lang.reflect.Executable;

/** 编译期 stub：框架会调用 attachFramework 注入实现，模块不得自行实例化。 */
public class XposedInterfaceWrapper implements XposedInterface {
    public final void attachFramework(XposedInterface base, Runnable detachImpl) {}
    @Override public String getFrameworkName() { return ""; }
    @Override public String getFrameworkVersion() { return ""; }
    @Override public long getFrameworkVersionCode() { return 0; }
    @Override public long getFrameworkProperties() { return 0; }
    @Override public HookBuilder hook(Executable origin) { return null; }
    @Override public void log(int priority, String tag, String msg) {}
    @Override public void log(int priority, String tag, String msg, Throwable tr) {}
    @Override public SharedPreferences getRemotePreferences(String group) { return null; }
    @Override public ApplicationInfo getModuleApplicationInfo() { return null; }
}
