package com.su.eggymod;

import net.fabricmc.api.ClientModInitializer;

import java.lang.reflect.Proxy;

/**
 * 蛋仔模组 / EggyMod - a client-side Fabric mod for Minecraft 1.20.1.
 *
 * <p>Two halves, both driven by the same question: is the sprint animation the rolling one?</p>
 *
 * <ul>
 *   <li>audio: rolling start/loop, jump and hurt samples, played through Java Sound so no
 *       resource pack or sound event is involved</li>
 *   <li>rolling combat: while rolling, nearby living entities are knocked back (never damaged)
 *       and the player is immune to damage - implemented on the integrated server, so it only
 *       works in single player</li>
 * </ul>
 *
 * <p>When the sprint animation is a plain run, all rolling audio and all rolling combat are
 * switched off; jump and hurt samples keep working.</p>
 */
public final class EggyMod implements ClientModInitializer {

    private static final int IDLE = 0;
    private static final int RUNNING = 1;

    private static final Object LOCK = new Object();

    private static int state = IDLE;
    private static boolean startFinished = true;
    private static float level;
    private static double lastX = Double.NaN;
    private static double lastZ = Double.NaN;
    private static volatile long lastTickAt;

    /** Per-player edge detection; reset whenever the player instance changes. */
    private static Object trackedPlayer;
    private static boolean tracked;
    private static boolean wasOnGround;
    private static float lastHealth = Float.NaN;
    private static long lastHurtAt;
    private static long leftGroundAt;
    private static long quietResumeAt;

    private static boolean openKeyDown;

    /** Last (gun held, flags) pair we logged, so the debug log shows transitions only. */
    private static int taczSignature = Integer.MIN_VALUE;

    /** Attack key state as of the previous tick, for press edge detection. */
    private static boolean attackDown;
    private static long lastClickNoteAt;

    @Override
    public void onInitializeClient() {
        // The models (mgd / su00-su02) are packed in this jar; unpack them into
        // 3d-skin/EntityPlayer before MMD Skin scans that folder so one jar is enough.
        String models = BundledModels.install();
        log("models: " + models);
        // MMD Skin is bundled in this jar and has no Fabric entrypoint of its own any more;
        // run its client initializer first so entity renderers, key bindings and the animation
        // runtime exist before the egg-mod binds to them.
        EggyModMain.initBundledClient();
        Config.load();
        CardSystem.init();
        if (!GameRefs.bindClient()) {
            return;
        }
        Sounds.load();
        if (Config.openKey > 0) {
            Keybinds.register(Config.openKey);
        }

        GameRefs.bindServer();
        try {
            registerServerTick();
        } catch (Throwable t) {
            log("server tick event unavailable (" + t + "), rolling combat disabled");
        }

        try {
            registerClientTick();
        } catch (Throwable t) {
            log("client tick event unavailable (" + t + "), falling back to polling");
            startPolling();
        }

        startStallWatchdog();
        log("ready: start=" + Sounds.describe(Sounds.startClip)
                + ", loop=" + Sounds.describe(Sounds.loopClip)
                + ", jump=" + Sounds.describe(Sounds.jumpClip)
                + ", hurt=" + Sounds.hurtSampleCount()
                + ", volume=" + Config.volume
                + ", mmdskin=" + GameRefs.mmdskinVersion()
                + ", style=" + SprintStyle.describe()
                + ", combat=" + (Config.rollCombat && GameRefs.hasServerBindings())
                + ", hitSound=" + Config.hitSound
                + ", swingHold=" + SwingHold.describe()
                + ", tacz=" + TaczCompat.version()
                + (TaczCompat.available() ? "" : " (compat unavailable)")
                + ", " + TaczHold.describe()
                + ", anim=" + AnimHold.probeStatus()
                + ", models=" + models
                + ", key=" + Keybinds.describe());
    }

    // --------------------------------------------------------------- events

