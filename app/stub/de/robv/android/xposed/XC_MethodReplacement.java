package de.robv.android.xposed;
public abstract class XC_MethodReplacement extends XC_MethodHook {
    protected abstract Object replaceHookedMethod(MethodHookParam p) throws Throwable;
    public static XC_MethodReplacement returnConstant(final Object r) {
        return new XC_MethodReplacement() {
            @Override protected Object replaceHookedMethod(MethodHookParam p) { return r; }
            @Override protected void beforeHookedMethod(MethodHookParam p) { p.setResult(r); }
        };
    }
}
