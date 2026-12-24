package com.su.eggymod;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.List;
import java.util.Map;
import java.util.Properties;

/**
 * Holds MmdSkin's overlay layer (layer 1) on a gun pose while a TACZ gun is in hand.
 *
 * <p>MmdSkin only drives that layer when one of three things is true: the item is being used
 * ({@code isUsingItem}), the hand is swinging, or the item-use timer is counting down. TACZ does
 * none of them while carrying or aiming - its right-click handler never calls
 * {@code startUsingItem} - so the layer is cleared every frame and the arm drops back to the
 * walk/idle pose.
 *
 * <p>The workaround needs no mixin. {@code AnimationStateManager.updateLayer1Animation} clears
 * the layer only when {@code stateLayers[1] != Idle}; leaving that slot on {@code Idle} while
 * pointing {@code layerAnimationKeys[1]} at our clip sends it down the "nothing to do" branch, so
 * the native side keeps playing whatever we started. Layer 0 (walk/sprint/jump) and layer 2
 * (sneak) keep updating normally, which is what makes this additive rather than a replacement.
 *
 * <p>That mismatch - Idle state, non-null key - is deliberate. Do not "fix" it: setting the slot
 * to {@code ItemRight} would make MmdSkin clear the layer on the next frame and the pose would
 * flicker at 20 Hz.
 *
 * <p>Every member below belongs to MmdSkin, so the whole file is reflective and happily does
 * nothing when the mod is absent or its internals move.
 */
final class TaczHold {

    /** Overlay layer. 0 = locomotion, 1 = item/hand, 2 = sneak. */
    private static final int LAYER = 1;
    /** No cross-fade: the blend squashes this mesh, so the pose switches are instant cuts. */
    private static final float FADE = 0f;

    private static final String HOLD_ANIM = "tacz_hold";
    private static final String AIM_ANIM = "tacz_aim";

    /** The key prefixes MmdSkin's item renderer looks up, see {@link #pushItemAngles}. */
    private static final String[] HANDS = {"Right", "Left"};
    private static final String[] STATES = {"idle", "using", "swinging"};

    /**
     * MMD model units per block times the {@code 10} MmdSkin scales the model by: one block of
     * travel is {@code 16/10} units of bone position. The panel works in blocks because that is
     * what a player can eyeball; the clip stores the model's own units.
     */
    private static final float UNITS_PER_BLOCK = 16f / 10f;
    /** Ticks a value has to stay put before the clips are rewritten - a drag must not thrash. */
    private static final int OFFSET_SETTLE_TICKS = 10;
    /** Bytes per bone frame: 15 name + 4 frame + 12 position + 16 rotation + 64 interp. */
    private static final int FRAME_SIZE = 111;
    /** {@code 右腕} in Shift-JIS, the only bone our two clips animate. */
    private static final byte[] WRIST = {(byte) 0x89, 0x45, (byte) 0x98, 0x48};

    private static boolean probed;
    private static boolean usable;
    private static String probeError = "";

    private static Method mRuntimeGet;
    private static Method mRepoOf;
    private static Method mLoadedModels;
    private static Method mRequestKey;
    private static Method mSubjectKind;
    private static Method mSubjectId;
    private static Method mEntityState;
    private static Method mModelInstance;
    private static Method mAnimationLibrary;
    private static Method mModelDir;
    private static Method mInvalidate;
    private static Method mLibAnimation;
    private static Method mTransitionAnim;
    private static Method mSetLayerLoop;
    private static Method mUuid;
    private static Field fStateLayers;
    private static Field fLayerKeys;
    private static Field fProperties;
    private static Method mModelName;
    private static Method mGetModelConfig;
    private static Field fModelConfigCache;
    private static Field fHeldItemScale;
    private static Object idleState;

    /** Last model we resolved for the local player; revalidated every RESCAN ticks. */
    private static Object modelRef;
    private static Object playerRef;
    private static int rescanIn;

    /** Key we currently own on the layer, or null when we hold nothing. */
    private static String appliedKey;
    private static boolean warnedMissingAnim;

