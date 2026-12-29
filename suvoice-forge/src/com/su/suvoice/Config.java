package com.su.suvoice;

import java.io.File;
import java.io.FileInputStream;
import java.io.InputStream;
import java.util.Properties;

/**
 * Tunables for every voice set, read from {@code config/suvoice.properties} at startup and written
 * back by the settings screen (F10) whenever it closes.
 *
 * <p>Four triggers, each with its own numbers:</p>
 *
 * <ul>
 *   <li><b>jump</b> - three common takes and two rarer ones ({@code enabled}, {@code volume},
 *       {@code normal_chance}, {@code rare_chance}, {@code cooldown_ms})</li>
 *   <li><b>roll</b> - two common takes and one rarer one ({@code roll_*}), fired once when a
 *       sprint starts</li>
 *   <li><b>hurt</b> - three takes, one plain chance and no rare split ({@code hurt_*}), fired
 *       when the player's health drops</li>
 *   <li><b>hit</b> - three takes, one plain chance ({@code hit_*}), fired when a roll bangs into
 *       a living thing</li>
 * </ul>
 *
 * <p>Within a pool pair the rare one wins the roll because it is meant to stay a surprise. See
 * {@link Sounds#onJump()}, {@link Sounds#onRoll()}, {@link Sounds#onHurt()} and
 * {@link Sounds#onHit()}.</p>
 *
 * <p>The jump keys keep their names from the first release, so an existing file stays valid; the
 * roll keys are new in {@code cfg_rev} 2, the hurt ones in 3, the hit ones in 5, and
 * {@code cfg_rev} 4 only widened the volume range to 200%, so old files load unchanged.</p>
 */
public final class Config {

    /**
     * Volume sliders run to 200%. 1.0 is the sample exactly as recorded; above that the sound is
     * amplified in software (the platform gain control stops at 0 dB, i.e. 100%), see
     * {@code Sounds.BOOST}.
     */
    public static final float VOLUME_MAX = 2.0f;

    // ------------------------------------------------------------------ jump

    /** Both jump pools off in one switch; the volume slider still applies when it is on. */
    public static boolean enabled = true;

    /** Jump master volume, linear 0..{@link #VOLUME_MAX}. */
    public static float volume = 0.9f;

    /** Chance per jump of playing a sample from the common pool (0..1). */
    public static float normalChance = 0.35f;

    /** Chance per jump of playing a sample from the rare pool (0..1). Takes precedence. */
    public static float rareChance = 0.08f;

    /**
     * Minimum gap between two jump voices, in milliseconds. The overlap guard already stops one
     * sample from cutting into the next, but a player bunny-hopping would otherwise hear a voice
     * on nearly every hop.
     */
    public static long cooldownMs = 120L;

    // ------------------------------------------------------------------ roll

    /** Both roll pools off in one switch. */
    public static boolean rollEnabled = true;

    /** Roll master volume, linear 0..{@link #VOLUME_MAX}, independent of the jump one. */
    public static float rollVolume = 0.8f;

    /** Chance that starting a sprint speaks at all, common pool share (0..1). */
    public static float rollNormalChance = 0.30f;

    /** Chance that starting a sprint takes the rare pool (0..1). Takes precedence. */
    public static float rollRareChance = 0.06f;

    /**
     * Minimum gap between two roll voices. Larger than the jump one on purpose: a player who taps
     * sprint repeatedly would otherwise hear a take every time the flag flips.
     */
    public static long rollCooldownMs = 400L;

    // ------------------------------------------------------------------ hurt

    /** All three hurt takes off in one switch. */
    public static boolean hurtEnabled = true;

    /** Hurt master volume, linear 0..{@link #VOLUME_MAX}, independent of the other two. */
    public static float hurtVolume = 0.85f;

    /**
     * Chance per hit of speaking (0..1). One pool of three takes, so there is no rare split here -
     * just how often 苏 reacts when the health bar drops.
     */
    public static float hurtChance = 0.5f;

    /**
     * Minimum gap between two hurt voices. Shorter than the roll one on purpose: damage comes in
     * bursts, and a hit that lands inside the gap would otherwise be swallowed even when the roll
     * would have spoken.
     */
    public static long hurtCooldownMs = 300L;

    // ------------------------------------------------------------------- hit

    /** All three hit takes off in one switch. */
    public static boolean hitEnabled = true;

    /** Hit master volume, linear 0..{@link #VOLUME_MAX}, independent of the other three. */
    public static float hitVolume = 0.9f;

