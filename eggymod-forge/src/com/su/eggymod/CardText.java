package com.su.eggymod;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.ToIntFunction;

/** Small text/layout helpers shared by the 属性界面 on both platforms. */
public final class CardText {

    private CardText() {
    }

    /** Colour for a card quality tag. */
    public static int qualityColor(int quality) {
        switch (quality) {
            case CardDefs.BLUE:
                return 0xFF5AA0FF;
            case CardDefs.PURPLE:
                return 0xFFB07CFF;
            case CardDefs.RAINBOW:
                return 0xFFFFC83D;
            default:
                return 0xFF6FE0C0;
        }
    }

    /** Formats a multiplier/ratio as a percentage without trailing zeroes: 1.3 -> "130%". */
    public static String percent(float ratio) {
        return trim((double) ratio * 100.0D) + "%";
    }

    /** Formats a stat value, keeping at most one decimal. */
    public static String number(float value) {
        return trim(value);
    }

    private static String trim(double value) {
        double rounded = Math.round(value * 10.0D) / 10.0D;
        if (Math.abs(rounded - Math.round(rounded)) < 0.05D) {
            return Long.toString(Math.round(rounded));
        }
        return String.format(Locale.ROOT, "%.1f", rounded);
    }

    /** Label/value rows shown on the left side of the 属性界面. */
    public static List<String[]> statRows(CardState.Stats s) {
        List<String[]> rows = new ArrayList<>();
        rows.add(new String[]{"物理攻击", number(1.0F + s.physicalAttack)});
        rows.add(new String[]{"法术攻击", number(s.spellAttack)});
        rows.add(new String[]{"暴击率", percent(s.critChance)});
        rows.add(new String[]{"暴击伤害", "150%"});
        rows.add(new String[]{"攻击速度", percent(s.attackSpeedMul)});
        rows.add(new String[]{"冷却缩减", percent(s.cooldownReduction)});
        rows.add(new String[]{"最大生命", number((20.0F + s.maxHealthFlat) * s.maxHealthMul)});
        rows.add(new String[]{"反弹比例", percent(s.reflectRatio)});
        rows.add(new String[]{"跳跃高度", percent(s.jumpHeightMul)});
        return rows;
    }

    /** Character-wise wrapping that works for Chinese text without spaces. */
    public static List<String> wrap(String text, int maxWidth, ToIntFunction<String> measure) {
        List<String> lines = new ArrayList<>();
        if (text == null) {
            return lines;
        }
        for (String paragraph : text.split("\n")) {
            StringBuilder line = new StringBuilder();
            for (int i = 0; i < paragraph.length(); i++) {
                char c = paragraph.charAt(i);
                line.append(c);
                if (line.length() > 1 && measure.applyAsInt(line.toString()) > maxWidth) {
                    line.setLength(line.length() - 1);
                    lines.add(line.toString());
                    line.setLength(0);
                    line.append(c);
                }
            }
            lines.add(line.toString());
        }
        return lines;
    }
}
