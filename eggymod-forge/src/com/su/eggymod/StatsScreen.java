package com.su.eggymod;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

import java.util.ArrayList;
import java.util.List;

/**
 * 蛋仔面板 (Forge, SRG names): opened with "=" or the right-middle 三横杠 button.
 *
 * <p>On top of the live stats and chosen cards it carries a quick switch for the bundled 蛋仔
 * models only (mgd / dxhei / su00-s02, each with its Chinese name) and shortcuts that jump
 * straight to the voice settings, sound-effect settings and the main 蛋仔 settings hub.</p>
 */
public final class StatsScreen extends Screen {

    private static final int PANEL_BG = 0xEE12151C;
    private static final int PANEL_EDGE = 0xFF3A4150;
    private static final int ROW_BG = 0x551E232E;
    private static final int TEXT = 0xFFEDEDED;
    private static final int TEXT_DIM = 0xFF9AA0AA;
    private static final int ACCENT = 0xFF5AA0FF;
    private static final int THUMB_W = 38;
    private static final int THUMB_H = 48;
    private static final int LEFT_W = 228;

    /** The only models this quick switch offers, with the Chinese names shown on the buttons. */
    private static final String[][] EGG_MODELS = {
            {"mgd", "魔鬼蛋"},
            {"dxhei", "蛋小黑"},
            {"dxlan", "蛋小蓝"},
            {"su00", "爆破师（原版）"},
            {"su01", "爆破师（粉蓝）"},
            {"su02", "爆破师（紫绿）"},
            {"su00moba", "爆破师MOBA（原版）"},
            {"su01moba", "爆破师MOBA（粉蓝）"},
            {"su02moba", "爆破师MOBA（紫绿）"},
    };

    private double scroll;
    private int lastViewH = 1;

    private final List<Row> rows = new ArrayList<>();
    private final List<ModelButton> modelButtons = new ArrayList<>();

    private int panelX;
    private int panelY;
    private int panelW;
    private int panelH;
    private int modelLabelY;
    private int dividerY;
    private int bodyTop;
    private String currentFolder;

    private static final class Row {
        CardDefs.Card card;
        List<String> lines;
        int height;
    }

    private static final class ModelButton {
        final String folder;
        final String name;
        final Button button;
        final int x;
        final int y;
        final int w;
        final int h;

        ModelButton(String folder, String name, Button button, int x, int y, int w, int h) {
            this.folder = folder;
            this.name = name;
            this.button = button;
            this.x = x;
            this.y = y;
            this.w = w;
            this.h = h;
        }
    }

    public StatsScreen() {
        super(Component.m_237113_("角色属性"));
    }

    @Override
    public boolean m_7043_() {
        return false;
    }

    @Override
    protected void m_7856_() {
        this.m_169413_();
        modelButtons.clear();

        panelW = Math.min(720, f_96543_ - 24);
        panelH = Math.min(460, f_96544_ - 12);
        panelX = Math.max(2, (f_96543_ - panelW) / 2);
        panelY = Math.max(2, (f_96544_ - panelH) / 2);

        int left = panelX + 16;
        int avail = panelW - 32;
        int btnH = 20;
        int gap = 4;

        modelLabelY = panelY + 38;
        int y = modelLabelY + 13;
        currentFolder = currentModelFolder();

        int x = left;
        for (String[] model : EGG_MODELS) {
            String label = modelLabel(model[0], model[1]);
            int w = Math.min(avail, f_96547_.m_92895_("● " + model[1]) + 16);
            if (x > left && x + w > left + avail) {
                x = left;
                y += btnH + gap;
            }
            final String folder = model[0];
            Button button = Button.m_253074_(text(label), b -> onModelButton(folder))
                    .m_252987_(x, y, w, btnH).m_253136_();
            this.m_142416_(button);
            modelButtons.add(new ModelButton(folder, model[1], button, x, y, w, btnH));
            x += w + gap;
        }

        y += btnH + 8;
        int shortcutW = Math.max(30, (avail - gap * 2) / 3);
        addShortcut(left, y, shortcutW, btnH, "语音配置", () -> {
            Minecraft client = Minecraft.m_91087_();
            if (client != null) {
                client.m_91152_(com.su.suvoice.ConfigScreen.forParent(this));
            }
        });
        addShortcut(left + shortcutW + gap, y, shortcutW, btnH, "音效配置", () -> {
            Minecraft client = Minecraft.m_91087_();
            if (client != null) {
                client.m_91152_(ConfigScreen.forParent(this));
            }
        });
        addShortcut(left + (shortcutW + gap) * 2, y, shortcutW, btnH, "蛋仔设置", () -> {
            Minecraft client = Minecraft.m_91087_();
            if (client != null) {
                client.m_91152_(MainConfigScreen.forParent(this));
            }
        });

        y += btnH + 7;
        dividerY = y;
        bodyTop = y + 8;
    }

