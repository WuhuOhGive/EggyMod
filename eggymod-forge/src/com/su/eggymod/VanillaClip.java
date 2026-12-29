package com.su.eggymod;

import java.lang.reflect.Field;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.Locale;

/**
 * Plays decoded mod audio through Minecraft's own {@code SoundManager} / {@code SoundEngine}.
 *
 * <p>This is the same code path vanilla Minecraft sounds use: PCM is pre-encoded as Ogg Vorbis
 * resources under {@code assets/eggymod/sounds/} and registered in {@code sounds.json}, so
 * Minecraft's own {@code SoundBufferLibrary} / {@code Library} / {@code SoundEngineExecutor}
 * handle decoding, resampling, source allocation, buffering and mixing. No {@code javax.sound},
 * no parallel OpenAL device, no custom source pool - which avoids the severe distortion seen on
 * FCL / Android launchers where an independent audio bridge collides with the game's context.</p>
 *
 * <p>All Minecraft class and member names are resolved reflectively with Fabric intermediary,
 * Forge SRG and Mojmap candidates, so the same file works in both builds.</p>
 */
final class VanillaClip implements SoundClip.Backend {

    private static final String[] MANAGER_TYPES = {
            "net.minecraft.class_1144", "net.minecraft.client.sounds.SoundManager"
    };
    private static final String[] INSTANCE_TYPES = {
            "net.minecraft.class_1113", "net.minecraft.client.resources.sounds.SoundInstance"
    };
    private static final String[] LOCATION_TYPES = {
            "net.minecraft.class_2960", "net.minecraft.resources.ResourceLocation"
    };
    private static final String[] SOURCE_TYPES = {
            "net.minecraft.class_3419", "net.minecraft.sounds.SoundSource"
    };
    private static final String[] ATTENUATION_TYPES = {
            "net.minecraft.class_1113$class_1114",
            "net.minecraft.client.resources.sounds.SoundInstance$Attenuation"
    };
    private static final String[] WEIGHTED_TYPES = {
            "net.minecraft.class_1146", "net.minecraft.client.sounds.WeighedSoundEvents"
    };

    /** SoundManager methods: intermediary, SRG, Mojmap. */
    private static final String[] M_PLAY = {"method_4873", "m_120367_", "play"};
    private static final String[] M_STOP = {"method_4870", "m_120399_", "stop"};
    private static final String[] M_GET_EVENT = {"method_4869", "m_120384_", "getSoundEvent"};
    private static final String[] M_PICK_SOUND = {"method_4887", "m_213718_", "getSound"};
    private static final String[] M_NEW_RANDOM = {"method_43221", "m_235150_", "createUnseededRandom"};

    /** SoundInstance interface methods: intermediary, SRG, Mojmap. */
    private static final String[] M_LOCATION = {"method_4775", "m_7904_", "getLocation"};
    private static final String[] M_RESOLVE = {"method_4783", "m_6775_", "resolve"};
    private static final String[] M_GET_SOUND = {"method_4776", "m_5891_", "getSound"};
    private static final String[] M_GET_SOURCE = {"method_4774", "m_8070_", "getSource"};
    private static final String[] M_IS_LOOPING = {"method_4786", "m_7775_", "isLooping"};
    private static final String[] M_IS_RELATIVE = {"method_4787", "m_7796_", "isRelative"};
    private static final String[] M_GET_DELAY = {"method_4780", "m_7766_", "getDelay"};
    private static final String[] M_GET_VOLUME = {"method_4781", "m_7769_", "getVolume"};
    private static final String[] M_GET_PITCH = {"method_4782", "m_7783_", "getPitch"};
    private static final String[] M_GET_X = {"method_4784", "m_7772_", "getX"};
    private static final String[] M_GET_Y = {"method_4779", "m_7780_", "getY"};
    private static final String[] M_GET_Z = {"method_4778", "m_7778_", "getZ"};
    private static final String[] M_GET_ATTENUATION = {"method_4777", "m_7438_", "getAttenuation"};
    private static final String[] M_CAN_START_SILENT = {"method_26273", "m_7784_", "canStartSilent"};
    private static final String[] M_CAN_PLAY = {"method_4785", "m_7767_", "canPlaySound"};

    private static final String[] MASTER_SOURCE = {"field_15250", "MASTER"};
    private static final String[] ATTENUATION_NONE = {"field_5478", "NONE"};

