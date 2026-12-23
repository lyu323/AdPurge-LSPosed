package io.github.lyu323.adpurge;

import java.lang.reflect.Constructor;
import java.lang.reflect.Executable;
import java.lang.reflect.Method;
import java.util.List;

import io.github.libxposed.api.XposedInterface;

/**
 * v2.2 防闪退核心的可执行验证：直接驱动 HookKit$SafeHooker，
 * 覆盖「拦截哨兵 BLOCK 在各种返回类型下生成安全空值」「自定义对象类型不返回 null 而是放行」
 * 「hooker 抛异常自动回退」「返回类型不匹配自动回退」四类真实闪退场景。
 */
public class TestSafeHooker {

    static int checks;
    static void ok(boolean b, String what) {
        checks++;
        if (!b) throw new AssertionError("FAIL: " + what);
        System.out.println("  ✔ " + what);
    }

    static class Custom { String v = "real object"; }

    // 各种返回类型的桩方法，只用于拿 Executable 的返回类型
    boolean boolM() { return true; }
    int intM() { return 7; }
    long longM() { return 9L; }
    void voidM() {}
    String strM() { return "orig"; }
    List<?> listM() { return null; }
    Custom objM() { return new Custom(); }

    static final class FakeChain implements XposedInterface.Chain {
        int proceedCalls;
        Object value;
        FakeChain(Object value) { this.value = value; }
        @Override public Executable getExecutable() { return null; }
        @Override public Object getThisObject() { return null; }
        @Override public List<Object> getArgs() { return java.util.Collections.emptyList(); }
        @Override public Object getArg(int i) { return null; }
        @Override public Object proceed() { proceedCalls++; return value; }
        @Override public Object proceed(Object[] args) { proceedCalls++; return value; }
        @Override public Object proceedWith(Object o, Object[] args) { proceedCalls++; return value; }
    }

    private static Object drive(Method m, XposedInterface.Hooker h, Object original) throws Throwable {
        Constructor<?> c = Class.forName("io.github.lyu323.adpurge.HookKit$SafeHooker")
                .getDeclaredConstructors()[0];
        c.setAccessible(true);
        HookKit kit = new HookKit(null);
        XposedInterface.Hooker safe = (XposedInterface.Hooker) c.newInstance(m, h, kit);
        FakeChain fc = new FakeChain(original);
        lastChain = fc;
        return safe.intercept(fc);
    }
    static FakeChain lastChain;

    public static void main(String[] args) throws Throwable {
        System.out.println("=== v2.2 SafeHooker 类型安全 / 防闪退验证 ===\n");
        Method bool = TestSafeHooker.class.getDeclaredMethod("boolM");
        Method intM = TestSafeHooker.class.getDeclaredMethod("intM");
        Method longM = TestSafeHooker.class.getDeclaredMethod("longM");
        Method voidM = TestSafeHooker.class.getDeclaredMethod("voidM");
        Method strM = TestSafeHooker.class.getDeclaredMethod("strM");
        Method listM = TestSafeHooker.class.getDeclaredMethod("listM");
        Method objM = TestSafeHooker.class.getDeclaredMethod("objM");
        XposedInterface.Hooker block = chain -> HookKit.BLOCK;

        ok(Boolean.FALSE.equals(drive(bool, block, Boolean.TRUE)) && lastChain.proceedCalls == 0,
                "boolean 方法拦截 -> false，不调用原方法");
        ok(Integer.valueOf(0).equals(drive(intM, block, 7)) && lastChain.proceedCalls == 0,
                "int 方法拦截 -> 0");
        ok(Long.valueOf(0L).equals(drive(longM, block, 9L)), "long 方法拦截 -> 0L");
        ok(drive(voidM, block, null) == null, "void 方法拦截 -> null（框架忽略）");
        ok("".equals(drive(strM, block, "orig")), "String 方法拦截 -> 空串而不是 null");
        Object lr = drive(listM, block, null);
        ok(lr instanceof List && ((List<?>) lr).isEmpty(), "List 方法拦截 -> 空集合而不是 null");

        Custom real = new Custom();
        Object or = drive(objM, block, real);
        ok(or == real && lastChain.proceedCalls == 1,
                "自定义对象方法：绝不返回 null，自动放行原方法（根治 build()/getInstance() 闪退）");

        Object er = drive(bool, chain -> { throw new IllegalStateException("boom"); }, Boolean.TRUE);
        ok(Boolean.TRUE.equals(er) && lastChain.proceedCalls == 1,
                "hooker 抛异常 -> 自动回退到原方法，异常不抛回宿主");

        Object tr = drive(bool, chain -> Integer.valueOf(3), Boolean.TRUE);
        ok(Boolean.TRUE.equals(tr) && lastChain.proceedCalls == 1,
                "返回值类型不匹配 -> 自动回退，杜绝 ClassCastException");

        Object nr = drive(objM, chain -> null, real);
        ok(nr == null, "hooker 主动返回 null 对对象方法合法（框架自行处理）");

        XposedInterface.Hooker proceedTwice = chain -> {
            chain.proceed();
            return HookKit.BLOCK;
        };
        Object pr = drive(bool, proceedTwice, Boolean.TRUE);
        ok(Boolean.FALSE.equals(pr) && lastChain.proceedCalls == 1,
                "hooker 已 proceed 后返回 BLOCK：不重复调用原方法");

        boolean cnf = false;
        try { drive(strM, chain -> HookKit.THROW_CNF, "orig"); }
        catch (ClassNotFoundException e) { cnf = true; }
        catch (Throwable t) { /* 其它异常视为失败 */ }
        ok(cnf && lastChain.proceedCalls == 0,
                "THROW_CNF 抛 ClassNotFoundException 且不回退原方法（隐藏框架类）");

        System.out.println("\n" + checks + " checks passed.  SAFE HOOKER OK");
    }
}