    /** Signature of the last angle set we pushed, so it is not rewritten every tick. */
    private static String pushedAngles;
    /** Scale currently written into MmdSkin's model config; NaN until the first push. */
    private static float pushedScale = Float.NaN;
    /** Offset currently baked into the clips, in blocks. */
    private static float writtenOffX;
    private static float writtenOffY;
    private static float writtenOffZ;
    private static Object offsetModel;
    /** Offset the config showed last tick, so a drag restarts the settle count instead of racing it. */
    private static float seenOffX;
    private static float seenOffY;
    private static float seenOffZ;
    private static int offsetStable;

    private TaczHold() {
    }

    /** Called once per client tick with the local player. */
    static void tick(Object player) {
        if (!Config.taczCompat) {
            release();
            return;
        }
        if (!probe() || player == null) {
            return;
        }
        try {
            // Before the TACZ check, because the size is a model setting rather than an item one:
            // whatever the player holds, it should come out at the size they asked for.
            Object model = model(player);
            if (model == null) {
                return;
            }
            pushItemScale(model);
            if (!TaczCompat.holdingGun(player)) {
                release();
                return;
            }
            // Ahead of every early return below: switching the pose off has to undo a correction
            // that is already in the properties, or the item keeps the old angle.
            pushItemAngles(model, player, Config.taczPose);
            pushItemOffset(model);
            if (!Config.taczPose) {
                release();
                return;
            }
            // While a vanilla item is in use or the arm is mid-swing MmdSkin has its own clip to
            // play; stepping in there would fight it.
            if (GameRefs.isUsingItem(player) || GameRefs.isHandSwinging(player)) {
                release();
                return;
            }
            String wanted = TaczCompat.aiming(player) ? AIM_ANIM : HOLD_ANIM;
            long handle = (Long) mLibAnimation.invoke(mAnimationLibrary.invoke(model), wanted);
            if (handle == 0L) {
                // No clip installed. Say it once per session instead of every tick.
                if (!warnedMissingAnim) {
                    warnedMissingAnim = true;
                    EggYMod.debug("tacz pose: anims/" + wanted + ".vmd not found, arm stays default");
                }
                release();
                return;
            }
            apply(model, wanted, handle);
        } catch (Throwable t) {
            usable = false;
            probeError = String.valueOf(t);
            release();
            EggYMod.log("tacz pose disabled: " + t);
        }
    }

    /** Forget everything - called on world unload so a stale model reference cannot linger. */
    static void reset() {
        appliedKey = null;
        modelRef = null;
        playerRef = null;
        rescanIn = 0;
        pushedAngles = null;
        offsetModel = null;
        offsetStable = 0;
    }

    static String describe() {
        if (!probe()) {
            return "pose n/a";
        }
        if (!Config.taczPose) {
            return "pose off";
        }
        String angles = " x" + Math.round(Config.itemRotX)
                + "/y" + Math.round(Config.itemRotY)
                + "/z" + Math.round(Config.itemRotZ)
                + " off=" + Config.itemOffX + "/" + Config.itemOffY + "/"
                + Config.itemOffZ;
        if (appliedKey == null) {
            return "pose idle" + angles;
        }
        return "pose " + appliedKey + angles;
    }

    // ---------------------------------------------------------------- item angles

