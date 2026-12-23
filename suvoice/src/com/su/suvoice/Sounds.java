package com.su.suvoice;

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
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Every 苏 sample, played through the JDK's Java Sound stack rather than Minecraft's OpenAL one.
 *
 * <p>That choice is what keeps this mod out of the egg mod's way: two mods each owning their own
 * {@link Clip} objects cannot duck, mute or steal each other's sounds the way two users of the
 * game's own sound engine could. Nothing here touches a sound event, a resource pack or
 * {@code SoundCategory}, so the egg mod's rolling audio is unaffected in both directions.</p>
 *
 * <p>Four sets:</p>
 *
 * <ul>
 *   <li>{@link #JUMP} - 苏跳跃, three common takes and two rarer ones</li>
 *   <li>{@link #ROLL} - 苏滚动, two common takes and one rarer one, once per sprint start</li>
 *   <li>{@link #HURT} - 苏受伤, three takes in one pool, one per hit</li>
 *   <li>{@link #HIT} - 苏撞击, three takes in one pool, when a roll bangs into a creature</li>
 * </ul>
 *
 * <p>Across <em>all</em> sets the samples are strictly one at a time: every play is gated on
 * {@link #busy()}, which scans every clip this mod owns, so a roll voice never overlaps a jump
 * voice either. The guard is time-based on top of {@link Clip#isRunning()} because a Clip reports
 * "running" a few milliseconds late.</p>
 *
 * <p><b>Loudness up to 200%.</b> A {@code Clip}'s {@code MASTER_GAIN} tops out at 0 dB, which is
 * the sample as recorded - asking for 150% through it changes nothing. So every sample is decoded
 * twice at load: once untouched, once rendered {@link #BOOST} times louder with a soft limiter.
 * A setting up to 100% plays the plain clip at {@code 20*log10(v)} dB; anything above plays the
 * loud render at {@code 20*log10(v/BOOST)} dB, which is still a cut, so the two halves join
 * seamlessly at 100% and every value in between is reachable.</p>
 */
public final class Sounds {

    /**
     * Amplitude of the prepared "loud" render. 2.0 covers the whole 100%..200% range with a single
     * extra clip per sample: the most it ever has to be attenuated is -6 dB.
     */
    static final float BOOST = 2.0f;

    /**
     * Soft-limit knee for the boost render, as a fraction of full scale. Samples below it are
     * scaled linearly; above it the curve flattens towards 1.0 instead of clipping square, which
     * matters only for a custom clip dropped into {@code config/suvoice/} - the shipped 苏 takes
     * peak around 0.3, so 2x stays untouched.
     */
    private static final double LIMIT_KNEE = 0.7;

    /** 苏跳跃1a / 2a / 3a - the pool the player hears on an ordinary jump. */
    private static final String[] JUMP_NORMAL_FILES = {"normal0.wav", "normal1.wav", "normal2.wav"};
    /** 苏跳跃1 / 2 - the rarer jump takes. */
    private static final String[] JUMP_RARE_FILES = {"rare0.wav", "rare1.wav"};
    /** 苏滚动1a / 2a - the pool the player hears when a sprint starts. */
    private static final String[] ROLL_NORMAL_FILES = {"roll_normal0.wav", "roll_normal1.wav"};
    /** 苏滚动1 - the rarer roll take. */
    private static final String[] ROLL_RARE_FILES = {"roll_rare0.wav"};
    /** 苏受伤1 / 2 / 3 - one pool, no rare split: the player asked for a plain chance. */
    private static final String[] HURT_FILES = {"hurt0.wav", "hurt1.wav", "hurt2.wav"};
    /** 苏撞击1 / 2 / 3 - one pool as well: rolling into a creature. */
    private static final String[] HIT_FILES = {"hit0.wav", "hit1.wav", "hit2.wav"};

    /** One loaded sample. There is exactly one per file: the mod never plays two at once. */
    static final class Voice {
        final Clip clip;
        final FloatControl gain;
        /**
         * The same sample pre-rendered {@link #BOOST} times louder, so a setting above 100% has
         * headroom the platform gain control cannot give: {@code MASTER_GAIN} stops at 0 dB, which
         * is exactly 100%. Null when the wav format could not be amplified in memory.
         */
        final Clip loud;
        final FloatControl loudGain;
        /** Wall clock (nanoTime) until which this sample is still audible. */
        long busyUntil;

        Voice(Clip clip, Clip loud) {
            this.clip = clip;
            this.gain = gainOf(clip);
            this.loud = loud;
            this.loudGain = gainOf(loud);
        }
    }

    /** A trigger's worth of samples: a common list, a rare list, and the state they share. */
    static final class Pool {
        final String id;
        final String[] normalFiles;
        final String[] rareFiles;
        final List<Voice> normal = new ArrayList<>();
        final List<Voice> rare = new ArrayList<>();
        int lastNormal = -1;
        int lastRare = -1;
        /** Last time this pool spoke, for its own cooldown. */
        long lastPlayAt;

        Pool(String id, String[] normalFiles, String[] rareFiles) {
            this.id = id;
            this.normalFiles = normalFiles;
            this.rareFiles = rareFiles;
        }

        int size() {
            return normal.size() + rare.size();
        }
    }

    static final Pool JUMP = new Pool("jump", JUMP_NORMAL_FILES, JUMP_RARE_FILES);
    static final Pool ROLL = new Pool("roll", ROLL_NORMAL_FILES, ROLL_RARE_FILES);
    /** No rare list: 苏受伤 is a single pool, the chance comes from {@code hurt_chance}. */
    static final Pool HURT = new Pool("hurt", HURT_FILES, new String[0]);
    /** Same shape, for 苏撞击. */
    static final Pool HIT = new Pool("hit", HIT_FILES, new String[0]);
    private static final List<Pool> POOLS = Arrays.asList(JUMP, ROLL, HURT, HIT);

    /**
     * Every clip of every pool, in load order. {@link #busy()} walks this list, which is what
     * makes the "no overlap" rule hold across the jump, roll and hurt sets rather than within one.
     */
    private static final List<Voice> ALL = new ArrayList<>();

    /** How many triggers ended in a sample, for the startup line and the tests. */
    public static volatile int playCount;

    /** Which file played last, e.g. "jump:normal1" - the debug log line reads it. */
    public static volatile String lastPlayed = "none";

    private Sounds() {
    }

    // ---------------------------------------------------------------- loading

    public static void load() {
        File dir = new File("config", "suvoice");
        boolean any = false;
        for (Pool pool : POOLS) {
            loadPool(dir, pool.normalFiles, pool.normal);
            loadPool(dir, pool.rareFiles, pool.rare);
            ALL.addAll(pool.normal);
            ALL.addAll(pool.rare);
            SuVoice.log("samples " + pool.id + ": normal=" + pool.normal.size() + "/"
                    + pool.normalFiles.length + ", rare=" + pool.rare.size() + "/"
                    + pool.rareFiles.length);
            for (int i = 0; i < pool.normal.size(); i++) {
                SuVoice.debug("  " + pool.id + " normal" + i + " " + describe(pool.normal.get(i).clip));
            }
            for (int i = 0; i < pool.rare.size(); i++) {
                SuVoice.debug("  " + pool.id + " rare" + i + " " + describe(pool.rare.get(i).clip));
            }
            any |= pool.size() > 0;
        }
        SuVoice.log("boost: " + boostCount() + "/" + ALL.size() + " samples can reach "
                + Math.round(BOOST * 100) + "%");
        if (!any) {
            SuVoice.log("no samples loaded - check assets/suvoice/sounds");
        }
    }

    private static void loadPool(File dir, String[] files, List<Voice> into) {
        for (String name : files) {
            Voice voice = openVoice(dir, name);
            if (voice != null) {
                into.add(voice);
            }
        }
    }

    private static Voice openVoice(File dir, String name) {
        File override = new File(dir, name);
        try {
            // A file in config/suvoice/ wins over the one packed into the jar, so a take can be
            // swapped without repacking.
            InputStream raw = override.isFile()
                    ? new FileInputStream(override)
                    : Sounds.class.getResourceAsStream("/assets/suvoice/sounds/" + name);
            if (raw == null) {
                SuVoice.log("missing sample " + name);
                return null;
            }
            try (InputStream in = new BufferedInputStream(raw)) {
                return decode(in, name);
            }
        } catch (Throwable t) {
            SuVoice.log("cannot load " + name + ": " + t);
            return null;
        }
    }

    /**
     * Decodes one wav twice: the clip as recorded, and a {@link #BOOST} render for volumes above
     * 100%. Both are built from the same in-memory PCM, so the two clips are sample-for-sample
     * identical in length and only differ in amplitude.
     */
    private static Voice decode(InputStream in, String name) throws Exception {
        AudioInputStream source =
                AudioSystem.getAudioInputStream(new ByteArrayInputStream(readAll(in)));
        AudioFormat format = source.getFormat();
        byte[] pcm = readAll(source);

        Clip base = clipOf(pcm, format);
        Clip loud = null;
        byte[] boosted = amplify(pcm, format, BOOST);
        if (boosted == null) {
            SuVoice.log("cannot boost " + name + " (" + format.getEncoding() + " "
                    + format.getSampleSizeInBits() + " bit): 100% is its maximum");
        } else {
            try {
                loud = clipOf(boosted, format);
            } catch (Throwable t) {
                SuVoice.log("boost render failed for " + name + ": " + t);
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

    /**
     * Scales 8- and 16-bit PCM in place-copy, through {@link #limit(double)}.
     *
     * <p>The shipped takes are all 16-bit signed, but a hand-dropped override may be 8-bit, and
     * anything else (a compressed wav, 24-bit) simply returns null: that sample then plays at its
     * recorded level, and only the 100%..200% half of its slider goes flat. Losing the boost is
     * better than refusing the file.</p>
     */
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

    /**
     * The limiter the boost render goes through: linear below the knee, a tanh bend above it, and
     * never past full scale. Kept public and free of audio state so the headless tests can pin the
     * shape down.
     */
    public static double limit(double value) {
        double magnitude = Math.abs(value);
        if (magnitude <= LIMIT_KNEE) {
            return value;
        }
        double over = (magnitude - LIMIT_KNEE) / (1.0 - LIMIT_KNEE);
        double shaped = LIMIT_KNEE + (1.0 - LIMIT_KNEE) * Math.tanh(over);
        return value < 0.0 ? -shaped : shaped;
    }

    private static byte[] readAll(InputStream in) throws java.io.IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream(Math.max(4096, in.available()));
        byte[] buffer = new byte[8192];
        int read;
        while ((read = in.read(buffer)) > 0) {
            out.write(buffer, 0, read);
        }
        return out.toByteArray();
    }

    // ----------------------------------------------------------- triggering

    /** The jump hook: three common takes and two rarer ones. */
    public static boolean onJump() {
        return trigger(JUMP, Config.enabled, Config.volume, Config.effectiveNormalChance(),
                Config.rareChance, Config.cooldownMs);
    }

    /** The roll hook: fired once when a sprint starts, two common takes and one rarer one. */
    public static boolean onRoll() {
        return trigger(ROLL, Config.rollEnabled, Config.rollVolume,
                Config.effectiveRollNormalChance(), Config.rollRareChance, Config.rollCooldownMs);
    }

    /**
     * The hurt hook: fired when the health bar drops. Three takes, one chance, no rare pool - the
     * one set the player asked for without a split.
     */
    public static boolean onHurt() {
        return trigger(HURT, Config.hurtEnabled, Config.hurtVolume,
                Config.hurtChance, 0.0, Config.hurtCooldownMs);
    }

    /**
     * The hit hook: a roll banged into a living thing. Three takes, one chance, no rare pool -
     * same shape as the hurt set. Fired at most once per scan, whatever the crowd in front.
     */
    public static boolean onHit() {
        return trigger(HIT, Config.hitEnabled, Config.hitVolume,
                Config.hitChance, 0.0, Config.hitCooldownMs);
    }

    /**
     * Rolls one pool pair. The rare pool goes first: it is meant to be the surprise, so when both
     * chances are set high the rare one still gets its turn. Returns true when a sample started.
     */
    private static boolean trigger(Pool pool, boolean enabled, float volume, double normal,
                                   double rare, long cooldown) {
        if (!enabled) {
            return false;
        }
        long now = System.currentTimeMillis();
        if (cooldown > 0 && pool.lastPlayAt > 0 && now - pool.lastPlayAt < cooldown) {
            return false;
        }
        if (busy()) {
            return false;
        }
        int which = roll(ThreadLocalRandom.current().nextDouble(), normal, rare);
        if (which == POOL_RARE) {
            return play(pool, true, volume);
        }
        if (which == POOL_NORMAL) {
            return play(pool, false, volume);
        }
        return false;
    }

    public static final int POOL_NONE = 0;
    public static final int POOL_NORMAL = 1;
    public static final int POOL_RARE = 2;

    /**
     * Which pool a single roll of {@code [0,1)} lands in.
     *
     * <p>The rare pool owns the first slice, so raising both sliders still lets the rare takes
     * through - and the common pool is capped at whatever the rare one leaves, which is why the
     * screen prints the split it actually gets. Split out from the triggers so the chances can be
     * tested without an audio device in the way.</p>
     */
    public static int roll(double value, double normal, double rare) {
        double rareSlice = Math.max(0.0, Math.min(1.0, rare));
        if (value < rareSlice) {
            return POOL_RARE;
        }
        double normalSlice = Math.max(0.0, Math.min(normal, 1.0 - rareSlice));
        if (value < rareSlice + normalSlice) {
            return POOL_NORMAL;
        }
        return POOL_NONE;
    }

    /** Plays one sample from the given pool, preferring a different take than the last one. */
    private static boolean play(Pool pool, boolean rare, float volume) {
        List<Voice> list = rare ? pool.rare : pool.normal;
        if (list.isEmpty()) {
            return false;
        }
        int index = pick(list.size(), rare ? pool.lastRare : pool.lastNormal);
        if (rare) {
            pool.lastRare = index;
        } else {
            pool.lastNormal = index;
        }
        lastPlayed = pool.id + ":" + (rare ? "rare" : "normal") + index;
        start(list.get(index), volume);
        playCount++;
        pool.lastPlayAt = System.currentTimeMillis();
        return true;
    }

    /** A random index, but never the one just used while there is another to choose from. */
    private static int pick(int size, int last) {
        if (size <= 1) {
            return 0;
        }
        int index = ThreadLocalRandom.current().nextInt(size);
        if (index == last) {
            index = (index + 1 + ThreadLocalRandom.current().nextInt(size - 1)) % size;
        }
        return index;
    }

    private static void start(Voice voice, float volume) {
        if (voice == null || voice.clip == null) {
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
            // Trust the sample's own length a little past the end: Clip.isRunning() lags and the
            // audible tail is what would overlap, not the buffer state.
            voice.busyUntil = System.nanoTime()
                    + clip.getMicrosecondLength() * 1000L + 40_000_000L;
        } catch (Throwable ignored) {
        }
    }

    private static void stop(Clip clip) {
        if (clip == null) {
            return;
        }
        try {
            clip.stop();
        } catch (Throwable ignored) {
        }
    }

    /** True while any sample of either set is still audible. */
    public static boolean busy() {
        long now = System.nanoTime();
        for (Voice voice : ALL) {
            if (voice.busyUntil > now) {
                return true;
            }
            if (isRunning(voice.clip) || isRunning(voice.loud)) {
                return true;
            }
        }
        return false;
    }

    // --------------------------------------------------------------- preview

    public static final int PREVIEW_JUMP_NORMAL = 0;
    public static final int PREVIEW_JUMP_RARE = 1;
    public static final int PREVIEW_ROLL_NORMAL = 2;
    public static final int PREVIEW_ROLL_RARE = 3;
    public static final int PREVIEW_HURT = 4;
    public static final int PREVIEW_HIT = 5;

    /** For the settings screen: a one-shot preview that ignores chances and cooldown. */
    public static void preview(int code) {
        Pool pool = poolOf(code);
        boolean rare = isRare(code);
        List<Voice> list = rare ? pool.rare : pool.normal;
        if (list.isEmpty() || busy()) {
            return;
        }
        play(pool, rare, volumeOf(pool));
    }

    private static Pool poolOf(int code) {
        if (code >= PREVIEW_HIT) {
            return HIT;
        }
        if (code >= PREVIEW_HURT) {
            return HURT;
        }
        return code >= PREVIEW_ROLL_NORMAL ? ROLL : JUMP;
    }

    private static boolean isRare(int code) {
        return code == PREVIEW_JUMP_RARE || code == PREVIEW_ROLL_RARE;
    }

    /** Each set previews at its own volume, so a slider drag sounds the way it will in game. */
    private static float volumeOf(Pool pool) {
        if (pool == ROLL) {
            return Config.rollVolume;
        }
        if (pool == HURT) {
            return Config.hurtVolume;
        }
        if (pool == HIT) {
            return Config.hitVolume;
        }
        return Config.volume;
    }

    public static void halt() {
        for (Voice voice : ALL) {
            stop(voice.clip);
            stop(voice.loud);
            voice.busyUntil = 0L;
        }
    }

    // ---------------------------------------------------------------- counts

    /** How many loaded samples have a loud render, i.e. can actually exceed 100%. */
    public static int boostCount() {
        int count = 0;
        for (Voice voice : ALL) {
            if (voice.loud != null) {
                count++;
            }
        }
        return count;
    }

    /** Samples loaded across all three sets. */
    public static int sampleCount() {
        return ALL.size();
    }

    public static int normalCount() {
        return JUMP.normal.size();
    }

    public static int rareCount() {
        return JUMP.rare.size();
    }

    public static int rollNormalCount() {
        return ROLL.normal.size();
    }

    public static int rollRareCount() {
        return ROLL.rare.size();
    }

    public static int hurtCount() {
        return HURT.normal.size();
    }

    public static int hitCount() {
        return HIT.normal.size();
    }

    // --------------------------------------------------------------- helpers

    private static boolean isRunning(Clip clip) {
        try {
            return clip.isRunning();
        } catch (Throwable t) {
            return false;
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

    public static String describe(Clip clip) {
        if (clip == null) {
            return "missing";
        }
        return String.format("%.2fs/%dHz/%dch",
                clip.getMicrosecondLength() / 1_000_000.0,
                (int) clip.getFormat().getSampleRate(),
                clip.getFormat().getChannels());
    }

    /** "0.49s 0.35s 0.88s / 1.11s 1.42s | 1.14s 1.44s / 1.83s | 0.49s 0.37s 0.49s" */
    public static String describeAll() {
        StringBuilder sb = new StringBuilder();
        for (int p = 0; p < POOLS.size(); p++) {
            Pool pool = POOLS.get(p);
            if (p > 0) {
                sb.append(" | ");
            }
            appendDurations(sb, pool.normal);
            if (!pool.rare.isEmpty()) {
                sb.append(" / ");
                appendDurations(sb, pool.rare);
            }
        }
        return sb.toString();
    }

    private static void appendDurations(StringBuilder sb, List<Voice> list) {
        for (int i = 0; i < list.size(); i++) {
            if (i > 0) {
                sb.append(' ');
            }
            sb.append(describe(list.get(i).clip));
        }
    }
}