    private void addShortcut(int x, int y, int w, int h, String label, Runnable action) {
        this.m_142416_(Button.m_253074_(text(label), button -> action.run())
                .m_252987_(x, y, w, h).m_253136_());
    }

    // ------------------------------------------------------- quick model switch

    private static String currentModelFolder() {
        try {
            Minecraft client = Minecraft.m_91087_();
            Object player = client == null ? null : client.f_91074_;
            if (player == null) {
                return null;
            }
            return AnimHold.currentModelFolder(player);
        } catch (Throwable t) {
            return null;
        }
    }

    private static boolean isCurrent(String folder, String current) {
        return folder != null && folder.equalsIgnoreCase(current == null ? "" : current);
    }

    private String modelLabel(String folder, String name) {
        return (isCurrent(folder, currentFolder) ? "● " : "") + name;
    }

    private String currentModelText() {
        if (currentFolder == null || currentFolder.isEmpty()) {
            return "未知";
        }
        for (String[] model : EGG_MODELS) {
            if (isCurrent(model[0], currentFolder)) {
                return model[1];
            }
        }
        return "非蛋仔模型";
    }

    private void onModelButton(String folder) {
        if (switchEggModel(folder)) {
            currentFolder = currentModelFolder();
            if (currentFolder == null || currentFolder.isEmpty()) {
                currentFolder = folder;
            }
            refreshModelButtons();
        }
    }

    private void refreshModelButtons() {
        for (ModelButton mb : modelButtons) {
            mb.button.m_93666_(text(modelLabel(mb.folder, mb.name)));
        }
    }

    /** Uses MmdSkin's own selection service, so sync + runtime reload happen exactly as in its UI. */
    private static boolean switchEggModel(String folder) {
        try {
            Class<?> services = Class.forName("com.shiroha.mmdskin.ui.selector.ModelSelectorServices");
            Object selection = services.getMethod("modelSelection").invoke(null);
            if (selection == null) {
                throw new IllegalStateException("modelSelection() returned null");
            }
            selection.getClass().getMethod("selectModel", String.class).invoke(selection, folder);
            EggyMod.log("quick model switch -> " + folder);
            return true;
        } catch (Throwable t) {
            EggyMod.log("quick model switch to " + folder + " failed: " + t);
            return false;
        }
    }

    // ---------------------------------------------------------------- render

    @Override
    public boolean m_6050_(double mouseX, double mouseY, double amount) {
        scroll -= amount * 30.0D;
        if (scroll < 0.0D) {
            scroll = 0.0D;
        }
        return true;
    }

