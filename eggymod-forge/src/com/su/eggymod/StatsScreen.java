package com.su.eggymod;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

import java.util.ArrayList;
import java.util.List;

/**
 * 属性界面 (Forge, SRG names): opened with "=" or the top-right 三横杠 button. Shows the current
 * character's live stats and every card chosen for that character.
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

    private double scroll;
    private int lastViewH = 1;

    private static final class Row {
        CardDefs.Card card;
        List<String> lines;
        int height;
    }

    private final List<Row> rows = new ArrayList<>();

    public StatsScreen() {
        super(Component.m_237113_("角色属性"));
    }

    @Override
    public boolean m_7043_() {
        return false;
    }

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
        int pw = Math.min(720, sw - 24);
        int ph = Math.min(400, sh - 24);
        int px = (sw - pw) / 2;
        int py = (sh - ph) / 2;
        g.m_280509_(px - 1, py - 1, px + pw + 1, py + ph + 1, PANEL_EDGE);
        g.m_280509_(px, py, px + pw, py + ph, PANEL_BG);
        g.m_280509_(px, py, px + pw, py + 3, ACCENT);

        String character = CardSystem.currentCharacter();
        String uuid = CardSystem.currentUuid();
        String name = character == null ? "未激活蛋仔角色" : CardState.characterName(character);
        g.m_280488_(this.f_96547_, "角色属性 · " + name, px + 18, py + 14, 0xFFFFFFFF);
        String closeHint = "按 = 或 Esc 关闭";
        int hintW = this.f_96547_.m_92895_(closeHint);
        g.m_280488_(this.f_96547_, closeHint, px + pw - 16 - hintW, py + 14, TEXT_DIM);
        g.m_280509_(px + 16, py + 34, px + pw - 16, py + 35, 0xFF2E3442);

        int bodyTop = py + 46;
        if (character == null) {
            drawCentered(g, "当前没有激活的蛋仔角色", sw / 2, py + ph / 2 - 12, TEXT);
            drawCentered(g, "切换到爆破师 / 魔鬼蛋 / 蛋小黑后查看属性与所选卡牌", sw / 2,
                    py + ph / 2 + 6, TEXT_DIM);
            super.m_88315_(g, mouseX, mouseY, delta);
            return;
        }

        Minecraft client = Minecraft.m_91087_();
        Object player = client == null ? null : client.f_91074_;
        CardState.Stats stats = CardState.statsOf(player, System.currentTimeMillis());
        int leftX = px + 22;
        int rowY = bodyTop + 4;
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
        g.m_280488_(this.f_96547_, "已选卡牌（" + cardIds.size() + "）", cardsX, bodyTop + 2, ACCENT);
        int listTop = bodyTop + 20;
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
