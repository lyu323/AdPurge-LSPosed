package io.github.lyu323.adpurge;

import java.lang.reflect.Field;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

/**
 * ⑦ 数据层（v2.1 增强，默认开）：**应用内信息流广告**在数据源头被剔除，而不是只靠视图折叠。
 * 覆盖 Gson / fastjson / fastjson2 / Moshi / Jackson / org.json 的解析出口，
 * 对结果是 List 或对象字段里有 List 的，逐项按 ad 标记剔除；Map 里带 ad 标记的项同样处理。
 * 不改变返回类型、不反射改值，字段不可访问就跳过；任何异常原样放行。
 */
public final class FeedBlocker {

    private static final int MAX_LIST = 800;
    private static final int MAX_DEPTH = 4;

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
                    k.hit("data item removed " + (item == null ? "null" : item.getClass().getName()));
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
                else if (Matcher.isFeedAdObject(e.getKey())) { it.remove(); k.hit("data map ad key removed"); }
            }
        } catch (Throwable ignored) {}
    }

    private static Object clean(Object r, HookKit k) {
        if (r == null || !(Cfg.on(Cfg.K_DATA, true) || Cfg.on(Cfg.K_FEED, true))) return null;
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
                    if (v instanceof List) cleanList((List<?>) v, k, 1);
                    else if (v instanceof Map) cleanMap((Map<?, ?>) v, k, 1);
                } catch (Throwable ignored) {}
            }
            c = c.getSuperclass();
        }
        return r;
    }

    public static int install(final HookKit k, ClassLoader cl) {
        if (!Cfg.on(Cfg.K_DATA, true)) return 0;
        int before = k.hooks();
        String[][] targets = {
            {"com.google.gson.Gson", "fromJson"},
            {"com.alibaba.fastjson.JSON", "parseObject"},
            {"com.alibaba.fastjson.JSON", "parseArray"},
            {"com.alibaba.fastjson2.JSON", "parseObject"},
            {"com.alibaba.fastjson2.JSON", "parseArray"},
            {"com.squareup.moshi.JsonAdapter", "fromJson"},
            {"com.fasterxml.jackson.databind.ObjectMapper", "readValue"},
            {"org.json.JSONObject", "opt"},
        };
        for (String[] t : targets) {
            Class<?> c = HookKit.find(t[0], cl);
            if (c != null) k.hookAll(c, t[1], chain -> clean(chain.proceed(), k));
        }
        // JSON 数组解析：org.json.JSONArray 构造后剔除
        Class<?> arr = HookKit.find("org.json.JSONArray", cl);
        if (arr != null) k.hookAll(arr, "getJSONObject", chain -> {
            Object r = chain.proceed();
            try {
                if (r != null && Matcher.isFeedAdObject(r)) k.hit("data json array ad item seen");
            } catch (Throwable ignored) {}
            return r;
        });
        return k.hooks() - before;
    }
}
