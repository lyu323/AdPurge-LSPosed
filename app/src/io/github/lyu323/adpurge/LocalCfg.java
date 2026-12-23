package io.github.lyu323.adpurge;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.util.Log;

import java.util.HashMap;
import java.util.Map;

import io.github.libxposed.service.XposedService;

/**
 * 模块 App 侧配置仓库（v2.1 修复核心）：
 * 所有开关先写 **device-protected 本地暂存**（Direct Boot 安全、永远可写），
 * 框架 service 连上时再一次性迁移到 Remote Preferences；
 * 同时通过 XposedProvider 的 GetConfig 暴露给 Hook 进程 —— 即使框架 binder 没送达，
 * 设置页的开关依然能生效，不再出现"改动只写在本地、目标进程看不到"。
 */
public final class LocalCfg {

    private static final String TAG = "[AdPurge]";
    private static final String FILE = "adpurge_config";
    public static final String METHOD_GET_CONFIG = "GetConfig";

    private static SharedPreferences local;
    private static int migrated = -1;

    private LocalCfg() {}

    public static synchronized void init(Context ctx) {
        if (local != null) return;
        try {
            Context de = ctx.createDeviceProtectedStorageContext();
            local = de.getSharedPreferences(FILE, Context.MODE_PRIVATE);
        } catch (Throwable t) {
            local = ctx.getSharedPreferences(FILE, Context.MODE_PRIVATE);
        }
    }

    private static SharedPreferences p(Context ctx) {
        init(ctx);
        return local;
    }

    public static boolean get(Context ctx, String key, boolean def) {
        try { return p(ctx).getBoolean(key, def); } catch (Throwable t) { return def; }
    }

    public static String getString(Context ctx, String key, String def) {
        try { return p(ctx).getString(key, def); } catch (Throwable t) { return def; }
    }

    /** 写本地 + 尽力同步到框架远端；两者都失败也不会影响设置页记录。 */
    public static void put(Context ctx, String key, Object value) {
        SharedPreferences.Editor e = p(ctx).edit();
        if (value instanceof Boolean) e.putBoolean(key, (Boolean) value);
        else if (value instanceof String) e.putString(key, (String) value);
        else return;
        e.commit();
        syncToRemote(key, value);
    }

    private static void syncToRemote(String key, Object value) {
        XposedService s = App.service();
        if (s == null) return;
        try {
            SharedPreferences r = s.getRemotePreferences(Cfg.GROUP);
            if (r == null) return;
            SharedPreferences.Editor e = r.edit();
            if (value instanceof Boolean) e.putBoolean(key, (Boolean) value);
            else e.putString(key, (String) value);
            e.commit();
        } catch (Throwable t) { Log.e(TAG, "syncToRemote failed for " + key, t); }
    }

    /** 给 XposedProvider.GetConfig 用的快照。 */
    public static synchronized Bundle dump(Context ctx) {
        Map<String, Object> m = new HashMap<>();
        try {
            m.putAll(p(ctx).getAll());
        } catch (Throwable ignored) {}
        Bundle b = new Bundle();
        b.putSerializable("map", new HashMap<String, Object>(m));
        b.putInt("version", 1);
        return b;
    }

    /** 框架 binder 送达时调用：把本地暂存的 N 项一次性迁移到远端，配置不丢。 */
    public static synchronized int migrateToRemote(Context ctx) {
        XposedService s = App.service();
        if (s == null) return 0;
        SharedPreferences r;
        try { r = s.getRemotePreferences(Cfg.GROUP); } catch (Throwable t) { return 0; }
        if (r == null) return 0;
        Map<String, ?> all;
        try { all = p(ctx).getAll(); } catch (Throwable t) { return 0; }
        int n = 0;
        try {
            SharedPreferences.Editor e = r.edit();
            for (Map.Entry<String, ?> en : all.entrySet()) {
                Object v = en.getValue();
                if (v instanceof Boolean) { e.putBoolean(en.getKey(), (Boolean) v); n++; }
                else if (v instanceof String) { e.putString(en.getKey(), (String) v); n++; }
            }
            e.commit();
            migrated = n;
            Log.i(TAG, "已把本地暂存的 " + n + " 项配置迁移到 remote preferences");
        } catch (Throwable t) { Log.e(TAG, "migrateToRemote", t); }
        return n;
    }

    public static int migratedCount() { return migrated; }
}