    /**
     * Chance per bump of speaking (0..1). One pool of three takes, like the hurt set: the roll
     * already announces itself, so this is only about how often 苏 reacts to the collision.
     */
    public static float hitChance = 0.6f;

    /**
     * Minimum gap between two hit voices, in milliseconds. Like the hurt set this is global rather
     * than per target: the overlap guard already stops the same collision from speaking twice, and
     * a roll that keeps ploughing through a crowd should not machine-gun the takes.
     */
    public static long hitCooldownMs = 600L;

    // ---------------------------------------------------------------- shared

    /**
     * Only speak for real jumps, not for every way of leaving the ground. With this on, being
     * knocked into the air and stepping off a ledge stay silent; it is the vanilla jump input
     * being held that decides.
     */
    public static boolean jumpKeyOnly = true;

    // ---------------------------------------------------------------- devil egg
    // 魔鬼蛋语音 / Devil Egg voices: five groups, each its own switch and volume. Every trigger
    // fires unconditionally (no chance roll), so there are no chance or cooldown keys here.

    /** 魔鬼蛋跳跃 4 句. */
    public static boolean devilJumpEnabled = true;
    public static float devilJumpVolume = 1.0f;

    /** 魔鬼蛋受伤 6 句. */
    public static boolean devilHurtEnabled = true;
    public static float devilHurtVolume = 1.0f;

    /** 右勾拳语音 5 句 + 攻击音效. */
    public static boolean devilAttackEnabled = true;
    public static float devilAttackVolume = 1.0f;

    /** 击中音效: on every right hook / skill hit that damages a creature. */
    public static boolean devilHitEnabled = true;
    public static float devilHitVolume = 1.0f;

    /** 三头肌冲锋 / 过肩摔 / 炮拳 skill voices. */
    public static boolean devilSkillEnabled = true;
    public static float devilSkillVolume = 1.0f;

    // ---------------------------------------------------------------- dxhei
    // 蛋小黑语音 / Dxhei voices: four groups, each its own switch and volume. Jump / attack /
    // skill voices roll a fixed chance, hurt always plays.

    /** 蛋小黑跳跃 3 句 (66%). */
    public static boolean dxheiJumpEnabled = true;
    public static float dxheiJumpVolume = 1.0f;

    /** 蛋小黑受伤 9 句 (必播). */
    public static boolean dxheiHurtEnabled = true;
    public static float dxheiHurtVolume = 1.0f;

    /** 咸鱼棒: attack voice 2 句 (36%) + swing / hit effects. */
    public static boolean dxheiAttackEnabled = true;
    public static float dxheiAttackVolume = 1.0f;

    /** 技能1 投掷咸鱼 / 技能2 隐身 / 技能3 惊吓箱 voices + effects. */
    public static boolean dxheiSkillEnabled = true;
    public static float dxheiSkillVolume = 1.0f;

    // ---------------------------------------------------------------- dxlan
    // 蛋小蓝语音 / Dxlan voices: each group has its own switch and volume. Jump / hurt /
    // attack / skill effects always play; the kill voice rolls a 50% chance.

    /** 蛋小蓝跳跃 10 句 (必播). */
    public static boolean dxlanJumpEnabled = true;
    public static float dxlanJumpVolume = 1.0f;

    /** 蛋小蓝受伤 7 句 (必播). */
    public static boolean dxlanHurtEnabled = true;
    public static float dxlanHurtVolume = 1.0f;

    /** 普攻: 数码方块发射 + 击中药效. */
    public static boolean dxlanAttackEnabled = true;
    public static float dxlanAttackVolume = 1.0f;

    /** 技能1 引力炸弹 / 技能2 高能激光 / 技能3 头脑风暴 音效. */
    public static boolean dxlanSkillEnabled = true;
    public static float dxlanSkillVolume = 1.0f;

    /** 击杀语音 2 句 (50%). */
    public static boolean dxlanKillEnabled = true;
    public static float dxlanKillVolume = 1.0f;

    /** Chat-log spam from the tick loop; the startup "ready" line is always printed. */
    public static boolean debugLog = false;

    /**
     * Default GLFW key for the settings screen, F10 (299). Deliberately not F9: the egg mod owns
     * that one and both jars are installed side by side.
     */
    public static int openKey = 299;

    private static final File FILE = new File("config", "suvoice.properties");
    private static final String REV_KEY = "cfg_rev";
    private static final int CFG_REV = 8;

    private Config() {
    }

