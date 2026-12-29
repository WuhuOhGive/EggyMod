package com.su.suvoice;

import com.su.eggymod.DevilEgg;
import com.su.eggymod.DevilSounds;
import com.su.eggymod.DxheiEgg;
import com.su.eggymod.DxheiSounds;
import com.su.eggymod.DxlanEgg;
import com.su.eggymod.DxlanSounds;
import net.minecraft.network.chat.Component;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.Font;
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
 * 语音设置 (Voice settings), opened with F10.
 *
 * <p>Two voice packs share this screen: 苏语音 (4 pages - 跳跃/滚动/受伤/撞击) and 魔鬼蛋语音
 * (5 pages - 跳跃/受伤/右勾拳/命中/技能). The pack matching the player's current model is selected
 * automatically: while the devil egg model is active the screen opens straight on the devil egg
 * voice pages, otherwise on 苏语音; the two buttons at the top still switch manually.</p>
 *
 * <p>Every widget writes straight into the static fields {@link Config} exposes, so a drag is
 * audible on the next trigger without closing the screen; the file is written on close.</p>
 */
public final class ConfigScreen extends net.minecraft.client.gui.screens.Screen {

    private static final int PANEL_BG = 0xC8111418;
    private static final int PANEL_EDGE = 0xFF3A4150;
    private static final int TEXT = 0xFFEDEDED;
    private static final int TEXT_DIM = 0xFF9AA0AA;
    private static final int ACCENT = 0xFF7F6BFF;

    private static final int SLIDER_W = 210;
    /** Switch and volume share one row: 54 + 6 + 150 = the slider width. */
    private static final int VOLUME_W = 150;
    private static final int TOGGLE_W = 54;

    private static final int MODE_SU = 0;
    private static final int MODE_DEVIL = 1;
    private static final int MODE_DXHEI = 2;
    private static final int MODE_DXLAN = 3;
    private static final String[] MODE_TITLES = {"苏语音", "魔鬼蛋语音", "蛋小黑语音", "蛋小蓝语音"};
    private static final String[] SU_PAGE_TITLES = {"跳跃", "滚动", "受伤", "撞击"};
    private static final String[] DEVIL_PAGE_TITLES = {"跳跃", "受伤", "右勾拳", "命中", "技能"};
    private static final String[] DXHEI_PAGE_TITLES = {"跳跃", "受伤", "咸鱼棒", "技能1", "技能2", "技能3"};
    private static final String[] DXLAN_PAGE_TITLES = {"跳跃", "受伤", "普攻", "技能1", "技能2", "技能3", "击杀"};
    private static final int SU_PAGES = 4;
    private static final int DEVIL_PAGES = 5;
    private static final int DXHEI_PAGES = 6;
    private static final int DXLAN_PAGES = 7;
    private static final int ROWS = 7;

    /** Which voice pack is on screen: {@link #MODE_SU}, {@link #MODE_DEVIL} or {@link #MODE_DXHEI}. */
    private final int mode;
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
    private int modeY;
    private int titleY;
    private int tabY;
    private int tabH;
    private int hintY;
    private int footerY;

    private ConfigScreen(int mode, int page, net.minecraft.client.gui.screens.Screen parent) {
        super(text("语音设置"));
        this.mode = mode;
        this.page = page;
        this.parent = parent;
    }

    /** The voice pack to show first: devil egg pages while the devil egg model is active. */
    private static int autoMode() {
        try {
            if (DevilEgg.active()) {
                return MODE_DEVIL;
            }
            if (DxheiEgg.active()) {
                return MODE_DXHEI;
            }
            if (DxlanEgg.active()) {
                return MODE_DXLAN;
            }
            return MODE_SU;
        } catch (Throwable t) {
            return MODE_SU;
        }
    }

    /** Opens the screen, or does nothing when the client is not ready yet. */
    public static void open() {
        try {
            net.minecraft.client.Minecraft client = net.minecraft.client.Minecraft.m_91087_();
            if (client != null) {
                client.m_91152_(new ConfigScreen(autoMode(), 0, null));
            }
        } catch (Throwable t) {
            SuVoice.log("cannot open the settings screen: " + t);
        }
    }

    /** Entry point for ModMenu: the given screen comes back when this one closes. */
    public static ConfigScreen forParent(net.minecraft.client.gui.screens.Screen parent) {
        return new ConfigScreen(autoMode(), 0, parent);
    }

