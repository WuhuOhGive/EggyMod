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
 * 蛋小黑语音 / 音效 (Devil Black voices), played through {@link SoundClip} (Java Sound on desktop, Minecraft's OpenAL on mobile)
 * like the 魔鬼蛋 set. Files live in {@code assets/eggymod/dxhei/}; a same-named file in
 * {@code config/eggymod/dxhei/} overrides the packaged one.
 *
 * <p>Chance rolls from the source material: 跳跃 66% (3 takes), 咸鱼棒语音 36% (2 takes; the swing
 * and hit effects always play), 技能1 语音 50% (1 take), 技能2 语音 50% (4 takes, played on the
 * enhanced strike rather than when going invisible). 受伤 always plays one of 9 takes; all skill
 * sound effects always play.</p>
 */
public final class DxheiSounds {

    private static final float BOOST = 2.0f;

    public static final float JUMP_CHANCE = 0.66f;
    public static final float ATTACK_VOICE_CHANCE = 0.36f;
    public static final float SKILL1_VOICE_CHANCE = 0.50f;
    public static final float SKILL2_VOICE_CHANCE = 0.50f;

    private static final String[] JUMP_FILES = {"jump0.wav", "jump1.wav", "jump2.wav"};
    private static final String[] HURT_FILES = {"hurt0.wav", "hurt1.wav", "hurt2.wav", "hurt3.wav",
            "hurt4.wav", "hurt5.wav", "hurt6.wav", "hurt7.wav", "hurt8.wav"};
    private static final String[] ATTACK_FILES = {"attack0.wav", "attack1.wav"};
    private static final String[] SWING_FILES = {"swing0.wav", "swing1.wav", "swing2.wav"};
    private static final String[] HIT_FILES = {"hit0.wav", "hit1.wav", "hit2.wav"};
    private static final String[] SKILL2_VOICE_FILES = {"skill2_voice0.wav", "skill2_voice1.wav",
            "skill2_voice2.wav", "skill2_voice3.wav"};
    private static final String SKILL1_VOICE = "skill1_voice0.wav";
    private static final String SKILL1_THROW_FX = "skill1_throw.wav";
    private static final String SKILL2_INVIS_FX = "skill2_invis.wav";
    private static final String SKILL2_ENHANCE_FX = "skill2_enhance.wav";
    private static final String SKILL3_THROW_FX = "skill3_throw.wav";
    private static final String SKILL3_HIT_FX = "skill3_hit.wav";

    /** Preview selectors used by the settings screen. */
    public static final int PREVIEW_JUMP = 0;
    public static final int PREVIEW_HURT = 1;
    public static final int PREVIEW_ATTACK = 2;
    public static final int PREVIEW_HIT = 3;
    public static final int PREVIEW_SKILL1 = 4;
    public static final int PREVIEW_INVIS = 5;
    public static final int PREVIEW_ENHANCE = 6;
    public static final int PREVIEW_BOX_THROW = 7;
    public static final int PREVIEW_BOX_HIT = 8;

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
    private static final Group SWING = new Group();
    private static final Group HIT = new Group();
    private static final Group SKILL2_VOICE = new Group();
    private static Voice skill1Voice;
    private static Voice skill1ThrowFx;
    private static Voice skill2InvisFx;
    private static Voice skill2EnhanceFx;
    private static Voice skill3ThrowFx;
    private static Voice skill3HitFx;
    private static final List<Voice> ALL = new ArrayList<>();

    private static boolean loaded;
    private static int loadedCount;

    private DxheiSounds() {
    }

    public static synchronized void load() {
        if (loaded) {
            return;
        }
        loaded = true;
        File dir = new File(Config.configDir(), "dxhei");
        loadGroup(dir, JUMP_FILES, JUMP);
        loadGroup(dir, HURT_FILES, HURT);
        loadGroup(dir, ATTACK_FILES, ATTACK);
        loadGroup(dir, SWING_FILES, SWING);
        loadGroup(dir, HIT_FILES, HIT);
        loadGroup(dir, SKILL2_VOICE_FILES, SKILL2_VOICE);
        skill1Voice = open(dir, SKILL1_VOICE);
        skill1ThrowFx = open(dir, SKILL1_THROW_FX);
        skill2InvisFx = open(dir, SKILL2_INVIS_FX);
        skill2EnhanceFx = open(dir, SKILL2_ENHANCE_FX);
        skill3ThrowFx = open(dir, SKILL3_THROW_FX);
        skill3HitFx = open(dir, SKILL3_HIT_FX);
        EggyMod.log("dxhei sounds: " + describe());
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
                raw = DxheiSounds.class.getResourceAsStream("/assets/eggymod/dxhei/" + name);
            }
            if (raw == null) {
                EggyMod.log("dxhei sound missing: " + name);
                return null;
            }
            try (InputStream in = raw) {
                Voice voice = decode(readAll(in), name);
                ALL.add(voice);
                loadedCount++;
                return voice;
            }
        } catch (Throwable t) {
            EggyMod.log("cannot load dxhei sound " + name + ": " + t);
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
                + ATTACK.voices.size() + " attack, " + SWING.voices.size() + " swing, "
                + HIT.voices.size() + " hit, " + SKILL2_VOICE.voices.size() + " skill2 voice, "
                + "singles=" + (skill1Voice != null) + "/" + (skill1ThrowFx != null) + "/"
                + (skill2InvisFx != null) + "/" + (skill2EnhanceFx != null) + "/"
                + (skill3ThrowFx != null) + "/" + (skill3HitFx != null)
                + " (" + loadedCount + " files)";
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

    /** 跳跃: 66% chance of one of the three jump takes. */
    public static void playJump() {
        if (com.su.suvoice.Config.dxheiJumpEnabled && roll(JUMP_CHANCE)) {
            start(JUMP.pick(), com.su.suvoice.Config.dxheiJumpVolume);
        }
    }

    /** 受伤: one of nine takes, always. */
    public static void playHurt() {
        if (com.su.suvoice.Config.dxheiHurtEnabled) {
            start(HURT.pick(), com.su.suvoice.Config.dxheiHurtVolume);
        }
    }

    /** 咸鱼棒挥击: swing effect always, voice 36% chance. */
    public static void playAttack() {
        if (com.su.suvoice.Config.dxheiAttackEnabled) {
            float volume = com.su.suvoice.Config.dxheiAttackVolume;
            start(SWING.pick(), volume);
            if (roll(ATTACK_VOICE_CHANCE)) {
                start(ATTACK.pick(), volume);
            }
        }
    }

    /** 咸鱼棒击中: one of three hit effects. */
    public static void playHit() {
        if (com.su.suvoice.Config.dxheiAttackEnabled) {
            start(HIT.pick(), com.su.suvoice.Config.dxheiAttackVolume);
        }
    }

    /** 技能2 强化咸鱼棒: 加强咸鱼棒 effect always, invisibility voice 50% of four takes. */
    public static void playEnhance() {
        if (com.su.suvoice.Config.dxheiSkillEnabled) {
            float volume = com.su.suvoice.Config.dxheiSkillVolume;
            start(skill2EnhanceFx, volume);
            if (roll(SKILL2_VOICE_CHANCE)) {
                start(SKILL2_VOICE.pick(), volume);
            }
        }
    }

    /** 技能1 投掷咸鱼: 投掷咸鱼 effect always, voice 50%. */
    public static void playThrowFish() {
        if (com.su.suvoice.Config.dxheiSkillEnabled) {
            float volume = com.su.suvoice.Config.dxheiSkillVolume;
            start(skill1ThrowFx, volume);
            if (roll(SKILL1_VOICE_CHANCE)) {
                start(skill1Voice, volume);
            }
        }
    }

    /** 技能2 隐身: 隐身 effect always; the skill2 voice waits for the enhanced strike. */
    public static void playInvis() {
        if (com.su.suvoice.Config.dxheiSkillEnabled) {
            start(skill2InvisFx, com.su.suvoice.Config.dxheiSkillVolume);
        }
    }

    /** 技能3 惊吓箱扔出. */
    public static void playBoxThrow() {
        if (com.su.suvoice.Config.dxheiSkillEnabled) {
            start(skill3ThrowFx, com.su.suvoice.Config.dxheiSkillVolume);
        }
    }

    /** 技能3 惊吓箱命中. */
    public static void playBoxHit() {
        if (com.su.suvoice.Config.dxheiSkillEnabled) {
            start(skill3HitFx, com.su.suvoice.Config.dxheiSkillVolume);
        }
    }

    /** Sound keys requested by the bomber entities through their hook. */
    public static void playHook(String key) {
        if (key == null) {
            return;
        }
        switch (key) {
            case "skill1_hit":
                playHit();
                break;
            case "box_throw":
                playBoxThrow();
                break;
            case "box_hit":
                playBoxHit();
                break;
            default:
                break;
        }
    }

    /** One-shot preview for the settings screen; ignores the enable switches. */
    public static void preview(int code) {
        switch (code) {
            case PREVIEW_JUMP:
                start(JUMP.pick(), com.su.suvoice.Config.dxheiJumpVolume);
                break;
            case PREVIEW_HURT:
                start(HURT.pick(), com.su.suvoice.Config.dxheiHurtVolume);
                break;
            case PREVIEW_ATTACK: {
                float volume = com.su.suvoice.Config.dxheiAttackVolume;
                start(SWING.pick(), volume);
                start(ATTACK.pick(), volume);
                break;
            }
            case PREVIEW_HIT:
                start(HIT.pick(), com.su.suvoice.Config.dxheiAttackVolume);
                break;
            case PREVIEW_SKILL1: {
                float volume = com.su.suvoice.Config.dxheiSkillVolume;
                start(skill1ThrowFx, volume);
                start(skill1Voice, volume);
                break;
            }
            case PREVIEW_INVIS:
                start(skill2InvisFx, com.su.suvoice.Config.dxheiSkillVolume);
                break;
            case PREVIEW_ENHANCE: {
                float volume = com.su.suvoice.Config.dxheiSkillVolume;
                start(skill2EnhanceFx, volume);
                start(SKILL2_VOICE.pick(), volume);
                break;
            }
            case PREVIEW_BOX_THROW:
                start(skill3ThrowFx, com.su.suvoice.Config.dxheiSkillVolume);
                break;
            case PREVIEW_BOX_HIT:
                start(skill3HitFx, com.su.suvoice.Config.dxheiSkillVolume);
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
