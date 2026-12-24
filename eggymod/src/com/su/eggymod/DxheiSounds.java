package com.su.eggymod;

import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioInputStream;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.Clip;
import javax.sound.sampled.FloatControl;
import java.io.BufferedInputStream;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

/**
 * 蛋小黑语音 / 音效 (Devil Black voices), played through the JDK's Java Sound stack like the
 * 魔鬼蛋 set. Files live in {@code assets/eggymod/dxhei/}; a same-named file in
 * {@code config/eggymod/dxhei/} overrides the packaged one.
 *
 * <p>Chance rolls from the source material: 跳跃 66% (3 takes), 咸鱼棒语音 36% (2 takes; the swing
 * and hit effects always play), 技能1 语音 50% (1 take), 技能2 语音 50% (4 takes, played on the
 * enhanced strike rather than when going invisible). 受伤 always plays one of 9 takes; all skill
 * sound effects always play.</p>
 */
public final class DxheiSounds {

    private static final float BOOST = 2.0f;
    private static final double LIMIT_KNEE = 0.7;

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
        final Clip clip;
        final FloatControl gain;
        final Clip loud;
        final FloatControl loudGain;

        Voice(Clip clip, Clip loud) {
            this.clip = clip;
            this.gain = gainOf(clip);
            this.loud = loud;
            this.loudGain = gainOf(loud);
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
        AudioInputStream source =
                AudioSystem.getAudioInputStream(new ByteArrayInputStream(bytes));
        AudioFormat format = source.getFormat();
        byte[] pcm = readAll(source);
        Clip base = clipOf(pcm, format);
        Clip loud = null;
        byte[] boosted = amplify(pcm, format, BOOST);
        if (boosted != null) {
            try {
                loud = clipOf(boosted, format);
            } catch (Throwable t) {
                EggyMod.log("boost render failed for dxhei " + name + ": " + t);
            }
        }
        return new Voice(base, loud);
    }

    private static Clip clipOf(byte[] pcm, AudioFormat format) throws Exception {
        int frame = format.getFrameSize();
        long frames = frame > 0 ? pcm.length / frame : AudioSystem.NOT_SPECIFIED;
        Clip clip = AudioSystem.getClip();
        clip.open(new AudioInputStream(new ByteArrayInputStream(pcm), format, frames));
        return clip;
    }

    private static byte[] amplify(byte[] pcm, AudioFormat format, float factor) {
        boolean signed = AudioFormat.Encoding.PCM_SIGNED.equals(format.getEncoding());
        boolean unsigned = AudioFormat.Encoding.PCM_UNSIGNED.equals(format.getEncoding());
        if (!signed && !unsigned) {
            return null;
        }
        int bits = format.getSampleSizeInBits();
        if (bits == 16) {
            ByteOrder order = format.isBigEndian() ? ByteOrder.BIG_ENDIAN : ByteOrder.LITTLE_ENDIAN;
            ByteBuffer src = ByteBuffer.wrap(pcm).order(order);
            byte[] out = new byte[pcm.length / 2 * 2];
            ByteBuffer dst = ByteBuffer.wrap(out).order(order);
            while (src.remaining() >= 2) {
                int raw = signed ? src.getShort() : (src.getShort() & 0xFFFF) - 0x8000;
                int scaled = (int) Math.round(limit(raw / 32768.0 * factor) * 32767.0);
                dst.putShort((short) (signed ? scaled : scaled + 0x8000));
            }
            return out;
        }
        if (bits == 8) {
            byte[] out = new byte[pcm.length];
            for (int i = 0; i < pcm.length; i++) {
                int raw = signed ? pcm[i] : (pcm[i] & 0xFF) - 128;
                int scaled = (int) Math.round(limit(raw / 128.0 * factor) * 127.0);
                out[i] = (byte) (signed ? scaled : scaled + 128);
            }
            return out;
        }
        return null;
    }

    private static double limit(double value) {
        double magnitude = Math.abs(value);
        if (magnitude <= LIMIT_KNEE) {
            return value;
        }
        double over = (magnitude - LIMIT_KNEE) / (1.0 - LIMIT_KNEE);
        double shaped = LIMIT_KNEE + (1.0 - LIMIT_KNEE) * Math.tanh(over);
        return value < 0.0 ? -shaped : shaped;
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
        Clip clip = loud ? voice.loud : voice.clip;
        setGain(loud ? voice.loudGain : voice.gain, decibels(loud ? volume / BOOST : volume));
        try {
            stop(voice.clip);
            stop(voice.loud);
            clip.setFramePosition(0);
            clip.start();
        } catch (Throwable ignored) {
        }
    }

    private static void stop(Clip clip) {
        if (clip == null) {
            return;
        }
        try {
            if (clip.isRunning()) {
                clip.stop();
            }
        } catch (Throwable ignored) {
        }
    }

    private static FloatControl gainOf(Clip clip) {
        if (clip == null) {
            return null;
        }
        try {
            if (clip.isControlSupported(FloatControl.Type.MASTER_GAIN)) {
                return (FloatControl) clip.getControl(FloatControl.Type.MASTER_GAIN);
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    private static void setGain(FloatControl control, float db) {
        if (control == null) {
            return;
        }
        try {
            float value = Math.max(control.getMinimum(), Math.min(control.getMaximum(), db));
            control.setValue(value);
        } catch (Throwable ignored) {
        }
    }

    private static float decibels(float linear) {
        if (linear <= 0.0001f) {
            return -80f;
        }
        return (float) (20.0 * Math.log10(linear));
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
