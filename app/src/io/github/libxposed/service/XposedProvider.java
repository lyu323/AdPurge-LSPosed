package io.github.libxposed.service;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.database.Cursor;
import android.net.Uri;
import android.os.Bundle;
import android.os.IBinder;
import android.util.Log;

import io.github.lyu323.adpurge.App;
import io.github.lyu323.adpurge.LocalCfg;

/**
 * authority = ${applicationId}.XposedService；框架通过 call("SendBinder") 推送 binder。
 * v2.1：额外提供 call("GetConfig") 兜底通道 —— Hook 进程经 ContentResolver 读本地暂存配置，
 * 框架 binder 没送达时开关依然生效；SendBinder 时把本地配置一次性迁移到 Remote Preferences。
 * 与官方 libxposed/service 一致：directBootAware=true、exported=true。
 */
public final class XposedProvider extends ContentProvider {

    private static final String TAG = "[AdPurge]";

    @Override public boolean onCreate() {
        LocalCfg.init(getContext());
        return true;
    }
    @Override public Cursor query(Uri u, String[] p, String s, String[] a, String o) { return null; }
    @Override public String getType(Uri u) { return null; }
    @Override public Uri insert(Uri u, ContentValues v) { return null; }
    @Override public int delete(Uri u, String s, String[] a) { return 0; }
    @Override public int update(Uri u, ContentValues v, String s, String[] a) { return 0; }

    @Override public Bundle call(String method, String arg, Bundle extras) {
        if (IXposedService.SEND_BINDER.equals(method) && extras != null) {
            IBinder b = extras.getBinder("binder");
            if (b != null) {
                Log.d(TAG, "XposedProvider: binder received");
                XposedServiceHelper.onBinderReceived(b);
                try {
                    if (App.service() != null && getContext() != null)
                        LocalCfg.migrateToRemote(getContext());
                } catch (Throwable t) { Log.e(TAG, "migrate after bind", t); }
            }
            return new Bundle();
        }
        if (LocalCfg.METHOD_GET_CONFIG.equals(method)) {
            try { return LocalCfg.dump(getContext()); }
            catch (Throwable t) { Log.e(TAG, "GetConfig", t); return new Bundle(); }
        }
        return null;
    }
}