    private static void registerClientTick() throws Exception {
        Class<?> events = Class.forName(
                "net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents");
        Object holder = events.getField("END_CLIENT_TICK").get(null);
        Class<?> listenerType = Class.forName(
                "net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents$EndTick");

        Object listener = proxy(listenerType, "EggyModClientTick", args -> {
            if (args != null && args.length > 0) {
                onClientTick(args[0]);
            }
        });
        Class<?> eventType = Class.forName("net.fabricmc.fabric.api.event.Event");
        eventType.getMethod("register", Object.class).invoke(holder, listener);
    }

    private static void registerServerTick() throws Exception {
        Class<?> events = Class.forName(
                "net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents");
        Object holder = events.getField("END_SERVER_TICK").get(null);
        Class<?> listenerType = Class.forName(
                "net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents$EndTick");

        Object listener = proxy(listenerType, "EggyModServerTick", args -> {
            if (args != null && args.length > 0) {
                RollCombat.onServerTick(args[0]);
                DevilCombat.onServerTick(args[0]);
                CardSystem.serverTick(args[0]);
                DxheiCombat.onServerTick(args[0]);
                SuMobaCombat.onServerTick(args[0]);
                DxlanCombat.onServerTick(args[0]);
            }
        });
        Class<?> eventType = Class.forName("net.fabricmc.fabric.api.event.Event");
        eventType.getMethod("register", Object.class).invoke(holder, listener);
    }

    private interface TickAction {
        void run(Object[] args);
    }

    /** Builds a listener instance for a single-method fabric event interface. */
    private static Object proxy(Class<?> listenerType, String name, TickAction action) {
        return Proxy.newProxyInstance(listenerType.getClassLoader(), new Class<?>[]{listenerType},
                (proxy, method, args) -> {
                    switch (method.getName()) {
                        case "onEndTick":
                            action.run(args);
                            return null;
                        case "toString":
                            return name;
                        case "hashCode":
                            return System.identityHashCode(proxy);
                        case "equals":
                            return args != null && args.length > 0 && proxy == args[0];
                        default:
                            return null;
                    }
                });
    }

    // ----------------------------------------------------------- client tick

    /**
     * One debug line per gun-state change - held, aiming, reloading, drawing - instead of one per
     * tick. This is also the only way to see from the log that the compat layer is actually
     * reading TACZ, since the effect itself is "some sounds that should not have played".
     */
    private static void logTacz(Object player) {
        if (!TaczCompat.available()) {
            return;
        }
        boolean gun = TaczCompat.holdingGun(player);
        int flags = TaczCompat.stateFlags(player);
        int signature = (gun ? 1 : 0) | (flags << 1);
        if (signature == taczSignature) {
            return;
        }
        taczSignature = signature;
        EggyMod.debug("tacz " + TaczCompat.describe(flags, gun));
    }

    /**
     * A left click that cannot break a block has only a handful of causes, and the game shows none
     * of them: the click is swallowed before anything happens. Name the one that applies, once per
     * press and only in the debug log, so a "why can't I mine" report answers itself.
     */
    private static void explainClick(Object client, Object player) {
        if (!GameRefs.hasClickBindings()) {
            return;
        }
        boolean down;
        try {
            down = GameRefs.isAttackPressed(client);
        } catch (Throwable t) {
            return;
        }
        boolean rising = down && !attackDown;
        attackDown = down;
        if (!rising || GameRefs.hasScreenOpen(client)) {
            return;
        }
        String why = null;
        try {
            if (!GameRefs.isCursorLocked(client)) {
                why = "cursor is not grabbed";
            } else if (TaczCompat.holdingGun(player)) {
                // TACZ cancels the click on purpose while a gun is out - the left button is the
                // trigger. Holding its own interact key makes it pass the click through.
                why = "gun in hand, TACZ cancels the click";
            } else if (GameRefs.isUsingItem(player)) {
                why = "an item is being used";
            } else if (GameRefs.isRiding(player)) {
                why = "riding an entity";
            }
        } catch (Throwable ignored) {
            return;
        }
        if (why == null) {
            return;
        }
        long now = System.currentTimeMillis();
        if (now - lastClickNoteAt < 1500L) {
            return;
        }
        lastClickNoteAt = now;
        debug("click blocked: " + why + ", hand=" + GameRefs.mainHandKey(player));
    }