    /**
     * Pushes the correction angles into the model's {@code model.properties}.
     *
     * <p>MmdSkin assembles the in-hand transform on its own: the hand bone matrix, then a fixed
     * {@code rotateX(90°)}, {@code rotateY(180°)}, a 10x scale, and finally the vanilla
     * {@link net.minecraft.world.item.ItemDisplayContext#THIRD_PERSON_RIGHT_HAND} transform. Because our pose rotates 右腕, a held
     * model inherits the wrist instead of the arm - for a TACZ gun the barrel ended up pointing
     * at the floor. The only hook MmdSkin leaves open is this properties set, read every frame by
     * {@code ItemRenderHelper.applyConfiguredRotation} *after* its fixed rotation - which is
     * exactly where a correction belongs.
     *
     * <p>The keys carry the item id, so the correction lands on the item in hand and nowhere else;
     * that is also why the sliders do nothing for an item that was already oriented correctly.
     * Writing it at runtime (rather than shipping a file next to the model) means a change needs
     * no model reload and ships with the mod, not with one player's model folder.
     *
     * @param active false when the pose is switched off - the angles then go back to zero, since
     *               a leftover value would keep twisting an item that is no longer ours.
     */
    private static void pushItemAngles(Object model, Object player, boolean active) {
        String id = itemId(player);
        if (id.isEmpty()) {
            return;
        }
        float x = active ? Config.itemRotX : 0f;
        float y = active ? Config.itemRotY : 0f;
        float z = active ? Config.itemRotZ : 0f;
        String signature = System.identityHashCode(model) + "|" + id + "|" + x + "|" + y + "|" + z;
        if (signature.equals(pushedAngles)) {
            return;
        }
        try {
            Properties properties = (Properties) fProperties.get(model);
            if (properties == null) {
                return;
            }
            for (String hand : HANDS) {
                for (String state : STATES) {
                    String prefix = id + "_" + hand + "_" + state + "_";
                    properties.setProperty(prefix + "x", Float.toString(x));
                    properties.setProperty(prefix + "y", Float.toString(y));
                    properties.setProperty(prefix + "z", Float.toString(z));
                }
            }
            pushedAngles = signature;
            EggYMod.debug("held item angles x=" + x + " y=" + y + " z=" + z
                    + (active ? "" : " (pose off)"));
        } catch (Throwable ignored) {
            // Model swapped under us; the next tick tries again.
        }
    }

    /** {@code item.tacz.modern_kinetic_gun} -> {@code tacz.modern_kinetic_gun}, MmdSkin's key. */
    private static String itemId(Object player) {
        String key = GameRefs.mainHandKey(player);
        int dot = key.indexOf('.');
        if (dot < 0 || dot + 1 >= key.length()) {
            return "";
        }
        return key.substring(dot + 1);
    }

    // ----------------------------------------------------------------- item scale

    /**
     * Writes the size multiplier into MmdSkin's per-model config.
     *
     * <p>{@code PlayerModelRenderCoordinator} reads {@code ModelConfigData.heldItemScale} every
     * frame and passes it to the item renderer as the {@code 10 * scale} factor, so the value is
     * the model settings screen's "held item scale" - reachable here without leaving the world.
     * {@code getConfig} hands back a copy, which is why this reaches into the cache map instead:
     * mutating the cached instance is what the next frame reads.</p>
     */
    private static void pushItemScale(Object model) {
        if (mModelName == null || fHeldItemScale == null) {
            return;
        }
        // Deliberately not gated on taczPose: it is the model's held-item scale, and turning the
        // TACZ pose off is no reason to snap every item back to vanilla size.
        float scale = Config.itemScale;
        if (scale == pushedScale) {
            return;
        }
        try {
            Object data = modelConfig((String) mModelName.invoke(model));
            if (data == null) {
                return;
            }
            fHeldItemScale.setFloat(data, Math.max(0.2f, Math.min(3.0f, scale)));
            pushedScale = scale;
            EggYMod.debug("held item scale " + scale);
        } catch (Throwable ignored) {
            // MmdSkin changed shape; the angle correction still works, only the size does not.
        }
    }

    /** The live {@code ModelConfigData} for a model name, or null when it has none yet. */
    private static Object modelConfig(String name) throws Exception {
        if (name == null || name.isEmpty()) {
            return null;
        }
        Map<?, ?> cache = (Map<?, ?>) fModelConfigCache.get(null);
        Object data = cache.get(name);
        if (data != null) {
            return data;
        }
        // Not loaded yet: let MmdSkin parse the file, then take the instance it cached.
        mGetModelConfig.invoke(null, name);
        return cache.get(name);
    }

    // ---------------------------------------------------------------- item offset

