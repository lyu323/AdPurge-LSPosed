package de.robv.android.xposed;
public final class XSharedPreferences {
    public XSharedPreferences(String pkg, String pref) { }
    public boolean makeWorldReadable() { return false; }
    public void reload() { }
    public boolean getBoolean(String k, boolean d) { return d; }
    public String getString(String k, String d) { return d; }
    public int getInt(String k, int d) { return d; }
    public java.util.Set<String> getStringSet(String k, java.util.Set<String> d) { return d; }
    public boolean contains(String k) { return false; }
    public java.util.Map<String, ?> getAll() { return null; }
}
