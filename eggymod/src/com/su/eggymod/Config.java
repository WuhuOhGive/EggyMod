package com.su.eggymod;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.Properties;

/**
 * All tunables. Read from {@code config/eggymod.properties} at startup, and written back by the
 * in-game config screen (F9) whenever it closes.
 */
public final class Config {

    // ------------------------------------------------------------------ audio

    public static float volume = 0.85f;
    public static boolean startSound = true;
    public static boolean loopSound = true;
    public static float startVolume = 1.0f;
    public static float loopVolume = 1.0f;
    public static float jumpVolume = 1.0f;
    public static float hurtVolume = 1.0f;
    public static float hitVolume = 1.0f;

    public static boolean groundOnly = true;
    public static boolean overlapStartLoop = true;
    public static boolean jumpEnabled = true;
    public static boolean hurtEnabled = true;
    public static long hurtCooldownMs = 500L;
    public static long jumpSuppressAfterHurtMs = 300L;
    public static long resumeWithoutStartMs = 900L;
    public static double minStep = 0.05;

    /** auto, roll or run. Auto follows the sprint entry of the MmdSkin animations.json. */
    public static String sprintStyle = "auto";

    // ----------------------------------------------------------------- combat

    public static boolean rollCombat = true;
    public static double hitRadius = 0.72;
    public static double hitHeight = 1.35;
    public static double knockbackStrength = 0.7;
    public static long knockbackCooldownMs = 400L;
    /** How far to either side of the rolling direction a bumped entity is thrown, in degrees. */
    public static double knockbackSpreadDegrees = 32.0;
    /** Play a hurt sample every time rolling knocks an entity away. */
    public static boolean hitSound = true;
    /** Keep the player immune while rolling. */
    public static boolean rollImmune = true;
    /** Invulnerability frames written every tick while rolling, 20 is the vanilla maximum. */
    public static int rollInvulnerableFrames = 20;

    // ------------------------------------------------------------ swing / misc

    /** Hold handSwinging for the whole swing clip so the item does not snap back on the way in. */
    public static boolean swingHold = true;
    /** How long to hold it, slightly longer than the 0.8 s swing clip. */
    public static long swingHoldMs = 900L;

    /**
     * Stand down while a TACZ gun is in the main hand: no swing hold, and no roll sounds or
     * knockback while the gun is aiming / reloading / being drawn. See {@link TaczCompat}.
     */
    public static boolean taczCompat = true;

    /**
     * Drive MmdSkin's overlay layer so the arm actually holds the gun. Separate from
     * {@code tacz_compat} because a pose that does not suit the model is no reason to give up
     * the sound / knockback hand-off.
     */
    public static boolean taczPose = true;

    /**
     * Extra rotation of the held item about its own axes, in degrees.
     *
     * <p>MmdSkin builds the in-hand transform itself - hand bone matrix, then a fixed
     * {@code rotateX(90°)}, {@code rotateY(180°)}, then a 10x scale - and only after all that
     * hands the stack to the vanilla item renderer. A pose that rotates 右腕 makes the held model
     * inherit the wrist's orientation instead of the arm's, which for a TACZ gun left the barrel
     * pointing at the floor. These three numbers are applied by MmdSkin *after* its own fixed
     * rotation (see {@code ItemRenderHelper.applyConfiguredRotation}), which is exactly the lever
     * for correcting it. Written into the model's {@code model.properties} at runtime, so dragging
     * the sliders retargets the item without a restart.
     *
     * <p>The key is per item id, so what is written here only affects the item in hand. TACZ guns
     * are the case it was added for; items whose orientation was already right are untouched at
     * zero. Nothing in the mechanism is gun-specific.
     *
     * <p>Defaults are the values measured in game on the su00 model, not a guess: X 0 / Y -35 / Z 0
     * puts the TACZ barrel level with the arm. A model with a differently oriented wrist needs its
     * own numbers, which is exactly what the sliders are for.</p>
     */
    public static float itemRotX = 0f;
    public static float itemRotY = -35f;
    public static float itemRotZ = 0f;

    /**
     * Size multiplier for whatever is held. MmdSkin draws held items at {@code 10 * heldItemScale}
     * and keeps that value in its own per-model config ({@code ModelConfigData.heldItemScale}), so
     * this is the model settings screen's knob without leaving the world.
     *
     * <p>It is a model setting, not an item one: a single number covers guns, swords and blocks
     * alike. That is MmdSkin's design, not a leak.</p>
     */
    public static float itemScale = 1.5f;

