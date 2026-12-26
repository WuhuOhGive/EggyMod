package com.su.eggymod;

/**
 * "Is the local player holding one of the bomber mod's bombs right now?"
 *
 * <p>Answered from the main-hand item's translation key ({@code item.bomber.bomb} /
 * {@code item.bomber.tracking_bomb}), so the bomber mod itself does not have to be installed or
 * linked against: no bomb items means the answer is always false and everything else in eggymod
 * behaves exactly as before.</p>
 *
 * <p>Also hosts the two enum constants the guard mixins hand back. They are looked up once,
 * reflectively, so a mapping change can never crash the mixin at class load time.</p>
 */
public final class BombItems {

    public static final int NONE = 0;
    /** {@code bomber:bomb} - the ultimate bomb ("大招炸弹"), thrown with {@code moba_skill3}. */
    public static final int BOMB = 1;
    /** {@code bomber:tracking_bomb} - the homing bomb ("跟踪炸弹"), thrown with {@code moba_attack1}. */
    public static final int TRACKING = 2;
    /** {@code bomber:sticky_bomb} - the sticky bomb ("粘性炸弹"), thrown with {@code moba_skill1}. */
    public static final int STICKY = 3;

    private static final String KEY_BOMB = "item.bomber.bomb";
    private static final String KEY_TRACKING = "item.bomber.tracking_bomb";
    private static final String KEY_STICKY = "item.bomber.sticky_bomb";

    /**
     * Kind of bomb whose main-hand {@code interactItem} ran since the last client tick. Written by
     * the interaction mixin (same thread, during {@code doItemUse}) and consumed by
     * {@link AnimHold} at the end of the tick to fire the throw clip once per throw.
     */
    private static int pendingThrow = NONE;

    /** {@code ActionResult.PASS} (net.minecraft.world.InteractionResult.PASS) or null when unavailable. */
    public static final Object PASS = lookup("net.minecraft.world.InteractionResult", "PASS");
    /** {@code Hand.OFF_HAND} (net.minecraft.world.InteractionHand.OFF_HAND) or null when unavailable. */
    public static final Object OFF_HAND = lookup("net.minecraft.world.InteractionHand", "OFF_HAND");

    private BombItems() {
    }

    private static Object lookup(String className, String field) {
        try {
            return Class.forName(className).getField(field).get(null);
        } catch (Throwable t) {
            return null;
        }
    }

    /** Which bomb is in the given player's main hand: {@link #NONE}, {@link #BOMB} or {@link #TRACKING}. */
    public static int kindOf(Object player) {
        if (player == null) {
            return NONE;
        }
        String key = GameRefs.mainHandKey(player);
        if (KEY_TRACKING.equals(key)) {
            return TRACKING;
        }
        if (KEY_STICKY.equals(key)) {
            return STICKY;
        }
        if (KEY_BOMB.equals(key)) {
            return BOMB;
        }
        return NONE;
    }

    public static boolean holding(Object player) {
        return kindOf(player) != NONE;
    }

    /** True while the local player's main hand holds a bomber bomb; false whenever anything is unbound. */
    public static boolean holdingNow() {
        try {
            Object client = GameRefs.newClient();
            if (client == null) {
                return false;
            }
            Object player = GameRefs.playerOf(client);
            return player != null && holding(player);
        } catch (Throwable t) {
            return false;
        }
    }

    /**
     * Called from the main-hand {@code interactItem} path while a bomb is held. While a bomb is in
     * the main hand the only item use that reaches here is the bomb throw itself (block and entity
     * interaction are turned away by the same mixin), so a call that is not on cooldown means one
     * bomb just left the hand. The cooldown check mirrors vanilla's - while the item is cooling
     * down {@code interactItem} returns PASS without calling {@code use}.
     */
    public static void noteMainHandUse() {
        try {
            Object client = GameRefs.newClient();
            Object player = client == null ? null : GameRefs.playerOf(client);
            int kind = kindOf(player);
            if (kind == NONE) {
                return;
            }
            Object item = GameRefs.mainHandItem(player);
            if (GameRefs.isCoolingDown(player, item)) {
                return;
            }
            pendingThrow = kind;
        } catch (Throwable ignored) {
        }
    }

    /** The bomb kind thrown since the last call, then {@link #NONE}. */
    public static int takeThrow() {
        int kind = pendingThrow;
        pendingThrow = NONE;
        return kind;
    }

    public static void clearThrow() {
        pendingThrow = NONE;
    }

    public static boolean isOffHand(Object hand) {
        return hand != null && OFF_HAND != null && hand == OFF_HAND;
    }

    /**
     * True only for the swap-off-hand key binding ({@code F}) while a bomb is held, so the key
     * mixin does not disturb any other key that shares {@code KeyBinding.wasPressed()}.
     */
    public static boolean blocksSwapKey(Object keyBinding) {
        try {
            if (keyBinding == null) {
                return false;
            }
            Object client = GameRefs.newClient();
            if (client == null) {
                return false;
            }
            Object swapKey = GameRefs.swapHandsKey(client);
            if (swapKey == null || swapKey != keyBinding) {
                return false;
            }
            Object player = GameRefs.playerOf(client);
            return player != null && holding(player);
        } catch (Throwable t) {
            return false;
        }
    }
}
