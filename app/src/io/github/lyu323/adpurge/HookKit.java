package io.github.lyu323.adpurge;

import java.lang.reflect.Constructor;
import java.lang.reflect.Executable;
import java.lang.reflect.Method;
import java.util.concurrent.atomic.AtomicInteger;

import io.github.libxposed.api.XposedInterface;
import io.github.libxposed.api.XposedModule;

/**
 * Modern API 102 的拦截器链封装（OkHttp 式）：
 *   hook(Executable).setExceptionMode(PROTECTIVE).intercept(Hooker)
 * 取代 legacy 的 XposedBridge.hookAllMethods / XposedHelpers.findClassIfExists。
 * 任何一项失败只跳过这一项，绝不把异常抛回宿主。
 */
public final class HookKit {

    private final XposedModule m;
    private final AtomicInteger hooks = new AtomicInteger();
    private final AtomicInteger hits = new AtomicInteger();

    public HookKit(XposedModule m) { this.m = m; }

    public static Class<?> find(String name, ClassLoader cl) {
        if (name == null || cl == null) return null;
        try { return Class.forName(name, false, cl); }
        catch (Throwable t) { return null; }
    }

    public boolean hookOne(Executable e, XposedInterface.Hooker h) {
        if (e == null) return false;
        try {
            m.hook(e).setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE).intercept(h);
            hooks.incrementAndGet();
            return true;
        } catch (Throwable t) {
            AdLog.d("hook unavailable " + e + ": " + t);
            return false;
        }
    }

    /** 对目标类所有同名方法/构造生效（等价 hookAllMethods，但类型安全）。 */
    public int hookAll(Class<?> c, String name, XposedInterface.Hooker h) {
        if (c == null) return 0;
        int n = 0;
        try {
            for (Method x : c.getDeclaredMethods())
                if (x.getName().equals(name) && hookOne(x, h)) n++;
        } catch (Throwable t) { AdLog.d("hookAll methods " + name + ": " + t); }
        try {
            for (Constructor<?> x : c.getDeclaredConstructors())
                if (name.equals("<init>") && hookOne(x, h)) n++;
        } catch (Throwable ignored) {}
        return n;
    }

    public void hit(String what) {
        hits.incrementAndGet();
        AdLog.d(what);
    }

    public int hooks() { return hooks.get(); }
    public int hits() { return hits.get(); }
}
