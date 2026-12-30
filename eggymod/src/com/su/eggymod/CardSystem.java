package com.su.eggymod;

import java.util.Random;

/**
 * Client-side trigger for the 选卡 system: holding a crafted card voucher while switching to one
 * of the 蛋仔 characters pops up three same-quality cards to choose from.
 */
public final class CardSystem {

    private static String lastCharacter;
    private static String pendingCharacter;
    private static String pendingVoucher;
    private static int pendingPool = -1;
    private static final java.util.Queue<String[]> CONSUME_REQUESTS = new java.util.concurrent.ConcurrentLinkedQueue<>();
    private static boolean hooksInstalled;
    /** GLFW key code for "=" - opens the 属性界面. */
    private static final int STATS_KEY = 61;
    private static boolean statsKeyDown;
    private static volatile String clientUuid;
    private static volatile String clientCharacter;

    private CardSystem() {
    }

    public static void init() {
        CardState.load();
        installHooks();
        EggyMod.log("cards ready: " + CardDefs.all().size() + " definitions");
    }

    private static void installHooks() {
        if (hooksInstalled) {
            return;
        }
        hooksInstalled = true;
        try {
            ClassLoader loader = CardSystem.class.getClassLoader();
            Class<?> hooks = Class.forName("com.su.bomber.DxheiHooks");
            hooks.getField("ult").set(null,
                    (java.util.function.Consumer<Object>) player ->
                            CardState.onUlt(player, System.currentTimeMillis()));
            try {
                Class<?> formulaType = Class.forName("com.su.bomber.DxheiHooks$Formula");
                Object proxy = java.lang.reflect.Proxy.newProxyInstance(loader,
                        new Class<?>[]{formulaType}, (p, method, args) -> {
                            if ("apply".equals(method.getName()) && args != null && args.length == 4) {
                                return CardState.skillDamageIfCard(args[0],
                                        ((Number) args[1]).floatValue(),
                                        ((Number) args[2]).floatValue(),
                                        Boolean.TRUE.equals(args[3]));
                            }
                            return null;
                        });
                hooks.getField("formula").set(null, proxy);
            } catch (Throwable t) {
                EggyMod.log("card formula hook failed: " + t);
            }
            try {
                Class<?> spellType = Class.forName("com.su.bomber.DxheiHooks$SpellFormula");
                Object proxy = java.lang.reflect.Proxy.newProxyInstance(loader,
                        new Class<?>[]{spellType}, (p, method, args) -> {
                            if ("apply".equals(method.getName()) && args != null && args.length == 4) {
                                return CardState.skillSpellDamageIfCard(args[0],
                                        ((Number) args[1]).floatValue(),
                                        ((Number) args[2]).floatValue(),
                                        Boolean.TRUE.equals(args[3]));
                            }
                            return null;
                        });
                hooks.getField("spell").set(null, proxy);
            } catch (Throwable t) {
                EggyMod.log("card spell formula hook failed: " + t);
            }
            try {
                hooks.getField("sticky").set(null,
                        (java.util.function.BiConsumer<Object, Integer>) (player, delta) ->
                                CardState.onStickyChanged(player, delta == null ? 0 : delta));
            } catch (Throwable t) {
                EggyMod.log("card sticky hook failed: " + t);
            }
            try {
                Class<?> dxlanType = Class.forName("com.su.bomber.DxheiHooks$DxlanCheck");
                Object proxy = java.lang.reflect.Proxy.newProxyInstance(loader,
                        new Class<?>[]{dxlanType}, (p, method, args) -> {
                            if ("test".equals(method.getName()) && args != null && args.length == 1) {
                                String uuid = CardRefs.uuidOf(args[0]);
                                return CardState.CHAR_DXLAN.equals(CardState.activeCharacter(uuid));
                            }
                            return Boolean.FALSE;
                        });
                hooks.getField("dxlan").set(null, proxy);
            } catch (Throwable t) {
                EggyMod.log("card dxlan hook failed: " + t);
            }
        } catch (Throwable t) {
            EggyMod.log("card ult hook failed: " + t);
        }
    }

