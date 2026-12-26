package com.su.eggymod;

import java.util.List;

/**
 * Three-card choice screen shown when the player holds a card voucher and switches to a 蛋仔
 * character (Forge 1.20.1, SRG member names). Clicking a card applies it to that character only
 * and consumes one voucher.
 */
public final class CardSelectScreen extends net.minecraft.client.gui.screens.Screen {

    private static final int CARD_W = 196;
    private static final int CARD_H = 246;
    private static final int GAP = 20;

    private final List<CardDefs.Card> choices;
    private final String character;
    private final String voucherId;
    private int cardX;
    private int cardY;

    private CardSelectScreen(String character, String voucherId, List<CardDefs.Card> choices) {
        super(net.minecraft.network.chat.Component.m_237113_(
                "选卡 · " + CardState.characterName(character)));
        this.character = character;
        this.voucherId = voucherId;
        this.choices = choices;
    }

    public static void show(String character, String voucherId, List<CardDefs.Card> choices) {
        try {
            net.minecraft.client.Minecraft client = net.minecraft.client.Minecraft.m_91087_();
            if (client != null) {
                client.m_91152_(new CardSelectScreen(character, voucherId, choices));
                CardSounds.playPop();
            }
        } catch (Throwable t) {
            EggyMod.log("card screen failed: " + t);
        }
    }

    private int cardLeft(int index) {
        return cardX + index * (CARD_W + GAP);
    }

    @Override
    protected void m_7856_() {
        int totalW = choices.size() * CARD_W + Math.max(0, choices.size() - 1) * GAP;
        cardX = (this.f_96543_ - totalW) / 2;
        cardY = Math.max(42, (this.f_96544_ - CARD_H - 36) / 2);
    }

    private static net.minecraft.network.chat.Component text(String value) {
        return net.minecraft.network.chat.Component.m_237113_(value);
    }

    private void drawCentered(net.minecraft.client.gui.GuiGraphics g, String value, int y, int color) {
        int w = this.f_96547_.m_92895_(value);
        g.m_280430_(this.f_96547_, text(value), (this.f_96543_ - w) / 2, y, color);
    }

    @Override
    public void m_88315_(net.minecraft.client.gui.GuiGraphics g, int mouseX, int mouseY, float delta) {
        this.m_280273_(g);
        int pool = CardDefs.poolOfVoucher(voucherId);
        String title = "选卡 · " + CardState.characterName(character) + "（"
                + CardDefs.qualityName(pool) + "）";
        drawCentered(g, title, 20, 0xFFFFFFFF);
        for (int i = 0; i < choices.size(); i++) {
            CardDefs.Card card = choices.get(i);
            int x = cardLeft(i);
            boolean hover = mouseX >= x && mouseX <= x + CARD_W
                    && mouseY >= cardY && mouseY <= cardY + CARD_H;
            g.m_280509_(x - 4, cardY - 4, x + CARD_W + 4, cardY + CARD_H + 4,
                    hover ? 0xFFFFD54F : 0x88FFFFFF);
            g.m_280163_(new net.minecraft.resources.ResourceLocation("eggymod",
                            "textures/cards/" + card.id + ".png"),
                    x, cardY, 0F, 0F, CARD_W, CARD_H, CARD_W, CARD_H);
        }
        String hint = "点击其中一张卡片确认 · 效果只作用于" + CardState.characterName(character)
                + " · Esc 取消";
        drawCentered(g, hint, cardY + CARD_H + 14, 0xFFDDDDDD);
        super.m_88315_(g, mouseX, mouseY, delta);
    }

    @Override
    public boolean m_6375_(double mouseX, double mouseY, int button) {
        if (button == 0) {
            for (int i = 0; i < choices.size(); i++) {
                int x = cardLeft(i);
                if (mouseX >= x && mouseX <= x + CARD_W
                        && mouseY >= cardY && mouseY <= cardY + CARD_H) {
                    CardDefs.Card card = choices.get(i);
                    CardSounds.playSelect();
                    try {
                        Object player = net.minecraft.client.Minecraft.m_91087_().f_91074_;
                        String uuid = CardRefs.uuidOf(player);
                        CardState.choose(uuid, character, card.id);
                        CardSystem.requestConsume(uuid, voucherId);
                        EggyMod.log("card chosen: " + character + " -> " + card.id
                                + " (" + CardState.describe(player) + ")");
                    } catch (Throwable t) {
                        EggyMod.log("card choose failed: " + t);
                    }
                    net.minecraft.client.Minecraft.m_91087_().m_91152_(null);
                    return true;
                }
            }
        }
        return false;
    }
}