    /**
     * Hand offset in blocks, baked into the {@code 右腕} position channel of our two clips.
     *
     * <p>MmdSkin's item renderer applies no translate of its own, so the only place a shift can
     * live is the clip: the bone's position moves the hand, and whatever is held travels with it.
     * Values settle for {@code OFFSET_SETTLE_TICKS} before the files are rewritten, and the
     * animation library is invalidated afterwards so MmdSkin reads the new position back.</p>
     *
     * <p>Applies to every held item while our overlay clip is the one playing, which today means
     * the TACZ hold and aim poses.</p>
     */
    public static float itemOffX = 0f;
    public static float itemOffY = 0f;
    public static float itemOffZ = 0f;

    /** Chat-log spam from the combat loop; the startup "ready" line is always printed. */
    public static boolean debugLog = true;

    /**
     * Default GLFW key for the key binding, F9 (298). Only the default: once registered, the key
     * lives in the key binding list and options.txt, so rebinding there wins. 0 disables the
     * binding entirely (the raw-poll fallback then does nothing either).
     */
    public static int openKey = 298;

    private static final File FILE = resolveConfigFile();

    /** Legacy config folder/file used before the mod was renamed to EggYMod (2.1.2). */
    static File configDir() {
        File dir = new File("config", "eggymod");
        File legacy = new File("config", "eggmod");
        if (!dir.isDirectory() && legacy.isDirectory()) {
            if (legacy.renameTo(dir)) {
                return dir;
            }
            return legacy;
        }
        return dir;
    }

    /** Moves config/eggmod.properties to config/eggymod.properties once, if the new file is absent. */
    private static File resolveConfigFile() {
        configDir();
        File file = new File("config", "eggymod.properties");
        if (!file.isFile()) {
            File legacy = new File("config", "eggmod.properties");
            if (legacy.isFile()) {
                try {
                    java.nio.file.Files.move(legacy.toPath(), file.toPath());
                } catch (Throwable ignored) {
                    try {
                        java.nio.file.Files.copy(legacy.toPath(), file.toPath());
                    } catch (Throwable ignored2) {
                    }
                }
            }
        }
        return file;
    }

    /**
     * Marker for the config layout, not for the file's age. Bumped whenever this version would
     * read a stored value differently - a number that changed meaning, or a key that changed name
     * - so {@link #load()} can migrate it instead of applying an old value to a new purpose.
     */
    private static final String REV_KEY = "cfg_rev";
    private static final int CFG_REV = 2;

    private Config() {
    }

