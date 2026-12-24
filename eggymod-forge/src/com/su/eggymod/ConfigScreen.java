package com.su.eggymod;

import net.minecraft.network.chat.Component;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;
import java.util.function.DoubleConsumer;
import java.util.function.DoubleFunction;
import java.util.function.DoubleSupplier;
import java.util.function.Supplier;

/**
 * The in-game settings screen, opened with F9.
 *
 * <p>Three pages - audio, collision, misc - over the same static fields {@link Config} exposes, so
 * every change is live: the audio state machine and the combat loop both read those fields every
 * tick. The file is written when the screen closes.</p>
 *
 * <p>Everything here is compiled against the intermediary stubs in {@code stub/net/minecraft}, the
 * same way the rest of the mod talks to the game.</p>
 */
public final class ConfigScreen extends net.minecraft.client.gui.screens.Screen {

    private static final int PAGES = 4;
    private static final String[] PAGE_TITLES = {"音效", "碰撞", "其他", "物品"};
    private static final String[] STYLE_VALUES = {"auto", "roll", "run"};

    private static final int PANEL_BG = 0xC8111418;
    private static final int PANEL_EDGE = 0xFF3A4150;
    private static final int TEXT = 0xFFEDEDED;
    private static final int TEXT_DIM = 0xFF9AA0AA;
    private static final int ACCENT = 0xFF5AA0FF;

    private static final int SLIDER_W = 210;
    private static final int VOLUME_W = 150;
    private static final int TOGGLE_W = 54;
    private static final int STYLE_W = 150;

    private final int page;
    /** Screen to go back to on close; null when we were opened straight from the game. */
    private final net.minecraft.client.gui.screens.Screen parent;
    private final List<Label> labels = new ArrayList<>();

    private int rowIndex;
    private int rowH = 22;
    private int controlH = 20;
    private int panelX;
    private int panelY;
    private int panelW;
    private int panelH;
    private int panelRight;
    private int labelX;
    private int tabY;
    private int tabH;
    private int footerY;

    private ConfigScreen(int page) {
        this(page, null);
    }

    private ConfigScreen(int page, net.minecraft.client.gui.screens.Screen parent) {
        super(text("蛋仔模组"));
        this.page = page;
        this.parent = parent;
    }

    /** Opens the screen, or does nothing when the client is not ready yet. */
    public static void open() {
        try {
            net.minecraft.client.Minecraft client = net.minecraft.client.Minecraft.m_91087_();
            if (client != null) {
                client.m_91152_(new ConfigScreen(0));
            }
        } catch (Throwable t) {
            EggYMod.log("cannot open the config screen: " + t);
        }
    }

    /** Entry point for ModMenu: the given screen comes back when this one closes. */
    public static ConfigScreen forParent(net.minecraft.client.gui.screens.Screen parent) {
        return new ConfigScreen(0, parent);
    }

    // ---------------------------------------------------------------- layout

    private static int rowCount(int page) {
        // All three pages fit eight rows; the panel shrinks the row height on small windows.
        return 8;
    }

    @Override
    protected void m_7856_() {
        // init() runs again on every resize, and the vanilla list is not always cleared for us.
        this.m_169413_();
        labels.clear();
        rowIndex = 0;

        panelW = Math.min(430, f_96543_ - 16);
        panelX = (f_96543_ - panelW) / 2;
        panelRight = panelX + panelW - 10;
        labelX = panelX + 12;

        // Tabs and title shrink before the rows do: on a small window the rows are what matter.
        boolean compact = f_96544_ < 300;
        int header = compact ? 38 : 52;
        int footerGap = 30;
        int rows = rowCount(page);
        int fit = (f_96544_ - header - footerGap - 14) / Math.max(1, rows);
        rowH = Math.max(16, Math.min(22, fit));
        controlH = Math.max(14, Math.min(20, rowH - 2));

        panelH = rows * rowH + 10;
        int total = header + panelH + footerGap;
        int top = Math.max(3, (f_96544_ - total) / 2);
        panelY = top + header;
        tabH = compact ? 16 : 18;
        tabY = panelY - tabH - 6;
        footerY = Math.min(f_96544_ - 24, panelY + panelH + 8);

        buildTabs();
        buildRows();
        buildFooter();
    }