    public static void reset() {
        lastCharacter = null;
        pendingCharacter = null;
        pendingVoucher = null;
        pendingPool = -1;
        CONSUME_REQUESTS.clear();
        statsKeyDown = false;
        clientUuid = null;
        clientCharacter = null;
        NormalAttack.reset();
        DamagePopups.clear();
    }

    public static String currentUuid() {
        return clientUuid;
    }

    public static String currentCharacter() {
        return clientCharacter;
    }

    /**
     * Called once per client tick before any character shortcut returns. Switching to one of the
     * 蛋仔 characters while holding a voucher schedules a draw; if MmdSkin's selector GUI is still
     * open at that moment, the draw waits until that screen is closed instead of being lost.
     */
    public static void tick(Object client, Object player) {
        long now = System.currentTimeMillis();
        String folder = AnimHold.currentModelFolder(player);
        String character = CardState.characterOfFolder(folder);
        String uuid = CardRefs.uuidOf(player);
        CardState.setActiveCharacter(uuid, character);
        clientUuid = uuid;
        clientCharacter = character;

        // "=" opens the current character's stat sheet.
        boolean statsKey = false;
        try {
            statsKey = GameRefs.isKeyPressed(client, STATS_KEY);
        } catch (Throwable ignored) {
        }
        boolean statsRising = statsKey && !statsKeyDown;
        statsKeyDown = statsKey;
        if (statsRising && !GameRefs.hasScreenOpen(client)) {
            HudBridge.openStatsScreen();
        }

        if (character != null && !character.equals(lastCharacter)) {
            String held = GameRefs.mainHandKey(player);
            int pool = CardDefs.poolOfVoucher(held);
            if (pool >= 0) {
                pendingCharacter = character;
                pendingVoucher = held;
                pendingPool = pool;
            }
        }
        lastCharacter = character;

        if (pendingPool >= 0 && pendingCharacter != null) {
            try {
                if (!GameRefs.hasScreenOpen(client)) {
                    // Only show when the player is still on that character.
                    if (pendingCharacter.equals(character)) {
                        CardSelectScreen.show(pendingCharacter, pendingVoucher,
                                CardDefs.drawThree(pendingPool, new Random()));
                        EggyMod.log("card draw: " + pendingCharacter + " pool=" + pendingPool
                                + " held=" + pendingVoucher);
                    }
                    pendingPool = -1;
                    pendingCharacter = null;
                    pendingVoucher = null;
                }
            } catch (Throwable t) {
                EggyMod.log("card draw failed: " + t);
                pendingPool = -1;
                pendingCharacter = null;
                pendingVoucher = null;
            }
        }
        CardState.tick(player, character, now);
        // MOBA mode pins hunger full (and the HUD hides the bar); done after the character map update.
        MobaMode.tickPlayer(player);
    }

    public static void serverTick(Object server) {
        long now = System.currentTimeMillis();
        java.util.List<Object> players = new java.util.ArrayList<>();
        for (Object p : GameRefs.getPlayerList(server)) {
            players.add(p);
        }
        NormalAttack.serverTick(server, now);
        String[] req;
        while ((req = CONSUME_REQUESTS.poll()) != null) {
            for (Object p : players) {
                if (req[0].equals(CardRefs.uuidOf(p))) {
                    CardRefs.consumeVoucher(p, req[1]);
                    break;
                }
            }
        }
        for (Object p : players) {
            String uuid = CardRefs.uuidOf(p);
            if (uuid == null) {
                continue;
            }
            CardState.tick(p, CardState.activeCharacter(uuid), now);
            MobaMode.tickPlayer(p);
        }
    }

    /** Queued from the card screen so the server side removes one voucher from the real inventory. */
    public static void requestConsume(String uuid, String voucherId) {
        if (uuid != null && voucherId != null) {
            CONSUME_REQUESTS.offer(new String[]{uuid, voucherId});
        }
    }

}