    // ---------------------------------------------------------------- layout

    private int pages() {
        if (mode == MODE_DEVIL) {
            return DEVIL_PAGES;
        }
        if (mode == MODE_DXHEI) {
            return DXHEI_PAGES;
        }
        if (mode == MODE_DXLAN) {
            return DXLAN_PAGES;
        }
        return SU_PAGES;
    }

    private String pageTitle(int index) {
        if (mode == MODE_DEVIL) {
            return index < DEVIL_PAGES ? DEVIL_PAGE_TITLES[index] : "";
        }
        if (mode == MODE_DXHEI) {
            return index < DXHEI_PAGES ? DXHEI_PAGE_TITLES[index] : "";
        }
        if (mode == MODE_DXLAN) {
            return index < DXLAN_PAGES ? DXLAN_PAGE_TITLES[index] : "";
        }
        return index < SU_PAGES ? SU_PAGE_TITLES[index] : "";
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
        int header = (compact ? 38 : 52) + 26;
        int footerGap = 30;
        int fit = (f_96544_ - header - footerGap - 14) / ROWS;
        rowH = Math.max(16, Math.min(22, fit));
        controlH = Math.max(14, Math.min(20, rowH - 2));

        panelH = ROWS * rowH + 10;
        int total = header + panelH + footerGap;
        int top = Math.max(3, (f_96544_ - total) / 2);
        panelY = top + header;
        tabH = compact ? 16 : 18;
        tabY = panelY - tabH - 6;
        modeY = tabY - 26;
        // Title and the live probability hint used to share one line and overwrote each other;
        // the hint now sits on its own row right above the mode buttons, title one row higher.
        titleY = compact ? modeY - 12 : modeY - 23;
        hintY = compact ? -1 : modeY - 12;
        footerY = Math.min(f_96544_ - 24, panelY + panelH + 8);

        buildModeButtons();
        buildTabs();
        buildRows();
        buildFooter();
    }

    private void buildModeButtons() {
        int gap = 6;
        int count = MODE_TITLES.length;
        int w = Math.min(104, (panelW - 10 - gap * (count - 1)) / count);
        int totalW = w * count + gap * (count - 1);
        int x = panelX + (panelW - totalW) / 2;
        for (int i = 0; i < count; i++) {
            final int target = i;
            String label = (i == mode ? "◆ " : "") + MODE_TITLES[i];
            this.m_142416_(net.minecraft.client.gui.components.Button.m_253074_(text(label), button -> {
                if (target != mode) {
                    net.minecraft.client.Minecraft client = net.minecraft.client.Minecraft.m_91087_();
                    if (client != null) {
                        client.m_91152_(new ConfigScreen(target, 0, parent));
                    }
                }
            }).m_252987_(x + i * (w + gap), modeY, w, 20).m_253136_());
        }
    }

    private void buildTabs() {
        int count = pages();
        int tabW = tabWidth(count);
        for (int i = 0; i < count; i++) {
            final int target = i;
            int x = panelX + i * (tabW + 4);
            this.m_142416_(net.minecraft.client.gui.components.Button.m_253074_(text(pageTitle(i)), button -> {
                net.minecraft.client.Minecraft client = net.minecraft.client.Minecraft.m_91087_();
                if (client != null) {
                    client.m_91152_(new ConfigScreen(mode, target, parent));
                }
            }).m_252987_(x, tabY, tabW, tabH).m_253136_());
        }
    }

    /** Every tab has to fit inside the panel edge, so the trailing gaps come off the width. */
    private int tabWidth(int count) {
        return Math.max(24, (panelW - 10 - 4 * (count - 1)) / count);
    }

    private void buildFooter() {
        int y = footerY;
        this.m_142416_(net.minecraft.client.gui.components.Button.m_253074_(text("恢复默认"), button -> {
            Config.reset();
            net.minecraft.client.Minecraft client = net.minecraft.client.Minecraft.m_91087_();
            if (client != null) {
                client.m_91152_(new ConfigScreen(mode, page, parent));
            }
        }).m_252987_(panelX, y, 100, 20).m_253136_());

        this.m_142416_(net.minecraft.client.gui.components.Button.m_253074_(text("完成"), button -> this.m_7379_())
                .m_252987_(panelRight - 90, y, 100, 20).m_253136_());
    }

    // ------------------------------------------------------------------ rows