    private void buildTabs() {
        int tabW = tabWidth();
        for (int i = 0; i < PAGES; i++) {
            final int target = i;
            int x = panelX + i * (tabW + 4);
            this.m_142416_(net.minecraft.client.gui.components.Button.m_253074_(text(PAGE_TITLES[i]), button -> {
                net.minecraft.client.Minecraft client = net.minecraft.client.Minecraft.m_91087_();
                if (client != null) {
                    client.m_91152_(new ConfigScreen(target, parent));
                }
            }).m_252987_(x, tabY, tabW, tabH).m_253136_());
        }
    }

    /** Four tabs have to fit inside the panel edge, so the trailing gap comes off the width. */
    private int tabWidth() {
        return Math.max(24, (panelW - 10 - 4 * (PAGES - 1)) / PAGES);
    }

    private void buildFooter() {
        int y = footerY;
        this.m_142416_(net.minecraft.client.gui.components.Button.m_253074_(text("恢复默认"), button -> {
            Config.reset();
            net.minecraft.client.Minecraft client = net.minecraft.client.Minecraft.m_91087_();
            if (client != null) {
                client.m_91152_(new ConfigScreen(page, parent));
            }
        }).m_252987_(panelX, y, 100, 20).m_253136_());

        this.m_142416_(net.minecraft.client.gui.components.Button.m_253074_(text("完成"), button -> this.m_7379_())
                .m_252987_(panelRight - 90, y, 100, 20).m_253136_());
    }

    // ----------------------------------------------------------------- rows

