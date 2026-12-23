package io.github.libxposed.service;

import android.content.SharedPreferences;
import android.os.RemoteException;
import android.util.Log;

import java.util.Collections;
import java.util.List;

/** 模块 App 侧与框架通信的精简包装（官方 XposedService 的子集）。 */
public final class XposedService {

    private static final String TAG = "[AdPurge]";
    private final IXposedService s;

    public XposedService(IXposedService s) { this.s = s; }
    public IXposedService asInterface() { return s; }

    public int getApiVersion() { try { return s.getApiVersion(); } catch (Throwable t) { return 0; } }
    public String getFrameworkName() { try { return s.getFrameworkName(); } catch (Throwable t) { return "?"; } }
    public String getFrameworkVersion() { try { return s.getFrameworkVersion(); } catch (Throwable t) { return "?"; } }
    public long getFrameworkVersionCode() { try { return s.getFrameworkVersionCode(); } catch (Throwable t) { return 0; } }
    public long getFrameworkProperties() { try { return s.getFrameworkProperties(); } catch (Throwable t) { return 0; } }

    public List<String> getScope() {
        try { List<String> l = s.getScope(); return l == null ? Collections.<String>emptyList() : l; }
        catch (Throwable t) { return Collections.emptyList(); }
    }

    /** 与官方 RemotePreferences 协议一致：请求 group 的 map，返回一个可写 SharedPreferences。 */
    public SharedPreferences getRemotePreferences(String group) {
        try { return RemotePreferences.newInstance(s, group); }
        catch (Throwable t) { Log.e(TAG, "remote prefs unavailable", t); return null; }
    }
}