    private static void onClientTick(Object client) {
        pollOpenKey(client);
        lastTickAt = System.currentTimeMillis();
        RollCombat.driveFromClient(client);
        try {
            Object player = GameRefs.playerOf(client);
            Object world = GameRefs.worldOf(client);
            if (player == null || world == null) {
                resetPlayerTracking();
                update(false);
                DevilEgg.reset();
                DxheiEgg.reset();
                SuMobaEgg.reset();
                DxlanEgg.reset();
                CardSystem.reset();
                CardState.setActiveCharacter(null, null);
                return;
            }
            if (player != trackedPlayer) {
                trackedPlayer = player;
                resetPlayerTracking();
            }

            CardSystem.tick(client, player);

            // Tick every mode state machine each frame so inactive ones drop their own state when
            // the model changes (e.g. 爆破师MOBA -> 魔鬼蛋 must not leave SuMobaEgg active).
            boolean devilMode = DevilEgg.tick(client, player);
            boolean dxheiMode = DxheiEgg.tick(client, player);
            boolean suMobaMode = SuMobaEgg.tick(client, player);
            boolean dxlanMode = DxlanEgg.tick(client, player);

            if (devilMode) {
                // 魔鬼蛋 mode: the egg-mod jump / hurt voices keep working (the rolling loop
                // stays silent because sprinting is blocked); swing/tacz hold stand down as the
                // held item is neither usable nor drawn; AnimHold drives the devil clips.
                SwingHold.reset();
                boolean onGround = GameRefs.isOnGround(player);
                trackActions(player, onGround);
                AnimHold.tick(player, false);
                update(false);
                DevilCombat.driveFromClient(client);
                return;
            }

            if (dxheiMode) {
                // 蛋小黑 mode: the egg-mod jump / hurt voices keep working (the rolling loop
                // stays silent because sprinting is blocked), and the dxhei voice set speaks on
                // top of them; AnimHold drives the dxhei clips.
                SwingHold.reset();
                boolean onGround = GameRefs.isOnGround(player);
                trackActions(player, onGround);
                AnimHold.tick(player, false);
                update(false);
                DxheiCombat.driveFromClient(client);
                return;
            }

            if (dxlanMode) {
                // 蛋小蓝 mode: the egg-mod jump / hurt voices keep working, the dxlan voice set
                // speaks on top of them; AnimHold drives the floating / one-shot clips and
                // DxlanCombat spawns the cubes, gravity bomb, laser and storm.
                SwingHold.reset();
                boolean onGround = GameRefs.isOnGround(player);
                trackActions(player, onGround);
                AnimHold.tick(player, false);
                update(false);
                DxlanCombat.driveFromClient(client);
                return;
            }

            if (suMobaMode) {
                // MOBA 爆破师 mode: egg-mod jump/hurt voices keep working, AnimHold drives the
                // moba_* clips (throws / sprint / locomotion; sprint follows vanilla) and
                // SuMobaCombat spawns the bombs.
                SwingHold.reset();
                boolean onGround = GameRefs.isOnGround(player);
                trackActions(player, onGround);
                AnimHold.tick(player, false);
                update(false);
                SuMobaCombat.driveFromClient(client);
                return;
            }

            boolean gun = TaczCompat.holdingGun(player);
            if (gun) {
                // TACZ swings the hand on every shot; keeping the flag up would freeze the arm
                // in the swing pose, so the hold stands down entirely.
                SwingHold.reset();
            } else {
                SwingHold.tick(player);
            }
            TaczHold.tick(player);
            logTacz(player);
            explainClick(client, player);

            boolean onGround = GameRefs.isOnGround(player);
            trackActions(player, onGround);
            // A plain run animation must stay silent even though the player is sprinting. A busy
            // gun (aim / reload / draw) also silences rolling: TACZ is about to cancel the sprint.
            boolean rolling = SprintStyle.isRoll() && isRolling(player) && !TaczCompat.blocksRoll(player);
            AnimHold.tick(player, rolling);
            update(rolling);
        } catch (Throwable ignored) {
        }
    }

