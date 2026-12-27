package com.su.eggymod;

import java.io.BufferedInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;

/**
 * All rolling / jump / hurt sound handling, deliberately outside Minecraft's sound events and
 * resource packs. Files are loaded once from {@code config/eggymod/} (override) or from the jar's
 * {@code assets/eggymod/}.
 *
 * <p>Playback uses {@link SoundClip}: Java Sound where available (desktop), Minecraft's OpenAL
 * context where it is not (mobile launchers such as FCL).</p>
 */
public final class Sounds {

    private static final String START_FILE = "roll_start.wav";
    private static final String LOOP_FILE = "roll_loop.wav";
    private static final String JUMP_FILE = "jump.wav";
    private static final String[] HURT_FILES = {"hurt0.wav", "hurt1.wav"};

    /**
     * How many copies of each hurt sample to open. Rolling through a group hits several entities
     * on the same tick, and a single clip cannot speak twice at once - it would cut itself off.
     */
    private static final int VOICES_PER_SAMPLE = 2;

    public static SoundClip startClip;
    public static SoundClip loopClip;
    public static SoundClip jumpClip;

    /** One playable copy of a hurt sample. */
    static final class Voice {
        final int sample;
        final SoundClip clip;
        long usedAt;

        Voice(int sample, SoundClip clip) {
            this.sample = sample;
            this.clip = clip;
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
        File dir = Config.configDir();
        startClip = openClip(dir, START_FILE);
        loopClip = openClip(dir, LOOP_FILE);
        jumpClip = openClip(dir, JUMP_FILE);

        for (String name : HURT_FILES) {
            int sample = hurtSamples;
            boolean loaded = false;
            for (int copy = 0; copy < VOICES_PER_SAMPLE; copy++) {
                SoundClip clip = openClip(dir, name);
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
            EggyMod.log("missing " + START_FILE + ", only the loop will play");
        }
        if (loopClip == null) {
            EggyMod.log("missing " + LOOP_FILE + ", rolling sound disabled");
        } else {
            silence();
        }
    }

    private static SoundClip openClip(File dir, String name) {
        try {
            File override = new File(dir, name);
            if (override.isFile()) {
                try (InputStream in = new BufferedInputStream(new FileInputStream(override))) {
                    return decode(readAll(in));
                }
            }
            try (InputStream in = Sounds.class.getResourceAsStream("/assets/eggymod/" + name)) {
                if (in == null) {
                    return null;
                }
                return decode(readAll(in));
            }
        } catch (Throwable t) {
            EggyMod.log("cannot load " + name + ": " + t);
            return null;
        }
    }

    private static SoundClip decode(byte[] bytes) throws Exception {
        return SoundClip.open(SoundData.decode(bytes));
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

    public static void playOnce(SoundClip clip) {
        if (clip == null) {
            return;
        }
        clip.play(false);
    }

    public static void playLoop(SoundClip clip) {
        if (clip == null) {
            return;
        }
        clip.play(true);
    }

    /** Plays a one-shot outside the rolling fade, at the given linear volume. */
    public static void playFx(SoundClip clip, float volume) {
        if (clip == null) {
            return;
        }
        clip.setGain(volume);
        clip.play(false);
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
        playFx(voice.clip, volume);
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
                playFx(startClip, Config.volume * Config.startVolume);
                break;
            case PREVIEW_LOOP:
                playFx(loopClip, Config.volume * Config.loopVolume);
                break;
            case PREVIEW_JUMP:
                playFx(jumpClip, Config.volume * Config.jumpVolume);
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

    private static boolean isRunning(SoundClip clip) {
        return clip != null && clip.isRunning();
    }

    public static boolean nearEnd(SoundClip clip) {
        if (clip == null) {
            return true;
        }
        try {
            if (!clip.isRunning()) {
                return true;
            }
            return clip.positionMicros() >= clip.lengthMicros() - 60000L;
        } catch (Throwable t) {
            return true;
        }
    }

    public static void haltRolling() {
        if (startClip != null) {
            startClip.stop();
        }
        if (loopClip != null) {
            loopClip.stop();
        }
    }

    /** Rolling gain: the per-tick fade level times the master and the per-sample volumes. */
    public static void applyGain(float level) {
        if (startClip != null) {
            startClip.setGain(level * startFactor());
        }
        if (loopClip != null) {
            loopClip.setGain(level * loopFactor());
        }
    }

    public static float startFactor() {
        return Config.startSound ? Config.volume * Config.startVolume : 0f;
    }

    public static float loopFactor() {
        return Config.loopSound ? Config.volume * Config.loopVolume : 0f;
    }

    public static void silence() {
        if (startClip != null) {
            startClip.setGain(0f);
        }
        if (loopClip != null) {
            loopClip.setGain(0f);
        }
    }

    public static String describe(SoundClip clip) {
        if (clip == null) {
            return "missing";
        }
        return String.format("%.2fs/%dHz/%dch",
                clip.lengthMicros() / 1_000_000.0,
                (int) clip.sampleRate(),
                clip.channels());
    }
}