    private void buildRows() {
        switch (page) {
            case 0:
                addNumber("总音量", 0.0, 1.0, 0.01, percent(),
                        () -> Config.volume, v -> Config.volume = (float) v, -1);
                addToggleVolume("滚动开始音", () -> Config.startSound, v -> Config.startSound = v,
                        () -> Config.startVolume, v -> Config.startVolume = (float) v,
                        Sounds.PREVIEW_START);
                addToggleVolume("滚动中音效", () -> Config.loopSound, v -> Config.loopSound = v,
                        () -> Config.loopVolume, v -> Config.loopVolume = (float) v,
                        Sounds.PREVIEW_LOOP);
                addToggleVolume("跳跃音效", () -> Config.jumpEnabled, v -> Config.jumpEnabled = v,
                        () -> Config.jumpVolume, v -> Config.jumpVolume = (float) v,
                        Sounds.PREVIEW_JUMP);
                addToggleVolume("受伤音效", () -> Config.hurtEnabled, v -> Config.hurtEnabled = v,
                        () -> Config.hurtVolume, v -> Config.hurtVolume = (float) v,
                        Sounds.PREVIEW_HURT);
                addToggleVolume("撞击音效", () -> Config.hitSound, v -> Config.hitSound = v,
                        () -> Config.hitVolume, v -> Config.hitVolume = (float) v,
                        Sounds.PREVIEW_HIT);
                addToggle("只在着地时发声", () -> Config.groundOnly,
                        v -> Config.groundOnly = v);
                addToggle("起步立即叠播循环", () -> Config.overlapStartLoop,
                        v -> Config.overlapStartLoop = v);
                break;
            case 1:
                addToggle("滚动撞击生物", () -> Config.rollCombat, v -> Config.rollCombat = v);
                addNumber("撞击力度", 0.0, 2.0, 0.05, plain(2, ""),
                        () -> Config.knockbackStrength, v -> Config.knockbackStrength = v, -1);
                addNumber("弹开偏角", 0.0, 80.0, 1.0, plain(0, "°"),
                        () -> Config.knockbackSpreadDegrees, v -> Config.knockbackSpreadDegrees = v, -1);
                addNumber("撞击冷却", 0.0, 1500.0, 50.0, plain(0, "ms"),
                        () -> Config.knockbackCooldownMs, v -> Config.knockbackCooldownMs = (long) v, -1);
                addNumber("判定半径", 0.2, 2.0, 0.02, plain(2, " 格"),
                        () -> Config.hitRadius, v -> Config.hitRadius = v, -1);
                addNumber("判定高度", 0.5, 3.0, 0.05, plain(2, " 格"),
                        () -> Config.hitHeight, v -> Config.hitHeight = v, -1);
                addToggle("滚动时免疫伤害", () -> Config.rollImmune, v -> Config.rollImmune = v);
                addNumber("无敌帧", 11.0, 20.0, 1.0, plain(0, " 帧"),
                        () -> (double) Config.rollInvulnerableFrames,
                        v -> Config.rollInvulnerableFrames = (int) Math.round(v), -1);
                break;
            case 2:
                addStyleChoice();
                addToggle("挥击保持", () -> Config.swingHold, v -> Config.swingHold = v);
                addNumber("挥击保持时长", 400.0, 1600.0, 50.0, plain(0, "ms"),
                        () -> (double) Config.swingHoldMs, v -> Config.swingHoldMs = (long) v, -1);
                addToggle("TACZ 持枪适配", () -> Config.taczCompat,
                        v -> Config.taczCompat = v);
                addNumber("受伤音效冷却", 0.0, 1500.0, 50.0, plain(0, "ms"),
                        () -> (double) Config.hurtCooldownMs,
                        v -> Config.hurtCooldownMs = (long) v, -1);
                addNumber("续滚间隔", 0.0, 2000.0, 50.0, plain(0, "ms"),
                        () -> (double) Config.resumeWithoutStartMs,
                        v -> Config.resumeWithoutStartMs = (long) v, -1);
                addNumber("最小位移", 0.0, 0.3, 0.01, plain(2, ""),
                        () -> Config.minStep, v -> Config.minStep = v, -1);
                addToggle("调试日志", () -> Config.debugLog, v -> Config.debugLog = v);
                break;
            case 3:
                // Three different levers, because MmdSkin exposes three different seams: the
                // angles go into the model's properties bag (per item id), the size into its
                // per-model config (one number for every held item), and the offset into the
                // 右腕 bone of our clips - the hand and what it holds travel together.
                addToggle("TACZ 持枪姿势", () -> Config.taczPose, v -> Config.taczPose = v);
                addNumber("朝向 X 抬", -180.0, 180.0, 5.0, plain(0, "°"),
                        () -> (double) Config.itemRotX,
                        v -> Config.itemRotX = (float) v, -1);
                addNumber("朝向 Y 偏", -180.0, 180.0, 5.0, plain(0, "°"),
                        () -> (double) Config.itemRotY,
                        v -> Config.itemRotY = (float) v, -1);
                addNumber("朝向 Z 转", -180.0, 180.0, 5.0, plain(0, "°"),
                        () -> (double) Config.itemRotZ,
                        v -> Config.itemRotZ = (float) v, -1);
                addNumber("物品大小", 0.2, 3.0, 0.05, plain(2, "×"),
                        () -> (double) Config.itemScale,
                        v -> Config.itemScale = (float) v, -1);
                addNumber("位移 X", -0.6, 0.6, 0.02, plain(2, " 格"),
                        () -> (double) Config.itemOffX,
                        v -> Config.itemOffX = (float) v, -1);
                addNumber("位移 Y", -0.6, 0.6, 0.02, plain(2, " 格"),
                        () -> (double) Config.itemOffY,
                        v -> Config.itemOffY = (float) v, -1);
                addNumber("位移 Z", -0.6, 0.6, 0.02, plain(2, " 格"),
                        () -> (double) Config.itemOffZ,
                        v -> Config.itemOffZ = (float) v, -1);
                break;
        }
    }

    private int rowTop(int index) {
        return panelY + 5 + index * rowH;
    }

    private void addLabel(String name, boolean dim) {
        labels.add(new Label(name, labelX, rowTop(rowIndex) + (controlH - 8) / 2 + 1, dim));
        rowIndex++;
    }

