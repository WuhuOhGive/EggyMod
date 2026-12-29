package com.su.eggymod;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.Locale;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * One playable sound clip.
 *
 * <p>Desktop builds keep using the JDK's Java Sound {@code Clip}. On Android launchers (FCL /
 * Pojav), playback goes through {@link VanillaClip} -> Minecraft's own {@code SoundManager} and
 * {@code SoundEngine}, i.e. the exact same OpenAL pipeline as vanilla sounds. Running our own
 * parallel audio stack (Java Sound bridge or hand-rolled OpenAL sources) on those launchers
 * caused severe distortion ("full-loss" crackling), so the vanilla path is now the default
 * there; {@link AlAudio} remains available as a fallback and for diagnostics.</p>
 *
 * <p>Mobile runtimes also get a small output headroom ({@link #MOBILE_TRIM}) on the normal
 * renders; boosted renders (volume slider above 100%) are left untrimmed.</p>
 */
public final class SoundClip {

    /** Linear output trim applied on mobile runtimes for the non-boosted renders. */
    static final float MOBILE_TRIM = 0.85f;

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
    private static final int VANILLA = 4;

    private static int backendKind;
    private static final AtomicBoolean backendLogged = new AtomicBoolean();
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
                    logBackend("Java Sound (forced)");
                } catch (Throwable t) {
                    backendKind = VANILLA;
                    logBackend("Minecraft SoundManager (Java Sound forced but unavailable: " + t + ")");
                }
            } else if ("openal".equals(forced)) {
                backendKind = OPENAL;
                logBackend("OpenAL (forced)");
            } else if ("vanilla".equals(forced)) {
                backendKind = VANILLA;
                logBackend("Minecraft SoundManager (forced)");
            } else if (forcedOpenAl()) {
                if (VanillaClip.probe()) {
                    backendKind = VANILLA;
                    logBackend("Minecraft SoundManager (mobile; trim " + MOBILE_TRIM + ")");
                } else {
                    backendKind = OPENAL;
                    logBackend("OpenAL (mobile, SoundManager unavailable; trim " + MOBILE_TRIM + ")");
                }
            } else {
                try {
                    JdkClip.probe();
                    backendKind = JDK;
                } catch (Throwable t) {
                    backendKind = VanillaClip.probe() ? VANILLA : OPENAL;
                    logBackend("Java Sound unavailable (" + t + "), using "
                            + (backendKind == VANILLA ? "Minecraft SoundManager" : "OpenAL"));
                }
            }
        }
        if (backendKind == JDK) {
            try {
                return new JdkClip(data);
            } catch (Throwable t) {
                backendKind = VanillaClip.probe() ? VANILLA : OPENAL;
                logBackend("Java Sound open failed (" + t + "), using "
                        + (backendKind == VANILLA ? "Minecraft SoundManager" : "OpenAL"));
            }
        }
        if (backendKind == VANILLA) {
            try {
                return new VanillaClip(data, boosted);
            } catch (Throwable t) {
                backendKind = OPENAL;
                logBackend("Minecraft SoundManager failed (" + t + "), using OpenAL");
            }
        }
        if (backendKind == OPENAL) {
            try {
                return new AlAudio.Clip(data, boosted);
            } catch (Throwable t) {
                backendKind = NONE;
                logBackend("OpenAL backend unavailable (" + t + ")");
            }
        }
        return null;
    }

    private static void logBackend(String detail) {
        if (backendLogged.compareAndSet(false, true)) {
            EggyMod.log("audio: backend = " + detail);
        }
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
     * Optional override read from {@code config/eggymod/audio_backend.txt}: {@code vanilla} uses
     * Minecraft's own SoundManager, {@code java} tries the launcher's Java Sound, {@code openal}
     * forces our OpenAL path. Anything else (or a missing file) keeps the automatic choice.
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
                } else if (text.startsWith("vanilla") || text.startsWith("mc")) {
                    value = "vanilla";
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
