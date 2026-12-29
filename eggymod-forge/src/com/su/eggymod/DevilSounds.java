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
 * 魔鬼蛋语音 / 音效 (Devil Egg voices), played through {@link SoundClip} (Java Sound on desktop, Minecraft's OpenAL on mobile)
 * like the 苏语音 set so the mod stays independent of Minecraft's sound engine.
 *
 * <p>Unlike 苏语音 there is no one-at-a-time rule: a right hook plays its voice <em>and</em>
 * {@code attack_fx} together, and the hit effect can land on top of a voice that is still
 * speaking. Every trigger fires unconditionally - there is no chance roll anywhere.</p>
 *
 * <p>Files live in {@code assets/eggymod/devil/}; a same-named file in {@code config/eggymod/devil/}
 * overrides the packaged one. Groups:</p>
 * <ul>
 *   <li>{@link #JUMP} - 魔鬼蛋跳跃 1..4 (random, never the same take twice in a row)</li>
 *   <li>{@link #HURT} - 魔鬼蛋受伤 1..6</li>
 *   <li>{@link #ATTACK} - 魔鬼蛋攻击 1..5, played once per right hook</li>
 *   <li>single takes: 攻击 (right hook whoosh), 击中 (any damaging skill connects),
 *       三头肌冲锋 (skill 1), 过肩摔 (skill 2), 炮拳 (skill 3)</li>
 * </ul>
 *
 * <p>Each group has its own switch and volume in {@code config/suvoice.properties} (语音设置
 * screens, {@code devil_*} keys). Like 苏语音 every sample is decoded twice - plain and a
 * {@link #BOOST} render - so the volume slider reaches 200% instead of stopping at 0 dB.</p>
 */
public final class DevilSounds {

    /** Amplitude of the prepared "loud" render, matching {@code suvoice.Sounds.BOOST}. */
    private static final float BOOST = 2.0f;

    private static final String[] JUMP_FILES = {"jump0.wav", "jump1.wav", "jump2.wav", "jump3.wav"};
    private static final String[] HURT_FILES = {"hurt0.wav", "hurt1.wav", "hurt2.wav", "hurt3.wav",
            "hurt4.wav", "hurt5.wav"};
    private static final String[] ATTACK_FILES = {"attack0.wav", "attack1.wav", "attack2.wav",
            "attack3.wav", "attack4.wav"};
    private static final String ATTACK_FX = "attack_fx.wav";
    private static final String HIT_FX = "hit_fx.wav";
    private static final String DASH_CLIP = "dash.wav";
    private static final String THROW_CLIP = "throw.wav";
    private static final String CANNON_CLIP = "cannon.wav";

    /** Preview selectors used by the settings screen. */
    public static final int PREVIEW_JUMP = 0;
    public static final int PREVIEW_HURT = 1;
    public static final int PREVIEW_ATTACK = 2;
    public static final int PREVIEW_HIT = 3;
    public static final int PREVIEW_DASH = 4;
    public static final int PREVIEW_THROW = 5;
    public static final int PREVIEW_CANNON = 6;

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
    private static final Group ATTACK = new Group();
    private static Voice attackFx;
    private static Voice hitFx;
    private static Voice dashVoice;
    private static Voice throwVoice;
    private static Voice cannonVoice;
    private static final List<Voice> ALL = new ArrayList<>();

    private static boolean loaded;
    private static int loadedCount;

    private DevilSounds() {
    }

    /** Loads every sample once; safe to call more than once. */
    public static synchronized void load() {
        if (loaded) {
            return;
        }
        loaded = true;
        File dir = new File(Config.configDir(), "devil");
        loadGroup(dir, JUMP_FILES, JUMP);
        loadGroup(dir, HURT_FILES, HURT);
        loadGroup(dir, ATTACK_FILES, ATTACK);
        attackFx = open(dir, ATTACK_FX);
        hitFx = open(dir, HIT_FX);
        dashVoice = open(dir, DASH_CLIP);
        throwVoice = open(dir, THROW_CLIP);
        cannonVoice = open(dir, CANNON_CLIP);
        EggyMod.log("devil sounds: " + describe());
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
                raw = DevilSounds.class.getResourceAsStream("/assets/eggymod/devil/" + name);
            }
            if (raw == null) {
                EggyMod.log("devil sound missing: " + name);
                return null;
            }
            try (InputStream in = raw) {
                Voice voice = decode(readAll(in), name);
                ALL.add(voice);
                loadedCount++;
                return voice;
            }
        } catch (Throwable t) {
            EggyMod.log("cannot load devil sound " + name + ": " + t);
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
                + ATTACK.voices.size() + " attack, fx=" + (attackFx != null) + "/" + (hitFx != null)
                + ", skills=" + (dashVoice != null) + "/" + (throwVoice != null) + "/"
                + (cannonVoice != null) + " (" + loadedCount + " files)";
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

    /** 跳跃: one of the four jump takes. */
    public static void playJump() {
        if (com.su.suvoice.Config.devilJumpEnabled) {
            start(JUMP.pick(), com.su.suvoice.Config.devilJumpVolume);
        }
    }

    /** 受伤: one of the six hurt takes. */
    public static void playHurt() {
        if (com.su.suvoice.Config.devilHurtEnabled) {
            start(HURT.pick(), com.su.suvoice.Config.devilHurtVolume);
        }
    }

    /** 右勾拳: one of the five attack voices plus the whoosh effect, on the same tick. */
    public static void playAttack() {
        if (com.su.suvoice.Config.devilAttackEnabled) {
            float volume = com.su.suvoice.Config.devilAttackVolume;
            start(ATTACK.pick(), volume);
            start(attackFx, volume);
        }
    }

    public static void playAttackFx() {
        if (com.su.suvoice.Config.devilAttackEnabled) {
            start(attackFx, com.su.suvoice.Config.devilAttackVolume);
        }
    }

    /** 击中: played every time a right hook or one of the three skills damages a creature. */
    public static void playHit() {
        if (com.su.suvoice.Config.devilHitEnabled) {
            start(hitFx, com.su.suvoice.Config.devilHitVolume);
        }
    }

    /** 技能1 三头肌冲锋. */
    public static void playDash() {
        if (com.su.suvoice.Config.devilSkillEnabled) {
            start(dashVoice, com.su.suvoice.Config.devilSkillVolume);
        }
    }

    /** 技能2 过肩摔. */
    public static void playThrow() {
        if (com.su.suvoice.Config.devilSkillEnabled) {
            start(throwVoice, com.su.suvoice.Config.devilSkillVolume);
        }
    }

    /** 技能3 炮拳. */
    public static void playCannon() {
        if (com.su.suvoice.Config.devilSkillEnabled) {
            start(cannonVoice, com.su.suvoice.Config.devilSkillVolume);
        }
    }

    /** One-shot preview for the settings screen; ignores the enable switches, uses the slider volume. */
    public static void preview(int code) {
        switch (code) {
            case PREVIEW_JUMP:
                start(JUMP.pick(), com.su.suvoice.Config.devilJumpVolume);
                break;
            case PREVIEW_HURT:
                start(HURT.pick(), com.su.suvoice.Config.devilHurtVolume);
                break;
            case PREVIEW_ATTACK: {
                float volume = com.su.suvoice.Config.devilAttackVolume;
                start(ATTACK.pick(), volume);
                start(attackFx, volume);
                break;
            }
            case PREVIEW_HIT:
                start(hitFx, com.su.suvoice.Config.devilHitVolume);
                break;
            case PREVIEW_DASH:
                start(dashVoice, com.su.suvoice.Config.devilSkillVolume);
                break;
            case PREVIEW_THROW:
                start(throwVoice, com.su.suvoice.Config.devilSkillVolume);
                break;
            case PREVIEW_CANNON:
                start(cannonVoice, com.su.suvoice.Config.devilSkillVolume);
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
