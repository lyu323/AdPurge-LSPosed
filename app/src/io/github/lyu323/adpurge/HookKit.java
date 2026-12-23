package io.github.lyu323.adpurge;

import java.lang.reflect.Array;
import java.lang.reflect.Constructor;
import java.lang.reflect.Executable;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import io.github.libxposed.api.XposedInterface;
import io.github.libxposed.api.XposedModule;

/**
 * Modern API 102 拦截器链封装（OkHttp 式）+ v2.2 崩溃隔离层。
 *
 * <p>核心：所有 hooker 一律经 {@link SafeHooker} 包装。
 * <ul>
 *   <li>hooker 抛异常 → 自动回退到原方法，绝不把异常抛回宿主</li>
 *   <li>hooker 返回 {@link #BLOCK} → 按被 hook 方法的返回类型生成<b>类型安全</b>的空值；
 *       无法安全置空（自定义对象）时改为放行原方法，绝不再返回 null</li>
 *   <li>hooker 普通返回值也会做类型校验，杜绝 ClassCastException</li>
 * </ul>
 * 这是"打开应用就闪退"的根治手段：v2.1 对 build()/getInstance() 这类返回对象的方法
 * 直接返回 null，宿主紧接着解引用就崩。
 */
public final class HookKit {

    /** 拦截哨兵：由 SafeHooker 按返回类型生成安全空值。 */
    public static final Object BLOCK = new Object();
    /** v2.3：受控抛 ClassNotFoundException（用于隐藏框架类，异常会被宿主检测代码自行捕获）。 */
    public static final Object THROW_CNF = new Object();
    private static final Object UNSAFE = new Object();
    private static final int MAX_HOOKS = 420;

    private final XposedModule m;
    private final AtomicInteger hooks = new AtomicInteger();
    private final AtomicInteger hits = new AtomicInteger();
    private final AtomicInteger guards = new AtomicInteger();

    public HookKit(XposedModule m) { this.m = m; }

    public static Class<?> find(String name, ClassLoader cl) {
        if (name == null || cl == null) return null;
        try { return Class.forName(name, false, cl); }
        catch (Throwable t) { return null; }
    }

