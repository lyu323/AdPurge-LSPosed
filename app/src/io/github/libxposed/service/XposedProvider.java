package io.github.libxposed.service;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.database.Cursor;
import android.net.Uri;
import android.os.Bundle;
import android.os.IBinder;

/** authority = ${applicationId}.XposedService；框架通过 call("SendBinder") 推送 binder。 */
public final class XposedProvider extends ContentProvider {

    @Override public boolean onCreate() { return true; }
    @Override public Cursor query(Uri u, String[] p, String s, String[] a, String o) { return null; }
    @Override public String getType(Uri u) { return null; }
    @Override public Uri insert(Uri u, ContentValues v) { return null; }
    @Override public int delete(Uri u, String s, String[] a) { return 0; }
    @Override public int update(Uri u, ContentValues v, String s, String[] a) { return 0; }

    @Override public Bundle call(String method, String arg, Bundle extras) {
        if (IXposedService.SEND_BINDER.equals(method) && extras != null) {
            IBinder b = extras.getBinder("binder");
            if (b != null) XposedServiceHelper.onBinderReceived(b);
            return new Bundle();
        }
        return null;
    }
}