    /**
     * Opens the settings screen on the key binding, or - when the binding could not be registered -
     * by polling the raw key from {@code open_key}.
     */
    private static void pollOpenKey(Object client) {
        boolean down;
        if (Keybinds.available()) {
            down = Keybinds.consume();
        } else {
            if (!GameRefs.hasScreenBindings() || Config.openKey <= 0) {
                return;
            }
            try {
                down = GameRefs.isKeyPressed(client, Config.openKey);
            } catch (Throwable t) {
                return;
            }
        }
        boolean rising = down && !openKeyDown;
        openKeyDown = down;
        if (rising && !GameRefs.hasScreenOpen(client)) {
            openConfigScreen();
        }
    }

    /**
     * Loaded reflectively: if the screen class cannot link (a mapping slipped), the tick loop and
     * every sound keep working instead of dying with a NoClassDefFoundError.
     */
    private static void openConfigScreen() {
        try {
            Class.forName("com.su.eggymod.ConfigScreen").getMethod("open").invoke(null);
        } catch (Throwable t) {
            log("config screen unavailable: " + t);
        }
    }

    /** Baselines the egg-mod jump/hurt tracking again without touching the animation layer. */
    private static void resetActionTracking() {
        tracked = false;
        wasOnGround = false;
        lastHealth = Float.NaN;
        leftGroundAt = 0L;
        quietResumeAt = 0L;
        lastHurtAt = 0L;
        attackDown = false;
    }

    /** Drops all per-player state so a new world, respawn or login does not fire a false edge. */
    private static void resetPlayerTracking() {
        tracked = false;
        wasOnGround = false;
        lastHealth = Float.NaN;
        leftGroundAt = 0L;
        quietResumeAt = 0L;
        lastX = Double.NaN;
        lastZ = Double.NaN;
        SwingHold.reset();
        TaczHold.reset();
        AnimHold.reset();
        attackDown = false;
    }

    /**
     * One-shot sounds that are not tied to rolling: a jump sample when the player leaves the
     * ground upward, and a random hurt sample when their health drops.
     */
    private static void trackActions(Object player, boolean onGround) {
        float health = Float.NaN;
        double velocityY = 0.0;
        try {
            health = GameRefs.getHealth(player);
            velocityY = GameRefs.velocityY(player);
        } catch (Throwable t) {
            return;
        }

        if (!tracked) {
            tracked = true;
            wasOnGround = onGround;
            lastHealth = health;
            return;
        }

        long now = System.currentTimeMillis();

        // Hurt is handled first: knockback pushes velocity.y to about the same value as a jump,
        // so the only reliable way to tell them apart is "we just took damage".
        if (Config.hurtEnabled && !Float.isNaN(health) && !Float.isNaN(lastHealth)
                && health < lastHealth - 0.01f && now - lastHurtAt >= Config.hurtCooldownMs) {
            lastHurtAt = now;
            Sounds.playHurt();
        }
        if (!Float.isNaN(health)) {
            lastHealth = health;
        }
        boolean knockedBack = lastHurtAt > 0 && now - lastHurtAt < Config.jumpSuppressAfterHurtMs;

        if (wasOnGround && !onGround) {
            leftGroundAt = now;
            if (Config.jumpEnabled && !knockedBack && velocityY > 0.08 && !isFlying(player)) {
                Sounds.playFx(Sounds.jumpClip, Config.volume * Config.jumpVolume);
            }
        } else if (!wasOnGround && onGround && leftGroundAt > 0
                && now - leftGroundAt <= Config.resumeWithoutStartMs) {
            // A hop, not a full stop: resume the loop without replaying the start sample.
            quietResumeAt = now;
        }
        wasOnGround = onGround;
    }

    private static boolean isFlying(Object player) {
        try {
            return GameRefs.isFlying(player);
        } catch (Throwable t) {
            return false;
        }
    }