    public boolean hookOne(Executable e, XposedInterface.Hooker h) {
        if (e == null || hooks.get() >= MAX_HOOKS) return false;
        try {
            m.hook(e)
                    .setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE)
                    .intercept(new SafeHooker(e, h, this));
            hooks.incrementAndGet();
            return true;
        } catch (Throwable t) {
            AdLog.d("hook unavailable " + e + ": " + t);
            return false;
        }
    }

    /** 对目标类所有同名方法/构造生效；跳过 abstract / native / synthetic 以减少异常面。 */
    public int hookAll(Class<?> c, String name, XposedInterface.Hooker h) {
        if (c == null) return 0;
        int n = 0;
        try {
            for (Method x : c.getDeclaredMethods()) {
                if (!x.getName().equals(name)) continue;
                int mod = x.getModifiers();
                if (java.lang.reflect.Modifier.isAbstract(mod) ||
                        java.lang.reflect.Modifier.isNative(mod) || x.isSynthetic()) continue;
                if (hookOne(x, h)) n++;
            }
        } catch (Throwable t) { AdLog.d("hookAll methods " + name + ": " + t); }
        try {
            if ("<init>".equals(name))
                for (Constructor<?> x : c.getDeclaredConstructors()) if (hookOne(x, h)) n++;
        } catch (Throwable ignored) {}
        return n;
    }

    /** 只 hook 返回类型匹配的方法名（用于 SDK 就绪态等异构方法名）。 */
    public int hookAllReturning(Class<?> c, String name, Class<?> retType, XposedInterface.Hooker h) {
        if (c == null) return 0;
        int n = 0;
        try {
            for (Method x : c.getDeclaredMethods()) {
                if (!x.getName().equals(name)) continue;
                if (retType != null && !retType.isAssignableFrom(box(x.getReturnType()))) continue;
                int mod = x.getModifiers();
                if (java.lang.reflect.Modifier.isAbstract(mod) || x.isSynthetic()) continue;
                if (hookOne(x, h)) n++;
            }
        } catch (Throwable ignored) {}
        return n;
    }

    private static Class<?> box(Class<?> c) {
        if (!c.isPrimitive()) return c;
        if (c == boolean.class) return Boolean.class;
        if (c == int.class) return Integer.class;
        if (c == long.class) return Long.class;
        if (c == float.class) return Float.class;
        if (c == double.class) return Double.class;
        if (c == short.class) return Short.class;
        if (c == byte.class) return Byte.class;
        if (c == char.class) return Character.class;
        return Void.class;
    }

    /** 按返回类型生成"安全的空结果"；返回 UNSAFE 表示不能置空、应改为放行原方法。 */
    private static Object safeValue(Class<?> ret) {
        if (ret == void.class || ret == Void.class) return null;
        if (ret == boolean.class || ret == Boolean.class) return Boolean.FALSE;
        if (ret == int.class || ret == Integer.class) return Integer.valueOf(0);
        if (ret == long.class || ret == Long.class) return Long.valueOf(0L);
        if (ret == float.class || ret == Float.class) return Float.valueOf(0f);
        if (ret == double.class || ret == Double.class) return Double.valueOf(0d);
        if (ret == short.class || ret == Short.class) return Short.valueOf((short) 0);
        if (ret == byte.class || ret == Byte.class) return Byte.valueOf((byte) 0);
        if (ret == char.class || ret == Character.class) return Character.valueOf(' ');
        if (ret == String.class) return "";
        if (ret.isArray()) return Array.newInstance(ret.getComponentType(), 0);
        if (List.class.isAssignableFrom(ret)) return new ArrayList<>();
        if (java.util.Map.class.isAssignableFrom(ret)) return new HashMap<>();
        if (java.util.Set.class.isAssignableFrom(ret)) return new HashSet<>();
        return UNSAFE;
    }

    private static final class SafeChain implements XposedInterface.Chain {
        private final XposedInterface.Chain c;
        boolean proceeded;
        SafeChain(XposedInterface.Chain c) { this.c = c; }
        @Override public Executable getExecutable() { return c.getExecutable(); }
        @Override public Object getThisObject() { return c.getThisObject(); }
        @Override public List<Object> getArgs() { return c.getArgs(); }
        @Override public Object getArg(int i) { return c.getArg(i); }
        @Override public Object proceed() throws Throwable {
            proceeded = true;
            return c.proceed();
        }
        @Override public Object proceed(Object[] args) throws Throwable {
            proceeded = true;
            return c.proceed(args);
        }
        @Override public Object proceedWith(Object o, Object[] args) throws Throwable {
            proceeded = true;
            return c.proceedWith(o, args);
        }
    }

    private static final class SafeHooker implements XposedInterface.Hooker {
        private final Class<?> ret;
        private final XposedInterface.Hooker inner;
        private final HookKit kit;

        SafeHooker(Executable e, XposedInterface.Hooker inner, HookKit kit) {
            this.ret = e instanceof Method ? ((Method) e).getReturnType() : void.class;
            this.inner = inner;
            this.kit = kit;
        }

        private Object bail(SafeChain sc, String why) {
            kit.guards.incrementAndGet();
            AdLog.d("guard " + why);
            if (!sc.proceeded) {
                try { return sc.proceed(); } catch (Throwable ignored) {}
            }
            Object z = safeValue(ret);
            return z == UNSAFE ? null : z;
        }

        @Override public Object intercept(XposedInterface.Chain chain) throws Throwable {
            SafeChain sc = new SafeChain(chain);
            Object v;
            try { v = inner.intercept(sc); }
            catch (Throwable t) { return bail(sc, "hooker threw " + t); }

            if (v == THROW_CNF) {
                // 只抛 ClassNotFoundException：这是宿主检测代码预期的异常类型，SafeHooker 不回退
                kit.guards.incrementAndGet();
                throw new ClassNotFoundException("class not found");
            }
            if (v == BLOCK) {
                Object z = safeValue(ret);
                if (z != UNSAFE) return z;
                // 自定义对象类型：返回 null 会让宿主 NPE，改为放行原方法
                return bail(sc, "unsafe return type " + ret.getName());
            }
            if (v == null) {
                if (ret.isPrimitive()) return safeValue(ret);
                return null;
            }
            Class<?> want = box(ret);
            if (!want.isInstance(v)) {
                // boolean 方法可以接受 Boolean，反之亦然；其余一律视为类型不匹配
                if (want == Boolean.class && v instanceof Boolean) return v;
                return bail(sc, "type mismatch " + v.getClass().getName() + " -> " + ret.getName());
            }
            return v;
        }
    }

    public void hit(String what) {
        hits.incrementAndGet();
        AdLog.d(what);
    }

    public int hooks() { return hooks.get(); }
    public int hits() { return hits.get(); }
    public int guards() { return guards.get(); }
}