    private void buildRows() {
        if (mode == MODE_DEVIL) {
            buildDevilRows();
            return;
        }
        if (mode == MODE_DXHEI) {
            buildDxheiRows();
            return;
        }
        if (mode == MODE_DXLAN) {
            buildDxlanRows();
            return;
        }
        switch (page) {
            case 1:
                addToggleVolume("滚动语音", () -> Config.rollEnabled, v -> Config.rollEnabled = v,
                        () -> Config.rollVolume, v -> Config.rollVolume = (float) v,
                        () -> Sounds.preview(Sounds.PREVIEW_ROLL_NORMAL));
                addNumber("普通组 2 句", 0.0, 1.0, 0.01, percent(),
                        () -> (double) Config.rollNormalChance,
                        v -> Config.rollNormalChance = (float) v, -1);
                addNumber("稀有组 1 句", 0.0, 1.0, 0.01, percent(),
                        () -> (double) Config.rollRareChance,
                        v -> Config.rollRareChance = (float) v, -1);
                addNumber("最小间隔", 0.0, 1000.0, 20.0, plain(0, " ms"),
                        () -> (double) Config.rollCooldownMs,
                        v -> Config.rollCooldownMs = (long) v, -1);
                addLabel("触发：冲刺起步播一次", true);
                addToggle("调试日志", () -> Config.debugLog, v -> Config.debugLog = v);
                addPreviews(Sounds.PREVIEW_ROLL_NORMAL, Sounds.PREVIEW_ROLL_RARE);
                break;
            case 2:
                // One pool of three, so a plain chance instead of a common/rare split.
                addToggleVolume("受伤语音", () -> Config.hurtEnabled, v -> Config.hurtEnabled = v,
                        () -> Config.hurtVolume, v -> Config.hurtVolume = (float) v,
                        () -> Sounds.preview(Sounds.PREVIEW_HURT));
                addNumber("概率 3 句", 0.0, 1.0, 0.01, percent(),
                        () -> (double) Config.hurtChance,
                        v -> Config.hurtChance = (float) v, -1);
                addNumber("最小间隔", 0.0, 1000.0, 20.0, plain(0, " ms"),
                        () -> (double) Config.hurtCooldownMs,
                        v -> Config.hurtCooldownMs = (long) v, -1);
                addPreview(Sounds.PREVIEW_HURT);
                addLabel("触发：掉血时播一次", true);
                addToggle("调试日志", () -> Config.debugLog, v -> Config.debugLog = v);
                break;
            case 3:
                // Same shape as the hurt page: three takes, one chance, no rare pool.
                addToggleVolume("撞击语音", () -> Config.hitEnabled, v -> Config.hitEnabled = v,
                        () -> Config.hitVolume, v -> Config.hitVolume = (float) v,
                        () -> Sounds.preview(Sounds.PREVIEW_HIT));
                addNumber("概率 3 句", 0.0, 1.0, 0.01, percent(),
                        () -> (double) Config.hitChance,
                        v -> Config.hitChance = (float) v, -1);
                addNumber("最小间隔", 0.0, 1000.0, 20.0, plain(0, " ms"),
                        () -> (double) Config.hitCooldownMs,
                        v -> Config.hitCooldownMs = (long) v, -1);
                addPreview(Sounds.PREVIEW_HIT);
                addLabel("触发：滚动撞到生物", true);
                addToggle("调试日志", () -> Config.debugLog, v -> Config.debugLog = v);
                break;
            default:
                addToggleVolume("跳跃语音", () -> Config.enabled, v -> Config.enabled = v,
                        () -> Config.volume, v -> Config.volume = (float) v,
                        () -> Sounds.preview(Sounds.PREVIEW_JUMP_NORMAL));
                addNumber("普通组 3 句", 0.0, 1.0, 0.01, percent(),
                        () -> (double) Config.normalChance,
                        v -> Config.normalChance = (float) v, -1);
                addNumber("稀有组 2 句", 0.0, 1.0, 0.01, percent(),
                        () -> (double) Config.rareChance,
                        v -> Config.rareChance = (float) v, -1);
                addNumber("最小间隔", 0.0, 1000.0, 20.0, plain(0, " ms"),
                        () -> (double) Config.cooldownMs,
                        v -> Config.cooldownMs = (long) v, -1);
                addToggle("只认跳跃键", () -> Config.jumpKeyOnly, v -> Config.jumpKeyOnly = v);
                addToggle("调试日志", () -> Config.debugLog, v -> Config.debugLog = v);
                addPreviews(Sounds.PREVIEW_JUMP_NORMAL, Sounds.PREVIEW_JUMP_RARE);
                break;
        }
    }