    private void addNumber(String name, double min, double max, double step,
                           DoubleFunction<String> format, DoubleSupplier get, DoubleConsumer set,
                           int preview) {
        int y = rowTop(rowIndex);
        this.m_142416_(new GuiSlider(panelRight - SLIDER_W, y, SLIDER_W, controlH,
                min, max, step, format, get, set, preview));
        addLabel(name, false);
    }

    private void addToggleVolume(String name, Supplier<Boolean> get, Consumer<Boolean> set,
                                 DoubleSupplier volume, DoubleConsumer setVolume, int preview) {
        int y = rowTop(rowIndex);
        int sliderX = panelRight - VOLUME_W;
        int toggleX = sliderX - 6 - TOGGLE_W;

        this.m_142416_(net.minecraft.client.gui.components.Button.m_253074_(text(get.get() ? "开" : "关"), button -> {
            boolean next = !get.get();
            set.accept(next);
            button.m_93666_(text(next ? "开" : "关"));
            if (next) {
                Sounds.preview(preview);
            }
        }).m_252987_(toggleX, y, TOGGLE_W, controlH).m_253136_());

        this.m_142416_(new GuiSlider(sliderX, y, VOLUME_W, controlH,
                0.0, 1.0, 0.01, percent(), volume, setVolume, preview));
        addLabel(name, false);
    }

    private void addToggle(String name, Supplier<Boolean> get, Consumer<Boolean> set) {
        int y = rowTop(rowIndex);
        this.m_142416_(net.minecraft.client.gui.components.Button.m_253074_(text(get.get() ? "开" : "关"), button -> {
            boolean next = !get.get();
            set.accept(next);
            button.m_93666_(text(next ? "开" : "关"));
        }).m_252987_(panelRight - 120, y, 120, controlH).m_253136_());
        addLabel(name, false);
    }

    /**
     * The sprint animation is a declaration, not a switch: MmdSkin plays whatever its
     * {@code animations.json} maps {@code sprint} to, and this setting only tells the mod whether
     * that animation is the rolling one. The caption therefore spells the verdict out - with a
     * plain "自动" the option looked inert whenever auto already resolved to a roll, which is
     * exactly the common case.
     */
    private void addStyleChoice() {
        int y = rowTop(rowIndex);
        this.m_142416_(net.minecraft.client.gui.components.Button.m_253074_(text(styleCaption()), button -> {
            int next = (indexOf(STYLE_VALUES, Config.sprintStyle) + 1) % STYLE_VALUES.length;
            Config.sprintStyle = STYLE_VALUES[next];
            button.m_93666_(text(styleCaption()));
            EggYMod.log("sprint_style=" + Config.sprintStyle + " (" + SprintStyle.describe() + ")");
        }).m_252987_(panelRight - STYLE_W, y, STYLE_W, controlH).m_253136_());
        addLabel("疾跑动画判定", false);
    }

    private static String styleCaption() {
        String mode = Config.sprintStyle == null
                ? "auto" : Config.sprintStyle.trim().toLowerCase(Locale.ROOT);
        if ("roll".equals(mode)) {
            return "强制滚动";
        }
        if ("run".equals(mode)) {
            return "强制跑步";
        }
        return "自动 → " + (SprintStyle.isRoll() ? "滚动" : "跑步");
    }

    private static int indexOf(String[] values, String value) {
        for (int i = 0; i < values.length; i++) {
            if (values[i].equalsIgnoreCase(value)) {
                return i;
            }
        }
        return 0;
    }

    // --------------------------------------------------------------- drawing

