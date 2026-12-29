package com.su.eggymod;

import java.io.BufferedInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

/**
 * 蛋小蓝语音 / 音效 (Dxlan voices), played through {@link SoundClip} (Java Sound on desktop,
 * Minecraft's OpenAL on mobile) like the 魔鬼蛋 / 蛋小黑 sets. Files live in
 * {@code assets/eggymod/dxlan/}; a same-named file in {@code config/eggymod/dxlan/} overrides the
 * packaged one.
 *
 * <p>Everything plays unconditionally except the kill voice, which rolls 50% (2 takes). Trigger
 * groups: 跳跃 10 takes, 受伤 7 takes, 杀死敌对生物 50% (2 takes), 普攻 数码方块发射 + 击中,
 * 技能1 引力炸弹出现 / 爆炸, 技能2 高能激光发射, 技能3 头脑风暴发射 / 展开.</p>
 */
public final class DxlanSounds {

    private static final float BOOST = 2.0f;

    public static final float KILL_CHANCE = 0.50f;

    private static final String[] JUMP_FILES = {"jump0.wav", "jump1.wav", "jump2.wav", "jump3.wav",
            "jump4.wav", "jump5.wav", "jump6.wav", "jump7.wav", "jump8.wav", "jump9.wav"};
    private static final String[] HURT_FILES = {"hurt0.wav", "hurt1.wav", "hurt2.wav", "hurt3.wav",
            "hurt4.wav", "hurt5.wav", "hurt6.wav"};
    private static final String[] KILL_FILES = {"kill0.wav", "kill1.wav"};
    private static final String ATTACK_LAUNCH = "attack0.wav";
    private static final String HIT = "hit0.wav";
    private static final String SKILL1_APPEAR = "skill1_appear.wav";
    private static final String SKILL1_EXPLODE = "skill1_explode.wav";
    private static final String SKILL2_FIRE = "skill2_fire.wav";
    private static final String SKILL3_THROW = "skill3_throw.wav";
    private static final String SKILL3_EXPAND = "skill3_expand.wav";

    /** Preview selectors used by the settings screen. */
    public static final int PREVIEW_JUMP = 0;
    public static final int PREVIEW_HURT = 1;
    public static final int PREVIEW_ATTACK = 2;
    public static final int PREVIEW_HIT = 3;
    public static final int PREVIEW_SKILL1_APPEAR = 4;
    public static final int PREVIEW_SKILL1_EXPLODE = 5;
    public static final int PREVIEW_SKILL2 = 6;
    public static final int PREVIEW_SKILL3_THROW = 7;
    public static final int PREVIEW_SKILL3_EXPAND = 8;
    public static final int PREVIEW_KILL = 9;

    private static final class Voice {
        final SoundClip clip;
        final SoundClip loud;

        Voice(SoundClip clip, SoundClip loud) {
            this.clip = clip;
            this.loud = loud;
        }
    }

    private static final class Group {
        final List<Voice> voices = new ArrayList<>();
        int last = -1;

        Voice pick() {
            int n = voices.size();
            if (n == 0) {
                return null;
            }
            int i = n == 1 ? 0 : ThreadLocalRandom.current().nextInt(n);
            if (n > 1 && i == last) {
                i = (i + 1 + ThreadLocalRandom.current().nextInt(n - 1)) % n;
            }
            last = i;
            return voices.get(i);
        }
    }

    private static final Group JUMP = new Group();
    private static final Group HURT = new Group();
    private static final Group KILL = new Group();
    private static Voice attackLaunch;
    private static Voice hit;
    private static Voice skill1Appear;
    private static Voice skill1Explode;
    private static Voice skill2Fire;
    private static Voice skill3Throw;
    private static Voice skill3Expand;
    private static final List<Voice> ALL = new ArrayList<>();

    private static boolean loaded;
    private static int loadedCount;

    private DxlanSounds() {
    }

