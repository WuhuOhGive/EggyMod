package com.su.eggmod;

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
 * 魔鬼蛋语音 / 音效 (Devil Egg voices), played through the JDK's Java Sound stack like the
 * 苏语音 set so the mod stays independent of Minecraft's sound engine.
 *
 * <p>Unlike 苏语音 there is no one-at-a-time rule: a right hook plays its voice <em>and</em>
 * {@code attack_fx} together, and the hit effect can land on top of a voice that is still
 * speaking. Every trigger fires unconditionally - there is no chance roll anywhere.</p>
 *
 * <p>Files live in {@code assets/eggmod/devil/}; a same-named file in {@code config/eggmod/devil/}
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
    private static final double LIMIT_KNEE = 0.7;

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
        File dir = new File(new File("config", "eggmod"), "devil");
        loadGroup(dir, JUMP_FILES, JUMP);
        loadGroup(dir, HURT_FILES, HURT);
        loadGroup(dir, ATTACK_FILES, ATTACK);
        attackFx = open(dir, ATTACK_FX);
        hitFx = open(dir, HIT_FX);
        dashVoice = open(dir, DASH_CLIP);
        throwVoice = open(dir, THROW_CLIP);
        cannonVoice = open(dir, CANNON_CLIP);
        EggMod.log("devil sounds: " + describe());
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
                raw = DevilSounds.class.getResourceAsStream("/assets/eggmod/devil/" + name);
            }
            if (raw == null) {
                EggMod.log("devil sound missing: " + name);
                return null;
            }
            try (InputStream in = raw) {
                Voice voice = decode(readAll(in), name);
                ALL.add(voice);
                loadedCount++;
                return voice;
            }
        } catch (Throwable t) {
            EggMod.log("cannot load devil sound " + name + ": " + t);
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
                EggMod.log("boost render failed for devil " + name + ": " + t);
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

    /** Scales 8/16-bit PCM through the same soft limiter 苏语音 uses. */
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