    /**
     * Moves the wrist bone itself, so the hand and whatever it holds travel together.
     *
     * <p>MmdSkin builds the held-item transform with no translate step of its own, so a shift
     * cannot live in the item matrix without leaving the hand behind. The bone position is the
     * one place that carries both: writing the {@code 右腕} position channel into our two clips
     * pushes the hand, and the item inside it follows.</p>
     *
     * <p>Rewriting a clip is not free - the library drops its handle and MmdSkin reloads the
     * file - so a value has to stay put for {@link #OFFSET_SETTLE_TICKS} ticks first. Dragging
     * therefore costs one rewrite at the end instead of sixty along the way.</p>
     */
    private static void pushItemOffset(Object model) {
        float x = Config.taczPose ? Config.itemOffX : 0f;
        float y = Config.taczPose ? Config.itemOffY : 0f;
        float z = Config.taczPose ? Config.itemOffZ : 0f;
        // Counted from the config value, not from the written one: a slow drag must restart the
        // count on every step, or the clip gets rewritten while the player is still moving it.
        if (x != seenOffX || y != seenOffY || z != seenOffZ) {
            seenOffX = x;
            seenOffY = y;
            seenOffZ = z;
            offsetStable = 0;
            return;
        }
        if (model != offsetModel) {
            offsetModel = model;
            // Adopt whatever the clip already holds, so an untouched file is never rewritten -
            // but a stale one (config edited by hand, clips regenerated) still gets corrected.
            float[] current = readOffset(model);
            writtenOffX = current[0];
            writtenOffY = current[1];
            writtenOffZ = current[2];
            offsetStable = 0;
            return;
        }
        if (x == writtenOffX && y == writtenOffY && z == writtenOffZ) {
            offsetStable = 0;
            return;
        }
        if (++offsetStable < OFFSET_SETTLE_TICKS) {
            return;
        }
        offsetStable = 0;
        writeOffsets(model, x, y, z);
    }

    /** Reads the {@code 右腕} position out of the hold clip, in blocks. */
    private static float[] readOffset(Object model) {
        float[] out = {0f, 0f, 0f};
        try {
            Path path = clipPath(modelDir(model), HOLD_ANIM);
            if (path == null) {
                return out;
            }
            byte[] data = Files.readAllBytes(path);
            int frames = readInt(data, 50);
            for (int i = 0; i < frames; i++) {
                int frame = 54 + i * FRAME_SIZE;
                if (frame + FRAME_SIZE > data.length) {
                    break;
                }
                if (!isWrist(data, frame)) {
                    continue;
                }
                out[0] = readFloat(data, frame + 19) / UNITS_PER_BLOCK;
                out[1] = readFloat(data, frame + 23) / UNITS_PER_BLOCK;
                out[2] = readFloat(data, frame + 27) / UNITS_PER_BLOCK;
                break;
            }
        } catch (Throwable ignored) {
            // Missing or unreadable clip: assume zero, which is what a fresh one holds.
        }
        return out;
    }

    /** Bakes the offset into both clips, then makes MmdSkin read them again. */
    private static void writeOffsets(Object model, float x, float y, float z) {
        try {
            String dir = modelDir(model);
            boolean wrote = false;
            for (String name : new String[]{HOLD_ANIM, AIM_ANIM}) {
                Path path = clipPath(dir, name);
                if (path == null) {
                    continue;
                }
                byte[] data = Files.readAllBytes(path);
                int frames = readInt(data, 50);
                for (int i = 0; i < frames; i++) {
                    int frame = 54 + i * FRAME_SIZE;
                    if (frame + FRAME_SIZE > data.length) {
                        break;
                    }
                    if (!isWrist(data, frame)) {
                        continue;
                    }
                    putFloat(data, frame + 19, x * UNITS_PER_BLOCK);
                    putFloat(data, frame + 23, y * UNITS_PER_BLOCK);
                    putFloat(data, frame + 27, z * UNITS_PER_BLOCK);
                }
                Files.write(path, data);
                wrote = true;
            }
            if (!wrote) {
                return;
            }
            // Drop the cached handle, otherwise the layer keeps playing the old position.
            mInvalidate.invoke(mAnimationLibrary.invoke(model));
            // Every handle in that library was dropped, including the locomotion clip AnimHold
            // may have playing - it has to transition onto the reloaded handle again.
            AnimHold.onLibraryInvalidated();
            writtenOffX = x;
            writtenOffY = y;
            writtenOffZ = z;
            // The handle is gone; the next tick has to transition onto the freshly loaded clip.
            appliedKey = null;
            EggYMod.debug("held item offset " + x + "/" + y + "/" + z + " baked into anims");
        } catch (Throwable t) {
            EggYMod.log("held item offset not written: " + t);
        }
    }