    public static synchronized void load() {
        if (loaded) {
            return;
        }
        loaded = true;
        File dir = new File(Config.configDir(), "dxlan");
        loadGroup(dir, JUMP_FILES, JUMP);
        loadGroup(dir, HURT_FILES, HURT);
        loadGroup(dir, KILL_FILES, KILL);
        attackLaunch = open(dir, ATTACK_LAUNCH);
        hit = open(dir, HIT);
        skill1Appear = open(dir, SKILL1_APPEAR);
        skill1Explode = open(dir, SKILL1_EXPLODE);
        skill2Fire = open(dir, SKILL2_FIRE);
        skill3Throw = open(dir, SKILL3_THROW);
        skill3Expand = open(dir, SKILL3_EXPAND);
        EggyMod.log("dxlan sounds: " + describe());
    }

    private static void loadGroup(File dir, String[] files, Group group) {
        for (String name : files) {
            Voice voice = open(dir, name);
            if (voice != null) {
                group.voices.add(voice);
            }
        }
    }

    private static Voice open(File dir, String name) {
        try {
            File override = new File(dir, name);
            InputStream raw;
            if (override.isFile()) {
                raw = new BufferedInputStream(new FileInputStream(override));
            } else {
                raw = DxlanSounds.class.getResourceAsStream("/assets/eggymod/dxlan/" + name);
            }
            if (raw == null) {
                EggyMod.log("dxlan sound missing: " + name);
                return null;
            }
            try (InputStream in = raw) {
                Voice voice = decode(readAll(in), name);
                ALL.add(voice);
                loadedCount++;
                return voice;
            }
        } catch (Throwable t) {
            EggyMod.log("cannot load dxlan sound " + name + ": " + t);
            return null;
        }
    }

    private static Voice decode(byte[] bytes, String name) throws Exception {
        SoundData data = SoundData.decode(bytes);
        SoundClip base = SoundClip.open(data);
        if (base == null) {
            throw new IOException("no audio backend");
        }
        SoundClip loud = null;
        try {
            loud = SoundClip.openBoosted(data.amplified(BOOST));
        } catch (Throwable t) {
            EggyMod.log("boost render failed for " + name + ": " + t);
        }
        return new Voice(base, loud);
    }