    private static boolean isRolling(Object player) throws Exception {
        if (!GameRefs.isSprinting(player)) {
            lastX = Double.NaN;
            return false;
        }
        if (Config.groundOnly && !GameRefs.isOnGround(player)) {
            lastX = Double.NaN;
            return false;
        }
        double x = GameRefs.getX(player);
        double z = GameRefs.getZ(player);
        boolean moving;
        if (Double.isNaN(lastX)) {
            moving = true;
        } else {
            moving = Math.hypot(x - lastX, z - lastZ) >= Config.minStep;
        }
        lastX = x;
        lastZ = z;
        return moving;
    }

    // ----------------------------------------------------------- audio state

    private static void update(boolean rolling) {
        if (Sounds.loopClip == null && Sounds.startClip == null) {
            return;
        }
        synchronized (LOCK) {
            if (!rolling) {
                if (state == IDLE) {
                    return;
                }
                level -= 0.15f;
                if (level <= 0f) {
                    level = 0f;
                    Sounds.haltRolling();
                    state = IDLE;
                    Sounds.silence();
                    return;
                }
                Sounds.applyGain(level);
                return;
            }

            if (state == IDLE) {
                level = 1f;
                state = RUNNING;
                Sounds.applyGain(level);
                boolean quickResume = quietResumeAt > 0
                        && System.currentTimeMillis() - quietResumeAt < 250L;
                quietResumeAt = 0L;
                boolean withStart = Config.startSound && !quickResume && Sounds.startClip != null;
                if (withStart) {
                    Sounds.playOnce(Sounds.startClip);
                }
                // Both samples start on the same tick. Waiting for the start sample to end
                // left an audible seam, because the loop always restarts from frame 0.
                if (Config.loopSound && (!withStart || Config.overlapStartLoop)) {
                    startFinished = true;
                    Sounds.playLoop(Sounds.loopClip);
                } else {
                    startFinished = !withStart;
                }
            } else if (!startFinished) {
                if (Sounds.nearEnd(Sounds.startClip)) {
                    startFinished = true;
                    if (Config.loopSound) {
                        Sounds.playLoop(Sounds.loopClip);
                    }
                }
            } else if (Config.loopSound && Sounds.loopClip != null && !Sounds.loopClip.isRunning()) {
                Sounds.playLoop(Sounds.loopClip);
            }

            if (level < 1f) {
                level = Math.min(1f, level + 0.2f);
            }
            Sounds.applyGain(level);
        }
    }

    // ---------------------------------------------------------------- misc

    /**
     * Last resort when the fabric-api tick event cannot be registered: poll the client on a
     * background thread. Reading simple getters off-thread is safe enough for this purpose.
     */
    private static void startPolling() {
        Thread thread = new Thread(() -> {
            while (true) {
                try {
                    Thread.sleep(60L);
                } catch (InterruptedException e) {
                    return;
                }
                try {
                    Object client = GameRefs.newClient();
                    if (client != null) {
                        onClientTick(client);
                    }
                } catch (Throwable ignored) {
                }
            }
        }, "eggymod-poll");
        thread.setDaemon(true);
        thread.start();
    }

    /**
     * Single player pauses stop the client tick loop, which would leave the loop sample
     * playing forever. Kill the sound if no tick has arrived for a while.
     */
    private static void startStallWatchdog() {
        Thread thread = new Thread(() -> {
            while (true) {
                try {
                    Thread.sleep(200L);
                } catch (InterruptedException e) {
                    return;
                }
                if (state != IDLE && System.currentTimeMillis() - lastTickAt > 800L) {
                    synchronized (LOCK) {
                        Sounds.haltRolling();
                        level = 0f;
                        state = IDLE;
                        Sounds.silence();
                    }
                }
            }
        }, "eggymod-watchdog");
        thread.setDaemon(true);
        thread.start();
    }

    static void log(String message) {
        System.out.println("[EggyMod] " + message);
    }

    /** Same sink, but silenced by the debug_log switch in the config screen. */
    static void debug(String message) {
        if (Config.debugLog) {
            System.out.println("[EggyMod] " + message);
        }
    }
}
