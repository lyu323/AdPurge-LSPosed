package io.github.libxposed.service;

import android.os.Bundle;
import android.os.IBinder;
import android.os.IInterface;
import android.os.Parcel;
import android.os.RemoteException;

import java.util.List;

/**
 * libxposed/service 的 AIDL 客户端精简子集（事务号与官方 IXposedService.aidl 完全一致）。
 * 只实现本模块设置页需要的 7 个方法，避免把整个 AIDL 工具链拖进命令行构建。
 * 框架是服务端，这里只做 asInterface / Proxy。
 */
public interface IXposedService extends IInterface {

    String DESCRIPTOR = "io.github.libxposed.service.IXposedService";
    String AUTHORITY_SUFFIX = ".XposedService";
    String SEND_BINDER = "SendBinder";

    int API_101 = 101;
    int API_102 = 102;

    int getApiVersion() throws RemoteException;
    String getFrameworkName() throws RemoteException;
    String getFrameworkVersion() throws RemoteException;
    long getFrameworkVersionCode() throws RemoteException;
    long getFrameworkProperties() throws RemoteException;
    List<String> getScope() throws RemoteException;
    Bundle requestRemotePreferences(String group) throws RemoteException;
    void updateRemotePreferences(String group, Bundle diff) throws RemoteException;

    abstract class Stub extends android.os.Binder implements IXposedService {
        public static IXposedService asInterface(IBinder b) {
            if (b == null) return null;
            IInterface i = b.queryLocalInterface(DESCRIPTOR);
            if (i instanceof IXposedService) return (IXposedService) i;
            return new Proxy(b);
        }
        @Override public IBinder asBinder() { return this; }
    }

    final class Proxy implements IXposedService {
        private final IBinder remote;
        public Proxy(IBinder b) { remote = b; }
        @Override public IBinder asBinder() { return remote; }

        private Parcel data() {
            Parcel p = Parcel.obtain();
            p.writeInterfaceToken(DESCRIPTOR);
            return p;
        }
        private Parcel call(int code, Parcel p) throws RemoteException {
            Parcel r = Parcel.obtain();
            try {
                remote.transact(code, p, r, 0);
                r.readException();
            } finally { p.recycle(); }
            return r;
        }

        @Override public int getApiVersion() throws RemoteException {
            Parcel r = call(1, data());
            try { return r.readInt(); } finally { r.recycle(); }
        }
        @Override public String getFrameworkName() throws RemoteException {
            Parcel r = call(2, data());
            try { return r.readString(); } finally { r.recycle(); }
        }
        @Override public String getFrameworkVersion() throws RemoteException {
            Parcel r = call(3, data());
            try { return r.readString(); } finally { r.recycle(); }
        }
        @Override public long getFrameworkVersionCode() throws RemoteException {
            Parcel r = call(4, data());
            try { return r.readLong(); } finally { r.recycle(); }
        }
        @Override public long getFrameworkProperties() throws RemoteException {
            Parcel r = call(5, data());
            try { return r.readLong(); } finally { r.recycle(); }
        }
        @Override public List<String> getScope() throws RemoteException {
            Parcel r = call(10, data());
            try { return r.createStringArrayList(); } finally { r.recycle(); }
        }
        @Override public Bundle requestRemotePreferences(String group) throws RemoteException {
            Parcel d = data();
            d.writeString(group);
            Parcel r = call(20, d);
            try {
                if (r.readInt() != 0) return Bundle.CREATOR.createFromParcel(r);
                return null;
            } finally { r.recycle(); }
        }
        @Override public void updateRemotePreferences(String group, Bundle diff) throws RemoteException {
            Parcel d = data();
            d.writeString(group);
            d.writeBundle(diff);
            Parcel r = call(21, d);
            r.recycle();
        }
    }
}
