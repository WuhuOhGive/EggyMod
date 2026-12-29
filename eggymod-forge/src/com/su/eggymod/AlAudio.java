package com.su.eggymod;

import org.lwjgl.openal.AL10;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Executor;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * OpenAL playback on top of Minecraft's own sound engine context.
 *
 * <p>Used when the runtime has no Java Sound mixer (Android launchers such as FCL / Pojav):
 * Minecraft's OpenAL runs there for vanilla sounds, so the same buffers and sources play fine
 * through LWJGL. Every OpenAL call is posted onto the game's sound executor thread - the thread
 * that owns the context and its LWJGL capabilities - found reflectively on the client's
 * {@code SoundManager}, so no extra context or device is opened and no Minecraft class names
 * are compiled in (works for both Fabric intermediary and Forge SRG runtime names).</p>
 */
final class AlAudio {

    /** Sound-manager classes in Fabric intermediary and Forge/Mojmap runtimes. */
    private static final String[] MANAGER_TYPES = {
            "net.minecraft.class_1144",
            "net.minecraft.client.sounds.SoundManager",
            "net.minecraft.client.sound.SoundManager",
    };
    /** The object that owns the sound executor: Fabric SoundSystem / Forge SoundEngine. */
    private static final String[] ENGINE_TYPES = {
            "net.minecraft.class_1140",
            "net.minecraft.client.sounds.SoundEngine",
            "net.minecraft.client.sound.SoundSystem",
            "net.minecraft.client.sounds.SoundSystem",
    };
    /** The sound executor itself. */
    private static final String[] EXECUTOR_TYPES = {
            "net.minecraft.class_4238",
            "net.minecraft.client.sounds.SoundEngineExecutor",
            "net.minecraft.client.sound.SoundExecutor",
    };

    /** Reused sources for one-shot clips; growth limit keeps OpenAL from running dry. */
    private static final int HARD_SOURCE_LIMIT = 48;

    private static volatile Executor executor;
    private static final AtomicBoolean waitingLogged = new AtomicBoolean();
    private static final AtomicBoolean taskFailureLogged = new AtomicBoolean();
    private static final AtomicBoolean playErrorLogged = new AtomicBoolean();
    private static final List<Integer> SOURCES = new ArrayList<>();
    /** Sound-thread only: which clip currently owns each pooled source id. */
    private static final Map<Integer, Clip> OWNERS = new HashMap<>();

    private AlAudio() {
    }

    static void submit(Runnable task) {
        Executor ex = executor;
        if (ex == null) {
            ex = locateExecutor();
            if (ex == null) {
                if (waitingLogged.compareAndSet(false, true)) {
                    EggyMod.log("openal audio: waiting for Minecraft sound engine");
                }
                return;
            }
            executor = ex;
            EggyMod.log("openal audio: using Minecraft's OpenAL context (sound thread)");
        }
        try {
            ex.execute(() -> {
                try {
                    task.run();
                } catch (Throwable t) {
                    if (taskFailureLogged.compareAndSet(false, true)) {
                        EggyMod.log("openal audio task failed: " + t);
                    }
                }
            });
        } catch (Throwable t) {
            if (taskFailureLogged.compareAndSet(false, true)) {
                EggyMod.log("openal audio submit failed: " + t);
            }
        }
    }

    private static Executor locateExecutor() {
        Object client;
        try {
            client = GameRefs.newClient();
        } catch (Throwable t) {
            return null;
        }
        if (client == null) {
            return null;
        }
        try {
            Object manager = null;
            for (Method m : client.getClass().getMethods()) {
                if (m.getParameterCount() == 0 && matches(m.getReturnType().getName(), MANAGER_TYPES)) {
                    m.setAccessible(true);
                    manager = m.invoke(client);
                    break;
                }
            }
            if (manager == null) {
                manager = readField(client, MANAGER_TYPES);
            }
            if (manager == null) {
                return null;
            }
            Object engine = readField(manager, ENGINE_TYPES);
            if (engine == null) {
                return null;
            }
            Object found = readField(engine, EXECUTOR_TYPES);
            if (found instanceof Executor) {
                return (Executor) found;
            }
            for (Field f : engine.getClass().getDeclaredFields()) {
                if (Executor.class.isAssignableFrom(f.getType())) {
                    f.setAccessible(true);
                    Object value = f.get(engine);
                    if (value instanceof Executor) {
                        return (Executor) value;
                    }
                }
            }
        } catch (Throwable t) {
            if (taskFailureLogged.compareAndSet(false, true)) {
                EggyMod.log("openal audio locate failed: " + t);
            }
        }
        return null;
    }

    private static boolean matches(String name, String[] candidates) {
        for (String candidate : candidates) {
            if (candidate.equals(name)) {
                return true;
            }
        }
        return false;
    }

    private static Object readField(Object holder, String[] typeNames) {
        if (holder == null) {
            return null;
        }
        for (Field f : holder.getClass().getDeclaredFields()) {
            if (!matches(f.getType().getName(), typeNames)) {
                continue;
            }
            try {
                f.setAccessible(true);
                Object value = f.get(holder);
                if (value != null) {
                    return value;
                }
            } catch (Throwable ignored) {
            }
        }
        return null;
    }

