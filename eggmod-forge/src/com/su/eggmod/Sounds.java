package com.su.eggmod;

import javax.sound.sampled.AudioInputStream;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.Clip;
import javax.sound.sampled.FloatControl;
import java.io.BufferedInputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;

/**
 * All sound handling, on the JDK's Java Sound stack instead of Minecraft's OpenAL one, so no sound
 * event, resource pack or fabric-api is involved. Files are loaded once from
 * {@code config/eggmod/} (override) or from the jar's {@code assets/eggmod/}.
 */
public final class Sounds {

    private static final String START_FILE = "roll_start.wav";
    private static final String LOOP_FILE = "roll_loop.wav";
    private static final String JUMP_FILE = "jump.wav";
    private static final String[] HURT_FILES = {"hurt0.wav", "hurt1.wav"};

    /**
     * How many copies of each hurt sample to open. Rolling through a group hits several entities
     * on the same tick, and a single Clip cannot speak twice at once - it would cut itself off.
     */
    private static final int VOICES_PER_SAMPLE = 2;

    public static Clip startClip;
    public static Clip loopClip;
    public static Clip jumpClip;
    static FloatControl startGain;
    static FloatControl loopGain;
    static FloatControl jumpGain;

    /** One playable copy of a hurt sample. */
    static final class Voice {
        final int sample;
        final Clip clip;
        final FloatControl gain;
        long usedAt;

        Voice(int sample, Clip clip) {
            this.sample = sample;
            this.clip = clip;
            this.gain = gainOf(clip);
        }
    }

    private static final List<Voice> HURT_VOICES = new ArrayList<>();
    private static int hurtSamples;
    private static int lastHurtSample = -1;

    /** Number of distinct hurt files that loaded, for the startup log. */
    public static int hurtSampleCount() {
        return hurtSamples;
    }

    /** Every hit that asked for a sample, whether or not a voice was free. Used by the tests. */
    public static volatile int hurtPlayCount;

    private Sounds() {
    }

    public static void load() {
        File dir = new File("config", "eggmod");
        startClip = openClip(dir, START_FILE);
        loopClip = openClip(dir, LOOP_FILE);
        jumpClip = openClip(dir, JUMP_FILE);

        for (String name : HURT_FILES) {
            int sample = hurtSamples;
            boolean loaded = false;
            for (int copy = 0; copy < VOICES_PER_SAMPLE; copy++) {
                Clip clip = openClip(dir, name);
                if (clip == null) {
                    break;
                }
                HURT_VOICES.add(new Voice(sample, clip));
                loaded = true;
            }
            if (loaded) {
                hurtSamples++;
            }
        }

        if (startClip == null) {
            EggMod.log("missing " + START_FILE + ", only the loop will play");
        }
        if (loopClip == null) {
            EggMod.log("missing " + LOOP_FILE + ", rolling sound disabled");
        } else {
            startGain = gainOf(startClip);
            loopGain = gainOf(loopClip);
        }
        jumpGain = gainOf(jumpClip);
        if (loopClip != null) {
            silence();
        }
    }

    private static Clip openClip(File dir, String name) {
        try {
            File override = new File(dir, name);
            if (override.isFile()) {
                try (InputStream in = new BufferedInputStream(new FileInputStream(override))) {
                    return decode(in);
                }
            }
            try (InputStream in = Sounds.class.getResourceAsStream("/assets/eggmod/" + name)) {
                if (in == null) {
                    return null;
                }
                return decode(new BufferedInputStream(in));
            }
        } catch (Throwable t) {
            EggMod.log("cannot load " + name + ": " + t);
            return null;
        }
    }