    public static void load() {
        if (!FILE.isFile()) {
            return;
        }
        Properties p = new Properties();
        try (InputStream in = new FileInputStream(FILE)) {
            p.load(new java.io.InputStreamReader(in, java.nio.charset.StandardCharsets.UTF_8));
            volume = clamp(Float.parseFloat(p.getProperty("volume", "0.85").trim()), 0f, 1f);
            startSound = bool(p, "start_sound", true);
            loopSound = bool(p, "loop_sound", true);
            startVolume = clamp(Float.parseFloat(p.getProperty("start_volume", "1").trim()), 0f, 1f);
            loopVolume = clamp(Float.parseFloat(p.getProperty("loop_volume", "1").trim()), 0f, 1f);
            jumpVolume = clamp(Float.parseFloat(p.getProperty("jump_volume", "1").trim()), 0f, 1f);
            hurtVolume = clamp(Float.parseFloat(p.getProperty("hurt_volume", "1").trim()), 0f, 1f);
            hitVolume = clamp(Float.parseFloat(p.getProperty("hit_volume", "1").trim()), 0f, 1f);
            groundOnly = bool(p, "ground_only", true);
            overlapStartLoop = bool(p, "overlap_start_loop", true);
            jumpEnabled = bool(p, "jump_sound", true);
            hurtEnabled = bool(p, "hurt_sound", true);
            hurtCooldownMs = positive(p, "hurt_cooldown_ms", 500L);
            jumpSuppressAfterHurtMs = positive(p, "jump_suppress_after_hurt_ms", 300L);
            resumeWithoutStartMs = positive(p, "resume_without_start_ms", 900L);
            minStep = Double.parseDouble(p.getProperty("min_step_per_tick", "0.05").trim());
            sprintStyle = p.getProperty("sprint_style", "auto").trim();
            rollCombat = bool(p, "roll_combat", true);
            hitRadius = Double.parseDouble(p.getProperty("hit_radius", "0.72").trim());
            hitHeight = Double.parseDouble(p.getProperty("hit_height", "1.35").trim());
            knockbackStrength = Double.parseDouble(p.getProperty("knockback_strength", "0.7").trim());
            knockbackCooldownMs = positive(p, "knockback_cooldown_ms", 400L);
            knockbackSpreadDegrees = Math.max(0.0, Math.min(80.0,
                    Double.parseDouble(p.getProperty("knockback_spread_degrees", "32").trim())));
            hitSound = bool(p, "hit_sound", true);
            rollImmune = bool(p, "roll_immune", true);
            rollInvulnerableFrames = (int) Math.max(11L,
                    Math.min(20L, Long.parseLong(p.getProperty("roll_invulnerable_frames", "20").trim())));
            swingHold = bool(p, "swing_hold", true);
            swingHoldMs = positive(p, "swing_hold_ms", 900L);
            taczCompat = bool(p, "tacz_compat", true);
            taczPose = bool(p, "tacz_pose", true);
            // Revision 2 renamed these keys from tacz_gun_* to item_*: they were never about guns,
            // they are how the model carries whatever sits in the hand.
            int rev = rev(p);
            String held = rev < 2 ? "tacz_gun_" : "item_";
            itemRotX = angle(p, held + "rot_x", 0f);
            itemRotY = angle(p, held + "rot_y", -35f);
            itemRotZ = angle(p, held + "rot_z", 0f);
            itemScale = clamp(Float.parseFloat(p.getProperty(held + "scale", "1.5").trim()),
                    0.2f, 3.0f);
            itemOffX = offset(p, held + "off_x");
            itemOffY = offset(p, held + "off_y");
            itemOffZ = offset(p, held + "off_z");
            // Revision 1: these three used to shift the gun inside the hand and now push the
            // wrist bone, so an older file's numbers mean something else and are dropped.
            if (rev < 1) {
                itemOffX = 0f;
                itemOffY = 0f;
                itemOffZ = 0f;
            }
            debugLog = bool(p, "debug_log", true);
            openKey = Integer.parseInt(p.getProperty("open_key", "298").trim());
        } catch (Throwable t) {
            EggYMod.log("config ignored: " + t);
        }
    }

    /** Writes every key back, so the file always reflects what the screen shows. */
    /**
     * Writes every key back, grouped and commented, so the file stays readable when a player
     * edits it by hand instead of using the F9 screen.
     */
    public static void save() {
        StringBuilder sb = new StringBuilder();
        sb.append("# 蛋仔模组 / EggYMod\n");
        sb.append("# 关闭设置界面（F9）时整份重写；手改同样有效，重开游戏生效\n");
        put(sb, REV_KEY, CFG_REV);
        sb.append('\n');

        sb.append("# ---------------- 音效 ----------------\n");
        put(sb, "volume", volume);
        put(sb, "start_sound", startSound);
        put(sb, "start_volume", startVolume);
        put(sb, "loop_sound", loopSound);
        put(sb, "loop_volume", loopVolume);
        put(sb, "jump_sound", jumpEnabled);
        put(sb, "jump_volume", jumpVolume);
        put(sb, "hurt_sound", hurtEnabled);
        put(sb, "hurt_volume", hurtVolume);
        put(sb, "hit_sound", hitSound);
        put(sb, "hit_volume", hitVolume);
        put(sb, "overlap_start_loop", overlapStartLoop);
        put(sb, "ground_only", groundOnly);
        put(sb, "min_step_per_tick", minStep);
        put(sb, "hurt_cooldown_ms", hurtCooldownMs);
        put(sb, "jump_suppress_after_hurt_ms", jumpSuppressAfterHurtMs);
        put(sb, "resume_without_start_ms", resumeWithoutStartMs);

        sb.append("\n# ---------------- 滚动 / 动画 ----------------\n");
        put(sb, "sprint_style", sprintStyle);
        put(sb, "swing_hold", swingHold);
        put(sb, "swing_hold_ms", swingHoldMs);
        put(sb, "tacz_compat", taczCompat);
        put(sb, "tacz_pose", taczPose);
        put(sb, "item_rot_x", itemRotX);
        put(sb, "item_rot_y", itemRotY);
        put(sb, "item_rot_z", itemRotZ);
        put(sb, "item_scale", itemScale);
        put(sb, "item_off_x", itemOffX);
        put(sb, "item_off_y", itemOffY);
        put(sb, "item_off_z", itemOffZ);
        put(sb, "debug_log", debugLog);
        put(sb, "open_key", openKey);

        sb.append("\n# ---------------- 碰撞 / 免伤 ----------------\n");
        put(sb, "roll_combat", rollCombat);
        put(sb, "knockback_strength", knockbackStrength);
        put(sb, "knockback_spread_degrees", knockbackSpreadDegrees);
        put(sb, "knockback_cooldown_ms", knockbackCooldownMs);
        put(sb, "hit_radius", hitRadius);
        put(sb, "hit_height", hitHeight);
        put(sb, "roll_immune", rollImmune);
        put(sb, "roll_invulnerable_frames", rollInvulnerableFrames);

        try {
            File dir = FILE.getParentFile();
            if (dir != null && !dir.isDirectory()) {
                dir.mkdirs();
            }
            java.nio.file.Files.write(FILE.toPath(),
                    sb.toString().getBytes(java.nio.charset.StandardCharsets.UTF_8));
        } catch (Throwable t) {
            EggYMod.log("cannot write config: " + t);
        }
    }

