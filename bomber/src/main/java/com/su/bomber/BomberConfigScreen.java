package com.su.bomber;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.gui.widget.SliderWidget;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.DoubleConsumer;
import java.util.function.DoubleFunction;

/**
 * The settings screen (F8). Sliders write straight into {@link BomberConfig}'s static fields
 * so changes are live; closing the screen rewrites {@code config/bomber.properties}.
 *
 * <p>Two tabs share one panel: 大招炸弹 (blast range / fuse / held-item offset and rotation)
 * and 跟踪炸弹 (search radius; its damage is fixed at half a TNT blast). Bomb sizes and
 * throw cooldowns are fixed constants in the code, not sliders. Both tabs use the height of
 * the taller tab so the panel does not jump when switched.</p>
 */
public class BomberConfigScreen extends Screen {
    private static final int PANEL_MAX_WIDTH = 360;
    private static final int PAD = 12;
    private static final int BUTTON_HEIGHT = 20;
    /** 大招炸弹 tab: 2 blast rows (range, fuse) + 6 held-item rows (offset XYZ, rotation XYZ). */
    private static final int ROWS = 8;
    /** Rows in the 爆炸 group at the top of the 大招炸弹 tab. */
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
        super(Text.literal("炸弹设置"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        this.clearChildren();
        this.sliders.clear();

        this.panelW = Math.min(PANEL_MAX_WIDTH, Math.max(240, this.width - 20));

        // The full-size panel is ~204 px tall (compact ~172); drop to tighter rows on tiny windows
        // (e.g. 1280x720 at GUI scale 3 leaves only 240 logical pixels) so the buttons stay on screen.
        boolean compact = this.height < 300;
        this.rowHeight = compact ? 12 : 14;
        int rowBlock = compact ? 14 : 18;
        int headerHeight = compact ? 10 : 11;
        int contentTop = compact ? 22 : 24;

        // Lay out the taller tab (大招炸弹) relative to the panel top first; the finished panel
        // is then centred and the tracking tab reuses the same panel height.
        int cursor = contentTop;
        int g0 = cursor;
        cursor += headerHeight;
        int[] plainRows = new int[ROWS];
        for (int i = 0; i < GROUP0_ROWS; i++) {    // 爆炸：范围 / 延迟爆炸
            plainRows[i] = cursor;
            cursor += rowBlock;
        }
        int g1 = cursor + 2;
        cursor = g1 + headerHeight;
        for (int i = GROUP0_ROWS; i < ROWS; i++) { // 手持：位置 XYZ / 角度 XYZ（大小已固定）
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

        // Two tabs on the title row, right-aligned.
        int tabW = Math.min(84, (this.panelW - PAD * 2 - 44) / 2);
        int tabH = 16;
        int tabGap = 4;
        int tabX = this.panelX + this.panelW - PAD - (tabW * 2 + tabGap);
        int tabY = this.panelY + 4;
        this.addDrawableChild(ButtonWidget.builder(tabLabel("大招炸弹", 0), b -> this.switchTab(0))
                .dimensions(tabX, tabY, tabW, tabH).build());
        this.addDrawableChild(ButtonWidget.builder(tabLabel("跟踪炸弹", 1), b -> this.switchTab(1))
                .dimensions(tabX + tabW + tabGap, tabY, tabW, tabH).build());

        int by = this.panelY + buttonY;
        this.addDrawableChild(ButtonWidget.builder(Text.literal("恢复默认"), b -> {
            BomberConfig.resetToDefaults();
            for (ConfigSlider slider : this.sliders) {
                slider.resetToDefault();
            }
        }).dimensions(sx, by, 90, BUTTON_HEIGHT).build());
        this.addDrawableChild(ButtonWidget.builder(Text.literal("完成"), b -> this.close())
                .dimensions(this.panelX + this.panelW - PAD - 70, by, 70, BUTTON_HEIGHT).build());
    }

    private void switchTab(int tab) {
        if (this.activeTab != tab) {
            this.activeTab = tab;
            this.clearAndInit();
        }
    }

    private Text tabLabel(String label, int tab) {
        return this.activeTab == tab
                ? Text.literal("▶ " + label).formatted(Formatting.YELLOW)
                : Text.literal(label);
    }

    private void addSlider(int x, int w, int y, String label, double min, double max, double step,
                           double current, double defaultValue,
                           DoubleConsumer setter, DoubleFunction<String> format) {
        ConfigSlider slider = new ConfigSlider(x, y, w, this.rowHeight, label, min, max, step,
                current, defaultValue, setter, format);
        this.sliders.add(slider);
        this.addDrawableChild(slider);
    }

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float delta) {
        this.renderBackground(context);

        context.fill(this.panelX, this.panelY, this.panelX + this.panelW, this.panelY + this.panelH, 0xE614141C);
        context.drawBorder(this.panelX, this.panelY, this.panelW, this.panelH, 0xFF50506A);
        context.drawTextWithShadow(this.textRenderer, this.title,
                this.panelX + PAD, this.panelY + 8, 0xFFFFFFFF);

        if (this.activeTab == 0) {
            drawGroupTitle(context, this.groupY[0], "爆炸");
            drawGroupTitle(context, this.groupY[1], "手持（第一 / 第三人称）");
        } else {
            drawGroupTitle(context, this.groupY[0], "跟踪炸弹（自动追踪附近生物）");
        }

        super.render(context, mouseX, mouseY, delta);
    }

    private void drawGroupTitle(DrawContext context, int y, String text) {
        context.drawTextWithShadow(this.textRenderer, Text.literal(text),
                this.panelX + PAD, y, 0xFFFFC85A);
    }

    @Override
    public void removed() {
        BomberConfig.save();
        super.removed();
    }

    @Override
    public void close() {
        if (this.client != null) {
            this.client.setScreen(this.parent);
        }
    }

    /** Slider mapped onto a float/int range with snapping and a custom value label. */
    private static final class ConfigSlider extends SliderWidget {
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
            super(x, y, width, height, Text.empty(), (current - min) / (max - min));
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
            this.setMessage(Text.literal(this.label + "   " + this.format.apply(this.snapped())));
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