    /** 魔鬼蛋语音: every trigger fires unconditionally, so each page is just switch + volume + preview. */
    private void buildDevilRows() {
        switch (page) {
            case 1:
                addToggleVolume("受伤语音", () -> Config.devilHurtEnabled, v -> Config.devilHurtEnabled = v,
                        () -> Config.devilHurtVolume, v -> Config.devilHurtVolume = (float) v,
                        () -> DevilSounds.preview(DevilSounds.PREVIEW_HURT));
                addActionPreview("试听随机一句", () -> DevilSounds.preview(DevilSounds.PREVIEW_HURT));
                addLabel("6 句随机，每次受伤必播", true);
                addLabel("触发：生命值下降时", true);
                break;
            case 2:
                addToggleVolume("右勾拳语音", () -> Config.devilAttackEnabled, v -> Config.devilAttackEnabled = v,
                        () -> Config.devilAttackVolume, v -> Config.devilAttackVolume = (float) v,
                        () -> DevilSounds.preview(DevilSounds.PREVIEW_ATTACK));
                addActionPreview("试听语音 + 攻击音效", () -> DevilSounds.preview(DevilSounds.PREVIEW_ATTACK));
                addLabel("5 句随机 + 攻击音效", true);
                addLabel("触发：每次右勾拳", true);
                break;
            case 3:
                addToggleVolume("命中音效", () -> Config.devilHitEnabled, v -> Config.devilHitEnabled = v,
                        () -> Config.devilHitVolume, v -> Config.devilHitVolume = (float) v,
                        () -> DevilSounds.preview(DevilSounds.PREVIEW_HIT));
                addActionPreview("试听命中音效", () -> DevilSounds.preview(DevilSounds.PREVIEW_HIT));
                addLabel("触发：右勾拳或技能对生物造成伤害", true);
                break;
            case 4:
                addToggleVolume("技能语音", () -> Config.devilSkillEnabled, v -> Config.devilSkillEnabled = v,
                        () -> Config.devilSkillVolume, v -> Config.devilSkillVolume = (float) v,
                        () -> DevilSounds.preview(DevilSounds.PREVIEW_DASH));
                addNamedPreview("三头肌冲锋", () -> DevilSounds.preview(DevilSounds.PREVIEW_DASH));
                addNamedPreview("过肩摔", () -> DevilSounds.preview(DevilSounds.PREVIEW_THROW));
                addNamedPreview("炮拳", () -> DevilSounds.preview(DevilSounds.PREVIEW_CANNON));
                addLabel("触发：三个技能起手时各播一句", true);
                break;
            default:
                addToggleVolume("跳跃语音", () -> Config.devilJumpEnabled, v -> Config.devilJumpEnabled = v,
                        () -> Config.devilJumpVolume, v -> Config.devilJumpVolume = (float) v,
                        () -> DevilSounds.preview(DevilSounds.PREVIEW_JUMP));
                addActionPreview("试听随机一句", () -> DevilSounds.preview(DevilSounds.PREVIEW_JUMP));
                addLabel("4 句随机，每次跳跃必播", true);
                addLabel("触发：魔鬼蛋离地跳跃", true);
                break;
        }
    }