    private static Class<?> managerClass;
    private static Class<?> instanceClass;
    private static Class<?> locationClass;
    private static Class<?> sourceClass;
    private static Class<?> attenuationClass;
    private static Object masterSource;
    private static Object attenuationNone;
    private static volatile Object soundManager;
    private static volatile boolean unavailableLogged;

    private final SoundData data;
    private final String soundId;
    private final Object location;
    private final Object proxy;
    private volatile Object manager;
    private volatile Object sound;
    private volatile float gain = 1f;
    private volatile boolean looping;
    private volatile boolean active;
    private volatile long startNanos;
    private volatile long endNanos;

    VanillaClip(SoundData data, boolean boosted) {
        this.data = data;
        this.soundId = data.hash() + (boosted ? "_loud" : "");
        this.location = newLocation(soundId);
        this.proxy = Proxy.newProxyInstance(
                instanceClass.getClassLoader(), new Class<?>[]{instanceClass}, new Handler());
        this.manager = soundManager;
    }

    /** Reflectively resolves the Minecraft sound classes once; returns false if unsupported. */
    static boolean probe() {
        if (instanceClass != null) {
            return true;
        }
        synchronized (VanillaClip.class) {
            if (instanceClass != null) {
                return true;
            }
            managerClass = findClass(MANAGER_TYPES);
            instanceClass = findClass(INSTANCE_TYPES);
            locationClass = findClass(LOCATION_TYPES);
            sourceClass = findClass(SOURCE_TYPES);
            attenuationClass = findClass(ATTENUATION_TYPES);
            if (managerClass == null || instanceClass == null || locationClass == null
                    || sourceClass == null || attenuationClass == null) {
                return false;
            }
            masterSource = enumConstant(sourceClass, MASTER_SOURCE);
            attenuationNone = enumConstant(attenuationClass, ATTENUATION_NONE);
            return masterSource != null && attenuationNone != null;
        }
    }

    private static Class<?> findClass(String[] names) {
        for (String name : names) {
            try {
                return Class.forName(name);
            } catch (Throwable ignored) {
            }
        }
        return null;
    }

    private static Object enumConstant(Class<?> type, String[] names) {
        for (String name : names) {
            try {
                Field f = type.getField(name);
                return f.get(null);
            } catch (Throwable ignored) {
            }
        }
        return null;
    }

    private static Object newLocation(String id) {
        try {
            return locationClass.getConstructor(String.class, String.class).newInstance("eggymod", id);
        } catch (Throwable t) {
            EggyMod.log("vanilla audio: cannot create ResourceLocation for " + id + ": " + t);
            return null;
        }
    }

