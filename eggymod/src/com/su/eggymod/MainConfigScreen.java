package com.su.eggymod;

import net.minecraft.class_2561;
import net.minecraft.class_310;
import net.minecraft.class_332;
import net.minecraft.class_4185;
import net.minecraft.class_437;

import java.util.ArrayList;
import java.util.List;

/**
 * 蛋仔模组统一设置入口 (opened from ModMenu's "配置" button or via {@link #open()}).
 *
 * <p>After merging the voice and bomber mods into this one, the three existing settings screens
 * stay where they are (F9 eggymod, F10 su voice, F8 bomber) and this hub is the single front door:
 * one button per section, each returning here on close and finally back to the parent screen.</p>
 */
public final class MainConfigScreen extends class_437 {

    private static final int PANEL_BG = 0xC8111418;
    private static final int PANEL_EDGE = 0xFF3A4150;
    private static final int TEXT = 0xFFEDEDED;
    private static final int TEXT_DIM = 0xFF9AA0AA;
    private static final int ACCENT = 0xFF5AA0FF;

    private static final int PANEL_W = 330;
    private static final int BTN_H = 28;
    private static final int DESC_H = 14;
    private static final int BLOCK_H = BTN_H + DESC_H + 10;
    private static final int TOP_PAD = 36;
    private static final int BOTTOM_PAD = 44;

    private final class_437 parent;
    private final List<Hint> hints = new ArrayList<>();

    private int panelX;
    private int panelY;
    private int panelW;
    private int panelH;

    private MainConfigScreen(class_437 parent) {
        super(text("蛋仔模组"));
        this.parent = parent;
    }

    public static MainConfigScreen forParent(class_437 parent) {
        return new MainConfigScreen(parent);
    }

    public static void open() {
        try {
            class_310 client = class_310.method_1551();
            if (client != null) {
                client.method_1507(new MainConfigScreen(null));
            }
        } catch (Throwable t) {
            EggYMod.log("cannot open the main config screen: " + t);
        }
    }

    @Override
    protected void method_25426() {
        this.method_37067();
        hints.clear();

        panelW = Math.min(PANEL_W, field_22789 - 16);
        panelX = (field_22789 - panelW) / 2;
        panelH = TOP_PAD + 3 * BLOCK_H + BOTTOM_PAD;
        panelY = Math.max(4, (field_22790 - panelH) / 2);

        int btnW = panelW - 24;
        int btnX = panelX + 12;
        int y = panelY + TOP_PAD;

        addSection(btnX, y, btnW, "蛋仔本体设置（F9）", "音效 · 碰撞 · 操作 · 物品", () -> {
            class_310 client = class_310.method_1551();
            if (client != null) {
                client.method_1507(ConfigScreen.forParent(this));
            }
        });
        y += BLOCK_H;

        addSection(btnX, y, btnW, "语音设置（F10）", "苏语音 · 魔鬼蛋语音", () -> {
            class_310 client = class_310.method_1551();
            if (client != null) {
                client.method_1507(com.su.suvoice.ConfigScreen.forParent(this));
            }
        });
        y += BLOCK_H;

        addSection(btnX, y, btnW, "炸弹设置（F8）", "大招炸弹 · 跟踪炸弹", () -> {
            try {
                class_310 client = class_310.method_1551();
                if (client == null) {
                    return;
                }
                Object screen = Class.forName("com.su.bomber.BomberConfigScreen")
                        .getConstructor(class_437.class)
                        .newInstance(this);
                client.method_1507((class_437) screen);
            } catch (Throwable t) {
                EggYMod.log("cannot open the bomber screen: " + t);
            }
        });

        int doneW = 100;
        int doneY = panelY + panelH - 30;
        this.method_37063(class_4185.method_46430(text("完成"), button -> this.method_25419())
                .method_46434(panelX + panelW - 12 - doneW, doneY, doneW, 20).method_46431());
    }

    private void addSection(int x, int y, int width, String title, String desc, Runnable open) {
        this.method_37063(class_4185.method_46430(text(title), button -> open.run())
                .method_46434(x, y, width, BTN_H).method_46431());
        hints.add(new Hint(desc, y + BTN_H + 3));
    }

    @Override
    public void method_25394(class_332 context, int mouseX, int mouseY, float delta) {
        this.method_25420(context);

        context.method_25294(panelX - 1, panelY - 1, panelX + panelW + 1, panelY + panelH + 1, PANEL_EDGE);
        context.method_25294(panelX, panelY, panelX + panelW, panelY + panelH, PANEL_BG);

        context.method_27534(field_22793, text("蛋仔模组"), field_22789 / 2, panelY + 10, TEXT);
        context.method_25294(panelX + panelW / 2 - 24, panelY + 24, panelX + panelW / 2 + 24, panelY + 26, ACCENT);

        for (Hint hint : hints) {
            int w = field_22793.method_1727(hint.text);
            context.method_25303(field_22793, hint.text, (field_22789 - w) / 2, hint.y, TEXT_DIM);
        }

        String footer = "F8 炸弹 · F9 蛋仔 · F10 语音（均可在按键绑定里修改）";
        int fw = field_22793.method_1727(footer);
        if (fw <= panelW - 16) {
            context.method_25303(field_22793, footer, (field_22789 - fw) / 2, panelY + panelH - 44, TEXT_DIM);
        }

        super.method_25394(context, mouseX, mouseY, delta);
    }

    @Override
    public void method_25419() {
        if (parent != null) {
            class_310 client = class_310.method_1551();
            if (client != null) {
                client.method_1507(parent);
                return;
            }
        }
        super.method_25419();
    }

    private static class_2561 text(String value) {
        return class_2561.method_43470(value);
    }

    private static final class Hint {
        final String text;
        final int y;

        Hint(String text, int y) {
            this.text = text;
            this.y = y;
        }
    }
}