    /** 蛋小黑语音: jump / attack / skill voices roll a fixed chance, hurt always plays. */
    private void buildDxheiRows() {
        switch (page) {
            case 1:
                addToggleVolume("受伤语音", () -> Config.dxheiHurtEnabled, v -> Config.dxheiHurtEnabled = v,
                        () -> Config.dxheiHurtVolume, v -> Config.dxheiHurtVolume = (float) v,
                        () -> DxheiSounds.preview(DxheiSounds.PREVIEW_HURT));
                addActionPreview("试听随机一句", () -> DxheiSounds.preview(DxheiSounds.PREVIEW_HURT));
                addLabel("9 句随机，每次受伤必播", true);
                addLabel("触发：生命值下降时", true);
                break;
            case 2:
                addToggleVolume("咸鱼棒语音", () -> Config.dxheiAttackEnabled, v -> Config.dxheiAttackEnabled = v,
                        () -> Config.dxheiAttackVolume, v -> Config.dxheiAttackVolume = (float) v,
                        () -> DxheiSounds.preview(DxheiSounds.PREVIEW_ATTACK));
                addActionPreview("试听语音 + 挥动", () -> DxheiSounds.preview(DxheiSounds.PREVIEW_ATTACK));
                addNamedPreview("命中音效", () -> DxheiSounds.preview(DxheiSounds.PREVIEW_HIT));
                addLabel("挥动 3 种 + 语音 2 句（36%）+ 命中 3 种", true);
                addLabel("触发：左键轻点挥咸鱼棒", true);
                break;
            case 3:
                addToggleVolume("技能语音", () -> Config.dxheiSkillEnabled, v -> Config.dxheiSkillEnabled = v,
                        () -> Config.dxheiSkillVolume, v -> Config.dxheiSkillVolume = (float) v,
                        () -> DxheiSounds.preview(DxheiSounds.PREVIEW_SKILL1));
                addActionPreview("试听投掷咸鱼", () -> DxheiSounds.preview(DxheiSounds.PREVIEW_SKILL1));
                addLabel("投掷音效 + 语音 1 句（50%）", true);
                addLabel("触发：右键轻点，冷却 3 秒", true);
                break;
            case 4:
                addToggleVolume("技能语音", () -> Config.dxheiSkillEnabled, v -> Config.dxheiSkillEnabled = v,
                        () -> Config.dxheiSkillVolume, v -> Config.dxheiSkillVolume = (float) v,
                        () -> DxheiSounds.preview(DxheiSounds.PREVIEW_INVIS));
                addNamedPreview("隐身", () -> DxheiSounds.preview(DxheiSounds.PREVIEW_INVIS));
                addNamedPreview("加强咸鱼棒", () -> DxheiSounds.preview(DxheiSounds.PREVIEW_ENHANCE));
                addLabel("隐身音效；强化时播语音 4 句（50%）+ 加强音效", true);
                addLabel("触发：长按右键 0.5 秒；语音在隐身中攻击时播", true);
                break;
            case 5:
                addToggleVolume("技能语音", () -> Config.dxheiSkillEnabled, v -> Config.dxheiSkillEnabled = v,
                        () -> Config.dxheiSkillVolume, v -> Config.dxheiSkillVolume = (float) v,
                        () -> DxheiSounds.preview(DxheiSounds.PREVIEW_BOX_THROW));
                addNamedPreview("扔出", () -> DxheiSounds.preview(DxheiSounds.PREVIEW_BOX_THROW));
                addNamedPreview("命中", () -> DxheiSounds.preview(DxheiSounds.PREVIEW_BOX_HIT));
                addLabel("触发：长按左键 0.5 秒，冷却 6 秒", true);
                break;
            default:
                addToggleVolume("跳跃语音", () -> Config.dxheiJumpEnabled, v -> Config.dxheiJumpEnabled = v,
                        () -> Config.dxheiJumpVolume, v -> Config.dxheiJumpVolume = (float) v,
                        () -> DxheiSounds.preview(DxheiSounds.PREVIEW_JUMP));
                addActionPreview("试听随机一句", () -> DxheiSounds.preview(DxheiSounds.PREVIEW_JUMP));
                addLabel("3 句随机，每次跳跃 66% 概率播一句", true);
                addLabel("触发：蛋小黑离地跳跃", true);
                break;
        }
    }

