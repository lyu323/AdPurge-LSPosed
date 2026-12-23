package de.robv.android.xposed;
public final class XposedHelpers {
    public static Class<?> findClass(String n, ClassLoader cl) { return null; }
    public static Class<?> findClassIfExists(String n, ClassLoader cl) { return null; }
    public static XC_MethodHook.Unhook findAndHookMethod(String n, ClassLoader cl, String m, Object... a) { return null; }
    public static XC_MethodHook.Unhook findAndHookMethod(Class<?> c, String m, Object... a) { return null; }
    public static Object newInstance(Class<?> c, Object... a) { return null; }
    public static Object callMethod(Object o, String m, Object... a) { return null; }
    public static Object callStaticMethod(Class<?> c, String m, Object... a) { return null; }
    public static Object getObjectField(Object o, String f) { return null; }
    public static void setObjectField(Object o, String f, Object v) { }
    public static boolean getBooleanField(Object o, String f) { return false; }
    public static void setBooleanField(Object o, String f, boolean v) { }
    public static Object getAdditionalInstanceField(Object o, String k) { return null; }
    public static Object setAdditionalInstanceField(Object o, String k, Object v) { return null; }
    public static Object removeAdditionalInstanceField(Object o, String k) { return null; }
    public static java.lang.reflect.Method findMethodExact(Class<?> c, String m, Class<?>... p) { return null; }
}
