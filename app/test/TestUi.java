package io.github.lyu323.adpurge;

import android.graphics.Color;

import java.util.HashSet;
import java.util.Set;

/** v2.4 主题配色的纯 JVM 验证：深/浅色、5 种强调色、配色自洽。 */
public class TestUi {

    static int checks;
    static void ok(boolean b, String what) {
        checks++;
        if (!b) throw new AssertionError("FAIL: " + what);
        System.out.println("  ✔ " + what);
    }

    public static void main(String[] a) {
        System.out.println("=== v2.4 主题配色验证 ===\n");
        Ui.P dark = Ui.palette(null, "dark", "violet");
        Ui.P light = Ui.palette(null, "light", "blue");
        ok(dark.dark && !light.dark, "深色 / 浅色模式判定");
        ok(dark.accent == Color.parseColor("#FF9B7BF0"), "暮紫强调色");
        ok(light.accent == Color.parseColor("#FF4C8DF6"), "晴蓝强调色");
        ok(Ui.palette(null, "dark", "teal").accent == Color.parseColor("#FF28C7A8"), "默认青碧强调色");
        ok(Ui.palette(null, "light", "coral").accent == Color.parseColor("#FFFF806E"), "珊瑚强调色");
        ok(Ui.palette(null, "light", "lime").accent == Color.parseColor("#FF7DD66E"), "青柠强调色");

        Set<Integer> accents = new HashSet<>();
        for (String k : new String[]{"teal", "blue", "violet", "coral", "lime"})
            accents.add(Ui.palette(null, "light", k).accent);
        ok(accents.size() == 5, "5 种强调色互不相同");

        ok(Color.red(dark.accentPale) == Color.red(dark.accent) &&
                Color.alpha(dark.accentPale) == 38, "强调色淡色底同源且半透明");
        ok(dark.text != dark.sub && dark.card != dark.card2, "深浅背景与文字层级分明");
        ok(light.text != light.sub && light.card != light.card2, "浅色背景与文字层级分明");
        ok(dark.bgA != dark.bgB && light.bgA != light.bgB, "渐变背景两端异色");
        ok(dark.swOn == dark.accent && light.swOn == light.accent, "开关选中态跟随强调色");
        ok(Ui.isDark(null, "dark") && !Ui.isDark(null, "light"), "isDark 显式模式不触碰 Context");

        System.out.println("\n" + checks + " checks passed.  UI THEME OK");
    }
}
