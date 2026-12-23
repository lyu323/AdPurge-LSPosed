package io.github.lyu323.adpurge;

import java.lang.reflect.Field;
import java.util.Iterator;
import java.util.List;

/**
 * ⑦ 信息流数据层（v2 新增）：从 Gson / fastjson 的解析结果里剔除带 ad 标记的列表项。
 * 只在解析结果本身是 List，或结果对象的字段是 List 时动手；字段不可访问就跳过，不反射改值。
 * 这是 Ads Kill「通用模式」的思路，且不碰 App 自己的业务类。
 */
public final class FeedBlocker {

    private FeedBlocker() {}

    private static int cleanList(List<?> list, HookKit k) {
        if (list == null || list.isEmpty() || list.size() > 500) return 0;
        int n = 0;
        try {
            Iterator<?> it = list.iterator();
            while (it.hasNext()) {
                Object item = it.next();
                if (Matcher.isFeedAdObject(item)) {
                    it.remove();
                    n++;
                    k.hit("feed item removed " +
                            (item == null ? "null" : item.getClass().getName()));
                }
            }
        } catch (Throwable ignored) {}
        return n;
    }

    private static Object clean(Object r, HookKit k) {
        if (r == null) return null;
        if (r instanceof List) { cleanList((List<?>) r, k); return r; }
        if (r instanceof String || r instanceof Number || r instanceof Boolean) return r;
        Class<?> c = r.getClass();
        while (c != null && c != Object.class) {
            for (Field f : c.getDeclaredFields()) {
                try {
                    if (!List.class.isAssignableFrom(f.getType())) continue;
                    f.setAccessible(true);
                    Object v = f.get(r);
                    if (v instanceof List) cleanList((List<?>) v, k);
                } catch (Throwable ignored) {}
            }
            c = c.getSuperclass();
        }
        return r;
    }

    public static int install(final HookKit k, ClassLoader cl) {
        if (!Cfg.on(Cfg.K_FEED, false)) return 0; // 默认关：数据层剔除有误伤风险
        int before = k.hooks();
        Class<?> gson = HookKit.find("com.google.gson.Gson", cl);
        if (gson != null) k.hookAll(gson, "fromJson", chain -> clean(chain.proceed(), k));
        Class<?> fj = HookKit.find("com.alibaba.fastjson.JSON", cl);
        if (fj != null) {
            k.hookAll(fj, "parseObject", chain -> clean(chain.proceed(), k));
            k.hookAll(fj, "parseArray", chain -> clean(chain.proceed(), k));
        }
        Class<?> fj2 = HookKit.find("com.alibaba.fastjson2.JSON", cl);
        if (fj2 != null) {
            k.hookAll(fj2, "parseObject", chain -> clean(chain.proceed(), k));
            k.hookAll(fj2, "parseArray", chain -> clean(chain.proceed(), k));
        }
        return k.hooks() - before;
    }
}
