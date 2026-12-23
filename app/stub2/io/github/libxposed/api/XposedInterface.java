package io.github.libxposed.api;

import android.content.SharedPreferences;
import android.content.pm.ApplicationInfo;
import java.lang.reflect.Executable;
import java.util.List;

/** Modern Xposed API 102 编译期 stub（compileOnly）：只保留本模块用到的签名，运行时由框架提供。 */
public interface XposedInterface {
    int API_101 = 101, API_102 = 102, LIB_API = API_102;
    int PRIORITY_DEFAULT = 50, PRIORITY_LOWEST = Integer.MIN_VALUE, PRIORITY_HIGHEST = Integer.MAX_VALUE;

    interface Chain {
        Executable getExecutable();
        Object getThisObject();
        List<Object> getArgs();
        Object getArg(int index);
        Object proceed() throws Throwable;
        Object proceed(Object[] args) throws Throwable;
        Object proceedWith(Object thisObject, Object[] args) throws Throwable;
    }
    interface Hooker { Object intercept(Chain chain) throws Throwable; }
    interface HookHandle { Executable getExecutable(); void unhook(); }
    enum ExceptionMode { DEFAULT, PROTECTIVE, PASSTHROUGH }
    interface HookBuilder {
        HookBuilder setPriority(int priority);
        HookBuilder setExceptionMode(ExceptionMode mode);
        HookBuilder setId(String id);
        HookHandle intercept(Hooker hooker);
    }

    default int getApiVersion() { return LIB_API; }
    String getFrameworkName();
    String getFrameworkVersion();
    long getFrameworkVersionCode();
    long getFrameworkProperties();
    HookBuilder hook(Executable origin);
    void log(int priority, String tag, String msg);
    void log(int priority, String tag, String msg, Throwable tr);
    SharedPreferences getRemotePreferences(String group);
    ApplicationInfo getModuleApplicationInfo();
}