    @Override
    public void m_88315_(GuiGraphics g, int mouseX, int mouseY, float delta) {
        int sw = this.f_96543_;
        int sh = this.f_96544_;
        g.m_280509_(0, 0, sw, sh, 0x99000000);
        int px = panelX;
        int py = panelY;
        int pw = panelW;
        int ph = panelH;
        g.m_280509_(px - 1, py - 1, px + pw + 1, py + ph + 1, PANEL_EDGE);
        g.m_280509_(px, py, px + pw, py + ph, PANEL_BG);
        g.m_280509_(px, py, px + pw, py + 3, ACCENT);

        String character = CardSystem.currentCharacter();
        String uuid = CardSystem.currentUuid();
        String name = character == null ? "未激活蛋仔角色" : CardState.characterName(character);
        g.m_280488_(this.f_96547_, "角色属性 · " + name, px + 18, py + 12, 0xFFFFFFFF);
        String closeHint = "Esc 关闭";
        int hintW = this.f_96547_.m_92895_(closeHint);
        g.m_280488_(this.f_96547_, closeHint, px + pw - 16 - hintW, py + 12, TEXT_DIM);
        g.m_280509_(px + 16, py + 30, px + pw - 16, py + 31, 0xFF2E3442);

        // quick model switch row + shortcut row (buttons themselves are drawn by super)
        g.m_280488_(this.f_96547_, "快速切换蛋仔模型", px + 16, modelLabelY, ACCENT);
        String currentText = "当前：" + currentModelText();
        int cw = this.f_96547_.m_92895_(currentText);
        if (cw <= pw - 32 - this.f_96547_.m_92895_("快速切换蛋仔模型") - 8) {
            g.m_280488_(this.f_96547_, currentText, px + pw - 16 - cw, modelLabelY, TEXT_DIM);
        }
        for (ModelButton mb : modelButtons) {
            if (isCurrent(mb.folder, currentFolder)) {
                g.m_280509_(mb.x - 2, mb.y - 2, mb.x + mb.w + 2, mb.y, ACCENT);
                g.m_280509_(mb.x - 2, mb.y + mb.h, mb.x + mb.w + 2, mb.y + mb.h + 2, ACCENT);
                g.m_280509_(mb.x - 2, mb.y, mb.x, mb.y + mb.h, ACCENT);
                g.m_280509_(mb.x + mb.w, mb.y, mb.x + mb.w + 2, mb.y + mb.h, ACCENT);
            }
        }
        g.m_280509_(px + 16, dividerY, px + pw - 16, dividerY + 1, 0xFF2E3442);

        int bodyH = py + ph - 18 - bodyTop;
        if (character == null) {
            int cy = bodyTop + Math.max(10, bodyH / 2) - 22;
            drawCentered(g, "当前没有激活的蛋仔角色", px + pw / 2, cy, TEXT);
            drawCentered(g, "点上方按钮即可快速切换到蛋仔模型（只列出蛋仔模型）", px + pw / 2,
                    cy + 16, TEXT_DIM);
            drawCentered(g, "也可以直接打开上方的语音、音效与蛋仔设置", px + pw / 2,
                    cy + 30, TEXT_DIM);
            super.m_88315_(g, mouseX, mouseY, delta);
            return;
        }

        // ---- left column: live stats
        Minecraft client = Minecraft.m_91087_();
        Object player = client == null ? null : client.f_91074_;
        CardState.Stats stats = CardState.statsOf(player, System.currentTimeMillis());
        int leftX = px + 22;
        int rowY = bodyTop + 2;
        for (String[] row : CardText.statRows(stats)) {
            g.m_280509_(leftX - 6, rowY - 2, leftX + LEFT_W + 6, rowY + 16, ROW_BG);
            g.m_280488_(this.f_96547_, row[0], leftX, rowY + 1, TEXT_DIM);
            int vw = this.f_96547_.m_92895_(row[1]);
            g.m_280488_(this.f_96547_, row[1], leftX + LEFT_W - vw, rowY + 1, TEXT);
            rowY += 22;
        }

        int divX = px + 274;
        g.m_280509_(divX, bodyTop, divX + 1, py + ph - 18, 0xFF2E3448);

        int cardsX = divX + 18;
        int cardsW = px + pw - 16 - cardsX;
        List<String> cardIds = CardState.cardsOf(uuid, character);
        g.m_280488_(this.f_96547_, "已选卡牌（" + cardIds.size() + "）", cardsX, bodyTop, ACCENT);
        int listTop = bodyTop + 16;
        int listBottom = py + ph - 28;
        int viewH = Math.max(20, listBottom - listTop);
        lastViewH = viewH;

        if (cardIds.isEmpty()) {
            String line1 = "还没有选择任何卡牌";
            String line2 = "拿着卡牌券（蓝 / 紫 / 彩 / 装备）切换到" + name + "，";
            String line3 = "即可从随机三张同品质卡中选一张";
            int cy = listTop + viewH / 2 - 18;
            drawCenteredAt(g, line1, cardsX + cardsW / 2, cy, TEXT);
            drawCenteredAt(g, line2, cardsX + cardsW / 2, cy + 16, TEXT_DIM);
            drawCenteredAt(g, line3, cardsX + cardsW / 2, cy + 30, TEXT_DIM);
        } else {
            buildRows(cardIds, cardsW - THUMB_W - 12);
            int content = 0;
            for (Row r : rows) {
                content += r.height;
            }
            double maxScroll = Math.max(0, content - viewH);
            if (scroll > maxScroll) {
                scroll = maxScroll;
            }
            if (scroll < 0.0D) {
                scroll = 0.0D;
            }
            g.m_280588_(cardsX, listTop, cardsX + cardsW, listBottom);
            int y = listTop - (int) Math.round(scroll);
            for (Row r : rows) {
                if (y + r.height >= listTop && y <= listBottom) {
                    drawCardRow(g, r, cardsX, y, cardsW);
                }
                y += r.height;
            }
            g.m_280618_();
            if (content > viewH) {
                String more = "滚轮滚动查看全部卡牌";
                int mw = this.f_96547_.m_92895_(more);
                g.m_280488_(this.f_96547_, more, px + pw - 16 - mw, py + ph - 18, TEXT_DIM);
            }
        }
        g.m_280488_(this.f_96547_, "属性按当前卡牌与叠加层数实时计算", px + 18, py + ph - 18, TEXT_DIM);
        super.m_88315_(g, mouseX, mouseY, delta);
    }

