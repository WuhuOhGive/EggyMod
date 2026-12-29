package com.su.eggymod;

import net.minecraft.class_1657;
import net.minecraft.class_1702;
import net.minecraft.class_310;

/**
 * MOBA 模式: the state of an 蛋仔 character that disables the hotbar, block breaking/placing,
 * interaction, sneaking and rolling - 魔鬼蛋 (mgd), 蛋小黑 (dxhei) and the MOBA 爆破师 model
 * skins (su00moba / su01moba / su02moba) are in it by their model alone; the original 爆破师
 * skins stay ordinary characters. 爆破师 MOBA does not restrict sprinting. Chosen cards only
 * take effect in MOBA mode, and hunger is pinned full.
 */
public final class MobaMode {

    private static final int FULL_FOOD = 20;
    private static final float FULL_SATURATION = 20.0F;

    private MobaMode() {
    }

    /** True when the given player (local or server-side) is currently in MOBA mode. */
    public static boolean activeFor(Object player) {
        if (player == null) {
            return false;
        }
        try {
            String character = CardState.activeCharacter(CardRefs.uuidOf(player));
            if (character == null) {
                return false;
            }
            if (CardState.CHAR_MGD.equals(character) || CardState.CHAR_DXHEI.equals(character)
                    || CardState.CHAR_DXLAN.equals(character)) {
                return true;
            }
            return CardState.CHAR_SU.equals(character) && SuMobaEgg.activeFor(player);
        } catch (Throwable t) {
            return false;
        }
    }

    /** True while the local client player is in MOBA mode (used by the HUD mixins). */
    public static boolean hideHungerBar() {
        try {
            class_310 client = class_310.method_1551();
            return client != null && client.field_1724 != null && activeFor(client.field_1724);
        } catch (Throwable t) {
            return false;
        }
    }

    /** Called every tick for a player: pins hunger full while MOBA mode is active. */
    public static void tickPlayer(Object player) {
        if (!activeFor(player)) {
            return;
        }
        try {
            if (!(player instanceof class_1657)) {
                return;
            }
            class_1702 food = ((class_1657) player).method_7344();
            if (food == null) {
                return;
            }
            if (food.method_7586() != FULL_FOOD) {
                food.method_7580(FULL_FOOD);
            }
            if (food.method_7589() < FULL_SATURATION) {
                food.method_7581(FULL_SATURATION);
            }
            if (food.method_35219() != 0.0F) {
                food.method_35218(0.0F);
            }
        } catch (Throwable ignored) {
        }
    }
}