    private static Object locateManager() {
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
            for (Method m : client.getClass().getMethods()) {
                if (m.getParameterCount() == 0 && managerClass.isAssignableFrom(m.getReturnType())) {
                    m.setAccessible(true);
                    Object value = m.invoke(client);
                    if (value != null) {
                        return value;
                    }
                }
            }
            for (Field f : client.getClass().getDeclaredFields()) {
                if (managerClass.isAssignableFrom(f.getType())) {
                    f.setAccessible(true);
                    Object value = f.get(client);
                    if (value != null) {
                        return value;
                    }
                }
            }
        } catch (Throwable t) {
            if (!unavailableLogged) {
                unavailableLogged = true;
                EggyMod.log("vanilla audio: SoundManager lookup failed: " + t);
            }
        }
        return null;
    }

    private static Object findMethod(Object target, String[] names, int params) {
        if (target == null) {
            return null;
        }
        for (Class<?> c = target.getClass(); c != null; c = c.getSuperclass()) {
            for (Method m : c.getDeclaredMethods()) {
                if (m.getParameterCount() == params && oneOf(m.getName(), names)) {
                    m.setAccessible(true);
                    return m;
                }
            }
        }
        return null;
    }

    private static Object call(Object target, String[] names, Object... args) {
        Method m = (Method) findMethod(target, names, args.length);
        if (m == null) {
            return null;
        }
        try {
            return m.invoke(target, args);
        } catch (Throwable t) {
            if (!unavailableLogged) {
                unavailableLogged = true;
                EggyMod.log("vanilla audio: call " + m.getName() + " failed: " + t);
            }
            return null;
        }
    }

    private static boolean oneOf(String name, String[] candidates) {
        for (String candidate : candidates) {
            if (candidate.equals(name)) {
                return true;
            }
        }
        return false;
    }

    private Object ensureManager() {
        Object mgr = manager;
        if (mgr == null) {
            mgr = soundManager;
            if (mgr == null) {
                mgr = locateManager();
                soundManager = mgr;
            }
            manager = mgr;
        }
        return mgr;
    }

    @Override
    public boolean isRunning() {
        if (!active) {
            return false;
        }
        return looping || System.nanoTime() < endNanos;
    }

    @Override
    public void play(boolean loop) {
        Object mgr = ensureManager();
        if (mgr == null || location == null) {
            return;
        }
        long now = System.nanoTime();
        looping = loop;
        active = true;
        startNanos = now;
        endNanos = loop ? Long.MAX_VALUE : now + data.durationMicros() * 1000L + 20_000_000L;
        // Restart from the first frame even if the same proxy is still registered.
        call(mgr, M_STOP, proxy);
        call(mgr, M_PLAY, proxy);
    }

    @Override
    public void stop() {
        active = false;
        looping = false;
        Object mgr = manager;
        if (mgr != null) {
            call(mgr, M_STOP, proxy);
        }
    }

    @Override
    public void setGain(float linear) {
        gain = linear <= 0f ? 0f : Math.min(2f, linear);
    }

    @Override
    public long positionMicros() {
        long elapsed = (System.nanoTime() - startNanos) / 1000L;
        if (elapsed < 0L) {
            elapsed = 0L;
        }
        long length = lengthMicros();
        return length > 0L ? Math.min(elapsed, length) : elapsed;
    }

    @Override
    public long lengthMicros() {
        return data.durationMicros();
    }

    @Override
    public float sampleRate() {
        return data.sampleRate;
    }

    @Override
    public int channels() {
        return data.channels;
    }

    private final class Handler implements InvocationHandler {
        @Override
        public Object invoke(Object self, Method method, Object[] args) {
            String name = method.getName();
            if ("toString".equals(name)) {
                return "EggyModSound(" + soundId + ")";
            }
            if ("hashCode".equals(name)) {
                return System.identityHashCode(self);
            }
            if ("equals".equals(name)) {
                return self == (args == null ? null : args[0]);
            }
            if (oneOf(name, M_LOCATION)) {
                return location;
            }
            if (oneOf(name, M_RESOLVE)) {
                Object mgr = args != null && args.length > 0 ? args[0] : ensureManager();
                Object events = call(mgr, M_GET_EVENT, location);
                Object random = callStatic(M_NEW_RANDOM);
                sound = random == null ? null : call(events, M_PICK_SOUND, random);
                return events;
            }
            if (oneOf(name, M_GET_SOUND)) {
                return sound;
            }
            if (oneOf(name, M_GET_SOURCE)) {
                return masterSource;
            }
            if (oneOf(name, M_IS_LOOPING)) {
                return looping;
            }
            if (oneOf(name, M_IS_RELATIVE)) {
                return Boolean.TRUE;
            }
            if (oneOf(name, M_GET_DELAY)) {
                return 0;
            }
            if (oneOf(name, M_GET_VOLUME)) {
                return gain;
            }
            if (oneOf(name, M_GET_PITCH)) {
                return 1.0f;
            }
            if (oneOf(name, M_GET_X) || oneOf(name, M_GET_Y) || oneOf(name, M_GET_Z)) {
                return 0.0d;
            }
            if (oneOf(name, M_GET_ATTENUATION)) {
                return attenuationNone;
            }
            if (oneOf(name, M_CAN_START_SILENT) || oneOf(name, M_CAN_PLAY)) {
                return Boolean.TRUE;
            }
            Class<?> rt = method.getReturnType();
            if (rt == boolean.class) {
                return Boolean.FALSE;
            }
            if (rt == int.class) {
                return 0;
            }
            if (rt == float.class) {
                return 0f;
            }
            if (rt == double.class) {
                return 0d;
            }
            return null;
        }
    }

    private static Object callStatic(String[] names) {
        for (Method m : instanceClass.getMethods()) {
            if (m.getParameterCount() == 0 && oneOf(m.getName(), names)) {
                try {
                    m.setAccessible(true);
                    return m.invoke(null);
                } catch (Throwable ignored) {
                }
            }
        }
        return null;
    }
}