    /** 蛋小蓝语音: everything plays unconditionally except the kill voice (50%). */
    private void buildDxlanRows() {
        switch (page) {
            case 1:
                addToggleVolume("受伤语音", () -> Config.dxlanHurtEnabled, v -> Config.dxlanHurtEnabled = v,
                        () -> Config.dxlanHurtVolume, v -> Config.dxlanHurtVolume = (float) v,
                        () -> DxlanSounds.preview(DxlanSounds.PREVIEW_HURT));
                addActionPreview("试听随机一句", () -> DxlanSounds.preview(DxlanSounds.PREVIEW_HURT));
                addLabel("7 句随机，每次受伤必播", true);
                addLabel("触发：生命值下降时", true);
                break;
            case 2:
                addToggleVolume("普攻音效", () -> Config.dxlanAttackEnabled, v -> Config.dxlanAttackEnabled = v,
                        () -> Config.dxlanAttackVolume, v -> Config.dxlanAttackVolume = (float) v,
                        () -> DxlanSounds.preview(DxlanSounds.PREVIEW_ATTACK));
                addNamedPreview("数码方块发射", () -> DxlanSounds.preview(DxlanSounds.PREVIEW_ATTACK));
                addNamedPreview("魔方击中", () -> DxlanSounds.preview(DxlanSounds.PREVIEW_HIT));
                addLabel("发射 + 击中两个音效", true);
                addLabel("触发：智能平板自动锁定发射 / 魔方命中生物", true);
                break;
            case 3:
                addToggleVolume("引力炸弹音效", () -> Config.dxlanSkillEnabled, v -> Config.dxlanSkillEnabled = v,
                        () -> Config.dxlanSkillVolume, v -> Config.dxlanSkillVolume = (float) v,
                        () -> DxlanSounds.preview(DxlanSounds.PREVIEW_SKILL1_APPEAR));
                addNamedPreview("出现", () -> DxlanSounds.preview(DxlanSounds.PREVIEW_SKILL1_APPEAR));
                addNamedPreview("爆炸", () -> DxlanSounds.preview(DxlanSounds.PREVIEW_SKILL1_EXPLODE));
                addLabel("出现 + 爆炸两个音效", true);
                addLabel("触发：右键抛出引力炸弹 / 爆炸或手动引爆", true);
                break;
            case 4:
                addToggleVolume("高能激光音效", () -> Config.dxlanSkillEnabled, v -> Config.dxlanSkillEnabled = v,
                        () -> Config.dxlanSkillVolume, v -> Config.dxlanSkillVolume = (float) v,
                        () -> DxlanSounds.preview(DxlanSounds.PREVIEW_SKILL2));
                addActionPreview("试听激光发射", () -> DxlanSounds.preview(DxlanSounds.PREVIEW_SKILL2));
                addLabel("发射音效，每次长按右键必播", true);
                addLabel("触发：长按右键 0.5 秒，冷却 7 秒", true);
                break;
            case 5:
                addToggleVolume("头脑风暴音效", () -> Config.dxlanSkillEnabled, v -> Config.dxlanSkillEnabled = v,
                        () -> Config.dxlanSkillVolume, v -> Config.dxlanSkillVolume = (float) v,
                        () -> DxlanSounds.preview(DxlanSounds.PREVIEW_SKILL3_THROW));
                addNamedPreview("发射", () -> DxlanSounds.preview(DxlanSounds.PREVIEW_SKILL3_THROW));
                addNamedPreview("展开", () -> DxlanSounds.preview(DxlanSounds.PREVIEW_SKILL3_EXPAND));
                addLabel("发射 + 展开两个音效", true);
                addLabel("触发：长按左键 0.5 秒，冷却 15 秒", true);
                break;
            case 6:
                addToggleVolume("击杀语音", () -> Config.dxlanKillEnabled, v -> Config.dxlanKillEnabled = v,
                        () -> Config.dxlanKillVolume, v -> Config.dxlanKillVolume = (float) v,
                        () -> DxlanSounds.preview(DxlanSounds.PREVIEW_KILL));
                addActionPreview("试听随机一句", () -> DxlanSounds.preview(DxlanSounds.PREVIEW_KILL));
                addLabel("2 句随机，击杀敌对生物 50% 概率播一句", true);
                addLabel("触发：杀死敌对生物时", true);
                break;
            default:
                addToggleVolume("跳跃语音", () -> Config.dxlanJumpEnabled, v -> Config.dxlanJumpEnabled = v,
                        () -> Config.dxlanJumpVolume, v -> Config.dxlanJumpVolume = (float) v,
                        () -> DxlanSounds.preview(DxlanSounds.PREVIEW_JUMP));
                addActionPreview("试听随机一句", () -> DxlanSounds.preview(DxlanSounds.PREVIEW_JUMP));
                addLabel("10 句随机，每次跳跃必播", true);
                addLabel("触发：蛋小蓝离地跳跃", true);
                break;
        }
    }

    /** Two preview buttons on one row: the pools are what a player wants to compare. */
    private void addPreviews(int normal, int rare) {
        int y = rowTop(rowIndex);
        int half = Math.max(40, (Math.min(SLIDER_W, panelRight - labelX - 90) - 4) / 2);
        int right = panelRight;
        this.m_142416_(net.minecraft.client.gui.components.Button.m_253074_(text("试听普通组"),
                button -> Sounds.preview(normal))
                .m_252987_(right - 2 * half - 4, y, half, controlH).m_253136_());
        this.m_142416_(net.minecraft.client.gui.components.Button.m_253074_(text("试听稀有组"),
                button -> Sounds.preview(rare))
                .m_252987_(right - half, y, half, controlH).m_253136_());
        addLabel("试听", true);
    }

