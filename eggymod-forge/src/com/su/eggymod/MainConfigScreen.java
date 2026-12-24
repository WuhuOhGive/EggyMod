package com.su.eggymod;

import net.minecraft.network.chat.Component;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;

import java.util.ArrayList;
import java.util.List;

/**
 * 蛋仔模组统一设置入口 (opened from ModMenu's "配置" button or via {@link #open()}).
 *
 * <p>After merging the voice and bomber mods into this one, the three existing settings screens
 * stay where they are (F9 eggymod, F10 su voice, F8 bomber) and this hub is the single front door:
 * one button per section, each returning here on close and finally back to the parent screen.</p>
 */
public final class MainConfigScreen extends net.minecraft.client.gui.screens.Screen {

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

    private final net.minecraft.client.gui.screens.Screen parent;
    private final List<Hint> hints = new ArrayList<>();

    private int panelX;
    private int panelY;
    private int panelW;
    private int panelH;

    private MainConfigScreen(net.minecraft.client.gui.screens.Screen parent) {
        super(text("蛋仔模组"));
        this.parent = parent;
    }

    public static MainConfigScreen forParent(net.minecraft.client.gui.screens.Screen parent) {
        return new MainConfigScreen(parent);
    }

    public static void open() {
        try {
            net.minecraft.client.Minecraft client = net.minecraft.client.Minecraft.m_91087_();
            if (client != null) {
                client.m_91152_(new MainConfigScreen(null));
            }
        } catch (Throwable t) {
            EggyMod.log("cannot open the main config screen: " + t);
        }
    }

    @Override
    protected void m_7856_() {
        this.m_169413_();
        hints.clear();

        panelW = Math.min(PANEL_W, f_96543_ - 16);
        panelX = (f_96543_ - panelW) / 2;
        panelH = TOP_PAD + 3 * BLOCK_H + BOTTOM_PAD;
        panelY = Math.max(4, (f_96544_ - panelH) / 2);

        int btnW = panelW - 24;
        int btnX = panelX + 12;
        int y = panelY + TOP_PAD;

        addSection(btnX, y, btnW, "蛋仔本体设置（F9）", "音效 · 碰撞 · 操作 · 物品", () -> {
            net.minecraft.client.Minecraft client = net.minecraft.client.Minecraft.m_91087_();
            if (client != null) {
                client.m_91152_(ConfigScreen.forParent(this));
            }
        });
        y += BLOCK_H;

        addSection(btnX, y, btnW, "语音设置（F10）", "苏语音 · 魔鬼蛋语音", () -> {
            net.minecraft.client.Minecraft client = net.minecraft.client.Minecraft.m_91087_();
            if (client != null) {
                client.m_91152_(com.su.suvoice.ConfigScreen.forParent(this));
            }
        });
        y += BLOCK_H;

        addSection(btnX, y, btnW, "炸弹设置（F8）", "大招炸弹 · 跟踪炸弹", () -> {
            try {
                net.minecraft.client.Minecraft client = net.minecraft.client.Minecraft.m_91087_();
                if (client == null) {
                    return;
                }
                Object screen = Class.forName("com.su.bomber.BomberConfigScreen")
                        .getConstructor(net.minecraft.client.gui.screens.Screen.class)
                        .newInstance(this);
                client.m_91152_((net.minecraft.client.gui.screens.Screen) screen);
            } catch (Throwable t) {
                EggyMod.log("cannot open the bomber screen: " + t);
            }
        });

        int doneW = 100;
        int doneY = panelY + panelH - 30;
        this.m_142416_(net.minecraft.client.gui.components.Button.m_253074_(text("完成"), button -> this.m_7379_())
                .m_252987_(panelX + panelW - 12 - doneW, doneY, doneW, 20).m_253136_());
    }

    private void addSection(int x, int y, int width, String title, String desc, Runnable open) {
        this.m_142416_(net.minecraft.client.gui.components.Button.m_253074_(text(title), button -> open.run())
                .m_252987_(x, y, width, BTN_H).m_253136_());
        hints.add(new Hint(desc, y + BTN_H + 3));
    }

    @Override
    public void m_88315_(net.minecraft.client.gui.GuiGraphics context, int mouseX, int mouseY, float delta) {
        this.m_280273_(context);

        context.m_280509_(panelX - 1, panelY - 1, panelX + panelW + 1, panelY + panelH + 1, PANEL_EDGE);
        context.m_280509_(panelX, panelY, panelX + panelW, panelY + panelH, PANEL_BG);

        context.m_280653_(f_96547_, text("蛋仔模组"), f_96543_ / 2, panelY + 10, TEXT);
        context.m_280509_(panelX + panelW / 2 - 24, panelY + 24, panelX + panelW / 2 + 24, panelY + 26, ACCENT);

        for (Hint hint : hints) {
            int w = f_96547_.m_92895_(hint.text);
            context.m_280488_(f_96547_, hint.text, (f_96543_ - w) / 2, hint.y, TEXT_DIM);
        }

        String footer = "F8 炸弹 · F9 蛋仔 · F10 语音（均可在按键绑定里修改）";
        int fw = f_96547_.m_92895_(footer);
        if (fw <= panelW - 16) {
            context.m_280488_(f_96547_, footer, (f_96543_ - fw) / 2, panelY + panelH - 44, TEXT_DIM);
        }

        super.m_88315_(context, mouseX, mouseY, delta);
    }

    @Override
    public void m_7379_() {
        if (parent != null) {
            net.minecraft.client.Minecraft client = net.minecraft.client.Minecraft.m_91087_();
            if (client != null) {
                client.m_91152_(parent);
                return;
            }
        }
        super.m_7379_();
    }

    private static net.minecraft.network.chat.Component text(String value) {
        return net.minecraft.network.chat.Component.m_237113_(value);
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