    private static Component text(String value) {
        return Component.m_237113_(value);
    }

    private void buildRows(List<String> cardIds, int textW) {
        rows.clear();
        for (String id : cardIds) {
            CardDefs.Card card = CardDefs.byId(id);
            if (card == null) {
                continue;
            }
            Row row = new Row();
            row.card = card;
            row.lines = CardText.wrap(card.desc, Math.max(60, textW), this.f_96547_::m_92895_);
            row.height = Math.max(THUMB_H + 6, 18 + row.lines.size() * 10 + 6);
            rows.add(row);
        }
    }

    private void drawCardRow(GuiGraphics g, Row row, int x, int y, int cardsW) {
        CardDefs.Card card = row.card;
        int qColor = CardText.qualityColor(card.quality);
        g.m_280509_(x - 2, y, x + cardsW, y + row.height - 2, ROW_BG);
        g.m_280509_(x - 2, y, x - 1, y + row.height - 2, qColor);
        g.m_280163_(new ResourceLocation("eggymod", "textures/cards/" + card.id + ".png"),
                x + 2, y + 3, 0F, 0F, THUMB_W, THUMB_H, THUMB_W, THUMB_H);
        int tx = x + THUMB_W + 10;
        g.m_280488_(this.f_96547_, card.name, tx, y + 2, qColor);
        String tag = CardDefs.qualityName(card.quality);
        int nameW = this.f_96547_.m_92895_(card.name);
        g.m_280488_(this.f_96547_, tag, tx + nameW + 8, y + 2, qColor & 0xB0FFFFFF);
        int ly = y + 15;
        for (String line : row.lines) {
            g.m_280488_(this.f_96547_, line, tx, ly, 0xFFC9CDD6);
            ly += 10;
        }
    }

    private void drawCentered(GuiGraphics g, String text, int centerX, int y, int color) {
        drawCenteredAt(g, text, centerX, y, color);
    }

    private void drawCenteredAt(GuiGraphics g, String text, int centerX, int y, int color) {
        int w = this.f_96547_.m_92895_(text);
        g.m_280488_(this.f_96547_, text, centerX - w / 2, y, color);
    }
}