    private static byte[] readAll(InputStream in) throws java.io.IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream(8192);
        byte[] buffer = new byte[8192];
        int read;
        while ((read = in.read(buffer)) > 0) {
            out.write(buffer, 0, read);
        }
        return out.toByteArray();
    }

    public static String describe() {
        return JUMP.voices.size() + " jump, " + HURT.voices.size() + " hurt, "
                + KILL.voices.size() + " kill, singles=" + (attackLaunch != null) + "/"
                + (hit != null) + "/" + (skill1Appear != null) + "/" + (skill1Explode != null)
                + "/" + (skill2Fire != null) + "/" + (skill3Throw != null) + "/"
                + (skill3Expand != null) + " (" + loadedCount + " files)";
    }

    public static int sampleCount() {
        return loadedCount;
    }

    private static void start(Voice voice, float volume) {
        if (voice == null || voice.clip == null || volume <= 0.001f) {
            return;
        }
        boolean loud = volume > 1.0f && voice.loud != null;
        SoundClip clip = loud ? voice.loud : voice.clip;
        clip.setGain(loud ? volume / BOOST : volume);
        try {
            stop(voice.clip);
            stop(voice.loud);
            clip.play(false);
        } catch (Throwable ignored) {
        }
    }

    private static void stop(SoundClip clip) {
        if (clip == null) {
            return;
        }
        clip.stop();
    }

    private static boolean roll(float chance) {
        return ThreadLocalRandom.current().nextFloat() < chance;
    }

    /** 跳跃: one of ten takes, always. */
    public static void playJump() {
        if (com.su.suvoice.Config.dxlanJumpEnabled) {
            start(JUMP.pick(), com.su.suvoice.Config.dxlanJumpVolume);
        }
    }

    /** 受伤: one of seven takes, always. */
    public static void playHurt() {
        if (com.su.suvoice.Config.dxlanHurtEnabled) {
            start(HURT.pick(), com.su.suvoice.Config.dxlanHurtVolume);
        }
    }

    /** 杀死敌对生物: 50% chance of one of two takes. */
    public static void playKill() {
        if (com.su.suvoice.Config.dxlanKillEnabled && roll(KILL_CHANCE)) {
            start(KILL.pick(), com.su.suvoice.Config.dxlanKillVolume);
        }
    }

    /** 普攻 智能平板: cube launch effect, always. */
    public static void playAttack() {
        if (com.su.suvoice.Config.dxlanAttackEnabled) {
            start(attackLaunch, com.su.suvoice.Config.dxlanAttackVolume);
        }
    }

    /** 普攻 魔方击中生物. */
    public static void playHit() {
        if (com.su.suvoice.Config.dxlanAttackEnabled) {
            start(hit, com.su.suvoice.Config.dxlanAttackVolume);
        }
    }

    /** 技能1 引力炸弹出现. */
    public static void playSkill1Appear() {
        if (com.su.suvoice.Config.dxlanSkillEnabled) {
            start(skill1Appear, com.su.suvoice.Config.dxlanSkillVolume);
        }
    }

    /** 技能1 引力炸弹爆炸. */
    public static void playSkill1Explode() {
        if (com.su.suvoice.Config.dxlanSkillEnabled) {
            start(skill1Explode, com.su.suvoice.Config.dxlanSkillVolume);
        }
    }

    /** 技能2 高能激光发射. */
    public static void playSkill2Fire() {
        if (com.su.suvoice.Config.dxlanSkillEnabled) {
            start(skill2Fire, com.su.suvoice.Config.dxlanSkillVolume);
        }
    }

    /** 技能3 头脑风暴发射. */
    public static void playSkill3Throw() {
        if (com.su.suvoice.Config.dxlanSkillEnabled) {
            start(skill3Throw, com.su.suvoice.Config.dxlanSkillVolume);
        }
    }

    /** 技能3 头脑风暴展开. */
    public static void playSkill3Expand() {
        if (com.su.suvoice.Config.dxlanSkillEnabled) {
            start(skill3Expand, com.su.suvoice.Config.dxlanSkillVolume);
        }
    }

    /** Sound keys requested by the bomber entities through their hook. */
    public static void playHook(String key) {
        if (key == null) {
            return;
        }
        switch (key) {
            case "dxlan_laser_hit":
                playSkill2Fire();
                break;
            case "dxlan_gravity_explode":
                playSkill1Explode();
                break;
            case "dxlan_storm_expand":
                playSkill3Expand();
                break;
            case "dxlan_cube_fire":
                playAttack();
                break;
            case "dxlan_cube_hit":
                playHit();
                break;
            case "dxlan_kill":
                playKill();
                break;
            default:
                break;
        }
    }

    /** One-shot preview for the settings screen; ignores the enable switches. */
    public static void preview(int code) {
        switch (code) {
            case PREVIEW_JUMP:
                start(JUMP.pick(), com.su.suvoice.Config.dxlanJumpVolume);
                break;
            case PREVIEW_HURT:
                start(HURT.pick(), com.su.suvoice.Config.dxlanHurtVolume);
                break;
            case PREVIEW_KILL:
                start(KILL.pick(), com.su.suvoice.Config.dxlanKillVolume);
                break;
            case PREVIEW_ATTACK:
                start(attackLaunch, com.su.suvoice.Config.dxlanAttackVolume);
                break;
            case PREVIEW_HIT:
                start(hit, com.su.suvoice.Config.dxlanAttackVolume);
                break;
            case PREVIEW_SKILL1_APPEAR:
                start(skill1Appear, com.su.suvoice.Config.dxlanSkillVolume);
                break;
            case PREVIEW_SKILL1_EXPLODE:
                start(skill1Explode, com.su.suvoice.Config.dxlanSkillVolume);
                break;
            case PREVIEW_SKILL2:
                start(skill2Fire, com.su.suvoice.Config.dxlanSkillVolume);
                break;
            case PREVIEW_SKILL3_THROW:
                start(skill3Throw, com.su.suvoice.Config.dxlanSkillVolume);
                break;
            case PREVIEW_SKILL3_EXPAND:
                start(skill3Expand, com.su.suvoice.Config.dxlanSkillVolume);
                break;
            default:
                break;
        }
    }

    public static synchronized void halt() {
        for (Voice voice : ALL) {
            try {
                voice.clip.stop();
            } catch (Throwable ignored) {
            }
            try {
                if (voice.loud != null) {
                    voice.loud.stop();
                }
            } catch (Throwable ignored) {
            }
        }
    }
}