    /** Single preview, for the sets that have only one pool. */
    private void addPreview(int code) {
        int y = rowTop(rowIndex);
        int width = Math.min(SLIDER_W, panelRight - labelX - 90);
        this.m_142416_(net.minecraft.client.gui.components.Button.m_253074_(text("试听随机一句"),
                button -> Sounds.preview(code))
                .m_252987_(panelRight - width, y, width, controlH).m_253136_());
        addLabel("试听", true);
    }

    /** A wide preview button on the right half, used by the devil egg pages. */
    private void addActionPreview(String label, Runnable action) {
        int y = rowTop(rowIndex);
        int width = Math.min(SLIDER_W, panelRight - labelX - 90);
        this.m_142416_(net.minecraft.client.gui.components.Button.m_253074_(text(label), button -> action.run())
                .m_252987_(panelRight - width, y, width, controlH).m_253136_());
        addLabel("试听", true);
    }

    /** Named trigger on the left with its own 试听 button on the right. */
    private void addNamedPreview(String name, Runnable action) {
        int y = rowTop(rowIndex);
        int width = 90;
        this.m_142416_(net.minecraft.client.gui.components.Button.m_253074_(text("试听"), button -> action.run())
                .m_252987_(panelRight - width, y, width, controlH).m_253136_());
        addLabel(name, false);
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

    /**
     * Switch and volume on a single row: 210 px, same width as a slider, so labels line up. The
     * volume range runs to {@link Config#VOLUME_MAX} - 200%, half a slider either side of the
     * recorded level - because a quiet take often needs more than unity to sit right in game.
     */
    private void addToggleVolume(String name, Supplier<Boolean> get, Consumer<Boolean> set,
                                 DoubleSupplier volume, DoubleConsumer setVolume, int preview) {
        addToggleVolume(name, get, set, volume, setVolume, () -> Sounds.preview(preview));
    }

    private void addToggleVolume(String name, Supplier<Boolean> get, Consumer<Boolean> set,
                                 DoubleSupplier volume, DoubleConsumer setVolume, Runnable preview) {
        int y = rowTop(rowIndex);
        int sliderX = panelRight - VOLUME_W;
        int toggleX = sliderX - 6 - TOGGLE_W;

        this.m_142416_(net.minecraft.client.gui.components.Button.m_253074_(text(get.get() ? "开" : "关"), button -> {
            boolean next = !get.get();
            set.accept(next);
            button.m_93666_(text(next ? "开" : "关"));
            if (next) {
                preview.run();
            }
        }).m_252987_(toggleX, y, TOGGLE_W, controlH).m_253136_());

        this.m_142416_(new GuiSlider(sliderX, y, VOLUME_W, controlH,
                0.0, Config.VOLUME_MAX, 0.01, percent(), volume, setVolume, -1));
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

    // --------------------------------------------------------------- drawing

    @Override
    public void m_88315_(net.minecraft.client.gui.GuiGraphics context, int mouseX, int mouseY, float delta) {
        this.m_280273_(context);

        int bottom = panelY + panelH;
        context.m_280509_(panelX - 1, panelY - 1, panelRight + 11, bottom + 1, PANEL_EDGE);
        context.m_280509_(panelX, panelY, panelRight + 10, bottom, PANEL_BG);

        String title = "语音设置 · " + MODE_TITLES[mode] + " · " + pageTitle(page)
                + (mode == MODE_SU ? "语音" : "");
        context.m_280653_(f_96547_, text(title), f_96543_ / 2, titleY, TEXT);

        int tabW = tabWidth(pages());
        int underlineX = panelX + page * (tabW + 4);
        context.m_280509_(underlineX, tabY + tabH, underlineX + tabW, tabY + tabH + 2, ACCENT);

        // The numbers that actually apply, live: the rare pool rolls first, so it can squeeze the
        // common one below the slider value. Showing the split avoids "35% but it fires less".
        if (hintY >= 0) {
            String hint = bottomLine();
            int width = f_96547_.m_92895_(hint);
            context.m_280488_(f_96547_, hint, (f_96543_ - width) / 2, hintY, TEXT_DIM);
        }

        for (Label label : labels) {
            context.m_280488_(f_96547_, label.text, label.x, label.y,
                    label.dim ? TEXT_DIM : TEXT);
        }

        String key = "按键 " + Keybinds.describeKey();
        int gapLeft = panelX + 108;
        int gapRight = panelRight - 98;
        int keyWidth = f_96547_.m_92895_(key);
        if (keyWidth <= gapRight - gapLeft) {
            context.m_280488_(f_96547_, key,
                    (gapLeft + gapRight - keyWidth) / 2, footerY + 6, TEXT_DIM);
        }

        super.m_88315_(context, mouseX, mouseY, delta);
    }

    /** "普通 32% · 稀有 8% · 无 60%", measured after the rare pool takes its share. */
    private String bottomLine() {
        if (mode == MODE_DEVIL) {
            boolean on;
            switch (page) {
                case 1:
                    on = Config.devilHurtEnabled;
                    break;
                case 2:
                    on = Config.devilAttackEnabled;
                    break;
                case 3:
                    on = Config.devilHitEnabled;
                    break;
                case 4:
                    on = Config.devilSkillEnabled;
                    break;
                default:
                    on = Config.devilJumpEnabled;
                    break;
            }
            return on ? "每次触发必播（不受概率影响）" : "已关闭";
        }
        if (mode == MODE_DXLAN) {
            boolean on;
            switch (page) {
                case 1:
                    on = Config.dxlanHurtEnabled;
                    break;
                case 2:
                    on = Config.dxlanAttackEnabled;
                    break;
                case 3:
                case 4:
                case 5:
                    on = Config.dxlanSkillEnabled;
                    break;
                case 6:
                    on = Config.dxlanKillEnabled;
                    break;
                default:
                    on = Config.dxlanJumpEnabled;
                    break;
            }
            if (!on) {
                return "已关闭";
            }
            if (page == 6) {
                int chance = Math.round(DxlanSounds.KILL_CHANCE * 100);
                return "实际 " + chance + "% · 无 " + Math.max(0, 100 - chance) + "%";
            }
            return "每次触发必播（不受概率影响）";
        }
        if (mode == MODE_DXHEI) {
            boolean on;
            switch (page) {
                case 1:
                    on = Config.dxheiHurtEnabled;
                    break;
                case 2:
                    on = Config.dxheiAttackEnabled;
                    break;
                case 3:
                case 4:
                case 5:
                    on = Config.dxheiSkillEnabled;
                    break;
                default:
                    on = Config.dxheiJumpEnabled;
                    break;
            }
            if (!on) {
                return "已关闭";
            }
            int chance;
            switch (page) {
                case 1:
                case 5:
                    return "每次触发必播（不受概率影响）";
                case 2:
                    chance = Math.round(DxheiSounds.ATTACK_VOICE_CHANCE * 100);
                    break;
                case 3:
                    chance = Math.round(DxheiSounds.SKILL1_VOICE_CHANCE * 100);
                    break;
                case 4:
                    chance = Math.round(DxheiSounds.SKILL2_VOICE_CHANCE * 100);
                    break;
                default:
                    chance = Math.round(DxheiSounds.JUMP_CHANCE * 100);
                    break;
            }
            return "实际 " + chance + "% · 无 " + Math.max(0, 100 - chance) + "%";
        }
        // 受伤 and 撞击 are single-pool sets: the slider value is the chance, no squeeze to show.
        if (page == 2 || page == 3) {
            boolean on = page == 2 ? Config.hurtEnabled : Config.hitEnabled;
            if (!on) {
                return "已关闭";
            }
            int chance = Math.round((page == 2 ? Config.hurtChance : Config.hitChance) * 100);
            return "实际 " + chance + "% · 无 " + Math.max(0, 100 - chance) + "%";
        }
        boolean on = page == 1 ? Config.rollEnabled : Config.enabled;
        if (!on) {
            return "已关闭";
        }
        int rare = Math.round((page == 1 ? Config.rollRareChance : Config.rareChance) * 100);
        int normal = Math.round((page == 1 ? Config.effectiveRollNormalChance()
                : Config.effectiveNormalChance()) * 100);
        int none = Math.max(0, 100 - rare - normal);
        return "实际 普通 " + normal + "% · 稀有 " + rare + "% · 无 " + none + "%";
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

        GuiSlider(int x, int y, int width, int height, double min, double max,
                  double step, DoubleFunction<String> format, DoubleSupplier get,
                  DoubleConsumer sink, int preview) {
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