    @Override
    public void m_88315_(net.minecraft.client.gui.GuiGraphics context, int mouseX, int mouseY, float delta) {
        this.m_280273_(context);

        int bottom = panelY + panelH;

        context.m_280509_(panelX - 1, panelY - 1, panelRight + 11, bottom + 1, PANEL_EDGE);
        context.m_280509_(panelX, panelY, panelRight + 10, bottom, PANEL_BG);

        context.m_280653_(f_96547_, text("蛋仔模组 · 设置"), f_96543_ / 2,
                tabY - 14, TEXT);

        int tabW = tabWidth();
        int underlineX = panelX + page * (tabW + 4);
        context.m_280509_(underlineX, tabY + tabH, underlineX + tabW, tabY + tabH + 2, ACCENT);

        for (Label label : labels) {
            context.m_280488_(f_96547_, label.text, label.x, label.y,
                    label.dim ? TEXT_DIM : TEXT);
        }

        // Between the two footer buttons: the key that opens this screen, and where to change it.
        String hint = "按键 " + Keybinds.describeKey();
        int gapLeft = panelX + 108;
        int gapRight = panelRight - 98;
        int hintWidth = f_96547_.m_92895_(hint);
        if (hintWidth <= gapRight - gapLeft) {
            context.m_280488_(f_96547_, hint,
                    (gapLeft + gapRight - hintWidth) / 2, footerY + 6, TEXT_DIM);
        }

        super.m_88315_(context, mouseX, mouseY, delta);
    }

    @Override
    public void m_7379_() {
        Config.save();
        if (parent != null) {
            net.minecraft.client.Minecraft client = net.minecraft.client.Minecraft.m_91087_();
            if (client != null) {
                client.m_91152_(parent);
                return;
            }
        }
        super.m_7379_();
    }

    // ---------------------------------------------------------------- values

    private static net.minecraft.network.chat.Component text(String value) {
        return net.minecraft.network.chat.Component.m_237113_(value);
    }

    private static DoubleFunction<String> percent() {
        return v -> Math.round(v * 100) + "%";
    }

    private static DoubleFunction<String> plain(int decimals, String unit) {
        return v -> String.format(Locale.ROOT, "%." + decimals + "f", v) + unit;
    }

    private static final class Label {
        final String text;
        final int x;
        final int y;
        final boolean dim;

        Label(String text, int x, int y, boolean dim) {
            this.text = text;
            this.x = x;
            this.y = y;
            this.dim = dim;
        }
    }

    /**
     * A vanilla slider bound to one config field.
     *
     * <p>The superclass keeps the 0..1 position in {@code f_93577_} and calls
     * {@code updateMessage()} on every change, so the label can be rebuilt from that field and the
     * snapped value pushed into the config while the mouse is still down.</p>
     */
    private static final class GuiSlider extends net.minecraft.client.gui.components.AbstractSliderButton {

        private final double min;
        private final double max;
        private final double step;
        private final DoubleFunction<String> format;
        private final DoubleConsumer sink;
        private final int preview;

        GuiSlider(int x, int y, int width, int height, double min, double max, double step,
                  DoubleFunction<String> format, DoubleSupplier get, DoubleConsumer sink,
                  int preview) {
            super(x, y, width, height, text(""), normalise(get.getAsDouble(), min, max));
            this.min = min;
            this.max = max;
            this.step = step;
            this.format = format;
            this.sink = sink;
            this.preview = preview;
            this.m_5695_();
        }

        private static double normalise(double value, double min, double max) {
            if (max <= min) {
                return 0.0;
            }
            return Math.max(0.0, Math.min(1.0, (value - min) / (max - min)));
        }

        private double value() {
            double raw = min + f_93577_ * (max - min);
            if (step > 0.0) {
                raw = min + Math.round((raw - min) / step) * step;
            }
            return Math.max(min, Math.min(max, raw));
        }

        @Override
        protected void m_5695_() {
            if (format == null) {
                return; // called from the superclass constructor before our fields exist
            }
            double value = value();
            this.m_93666_(text(format.apply(value)));
            sink.accept(value);
        }

        /**
         * The superclass calls this on every value change, not only on release, so it stays empty:
         * the work happens in updateMessage, and the sample is previewed once the drag ends.
         */
        @Override
        protected void m_5697_() {
        }

        @Override
        public void m_7691_(double mouseX, double mouseY) {
            super.m_7691_(mouseX, mouseY);
            if (preview >= 0) {
                Sounds.preview(preview);
            }
        }
    }
}