    private static String modelDir(Object model) throws Exception {
        Object instance = mModelInstance.invoke(model);
        return instance == null ? null : (String) mModelDir.invoke(instance);
    }

    /** {@code <model>/anims/<name>.vmd} first, then the flat layout the library also accepts. */
    private static Path clipPath(String modelDir, String name) {
        if (modelDir == null || modelDir.isEmpty()) {
            return null;
        }
        Path nested = Paths.get(modelDir, "anims", name + ".vmd");
        if (Files.isRegularFile(nested)) {
            return nested;
        }
        Path flat = Paths.get(modelDir, name + ".vmd");
        return Files.isRegularFile(flat) ? flat : null;
    }

    private static boolean isWrist(byte[] data, int off) {
        return data[off] == WRIST[0] && data[off + 1] == WRIST[1]
                && data[off + 2] == WRIST[2] && data[off + 3] == WRIST[3]
                && data[off + 4] == 0;
    }

    private static int readInt(byte[] data, int off) {
        return (data[off] & 0xFF)
                | (data[off + 1] & 0xFF) << 8
                | (data[off + 2] & 0xFF) << 16
                | (data[off + 3] & 0xFF) << 24;
    }

    private static float readFloat(byte[] data, int off) {
        return Float.intBitsToFloat(readInt(data, off));
    }

    private static void putFloat(byte[] data, int off, float value) {
        int bits = Float.floatToIntBits(value);
        data[off] = (byte) bits;
        data[off + 1] = (byte) (bits >> 8);
        data[off + 2] = (byte) (bits >> 16);
        data[off + 3] = (byte) (bits >> 24);
    }

    // ---------------------------------------------------------------- layer plumbing

    private static void apply(Object model, String key, long handle) throws Exception {
        Object state = mEntityState.invoke(model);
        Object[] states = (Object[]) fStateLayers.get(state);
        String[] keys = (String[]) fLayerKeys.get(state);
        if (key.equals(appliedKey) && key.equals(keys[LAYER])) {
            return;                       // already playing, and MmdSkin left it alone
        }
        Object instance = mModelInstance.invoke(model);
        // See the class comment: Idle + a key is the state that keeps MmdSkin's hands off.
        states[LAYER] = idleState;
        keys[LAYER] = key;
        mSetLayerLoop.invoke(instance, (long) LAYER, true);
        mTransitionAnim.invoke(instance, handle, (long) LAYER, FADE);
        if (!key.equals(appliedKey)) {
            EggYMod.debug("tacz pose " + key);
        }
        appliedKey = key;
    }

    private static void release() {
        if (appliedKey == null || modelRef == null) {
            appliedKey = null;
            return;
        }
        try {
            Object state = mEntityState.invoke(modelRef);
            Object[] states = (Object[]) fStateLayers.get(state);
            String[] keys = (String[]) fLayerKeys.get(state);
            // Only clear what is still ours - if MmdSkin already took the layer over (bow, swing)
            // its key is different and wiping it would cut that animation short.
            if (appliedKey.equals(keys[LAYER])) {
                states[LAYER] = idleState;
                keys[LAYER] = null;
                Object instance = mModelInstance.invoke(modelRef);
                mSetLayerLoop.invoke(instance, (long) LAYER, true);
                mTransitionAnim.invoke(instance, 0L, (long) LAYER, FADE);
                EggYMod.debug("tacz pose released");
            }
        } catch (Throwable ignored) {
            // Model went away (respawn, model reload). Nothing to restore.
        }
        appliedKey = null;
    }

    // ---------------------------------------------------------------- model lookup