    private static void put(StringBuilder sb, String key, Object value) {
        String text = value instanceof Double ? num((Double) value)
                : value instanceof Float ? num((Float) value)
                : String.valueOf(value);
        sb.append(key).append('=').append(text).append('\n');
    }

    /** Back to the values the mod ships with, in memory only. */
    public static void reset() {
        volume = 0.85f;
        startSound = true;
        loopSound = true;
        startVolume = 1.0f;
        loopVolume = 1.0f;
        jumpVolume = 1.0f;
        hurtVolume = 1.0f;
        hitVolume = 1.0f;
        groundOnly = true;
        overlapStartLoop = true;
        jumpEnabled = true;
        hurtEnabled = true;
        hurtCooldownMs = 500L;
        jumpSuppressAfterHurtMs = 300L;
        resumeWithoutStartMs = 900L;
        minStep = 0.05;
        sprintStyle = "auto";
        rollCombat = true;
        hitRadius = 0.72;
        hitHeight = 1.35;
        knockbackStrength = 0.7;
        knockbackCooldownMs = 400L;
        knockbackSpreadDegrees = 32.0;
        hitSound = true;
        rollImmune = true;
        rollInvulnerableFrames = 20;
        swingHold = true;
        swingHoldMs = 900L;
        taczCompat = true;
        taczPose = true;
        itemRotX = 0f;
        itemRotY = -35f;
        itemRotZ = 0f;
        itemScale = 1.5f;
        itemOffX = 0f;
        itemOffY = 0f;
        itemOffZ = 0f;
        debugLog = true;
        openKey = 298;
    }

    /** Trims the float noise: 0.85f must be written as 0.85, not 0.8500000238418579. */
    private static String num(double value) {
        double rounded = Math.round(value * 10000.0) / 10000.0;
        if (rounded == Math.rint(rounded)) {
            return (long) rounded + ".0";
        }
        return String.valueOf(rounded);
    }

    private static boolean bool(Properties p, String key, boolean fallback) {
        return Boolean.parseBoolean(p.getProperty(key, String.valueOf(fallback)).trim());
    }

    private static long positive(Properties p, String key, long fallback) {
        return Math.max(0L, Long.parseLong(p.getProperty(key, String.valueOf(fallback)).trim()));
    }

    /** A gun angle: degrees, wrapped into a sane range so a typo cannot spin the model. */
    private static float angle(Properties p, String key, float fallback) {
        return clamp(Float.parseFloat(p.getProperty(key, String.valueOf(fallback)).trim()),
                -180f, 180f);
    }

    /** A hand offset in blocks; a whole block in either direction is already absurd. */
    private static float offset(Properties p, String key) {
        return clamp(Float.parseFloat(p.getProperty(key, "0").trim()), -1f, 1f);
    }

    /** The file's revision; a missing or unreadable marker counts as the oldest layout. */
    private static int rev(Properties p) {
        try {
            return Integer.parseInt(p.getProperty(REV_KEY, "0").trim());
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    private static float clamp(float v, float lo, float hi) {
        return v < lo ? lo : (v > hi ? hi : v);
    }
}
