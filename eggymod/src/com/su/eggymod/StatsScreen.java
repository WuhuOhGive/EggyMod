package com.su.eggymod;

import net.minecraft.class_2561;
import net.minecraft.class_2960;
import net.minecraft.class_310;
import net.minecraft.class_327;
import net.minecraft.class_332;
import net.minecraft.class_437;

import java.util.ArrayList;
import java.util.List;

/**
 * 属性界面: opened with "=" or the top-right 三横杠 button. Shows the current character's live
 * stats (物理攻击 / 法术攻击 / 暴击 / 暴击伤害 / 攻速 / 冷却缩减 / 生命 ...) and every card chosen
 * for that character, with a scrollable list when there are many cards.
 */
public final class StatsScreen extends class_437 {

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
        super(class_2561.method_43470("角色属性"));
    }

    @Override
    public boolean method_25421() {
        return false;
    }

    @Override
    public boolean method_25401(double mouseX, double mouseY, double amount) {
        scroll -= amount * 30.0D;
        if (scroll < 0.0D) {
            scroll = 0.0D;
        }
        return true;
    }

    @Override
    public void method_25394(class_332 ctx, int mouseX, int mouseY, float delta) {
        int sw = field_22789;
        int sh = field_22790;
        ctx.method_25294(0, 0, sw, sh, 0x99000000);
        int pw = Math.min(720, sw - 24);
        int ph = Math.min(400, sh - 24);
        int px = (sw - pw) / 2;
        int py = (sh - ph) / 2;
        ctx.method_25294(px - 1, py - 1, px + pw + 1, py + ph + 1, PANEL_EDGE);
        ctx.method_25294(px, py, px + pw, py + ph, PANEL_BG);
        ctx.method_25294(px, py, px + pw, py + 3, ACCENT);

        String character = CardSystem.currentCharacter();
        String uuid = CardSystem.currentUuid();
        String name = character == null ? "未激活蛋仔角色" : CardState.characterName(character);
        ctx.method_25303(field_22793, "角色属性 · " + name, px + 18, py + 14, 0xFFFFFFFF);
        String closeHint = "按 = 或 Esc 关闭";
        int hintW = field_22793.method_1727(closeHint);
        ctx.method_25303(field_22793, closeHint, px + pw - 16 - hintW, py + 14, TEXT_DIM);
        ctx.method_25294(px + 16, py + 34, px + pw - 16, py + 35, 0xFF2E3442);

        int bodyTop = py + 46;
        if (character == null) {
            drawCentered(ctx, "当前没有激活的蛋仔角色", sw / 2, py + ph / 2 - 12, TEXT);
            drawCentered(ctx, "切换到爆破师 / 魔鬼蛋 / 蛋小黑后查看属性与所选卡牌", sw / 2,
                    py + ph / 2 + 6, TEXT_DIM);
            super.method_25394(ctx, mouseX, mouseY, delta);
            return;
        }

        // ---- left column: live stats
        class_310 client = class_310.method_1551();
        Object player = client == null ? null : client.field_1724;
        CardState.Stats stats = CardState.statsOf(player, System.currentTimeMillis());
        int leftX = px + 22;
        int rowY = bodyTop + 4;
        for (String[] row : CardText.statRows(stats)) {
            ctx.method_25294(leftX - 6, rowY - 2, leftX + LEFT_W + 6, rowY + 16, ROW_BG);
            ctx.method_25303(field_22793, row[0], leftX, rowY + 1, TEXT_DIM);
            int vw = field_22793.method_1727(row[1]);
            ctx.method_25303(field_22793, row[1], leftX + LEFT_W - vw, rowY + 1, TEXT);
            rowY += 22;
        }

        int divX = px + 274;
        ctx.method_25294(divX, bodyTop, divX + 1, py + ph - 18, 0xFF2E3442);

        // ---- right column: chosen cards
        int cardsX = divX + 18;
        int cardsW = px + pw - 16 - cardsX;
        List<String> cardIds = CardState.cardsOf(uuid, character);
        ctx.method_25303(field_22793, "已选卡牌（" + cardIds.size() + "）", cardsX, bodyTop + 2, ACCENT);
        int listTop = bodyTop + 20;
        int listBottom = py + ph - 28;
        int viewH = Math.max(20, listBottom - listTop);
        lastViewH = viewH;

        if (cardIds.isEmpty()) {
            String line1 = "还没有选择任何卡牌";
            String line2 = "拿着卡牌券（蓝 / 紫 / 彩 / 装备）切换到" + name + "，";
            String line3 = "即可从随机三张同品质卡中选一张";
            int cy = listTop + viewH / 2 - 18;
            drawCenteredIn(ctx, line1, cardsX + cardsW / 2, cy, TEXT);
            drawCenteredIn(ctx, line2, cardsX + cardsW / 2, cy + 16, TEXT_DIM);
            drawCenteredIn(ctx, line3, cardsX + cardsW / 2, cy + 30, TEXT_DIM);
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
            ctx.method_44379(cardsX, listTop, cardsX + cardsW, listBottom);
            int y = listTop - (int) Math.round(scroll);
            for (Row r : rows) {
                if (y + r.height >= listTop && y <= listBottom) {
                    drawCardRow(ctx, r, cardsX, y, cardsW);
                }
                y += r.height;
            }
            ctx.method_44380();
            if (content > viewH) {
                String more = "滚轮滚动查看全部卡牌";
                int mw = field_22793.method_1727(more);
                ctx.method_25303(field_22793, more, px + pw - 16 - mw, py + ph - 18, TEXT_DIM);
            }
        }
        String foot = "属性按当前卡牌与叠加层数实时计算";
        ctx.method_25303(field_22793, foot, px + 18, py + ph - 18, TEXT_DIM);
        super.method_25394(ctx, mouseX, mouseY, delta);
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
            row.lines = CardText.wrap(card.desc, Math.max(60, textW), field_22793::method_1727);
            row.height = Math.max(THUMB_H + 6, 18 + row.lines.size() * 10 + 6);
            rows.add(row);
        }
    }

    private void drawCardRow(class_332 ctx, Row row, int x, int y, int cardsW) {
        CardDefs.Card card = row.card;
        int qColor = CardText.qualityColor(card.quality);
        ctx.method_25294(x - 2, y, x + cardsW, y + row.height - 2, ROW_BG);
        ctx.method_25294(x - 2, y, x - 1, y + row.height - 2, qColor);
        ctx.method_25290(new class_2960("eggymod", "textures/cards/" + card.id + ".png"),
                x + 2, y + 3, 0F, 0F, THUMB_W, THUMB_H, THUMB_W, THUMB_H);
        int tx = x + THUMB_W + 10;
        ctx.method_25303(field_22793, card.name, tx, y + 2, qColor);
        String tag = CardDefs.qualityName(card.quality);
        int nameW = field_22793.method_1727(card.name);
        ctx.method_25303(field_22793, tag, tx + nameW + 8, y + 2, qColor & 0xB0FFFFFF);
        int ly = y + 15;
        for (String line : row.lines) {
            ctx.method_25303(field_22793, line, tx, ly, 0xFFC9CDD6);
            ly += 10;
        }
    }

    private void drawCentered(class_332 ctx, String text, int centerX, int y, int color) {
        int w = field_22793.method_1727(text);
        ctx.method_25303(field_22793, text, centerX - w / 2, y, color);
    }

    /** Same as {@link #drawCentered} but inside a column clip (text is always clipped to the panel). */
    private void drawCenteredIn(class_332 ctx, String text, int centerX, int y, int color) {
        drawCentered(ctx, text, centerX, y, color);
    }
}