    public static void load() {
        if (!FILE.isFile()) {
            return;
        }
        Properties p = new Properties();
        try (InputStream in = new FileInputStream(FILE)) {
            p.load(new java.io.InputStreamReader(in, java.nio.charset.StandardCharsets.UTF_8));
            enabled = bool(p, "enabled", true);
            volume = volume(p, "volume", 0.9f);
            normalChance = chance(p, "normal_chance", 0.35f);
            rareChance = chance(p, "rare_chance", 0.08f);
            cooldownMs = Math.max(0L, Long.parseLong(p.getProperty("cooldown_ms", "120").trim()));

            rollEnabled = bool(p, "roll_enabled", true);
            rollVolume = volume(p, "roll_volume", 0.8f);
            rollNormalChance = chance(p, "roll_normal_chance", 0.30f);
            rollRareChance = chance(p, "roll_rare_chance", 0.06f);
            rollCooldownMs = Math.max(0L,
                    Long.parseLong(p.getProperty("roll_cooldown_ms", "400").trim()));

            hurtEnabled = bool(p, "hurt_enabled", true);
            hurtVolume = volume(p, "hurt_volume", 0.85f);
            hurtChance = chance(p, "hurt_chance", 0.5f);
            hurtCooldownMs = Math.max(0L,
                    Long.parseLong(p.getProperty("hurt_cooldown_ms", "300").trim()));

            hitEnabled = bool(p, "hit_enabled", true);
            hitVolume = volume(p, "hit_volume", 0.9f);
            hitChance = chance(p, "hit_chance", 0.6f);
            hitCooldownMs = Math.max(0L,
                    Long.parseLong(p.getProperty("hit_cooldown_ms", "600").trim()));

            devilJumpEnabled = bool(p, "devil_jump_enabled", true);
            devilJumpVolume = volume(p, "devil_jump_volume", 1.0f);
            devilHurtEnabled = bool(p, "devil_hurt_enabled", true);
            devilHurtVolume = volume(p, "devil_hurt_volume", 1.0f);
            devilAttackEnabled = bool(p, "devil_attack_enabled", true);
            devilAttackVolume = volume(p, "devil_attack_volume", 1.0f);
            devilHitEnabled = bool(p, "devil_hit_enabled", true);
            devilHitVolume = volume(p, "devil_hit_volume", 1.0f);
            devilSkillEnabled = bool(p, "devil_skill_enabled", true);
            devilSkillVolume = volume(p, "devil_skill_volume", 1.0f);

            dxheiJumpEnabled = bool(p, "dxhei_jump_enabled", true);
            dxheiJumpVolume = volume(p, "dxhei_jump_volume", 1.0f);
            dxheiHurtEnabled = bool(p, "dxhei_hurt_enabled", true);
            dxheiHurtVolume = volume(p, "dxhei_hurt_volume", 1.0f);
            dxheiAttackEnabled = bool(p, "dxhei_attack_enabled", true);
            dxheiAttackVolume = volume(p, "dxhei_attack_volume", 1.0f);
            dxheiSkillEnabled = bool(p, "dxhei_skill_enabled", true);
            dxheiSkillVolume = volume(p, "dxhei_skill_volume", 1.0f);

            dxlanJumpEnabled = bool(p, "dxlan_jump_enabled", true);
            dxlanJumpVolume = volume(p, "dxlan_jump_volume", 1.0f);
            dxlanHurtEnabled = bool(p, "dxlan_hurt_enabled", true);
            dxlanHurtVolume = volume(p, "dxlan_hurt_volume", 1.0f);
            dxlanAttackEnabled = bool(p, "dxlan_attack_enabled", true);
            dxlanAttackVolume = volume(p, "dxlan_attack_volume", 1.0f);
            dxlanSkillEnabled = bool(p, "dxlan_skill_enabled", true);
            dxlanSkillVolume = volume(p, "dxlan_skill_volume", 1.0f);
            dxlanKillEnabled = bool(p, "dxlan_kill_enabled", true);
            dxlanKillVolume = volume(p, "dxlan_kill_volume", 1.0f);

            jumpKeyOnly = bool(p, "jump_key_only", true);
            debugLog = bool(p, "debug_log", false);
            openKey = Integer.parseInt(p.getProperty("open_key", "299").trim());
        } catch (Throwable t) {
            SuVoice.log("config ignored: " + t);
        }
    }