    private static Object model(Object player) throws Exception {
        if (modelRef != null && player == playerRef && rescanIn > 0) {
            rescanIn--;
            return modelRef;
        }
        playerRef = player;
        rescanIn = 40;
        Object runtime = mRuntimeGet.invoke(null);
        if (runtime == null) {
            modelRef = null;
            return null;
        }
        Object repo = mRepoOf.invoke(runtime);
        if (repo == null) {
            modelRef = null;
            return null;
        }
        List<?> models = (List<?>) mLoadedModels.invoke(repo);
        String uuid = (String) mUuid.invoke(player);
        Object found = null;
        if (models != null) {
            for (Object candidate : models) {
                Object request = mRequestKey.invoke(candidate);
                if (request == null) {
                    continue;
                }
                if (!"PLAYER".equals(String.valueOf(mSubjectKind.invoke(request)))) {
                    continue;
                }
                if (uuid.equals(mSubjectId.invoke(request))) {
                    found = candidate;
                    break;
                }
            }
        }
        modelRef = found;
        return found;
    }

    // ---------------------------------------------------------------- binding

    private static boolean probe() {
        if (probed) {
            return usable;
        }
        probed = true;
        try {
            Class<?> runtimeClass = Class.forName("com.shiroha.mmdskin.render.bootstrap.ClientRenderRuntime");
            mRuntimeGet = runtimeClass.getMethod("get");
            mRepoOf = runtimeClass.getMethod("modelRepository");

            Class<?> repoClass = Class.forName("com.shiroha.mmdskin.model.runtime.ModelRepository");
            mLoadedModels = repoClass.getMethod("loadedModels");

            Class<?> keyClass = Class.forName("com.shiroha.mmdskin.model.runtime.ModelRequestKey");
            mRequestKey = Class.forName("com.shiroha.mmdskin.model.runtime.ManagedModel")
                    .getMethod("requestKey");
            mSubjectKind = keyClass.getMethod("subjectKind");
            mSubjectId = keyClass.getMethod("subjectId");

            Class<?> modelClass = Class.forName("com.shiroha.mmdskin.model.runtime.ManagedModel");
            mEntityState = modelClass.getMethod("entityState");
            mModelInstance = modelClass.getMethod("modelInstance");
            mAnimationLibrary = modelClass.getMethod("animationLibrary");
            mModelName = modelClass.getMethod("modelName");
            fProperties = modelClass.getField("properties");

            Class<?> libraryClass = Class.forName("com.shiroha.mmdskin.model.runtime.AnimationLibrary");
            mLibAnimation = libraryClass.getMethod("animation", String.class);
            mInvalidate = libraryClass.getMethod("invalidate");

            Class<?> instanceClass = Class.forName("com.shiroha.mmdskin.model.runtime.ModelInstance");
            mTransitionAnim = instanceClass.getMethod("transitionAnim", long.class, long.class, float.class);
            mSetLayerLoop = instanceClass.getMethod("setLayerLoop", long.class, boolean.class);
            mModelDir = instanceClass.getMethod("getModelDir");

            Class<?> stateClass = Class.forName("com.shiroha.mmdskin.player.runtime.EntityAnimState");
            fStateLayers = stateClass.getField("stateLayers");
            fLayerKeys = stateClass.getField("layerAnimationKeys");
            idleState = Class.forName("com.shiroha.mmdskin.player.runtime.EntityAnimState$State")
                    .getField("Idle").get(null);

            mUuid = Class.forName("net.minecraft.world.entity.Entity").getMethod("m_20149_");

            usable = true;
        } catch (Throwable t) {
            usable = false;
            probeError = String.valueOf(t);
        }
        // Kept apart on purpose: these only carry the size knob, and a private-field lookup is the
        // one thing here that can be refused outright. Failing them must not cost the pose.
        try {
            Class<?> configManager = Class.forName("com.shiroha.mmdskin.config.ModelConfigManager");
            mGetModelConfig = configManager.getMethod("getConfig", String.class);
            fModelConfigCache = configManager.getDeclaredField("cache");
            fModelConfigCache.setAccessible(true);
            fHeldItemScale = Class.forName("com.shiroha.mmdskin.config.ModelConfigData")
                    .getField("heldItemScale");
            mModelName = Class.forName("com.shiroha.mmdskin.model.runtime.ManagedModel")
                    .getMethod("modelName");
        } catch (Throwable t) {
            mModelName = null;
            fHeldItemScale = null;
            fModelConfigCache = null;
            EggYMod.log("held item scale disabled: " + t);
        }
        return usable;
    }

    static String probeStatus() {
        probe();
        return usable ? "ok" : ("n/a " + probeError);
    }
}
