package io.github.libxposed.service;

import android.content.SharedPreferences;
import android.os.Bundle;
import android.os.RemoteException;
import android.util.Log;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

/**
 * 官方 RemotePreferences 的精简实现：读走 requestRemotePreferences 的 "map"，
 * 写走 updateRemotePreferences 的 diff Bundle（clear / delete / put），协议逐字段对齐。
 * 设置页的开关因此能被 Hook 侧 getRemotePreferences("config") 实时读到。
 */
public final class RemotePreferences implements SharedPreferences {

    private static final String TAG = "[AdPurge]";
    private final IXposedService s;
    private final String group;
    private volatile Map<String, Object> map;

    private RemotePreferences(IXposedService s, String group) { this.s = s; this.group = group; }

    static RemotePreferences newInstance(IXposedService s, String group) throws RemoteException {
        Bundle out = s.requestRemotePreferences(group);
        RemotePreferences p = new RemotePreferences(s, group);
        Map<String, Object> m = null;
        if (out != null) {
            out.setClassLoader(RemotePreferences.class.getClassLoader());
            try { m = (Map<String, Object>) out.getSerializable("map"); } catch (Throwable ignored) {}
        }
        p.map = m == null ? new HashMap<String, Object>() : new HashMap<String, Object>(m);
        return p;
    }

    @Override public Map<String, ?> getAll() { return new TreeMap<String, Object>(map); }
    @Override public String getString(String k, String d) {
        Object v = map.get(k); return v instanceof String ? (String) v : d;
    }
    @Override public int getInt(String k, int d) {
        Object v = map.get(k); return v instanceof Integer ? (Integer) v : d;
    }
    @Override public long getLong(String k, long d) {
        Object v = map.get(k); return v instanceof Long ? (Long) v : d;
    }
    @Override public float getFloat(String k, float d) {
        Object v = map.get(k); return v instanceof Float ? (Float) v : d;
    }
    @Override public boolean getBoolean(String k, boolean d) {
        Object v = map.get(k); return v instanceof Boolean ? (Boolean) v : d;
    }
    @Override public Set<String> getStringSet(String k, Set<String> d) {
        Object v = map.get(k);
        return v instanceof Set ? (Set<String>) v : d;
    }
    @Override public boolean contains(String k) { return map.containsKey(k); }
    @Override public Editor edit() { return new Ed(); }
    @Override public void registerOnSharedPreferenceChangeListener(OnSharedPreferenceChangeListener l) {}
    @Override public void unregisterOnSharedPreferenceChangeListener(OnSharedPreferenceChangeListener l) {}

    private final class Ed implements Editor {
        private final Set<String> del = new HashSet<>();
        private final Map<String, Object> put = new HashMap<>();
        private boolean clear;

        private void p(String k, Object v) { del.remove(k); put.put(k, v); }
        @Override public Editor putString(String k, String v) { if (v == null) remove(k); else p(k, v); return this; }
        @Override public Editor putStringSet(String k, Set<String> v) { if (v == null) remove(k); else p(k, new HashSet<String>(v)); return this; }
        @Override public Editor putInt(String k, int v) { p(k, v); return this; }
        @Override public Editor putLong(String k, long v) { p(k, v); return this; }
        @Override public Editor putFloat(String k, float v) { p(k, v); return this; }
        @Override public Editor putBoolean(String k, boolean v) { p(k, v); return this; }
        @Override public Editor remove(String k) { del.add(k); put.remove(k); return this; }
        @Override public Editor clear() { clear = true; del.clear(); put.clear(); return this; }

        private Bundle diff() {
            if (!clear && del.isEmpty() && put.isEmpty()) return null;
            Bundle b = new Bundle();
            b.putBoolean("clear", clear);
            b.putSerializable("delete", new HashSet<String>(del));
            b.putSerializable("put", new HashMap<String, Object>(put));
            return b;
        }

        private void applyLocal() {
            synchronized (RemotePreferences.this) {
                Map<String, Object> n = new HashMap<String, Object>(map);
                if (clear) n.clear();
                n.keySet().removeAll(del);
                n.putAll(put);
                map = n;
            }
        }

        @Override public boolean commit() {
            Bundle b = diff();
            if (b == null) return true;
            applyLocal();
            try { s.updateRemotePreferences(group, b); return true; }
            catch (Throwable t) { Log.e(TAG, "updateRemotePreferences failed", t); return false; }
        }
        @Override public void apply() { commit(); }
    }
}