    private static Clip decode(InputStream in) throws Exception {
        AudioInputStream ais = AudioSystem.getAudioInputStream(in);
        Clip clip = AudioSystem.getClip();
        clip.open(ais);
        return clip;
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

    public static void playOnce(Clip clip) {
        if (clip == null) {
            return;
        }
        try {
            clip.stop();
            clip.setFramePosition(0);
            clip.start();
        } catch (Throwable ignored) {
        }
    }

    public static void playLoop(Clip clip) {
        if (clip == null) {
            return;
        }
        try {
            clip.stop();
            clip.setFramePosition(0);
            clip.loop(Clip.LOOP_CONTINUOUSLY);
        } catch (Throwable ignored) {
        }
    }

    /** Plays a one-shot outside the rolling fade, at the given linear volume. */
    public static void playFx(Clip clip, FloatControl gain, float volume) {
        if (clip == null) {
            return;
        }
        setGain(gain, decibels(volume));
        try {
            clip.stop();
            clip.setFramePosition(0);
            clip.start();
        } catch (Throwable ignored) {
        }
    }

    /**
     * Plays a random hurt sample. Safe to call several times in one tick: each call grabs a
     * separate voice, and a different sample is preferred over repeating the one just used.
     *
     * @param volume linear volume from the config, already multiplied by the master volume
     */
    public static void playHurt(float volume) {
        Voice voice = pickVoice();
        if (voice == null) {
            return;
        }
        hurtPlayCount++;
        lastHurtSample = voice.sample;
        voice.usedAt = System.currentTimeMillis();
        playFx(voice.clip, voice.gain, volume);
    }

    public static void playHurt() {
        playHurt(Config.volume * Config.hurtVolume);
    }

    /** The sample played when rolling bumps into something, on its own volume. */
    public static void playHit() {
        playHurt(Config.volume * Config.hitVolume);
    }

    /** One shot of the given category, used by the config screen to preview a volume slider. */
    public static void preview(int kind) {
        switch (kind) {
            case PREVIEW_START:
                playFx(startClip, startGain, Config.volume * Config.startVolume);
                break;
            case PREVIEW_LOOP:
                playFx(loopClip, loopGain, Config.volume * Config.loopVolume);
                break;
            case PREVIEW_JUMP:
                playFx(jumpClip, jumpGain, Config.volume * Config.jumpVolume);
                break;
            case PREVIEW_HURT:
                playHurt(Config.volume * Config.hurtVolume);
                break;
            case PREVIEW_HIT:
                playHurt(Config.volume * Config.hitVolume);
                break;
            default:
                break;
        }
    }

    public static final int PREVIEW_START = 0;
    public static final int PREVIEW_LOOP = 1;
    public static final int PREVIEW_JUMP = 2;
    public static final int PREVIEW_HURT = 3;
    public static final int PREVIEW_HIT = 4;

    /** A silent voice if one is available, otherwise the one that started longest ago. */
    private static Voice pickVoice() {
        if (HURT_VOICES.isEmpty()) {
            return null;
        }
        Voice best = null;
        for (Voice v : HURT_VOICES) {
            if (isRunning(v.clip)) {
                continue;
            }
            if (best == null || preferred(v, best)) {
                best = v;
            }
        }
        if (best != null) {
            return best;
        }
        for (Voice v : HURT_VOICES) {
            if (best == null || preferred(v, best)) {
                best = v;
            }
        }
        return best;
    }

    /** A different sample wins; otherwise the voice that has been quiet the longest. */
    private static boolean preferred(Voice a, Voice b) {
        if (hurtSamples > 1) {
            boolean aFresh = a.sample != lastHurtSample;
            boolean bFresh = b.sample != lastHurtSample;
            if (aFresh != bFresh) {
                return aFresh;
            }
        }
        return a.usedAt < b.usedAt;
    }

    private static boolean isRunning(Clip clip) {
        try {
            return clip.isRunning();
        } catch (Throwable t) {
            return false;
        }
    }

    public static boolean nearEnd(Clip clip) {
        if (clip == null) {
            return true;
        }
        try {
            if (!clip.isRunning()) {
                return true;
            }
            return clip.getMicrosecondPosition() >= clip.getMicrosecondLength() - 60000L;
        } catch (Throwable t) {
            return true;
        }
    }

    public static void haltRolling() {
        try {
            if (startClip != null) {
                startClip.stop();
            }
        } catch (Throwable ignored) {
        }
        try {
            if (loopClip != null) {
                loopClip.stop();
            }
        } catch (Throwable ignored) {
        }
    }

    /** Rolling gain: the per-tick fade level times the master and the per-sample volumes. */
    public static void applyGain(float level) {
        setGain(startGain, decibels(level * startFactor()));
        setGain(loopGain, decibels(level * loopFactor()));
    }

    public static float startFactor() {
        return Config.startSound ? Config.volume * Config.startVolume : 0f;
    }

    public static float loopFactor() {
        return Config.loopSound ? Config.volume * Config.loopVolume : 0f;
    }

    public static void silence() {
        setGain(startGain, -80f);
        setGain(loopGain, -80f);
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

    public static String describe(Clip clip) {
        if (clip == null) {
            return "missing";
        }
        return String.format("%.2fs/%dHz/%dch",
                clip.getMicrosecondLength() / 1_000_000.0,
                (int) clip.getFormat().getSampleRate(),
                clip.getFormat().getChannels());
    }
}