    /** Writes every key back, grouped, so hand edits stay readable. */
    public static void save() {
        StringBuilder sb = new StringBuilder();
        sb.append("# 语音设置 / Su Voice & Devil Egg Voice\n");
        sb.append("# 关闭设置界面（F10）时整份重写；手改同样有效，重开游戏生效\n");
        sb.append("# 跳跃语音用 enabled/volume/normal_chance/rare_chance，滚动语音用 roll_* 前缀\n");
        sb.append("# 受伤语音用 hurt_* 前缀，只有一个概率（三句随机，不分稀有组）\n");
        sb.append("# 撞击语音用 hit_* 前缀，滚动撞到生物时触发，同样只有一个概率\n");
        sb.append("# 魔鬼蛋语音用 devil_* 前缀：跳跃/受伤/右勾拳/命中/技能，各有开关和音量，必播无概率\n");
        sb.append("# 蛋小黑语音用 dxhei_* 前缀：跳跃/受伤/咸鱼棒/技能，各有开关和音量\n");
        sb.append("# 蛋小蓝语音用 dxlan_* 前缀：跳跃/受伤/普攻/技能/击杀，各有开关和音量\n");
        sb.append("# 音量是线性的：1.0 = 原始录音，最大 2.0 = 200%（软件放大）\n");
        put(sb, REV_KEY, CFG_REV);
        sb.append('\n');

        sb.append("# ---------------- 跳跃语音 ----------------\n");
        put(sb, "enabled", enabled);
        put(sb, "volume", volume);
        put(sb, "normal_chance", normalChance);
        put(sb, "rare_chance", rareChance);
        put(sb, "cooldown_ms", cooldownMs);
        put(sb, "jump_key_only", jumpKeyOnly);
        sb.append('\n');

        sb.append("# ---------------- 滚动语音 ----------------\n");
        put(sb, "roll_enabled", rollEnabled);
        put(sb, "roll_volume", rollVolume);
        put(sb, "roll_normal_chance", rollNormalChance);
        put(sb, "roll_rare_chance", rollRareChance);
        put(sb, "roll_cooldown_ms", rollCooldownMs);
        sb.append('\n');

        sb.append("# ---------------- 受伤语音 ----------------\n");
        put(sb, "hurt_enabled", hurtEnabled);
        put(sb, "hurt_volume", hurtVolume);
        put(sb, "hurt_chance", hurtChance);
        put(sb, "hurt_cooldown_ms", hurtCooldownMs);
        sb.append('\n');

        sb.append("# ---------------- 撞击语音 ----------------\n");
        put(sb, "hit_enabled", hitEnabled);
        put(sb, "hit_volume", hitVolume);
        put(sb, "hit_chance", hitChance);
        put(sb, "hit_cooldown_ms", hitCooldownMs);
        sb.append('\n');

        sb.append("# ---------------- 魔鬼蛋语音 ----------------\n");
        put(sb, "devil_jump_enabled", devilJumpEnabled);
        put(sb, "devil_jump_volume", devilJumpVolume);
        put(sb, "devil_hurt_enabled", devilHurtEnabled);
        put(sb, "devil_hurt_volume", devilHurtVolume);
        put(sb, "devil_attack_enabled", devilAttackEnabled);
        put(sb, "devil_attack_volume", devilAttackVolume);
        put(sb, "devil_hit_enabled", devilHitEnabled);
        put(sb, "devil_hit_volume", devilHitVolume);
        put(sb, "devil_skill_enabled", devilSkillEnabled);
        put(sb, "devil_skill_volume", devilSkillVolume);
        sb.append('\n');

        sb.append("# ---------------- 蛋小黑语音 ----------------\n");
        put(sb, "dxhei_jump_enabled", dxheiJumpEnabled);
        put(sb, "dxhei_jump_volume", dxheiJumpVolume);
        put(sb, "dxhei_hurt_enabled", dxheiHurtEnabled);
        put(sb, "dxhei_hurt_volume", dxheiHurtVolume);
        put(sb, "dxhei_attack_enabled", dxheiAttackEnabled);
        put(sb, "dxhei_attack_volume", dxheiAttackVolume);
        put(sb, "dxhei_skill_enabled", dxheiSkillEnabled);
        put(sb, "dxhei_skill_volume", dxheiSkillVolume);
        sb.append('\n');

        sb.append("# ---------------- 蛋小蓝语音 ----------------\n");
        put(sb, "dxlan_jump_enabled", dxlanJumpEnabled);
        put(sb, "dxlan_jump_volume", dxlanJumpVolume);
        put(sb, "dxlan_hurt_enabled", dxlanHurtEnabled);
        put(sb, "dxlan_hurt_volume", dxlanHurtVolume);
        put(sb, "dxlan_attack_enabled", dxlanAttackEnabled);
        put(sb, "dxlan_attack_volume", dxlanAttackVolume);
        put(sb, "dxlan_skill_enabled", dxlanSkillEnabled);
        put(sb, "dxlan_skill_volume", dxlanSkillVolume);
        put(sb, "dxlan_kill_enabled", dxlanKillEnabled);
        put(sb, "dxlan_kill_volume", dxlanKillVolume);
        sb.append('\n');

        sb.append("# ---------------- 其他 ----------------\n");
        put(sb, "debug_log", debugLog);
        put(sb, "open_key", openKey);

        try {
            File dir = FILE.getParentFile();
            if (dir != null && !dir.isDirectory()) {
                dir.mkdirs();
            }
            java.nio.file.Files.write(FILE.toPath(),
                    sb.toString().getBytes(java.nio.charset.StandardCharsets.UTF_8));
        } catch (Throwable t) {
            SuVoice.log("cannot write config: " + t);
        }
    }