    /** Sound-thread only: hand out a stopped source, growing the pool up to the hard limit. */
    private static int acquireSource() {
        for (int i = 0; i < SOURCES.size(); i++) {
            int id = SOURCES.get(i);
            if (!AL10.alIsSource(id)) {
                id = AL10.alGenSources();
                SOURCES.set(i, id);
                configure(id);
                return id;
            }
            if (AL10.alGetSourcei(id, AL10.AL_SOURCE_STATE) != AL10.AL_PLAYING) {
                configure(id);
                return id;
            }
        }
        if (SOURCES.size() < HARD_SOURCE_LIMIT) {
            int id = AL10.alGenSources();
            configure(id);
            SOURCES.add(id);
            return id;
        }
        // Only reached with dozens of simultaneous mod sounds: reuse the first one.
        int id = SOURCES.get(0);
        OWNERS.remove(id);
        if (!AL10.alIsSource(id)) {
            id = AL10.alGenSources();
            SOURCES.set(0, id);
        }
        AL10.alSourceStop(id);
        configure(id);
        return id;
    }

    private static void configure(int source) {
        AL10.alSourcei(source, AL10.AL_SOURCE_RELATIVE, AL10.AL_TRUE);
        AL10.alSource3f(source, AL10.AL_POSITION, 0f, 0f, 0f);
        AL10.alSourcef(source, AL10.AL_ROLLOFF_FACTOR, 0f);
    }

    /** One PCM sample played through a pooled OpenAL source, mirroring SoundClip's state API. */
    static final class Clip implements SoundClip.Backend {

        private final SoundData data;
        private final long lengthMicros;
        private final boolean boosted;

        /** Caller-side state for isRunning()/position; the OpenAL calls happen on the sound thread. */
        private volatile float gain;
        private volatile boolean looping;
        private volatile boolean loopActive;
        private volatile long startNanos;
        private volatile long endNanos;

        /** Sound-thread-owned handles. */
        private int bufferId;
        private int sourceId;

        Clip(SoundData data, boolean boosted) {
            this.data = data;
            this.boosted = boosted;
            this.lengthMicros = data.durationMicros();
            this.gain = boosted ? 1f : SoundClip.MOBILE_TRIM;
        }

        @Override
        public boolean isRunning() {
            if (looping) {
                return loopActive;
            }
            long end = endNanos;
            return end != 0L && System.nanoTime() < end;
        }

        @Override
        public void play(boolean loop) {
            long now = System.nanoTime();
            looping = loop;
            loopActive = loop;
            startNanos = now;
            long durationNanos = lengthMicros * 1000L;
            endNanos = loop ? now + durationNanos : now + durationNanos + 20_000_000L;
            AlAudio.submit(this::doPlay);
        }

        @Override
        public void stop() {
            looping = false;
            loopActive = false;
            endNanos = 0L;
            AlAudio.submit(this::doStop);
        }

        @Override
        public void setGain(float linear) {
            float clamped = linear <= 0f ? 0f : Math.min(1f, linear);
            gain = clamped;
            AlAudio.submit(() -> doSetGain(clamped));
        }

        @Override
        public long positionMicros() {
            long elapsed = (System.nanoTime() - startNanos) / 1000L;
            if (elapsed < 0L) {
                elapsed = 0L;
            }
            if (lengthMicros > 0L && elapsed > lengthMicros) {
                elapsed = lengthMicros;
            }
            return elapsed;
        }

        @Override
        public long lengthMicros() {
            return lengthMicros;
        }

        @Override
        public float sampleRate() {
            return data.sampleRate;
        }

        @Override
        public int channels() {
            return data.channels;
        }

        private void doPlay() {
            if (sourceId != 0) {
                if (OWNERS.get(sourceId) == this && AL10.alIsSource(sourceId)) {
                    AL10.alSourceStop(sourceId);
                    AL10.alSourcei(sourceId, AL10.AL_BUFFER, 0);
                    OWNERS.remove(sourceId);
                }
                sourceId = 0;
            }
            if (bufferId != 0 && !AL10.alIsBuffer(bufferId)) {
                bufferId = 0;
            }
            if (bufferId == 0) {
                bufferId = upload();
            }
            int source = acquireSource();
            OWNERS.put(source, this);
            AL10.alSourcei(source, AL10.AL_BUFFER, bufferId);
            AL10.alSourcei(source, AL10.AL_LOOPING, looping ? AL10.AL_TRUE : AL10.AL_FALSE);
            AL10.alSourcef(source, AL10.AL_GAIN, gain);
            AL10.alSourcePlay(source);
            sourceId = source;
            int err = AL10.alGetError();
            if (err != AL10.AL_NO_ERROR && playErrorLogged.compareAndSet(false, true)) {
                EggyMod.log("openal play error 0x" + Integer.toHexString(err)
                        + " (source " + source + ", buffer " + bufferId + ", gain " + gain + ")");
            }
        }

        private void doStop() {
            if (sourceId == 0) {
                return;
            }
            if (OWNERS.get(sourceId) == this) {
                if (AL10.alIsSource(sourceId)) {
                    AL10.alSourceStop(sourceId);
                    AL10.alSourcei(sourceId, AL10.AL_BUFFER, 0);
                }
                OWNERS.remove(sourceId);
            }
            sourceId = 0;
        }

        private void doSetGain(float value) {
            if (sourceId != 0 && OWNERS.get(sourceId) == this && AL10.alIsSource(sourceId)) {
                AL10.alSourcef(sourceId, AL10.AL_GAIN, value);
            }
        }

        private int upload() {
            int buffer = AL10.alGenBuffers();
            ByteBuffer direct = ByteBuffer.allocateDirect(data.pcm.length).order(ByteOrder.nativeOrder());
            direct.put(data.pcm);
            direct.flip();
            int format = data.channels == 1 ? AL10.AL_FORMAT_MONO16 : AL10.AL_FORMAT_STEREO16;
            AL10.alBufferData(buffer, format, direct, data.sampleRate);
            return buffer;
        }
    }
}
