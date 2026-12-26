package com.su.eggymod;

import net.minecraft.class_2561;
import net.minecraft.class_2960;
import net.minecraft.class_310;
import net.minecraft.class_332;
import net.minecraft.class_437;

import java.util.List;

/**
 * Three-card choice screen shown when the player holds a card voucher and switches to a 蛋仔
 * character. Clicking one card applies it to that character only and consumes one voucher.
 */
public final class CardSelectScreen extends class_437 {

    private static final int CARD_W = 200;
    private static final int CARD_H = 252;
    private static final int GAP = 26;

    private final List<CardDefs.Card> choices;
    private final String character;
    private final String voucherId;
    private int cardX;
    private int cardY;

    private CardSelectScreen(String character, String voucherId, List<CardDefs.Card> choices) {
        super(class_2561.method_43470("选卡 · " + CardState.characterName(character)));
        this.character = character;
        this.voucherId = voucherId;
        this.choices = choices;
    }

    public static void show(String character, String voucherId, List<CardDefs.Card> choices) {
        try {
            class_310 client = class_310.method_1551();
            if (client != null) {
                client.method_1507(new CardSelectScreen(character, voucherId, choices));
                CardSounds.playPop();
            }
        } catch (Throwable t) {
            EggyMod.log("card screen failed: " + t);
        }
    }

    @Override
    protected void method_25426() {
        int totalW = choices.size() * CARD_W + Math.max(0, choices.size() - 1) * GAP;
        cardX = (field_22789 - totalW) / 2;
        cardY = Math.max(48, (field_22790 - CARD_H - 40) / 2);
    }

    @Override
    public void method_25394(class_332 context, int mouseX, int mouseY, float delta) {
        this.method_25420(context);
        String title = "选卡 · " + CardState.characterName(character) + "（"
                + CardDefs.qualityName(CardDefs.poolOfVoucher(voucherId)) + "）";
        context.method_27534(field_22793, class_2561.method_43470(title),
                field_22789 / 2, 22, 0xFFFFFFFF);
        for (int i = 0; i < choices.size(); i++) {
            CardDefs.Card card = choices.get(i);
            int x = cardX + i * (CARD_W + GAP);
            boolean hover = mouseX >= x && mouseX <= x + CARD_W
                    && mouseY >= cardY && mouseY <= cardY + CARD_H;
            context.method_25294(x - 4, cardY - 4, x + CARD_W + 4, cardY + CARD_H + 4,
                    hover ? 0xFFFFD54F : 0x88FFFFFF);
            context.method_25290(new class_2960("eggymod", "textures/cards/" + card.id + ".png"),
                    x, cardY, 0F, 0F, CARD_W, CARD_H, CARD_W, CARD_H);
        }
        String hint = "点击其中一张卡片确认 · 效果只作用于" + CardState.characterName(character)
                + " · Esc 取消";
        context.method_27534(field_22793, class_2561.method_43470(hint),
                field_22789 / 2, cardY + CARD_H + 16, 0xFFDDDDDD);
        super.method_25394(context, mouseX, mouseY, delta);
    }

    @Override
    public boolean method_25402(double mouseX, double mouseY, int button) {
        if (button == 0) {
            for (int i = 0; i < choices.size(); i++) {
                int x = cardX + i * (CARD_W + GAP);
                if (mouseX >= x && mouseX <= x + CARD_W
                        && mouseY >= cardY && mouseY <= cardY + CARD_H) {
                    CardDefs.Card card = choices.get(i);
                    CardSounds.playSelect();
                    try {
                        Object player = class_310.method_1551().field_1724;
                        String uuid = CardRefs.uuidOf(player);
                        CardState.choose(uuid, character, card.id);
                        CardSystem.requestConsume(uuid, voucherId);
                        EggyMod.log("card chosen: " + character + " -> " + card.id
                                + " (" + CardState.describe(player) + ")");
                    } catch (Throwable t) {
                        EggyMod.log("card choose failed: " + t);
                    }
                    this.method_25419();
                    return true;
                }
            }
        }
        return super.method_25402(mouseX, mouseY, button);
    }
}
