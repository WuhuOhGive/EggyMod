package com.su.eggymod;

import java.util.Locale;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * One playable sound clip. Desktops keep using the JDK's Java Sound {@code Clip} (the original
 * behaviour); when Java Sound is missing - as on FCL / Pojav Android runtimes - it transparently
 * plays the same PCM through Minecraft's OpenAL context instead (see {@link AlAudio}).
 */
public final class SoundClip {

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

    private final Backend backend;
    private final long lengthMicros;
    private final int sampleRate;
    private final int channels;

    private SoundClip(Backend backend, SoundData data) {
        this.backend = backend;
        this.lengthMicros = data.durationMicros();
        this.sampleRate = data.sampleRate;
        this.channels = data.channels;
    }

    /** Opens one clip from decoded PCM, or null when no audio backend can be created. */
    public static SoundClip open(SoundData data) {
        if (data == null || data.pcm.length == 0) {
            return null;
        }
        Backend backend = createBackend(data);
        if (backend == null) {
            return null;
        }
        return new SoundClip(backend, data);
    }

    private static synchronized Backend createBackend(SoundData data) {
        if (backendKind == UNKNOWN) {
            if (forcedOpenAl()) {
                backendKind = OPENAL;
                EggyMod.log("audio: mobile runtime detected, using OpenAL (Minecraft sound engine)");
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
                return new AlAudio.Clip(data);
            } catch (Throwable t) {
                backendKind = NONE;
                if (openAlLogged.compareAndSet(false, true)) {
                    EggyMod.log("audio: OpenAL backend unavailable (" + t + ")");
                }
            }
        }
        return null;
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

    public void setGain(float linear) {
        try {
            backend.setGain(linear);
        } catch (Throwable ignored) {
        }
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
