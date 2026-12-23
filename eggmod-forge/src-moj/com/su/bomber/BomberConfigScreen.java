package com.su.bomber;

import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.DoubleConsumer;
import java.util.function.DoubleFunction;

/**
 * The settings screen (F8). Sliders write straight into {@link BomberConfig}'s static fields
 * so changes are live; closing the screen rewrites {@code config/bomber.properties}.
 */
public class BomberConfigScreen extends Screen {
    private static final int PANEL_MAX_WIDTH = 360;
    private static final int PAD = 12;
    private static final int BUTTON_HEIGHT = 20;
    private static final int ROWS = 8;
    private static final int GROUP0_ROWS = 2;

    private final Screen parent;
    private final List<ConfigSlider> sliders = new ArrayList<>();
    private final int[] groupY = new int[2];
    private final int[] rowY = new int[ROWS];

    private int activeTab;
    private int panelX;
    private int panelY;
    private int panelW;
    private int panelH;
    private int rowHeight;

    public BomberConfigScreen(Screen parent) {
        super(Component.literal("炸弹设置"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        this.clearWidgets();
        this.sliders.clear();

        this.panelW = Math.min(PANEL_MAX_WIDTH, Math.max(240, this.width - 20));

        boolean compact = this.height < 300;
        this.rowHeight = compact ? 12 : 14;
        int rowBlock = compact ? 14 : 18;
        int headerHeight = compact ? 10 : 11;
        int contentTop = compact ? 22 : 24;

        int cursor = contentTop;
        int g0 = cursor;
        cursor += headerHeight;
        int[] plainRows = new int[ROWS];
        for (int i = 0; i < GROUP0_ROWS; i++) {
            plainRows[i] = cursor;
            cursor += rowBlock;
        }
        int g1 = cursor + 2;
        cursor = g1 + headerHeight;
        for (int i = GROUP0_ROWS; i < ROWS; i++) {
            plainRows[i] = cursor;
            cursor += rowBlock;
        }
        int buttonY = cursor + 2;
        this.panelH = buttonY + BUTTON_HEIGHT + 8;

        this.panelX = (this.width - this.panelW) / 2;
        this.panelY = Math.max(4, (this.height - this.panelH) / 2);

        int sx = this.panelX + PAD;
        int sw = this.panelW - PAD * 2;
        int r = 0;

        if (this.activeTab == 0) {
            this.groupY[0] = this.panelY + g0;
            this.groupY[1] = this.panelY + g1;
            for (int i = 0; i < ROWS; i++) {
                this.rowY[i] = this.panelY + plainRows[i];
            }

            addSlider(sx, sw, this.rowY[r++], "爆炸范围",
                    BomberConfig.RANGE_MIN, BomberConfig.RANGE_MAX, BomberConfig.RANGE_STEP,
                    BomberConfig.explosionRange, BomberConfig.RANGE_DEFAULT,
                    v -> BomberConfig.explosionRange = (float) v,
                    v -> String.format(Locale.ROOT, "%.1f", v));
            addSlider(sx, sw, this.rowY[r++], "延迟爆炸",
                    BomberConfig.FUSE_MIN, BomberConfig.FUSE_MAX, 1.0,
                    BomberConfig.fuseTicks, BomberConfig.FUSE_DEFAULT,
                    v -> BomberConfig.fuseTicks = (int) Math.round(v),
                    v -> String.format(Locale.ROOT, "%d tick / %.2f 秒", Math.round(v), v / 20.0));
            addSlider(sx, sw, this.rowY[r++], "手持位置 X",
                    BomberConfig.HOLD_OFFSET_MIN, BomberConfig.HOLD_OFFSET_MAX, 1.0,
                    BomberConfig.holdOffsetX, BomberConfig.HOLD_OFFSET_DEFAULT,
                    v -> BomberConfig.holdOffsetX = (float) v,
                    v -> Math.round(v) + " px");
            addSlider(sx, sw, this.rowY[r++], "手持位置 Y",
                    BomberConfig.HOLD_OFFSET_MIN, BomberConfig.HOLD_OFFSET_MAX, 1.0,
                    BomberConfig.holdOffsetY, BomberConfig.HOLD_OFFSET_DEFAULT,
                    v -> BomberConfig.holdOffsetY = (float) v,
                    v -> Math.round(v) + " px");
            addSlider(sx, sw, this.rowY[r++], "手持位置 Z",
                    BomberConfig.HOLD_OFFSET_MIN, BomberConfig.HOLD_OFFSET_MAX, 1.0,
                    BomberConfig.holdOffsetZ, BomberConfig.HOLD_OFFSET_DEFAULT,
                    v -> BomberConfig.holdOffsetZ = (float) v,
                    v -> Math.round(v) + " px");
            addSlider(sx, sw, this.rowY[r++], "手持角度 X",
                    BomberConfig.HOLD_ROT_MIN, BomberConfig.HOLD_ROT_MAX, BomberConfig.HOLD_ROT_STEP,
                    BomberConfig.holdRotX, BomberConfig.HOLD_ROT_DEFAULT,
                    v -> BomberConfig.holdRotX = (float) v,
                    v -> Math.round(v) + "°");
            addSlider(sx, sw, this.rowY[r++], "手持角度 Y",
                    BomberConfig.HOLD_ROT_MIN, BomberConfig.HOLD_ROT_MAX, BomberConfig.HOLD_ROT_STEP,
                    BomberConfig.holdRotY, BomberConfig.HOLD_ROT_DEFAULT,
                    v -> BomberConfig.holdRotY = (float) v,
                    v -> Math.round(v) + "°");
            addSlider(sx, sw, this.rowY[r++], "手持角度 Z",
                    BomberConfig.HOLD_ROT_MIN, BomberConfig.HOLD_ROT_MAX, BomberConfig.HOLD_ROT_STEP,
                    BomberConfig.holdRotZ, BomberConfig.HOLD_ROT_DEFAULT,
                    v -> BomberConfig.holdRotZ = (float) v,
                    v -> Math.round(v) + "°");
        } else {
            int tg = this.panelY + contentTop;
            this.groupY[0] = tg;
            this.rowY[0] = tg + headerHeight;
            this.rowY[1] = this.rowY[0] + rowBlock;

            addSlider(sx, sw, this.rowY[r++], "跟踪半径",
                    BomberConfig.TRACKING_RADIUS_MIN, BomberConfig.TRACKING_RADIUS_MAX, BomberConfig.TRACKING_RADIUS_STEP,
                    BomberConfig.trackingRadius, BomberConfig.TRACKING_RADIUS_DEFAULT,
                    v -> BomberConfig.trackingRadius = (float) v,
                    v -> String.format(Locale.ROOT, "%.0f 格", v));
        }

        int tabW = Math.min(84, (this.panelW - PAD * 2 - 44) / 2);
        int tabH = 16;
        int tabGap = 4;
        int tabX = this.panelX + this.panelW - PAD - (tabW * 2 + tabGap);
        int tabY = this.panelY + 4;
        this.addRenderableWidget(Button.builder(tabLabel("大招炸弹", 0), b -> this.switchTab(0))
                .bounds(tabX, tabY, tabW, tabH).build());
        this.addRenderableWidget(Button.builder(tabLabel("跟踪炸弹", 1), b -> this.switchTab(1))
                .bounds(tabX + tabW + tabGap, tabY, tabW, tabH).build());

        int by = this.panelY + buttonY;
        this.addRenderableWidget(Button.builder(Component.literal("恢复默认"), b -> {
            BomberConfig.resetToDefaults();
            for (ConfigSlider slider : this.sliders) {
                slider.resetToDefault();
            }
        }).bounds(sx, by, 90, BUTTON_HEIGHT).build());
        this.addRenderableWidget(Button.builder(Component.literal("完成"), b -> this.onClose())
                .bounds(this.panelX + this.panelW - PAD - 70, by, 70, BUTTON_HEIGHT).build());
    }

    private void switchTab(int tab) {
        if (this.activeTab != tab) {
            this.activeTab = tab;
            this.rebuildWidgets();
        }
    }

    private Component tabLabel(String label, int tab) {
        return this.activeTab == tab
                ? Component.literal("▶ " + label).withStyle(ChatFormatting.YELLOW)
                : Component.literal(label);
    }

    private void addSlider(int x, int w, int y, String label, double min, double max, double step,
                           double current, double defaultValue,
                           DoubleConsumer setter, DoubleFunction<String> format) {
        ConfigSlider slider = new ConfigSlider(x, y, w, this.rowHeight, label, min, max, step,
                current, defaultValue, setter, format);
        this.sliders.add(slider);
        this.addRenderableWidget(slider);
    }

    @Override
    public void render(GuiGraphics context, int mouseX, int mouseY, float delta) {
        this.renderBackground(context);

        context.fill(this.panelX, this.panelY, this.panelX + this.panelW, this.panelY + this.panelH, 0xE614141C);
        context.renderOutline(this.panelX, this.panelY, this.panelW, this.panelH, 0xFF50506A);
        context.drawString(this.font, this.title,
                this.panelX + PAD, this.panelY + 8, 0xFFFFFFFF);

        if (this.activeTab == 0) {
            drawGroupTitle(context, this.groupY[0], "爆炸");
            drawGroupTitle(context, this.groupY[1], "手持（第一 / 第三人称）");
        } else {
            drawGroupTitle(context, this.groupY[0], "跟踪炸弹（自动追踪附近生物）");
        }

        super.render(context, mouseX, mouseY, delta);
    }

    private void drawGroupTitle(GuiGraphics context, int y, String text) {
        context.drawString(this.font, Component.literal(text),
                this.panelX + PAD, y, 0xFFFFC85A);
    }

    @Override
    public void removed() {
        BomberConfig.save();
        super.removed();
    }

    @Override
    public void onClose() {
        if (this.minecraft != null) {
            this.minecraft.setScreen(this.parent);
        }
    }

    private static final class ConfigSlider extends AbstractSliderButton {
        private final String label;
        private final double min;
        private final double max;
        private final double step;
        private final double defaultValue;
        private final DoubleConsumer setter;
        private final DoubleFunction<String> format;

        ConfigSlider(int x, int y, int width, int height, String label, double min, double max, double step,
                     double current, double defaultValue, DoubleConsumer setter,
                     DoubleFunction<String> format) {
            super(x, y, width, height, Component.empty(), (current - min) / (max - min));
            this.label = label;
            this.min = min;
            this.max = max;
            this.step = step;
            this.defaultValue = defaultValue;
            this.setter = setter;
            this.format = format;
            this.updateMessage();
        }

        private double snapped() {
            double raw = this.min + this.value * (this.max - this.min);
            double snapped = Math.round((raw - this.min) / this.step) * this.step + this.min;
            return Math.max(this.min, Math.min(this.max, snapped));
        }

        @Override
        protected void updateMessage() {
            this.setMessage(Component.literal(this.label + "   " + this.format.apply(this.snapped())));
        }

        @Override
        protected void applyValue() {
            this.setter.accept(this.snapped());
        }

        void resetToDefault() {
            this.value = (this.defaultValue - this.min) / (this.max - this.min);
            this.updateMessage();
        }
    }
}
