package com.su.eggymod;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.Locale;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * One playable sound clip. Desktops keep using the JDK's Java Sound {@code Clip} (the original
 * behaviour); when Java Sound is missing - as on FCL / Pojav Android runtimes - it transparently
 * plays the same PCM through Minecraft's OpenAL context instead (see {@link AlAudio}).
 *
 * <p>Mobile runtimes get a fixed output headroom ({@link #MOBILE_TRIM}) on the normal renders:
 * our voices are peak-normalised (about 0.95 full scale) and at gain 1.0 they drive a phone's
 * output chain into hard clipping (loud, gritty, buzzing). The boosted render (above 100% volume)
 * is left untrimmed so the volume sliders can still reach full scale when wanted.</p>
 */
public final class SoundClip {

    /** Linear output trim applied on mobile runtimes for the non-boosted renders. */
    static final float MOBILE_TRIM = 0.55f;

    interface Backend {
        boolean isRunning();
        void play(boolean loop);
        void stop();
        void setGain(float linear);
        long positionMicros();
        long lengthMicros();
        float sampleRate();
        int channels();
    }

    private static final int UNKNOWN = 0;
    private static final int JDK = 1;
    private static final int OPENAL = 2;
    private static final int NONE = 3;

    private static int backendKind;
    private static final AtomicBoolean openAlLogged = new AtomicBoolean();
    private static Boolean mobileRuntime;
    private static String backendOverride;

    private final Backend backend;
    private final boolean boosted;
    private final float trim;
    private final long lengthMicros;
    private final int sampleRate;
    private final int channels;

    private SoundClip(Backend backend, SoundData data, boolean boosted, float trim) {
        this.backend = backend;
        this.boosted = boosted;
        this.trim = trim;
        this.lengthMicros = data.durationMicros();
        this.sampleRate = data.sampleRate;
        this.channels = data.channels;
    }

    /** Opens one clip from decoded PCM, or null when no audio backend can be created. */
    public static SoundClip open(SoundData data) {
        return open(data, false);
    }

    /**
     * Opens the soft-limited loud render used when a volume slider goes above 100%. It already
     * carries the boost in its samples, so it is not trimmed on mobile.
     */
    public static SoundClip openBoosted(SoundData data) {
        return open(data, true);
    }

    private static SoundClip open(SoundData data, boolean boosted) {
        if (data == null || data.pcm.length == 0) {
            return null;
        }
        Backend backend = createBackend(data, boosted);
        if (backend == null) {
            return null;
        }
        boolean mobile = isMobileRuntime();
        float trim = (mobile && !boosted) ? MOBILE_TRIM : 1f;
        SoundClip clip = new SoundClip(backend, data, boosted, trim);
        if (trim != 1f) {
            try {
                backend.setGain(trim);
            } catch (Throwable ignored) {
            }
        }
        return clip;
    }

    private static synchronized Backend createBackend(SoundData data, boolean boosted) {
        if (backendKind == UNKNOWN) {
            String forced = backendOverride();
            if ("java".equals(forced)) {
                try {
                    JdkClip.probe();
                    backendKind = JDK;
                    EggyMod.log("audio: backend forced to Java Sound");
                } catch (Throwable t) {
                    backendKind = OPENAL;
                    EggyMod.log("audio: forced Java Sound unavailable (" + t + "), using OpenAL");
                }
            } else if ("openal".equals(forced)) {
                backendKind = OPENAL;
                EggyMod.log("audio: backend forced to OpenAL");
            } else if (forcedOpenAl()) {
                backendKind = OPENAL;
                EggyMod.log("audio: mobile runtime detected, using OpenAL (Minecraft sound engine, trim "
                        + MOBILE_TRIM + ")");
            } else {
                try {
                    JdkClip.probe();
                    backendKind = JDK;
                } catch (Throwable t) {
                    backendKind = OPENAL;
                    if (openAlLogged.compareAndSet(false, true)) {
                        EggyMod.log("audio: Java Sound unavailable (" + t + "), using OpenAL");
                    }
                }
            }
        }
        if (backendKind == JDK) {
            try {
                return new JdkClip(data);
            } catch (Throwable t) {
                backendKind = OPENAL;
                if (openAlLogged.compareAndSet(false, true)) {
                    EggyMod.log("audio: Java Sound open failed (" + t + "), using OpenAL");
                }
            }
        }
        if (backendKind == OPENAL) {
            try {
                return new AlAudio.Clip(data, boosted);
            } catch (Throwable t) {
                backendKind = NONE;
                if (openAlLogged.compareAndSet(false, true)) {
                    EggyMod.log("audio: OpenAL backend unavailable (" + t + ")");
                }
            }
        }
        return null;
    }

    /** Cached result of {@link #forcedOpenAl()}. */
    private static boolean isMobileRuntime() {
        Boolean cached = mobileRuntime;
        if (cached == null) {
            cached = forcedOpenAl();
            mobileRuntime = cached;
        }
        return cached;
    }

    /**
     * Optional override read from {@code config/eggymod/audio_backend.txt}: {@code java} tries the
     * JDK/launcher Java Sound implementation first, {@code openal} forces Minecraft's OpenAL.
     * Anything else (or a missing file) keeps the automatic choice.
     */
    private static String backendOverride() {
        String cached = backendOverride;
        if (cached != null) {
            return cached;
        }
        String value = "";
        try {
            File file = new File(Config.configDir(), "audio_backend.txt");
            if (file.isFile()) {
                String text = new String(Files.readAllBytes(file.toPath()), StandardCharsets.UTF_8)
                        .trim().toLowerCase(Locale.ROOT);
                if (text.startsWith("java") || text.startsWith("jdk")) {
                    value = "java";
                } else if (text.startsWith("openal") || text.equals("al")) {
                    value = "openal";
                }
            }
        } catch (Throwable ignored) {
        }
        backendOverride = value;
        return value;
    }

    /** True on Android launchers (FCL / Pojav) even if a stub Java Sound class happens to exist. */
    private static boolean forcedOpenAl() {
        String os = System.getProperty("os.name", "").toLowerCase(Locale.ROOT);
        if (os.contains("android")) {
            return true;
        }
        for (String name : new String[]{"FCL_NATIVEDIR", "POJAV_NATIVEDIR", "MOD_ANDROID_RUNTIME",
                "FCL_VERSION_CODE", "ANDROID_ROOT", "ANDROID_DATA"}) {
            String value = System.getenv(name);
            if (value != null && !value.isEmpty()) {
                return true;
            }
        }
        try {
            if (new java.io.File("/system/build.prop").exists()) {
                return true;
            }
        } catch (Throwable ignored) {
        }
        String vendor = System.getProperty("java.vendor", "").toLowerCase(Locale.ROOT);
        String vm = System.getProperty("java.vm.name", "").toLowerCase(Locale.ROOT);
        return vendor.contains("android") || vm.contains("dalvik") || vm.contains("art");
    }

    public boolean isRunning() {
        try {
            return backend.isRunning();
        } catch (Throwable t) {
            return false;
        }
    }

    /** Stops and restarts from the first frame; loops forever when {@code loop} is true. */
    public void play(boolean loop) {
        try {
            backend.play(loop);
        } catch (Throwable ignored) {
        }
    }

    public void stop() {
        try {
            backend.stop();
        } catch (Throwable ignored) {
        }
    }

    /** Linear gain requested by the player (1.0 = full scale before the mobile headroom trim). */
    public void setGain(float linear) {
        try {
            backend.setGain(linear * trim);
        } catch (Throwable ignored) {
        }
    }

    public boolean isBoosted() {
        return boosted;
    }

    public long positionMicros() {
        try {
            return backend.positionMicros();
        } catch (Throwable t) {
            return 0L;
        }
    }

    public long lengthMicros() {
        return lengthMicros;
    }

    public float sampleRate() {
        return sampleRate;
    }

    public int channels() {
        return channels;
    }
}
