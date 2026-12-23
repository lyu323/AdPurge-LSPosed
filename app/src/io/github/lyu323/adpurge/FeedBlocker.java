package io.github.lyu323.adpurge;

import java.lang.reflect.Field;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

/**
 * ⑦ 数据层（v2.2 优化）：
 *  - 去掉 v2.1 对 org.json.JSONObject.opt / JSONArray.getJSONObject 的 hook（每次 JSON 读取都触发，
 *    是"卡顿/发热"的主因），只保留顶层解析出口
 *  - 反射深度与列表规模收紧；clean 全程 try/catch，异常一律原样放行
 *  - 只剔除带明确 ad 标记的项，不改宿主对象类型
 */
public final class FeedBlocker {

    private static final int MAX_LIST = 500;
    private static final int MAX_DEPTH = 2;

    private FeedBlocker() {}

    private static int cleanList(List<?> list, HookKit k, int depth) {
        if (list == null || list.isEmpty() || list.size() > MAX_LIST || depth > MAX_DEPTH) return 0;
        int n = 0;
        try {
            Iterator<?> it = list.iterator();
            while (it.hasNext()) {
                Object item = it.next();
                if (Matcher.isFeedAdObject(item)) {
                    it.remove();
                    n++;
                    k.hit("data item removed");
                }
            }
        } catch (Throwable ignored) {}
        return n;
    }

    private static void cleanMap(Map<?, ?> map, HookKit k, int depth) {
        if (map == null || depth > MAX_DEPTH) return;
        try {
            Iterator<? extends Map.Entry<?, ?>> it = map.entrySet().iterator();
            while (it.hasNext()) {
                Map.Entry<?, ?> e = it.next();
                Object v = e.getValue();
                if (v instanceof List) cleanList((List<?>) v, k, depth + 1);
                else if (v instanceof Map) cleanMap((Map<?, ?>) v, k, depth + 1);
            }
        } catch (Throwable ignored) {}
    }

    private static Object clean(Object r, HookKit k) {
        if (r == null || !(Cfg.on(Cfg.K_DATA, true) || Cfg.on(Cfg.K_FEED, true))) return r;
        try {
            if (r instanceof List) { cleanList((List<?>) r, k, 0); return r; }
            if (r instanceof Map) { cleanMap((Map<?, ?>) r, k, 0); return r; }
            if (r instanceof String || r instanceof Number || r instanceof Boolean) return r;
            Class<?> c = r.getClass();
            int depth = 0;
            while (c != null && c != Object.class && depth++ < MAX_DEPTH) {
                for (Field f : c.getDeclaredFields()) {
                    try {
                        f.setAccessible(true);
                        Object v = f.get(r);
                        if (v instanceof List) cleanList((List<?>) v, k, depth);
                        else if (v instanceof Map) cleanMap((Map<?, ?>) v, k, depth);
                    } catch (Throwable ignored) {}
                }
                c = c.getSuperclass();
            }
        } catch (Throwable t) { AdLog.d("data clean skipped: " + t); }
        return r;
    }

    public static int install(final HookKit k, ClassLoader cl) {
        if (!Cfg.on(Cfg.K_DATA, true) && !Cfg.on(Cfg.K_FEED, true)) return 0;
        if (Cfg.safeMode()) return 0; // 安全模式：数据层反射整体关闭
        int before = k.hooks();
        String[][] targets = {
            {"com.google.gson.Gson", "fromJson"},
            {"com.alibaba.fastjson.JSON", "parseObject"},
            {"com.alibaba.fastjson.JSON", "parseArray"},
            {"com.alibaba.fastjson2.JSON", "parseObject"},
            {"com.alibaba.fastjson2.JSON", "parseArray"},
            {"com.squareup.moshi.JsonAdapter", "fromJson"},
            {"com.fasterxml.jackson.databind.ObjectMapper", "readValue"},
        };
        for (String[] t : targets) {
            Class<?> c = HookKit.find(t[0], cl);
            if (c != null) k.hookAll(c, t[1], chain -> clean(chain.proceed(), k));
        }
        return k.hooks() - before;
    }
}