    /** Back to the shipped values, in memory only. */
    public static void reset() {
        enabled = true;
        volume = 0.9f;
        normalChance = 0.35f;
        rareChance = 0.08f;
        cooldownMs = 120L;
        rollEnabled = true;
        rollVolume = 0.8f;
        rollNormalChance = 0.30f;
        rollRareChance = 0.06f;
        rollCooldownMs = 400L;
        hurtEnabled = true;
        hurtVolume = 0.85f;
        hurtChance = 0.5f;
        hurtCooldownMs = 300L;
        hitEnabled = true;
        hitVolume = 0.9f;
        hitChance = 0.6f;
        hitCooldownMs = 600L;
        devilJumpEnabled = true;
        devilJumpVolume = 1.0f;
        devilHurtEnabled = true;
        devilHurtVolume = 1.0f;
        devilAttackEnabled = true;
        devilAttackVolume = 1.0f;
        devilHitEnabled = true;
        devilHitVolume = 1.0f;
        devilSkillEnabled = true;
        devilSkillVolume = 1.0f;
        dxheiJumpEnabled = true;
        dxheiJumpVolume = 1.0f;
        dxheiHurtEnabled = true;
        dxheiHurtVolume = 1.0f;
        dxheiAttackEnabled = true;
        dxheiAttackVolume = 1.0f;
        dxheiSkillEnabled = true;
        dxheiSkillVolume = 1.0f;
        dxlanJumpEnabled = true;
        dxlanJumpVolume = 1.0f;
        dxlanHurtEnabled = true;
        dxlanHurtVolume = 1.0f;
        dxlanAttackEnabled = true;
        dxlanAttackVolume = 1.0f;
        dxlanSkillEnabled = true;
        dxlanSkillVolume = 1.0f;
        dxlanKillEnabled = true;
        dxlanKillVolume = 1.0f;
        jumpKeyOnly = true;
        debugLog = false;
        openKey = 299;
    }

    /** Common share the jump pools actually get, after the rare one took its slice. */
    public static float effectiveNormalChance() {
        return effective(normalChance, rareChance);
    }

    /** Same, for the roll pools. */
    public static float effectiveRollNormalChance() {
        return effective(rollNormalChance, rollRareChance);
    }

    /** The rare pool rolls first, so the common one can never claim more than it leaves. */
    public static float effective(float normal, float rare) {
        float rareSlice = Math.max(0f, Math.min(1f, rare));
        return Math.max(0f, Math.min(normal, 1f - rareSlice));
    }

    private static void put(StringBuilder sb, String key, Object value) {
        String text = value instanceof Double ? num((Double) value)
                : value instanceof Float ? num((Float) value)
                : String.valueOf(value);
        sb.append(key).append('=').append(text).append('\n');
    }

    /** Trims float noise: 0.35f must be written as 0.35, not 0.3499999940395355. */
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

    /** A probability or a volume; anything outside 0..1 is a typo, not an instruction. */
    private static float chance(Properties p, String key, float fallback) {
        float value = Float.parseFloat(p.getProperty(key, String.valueOf(fallback)).trim());
        return value < 0f ? 0f : (value > 1f ? 1f : value);
    }

    /**
     * A volume. Unlike a chance it may go past 1.0 - anything up to {@link #VOLUME_MAX} is a real
     * setting, and only numbers beyond that are treated as a typo.
     */
    private static float volume(Properties p, String key, float fallback) {
        float value = Float.parseFloat(p.getProperty(key, String.valueOf(fallback)).trim());
        return value < 0f ? 0f : (value > VOLUME_MAX ? VOLUME_MAX : value);
    }
}
