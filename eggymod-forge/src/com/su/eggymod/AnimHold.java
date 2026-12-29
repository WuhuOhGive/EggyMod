package com.su.eggymod;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Drives MmdSkin's locomotion layer (layer 0) where its own state table cannot, and keeps the
 * hand layer (layer 1) quiet while a bomber bomb is thrown.
 *
 * <p>MmdSkin's {@code updateLayer0Animation} resolves a state every frame and calls
 * {@code changeAnimationOnce}, which only skips when the stored state AND its property-name key
 * both match the resolved state. Leaving that pair at the natural {@code (Idle|Walk|Sprint, key)}
 * while the native layer plays one of our clips makes MmdSkin's own state machine a no-op, so the
 * clip stays on screen without a mixin. Releasing is the reverse: clearing the key makes
 * {@code changeAnimationOnce} restore the natural clip on its next pass.</p>
 *
 * <p>What gets replaced:</p>
 * <ul>
 *   <li>airborne: MmdSkin 1.0.5 has an {@code Air} enum constant but never resolves it, so
 *       {@code jump1_2} (or {@code moba_jump1_2} with a bomb) is pushed here;</li>
 *   <li>a sprint that is not the rolling one: {@code run_fast}, or {@code moba_skill2} with a
 *       bomb;</li>
 *   <li>with a bomb in the main hand: idle {@code moba_idle}, walk {@code moba_walk}, airborne
 *       {@code moba_jump1_2}, rolling sprint {@code egg_roll}, and one throw clip per bomb
 *       ({@code moba_attack1} for the tracking bomb, {@code moba_skill1} for the sticky bomb,
 *       {@code moba_skill3} for the ultimate).</li>
 * </ul>
 *
 * <p>Throw clips play once and hand over without stopping: once the clip has reached its last
 * frame the follow-up clip (idle / walk / ...) - or the next queued throw when more bombs were
 * thrown during the clip - is cut in on that tick, so the motion never sits on a held final
 * frame. Throwing again while a throw clip is mid-play queues the next throw instead of cutting
 * the current one short, which chains consecutive throws back to back.</p>
 *
 * <p>Every switch is a hard cut ({@code fade = 0}). MmdSkin's 0.25 s cross-fade blends the bone
 * tracks of two clips with different bone sets and visibly squashes this mesh while it runs, so
 * none of the transitions in here use a fade (the same reason {@code MmdTransitionMixin} pins
 * MmdSkin's own transitions to zero).</p>
 *
 * <p>Sneaking sits on layer 2 (MmdSkin maps {@code sneak} to {@code walk.vmd} and loops it even
 * when standing still).  While sneaking, this class owns layer 2: moving plays {@code walk.vmd},
 * standing still swaps to {@code sneak_idle.vmd} - the same walk clip frozen on its most upright
 * frame - so the sneak animation pauses instead of marching in place.</p>
 *
 * <p>Everything else - death, elytra, sleep, riding, swimming, climbing, crawling and all item
 * use - is left to MmdSkin and its {@code animations.json}, exactly as before.</p>
 *
 * <p>Entirely reflective: no MmdSkin class is linked, so a missing mod or changed internals only
 * switch this file off.</p>
 */
final class AnimHold {

    /** 0 = locomotion, 1 = item/hand, 2 = sneak. */
    private static final int LOCO = 0;
    private static final int HAND = 1;
    private static final int SNEAK = 2;
    /** State.propertyName MmdSkin checks before it skips layer 2 (= State.Sneak). */
    private static final String SNEAK_KEY = "sneak";
    /**
     * Key that loads {@code walk.vmd} (the crouch-walk clip). It is deliberately NOT "walk":
     * MmdSkin resolves animation names through animations.json first, where "walk" maps to
     * run1.vmd (the ordinary locomotion walk) while "sneak" is the one mapped to walk.vmd.
     */
    private static final String SNEAK_WALK = "sneak";
    /** Frozen frame of walk.vmd (gen_sneak_idle.py) used while sneaking without moving. */
    private static final String SNEAK_IDLE = "sneak_idle";
    /** No cross-fade: the blend squashes this mesh, so every switch is an instant cut. */
    private static final float FADE = 0f;
    /** VMD frame rate, the same 30 fps MmdSkin plays clips at. */
    private static final double VMD_FPS = 30.0;
    /** Bytes per bone frame: 15 name + 4 frame + 12 position + 16 rotation + 64 interp. */
    private static final int FRAME_SIZE = 111;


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
    private static Method mLibAnimation;
    private static Method mTransitionAnim;
    private static Method mChangeAnim;
    private static Method mSetLayerLoop;
    private static Method mModelDir;
    private static Method mUuid;
    private static Method mManagedName;
    private static Method mEntityName;
    private static Method mCfgInstance;
    private static Method mCfgGetPlayerModel;
    private static String loggedModel = "";
    private static Field fStateLayers;
    private static Field fLayerKeys;
    private static Field fPropertyName;
    private static Object stateIdle;
    private static Object stateWalk;
    private static Object stateSprint;
    private static Object stateSwingRight;
    private static Object stateSwingLeft;
    private static Object stateItemRight;
    private static Object stateItemLeft;
    private static Object stateSneak;

    /** Last model resolved for the local player. */
    private static Object modelRef;
    private static Object playerRef;
    private static int rescanIn;
    /** Model the fields below belong to; a reload starts from a clean slate. */
    private static Object appliedModel;

    /** Clip we pushed onto layer 0, or null while MmdSkin owns that layer. */
    private static String appliedClip;
    private static long appliedHandle;
    /** Natural state we last wrote into layer 0's slot, so releasing only undoes our own mark. */
    private static Object markedState;
    private static String markedKey;
    /** Throw sequence last started on layer 0 (forces a replay of the same one-shot clip). */
    private static long lastThrowSeq;
    /** True while layer 1 is being held empty for a MOBA character. */
    private static boolean handHeld;
    /** Layer 2 (sneak): clip we last put there ("walk" | "sneak_idle") and whether we own the slot. */
    private static String sneakClip;
    private static long sneakHandle;
    private static boolean sneakMarked;

    private static final Set<String> warned = new HashSet<>();

    private AnimHold() {
    }

    /** Called once per client tick, after the rolling decision for this tick is known. */
    static void tick(Object player, boolean rolling) {
        if (player == null || !probe()) {
            return;
        }
        try {
            Object model = model(player);
            if (model == null) {
                return;
            }
            if (model != appliedModel) {
                appliedModel = model;
                appliedClip = null;
                appliedHandle = 0L;
                markedState = null;
                markedKey = null;
                lastThrowSeq = 0L;
                handHeld = false;
                sneakClip = null;
                sneakHandle = 0L;
                sneakMarked = false;
            }
            if (SuMobaEgg.active()) {
                tickSuMoba(model, player);
                return;
            }
            if (DxheiEgg.active()) {
                tickDxhei(model, player);
                return;
            }
            if (DxlanEgg.active()) {
                tickDxlan(model, player);
                return;
            }
            if (DevilEgg.active()) {
                tickDevil(model, player);
                return;
            }
            checkLost(model);

            // Sneak (layer 2) runs alongside every other state, so handle it before the returns below.
            updateSneak(model, player);

            // States MmdSkin drives itself (with clips from animations.json): leave them alone.
            if (GameRefs.getHealth(player) <= 0f
                    || GameRefs.isFallFlying(player)
                    || GameRefs.isSleeping(player)
                    || GameRefs.hasVehicle(player)
                    || GameRefs.isSwimming(player)
                    || GameRefs.isClimbing(player)
                    || GameRefs.isCrawling(player)) {
                releaseLayer0(model);
                return;
            }

            boolean sneaking = GameRefs.isSneaking(player);
            boolean sprint = GameRefs.isSprinting(player) && !sneaking;
            boolean moving = GameRefs.getX(player) != GameRefs.prevX(player)
                    || GameRefs.getZ(player) != GameRefs.prevZ(player);
            Object naturalState = sprint ? stateSprint : (moving ? stateWalk : stateIdle);
            String naturalKey = property(naturalState);
            boolean inAir = !GameRefs.isOnGround(player) && !GameRefs.isFlying(player);

            String clip = null;
            if (inAir) {
                clip = "jump1_2";
            } else if (sprint && !rolling) {
                // Rolling sprint is the plain "sprint" mapping (egg_roll.vmd), so only the run is ours.
                clip = "run_fast";
            }

            if (clip == null) {
                releaseLayer0(model);
                return;
            }
            long handle = animation(model, clip);
            if (handle == 0L) {
                releaseLayer0(model);
                return;
            }
            mark(model, naturalState, naturalKey);
            if (!clip.equals(appliedClip) || handle != appliedHandle) {
                Object instance = mModelInstance.invoke(model);
                mSetLayerLoop.invoke(instance, (long) LOCO, true);
                mTransitionAnim.invoke(instance, handle, (long) LOCO, FADE);
                if (!clip.equals(appliedClip)) {
                    EggyMod.debug("loco " + clip + " (natural " + naturalKey + ")");
                }
                appliedClip = clip;
                appliedHandle = handle;
            }
        } catch (Throwable t) {
            usable = false;
            probeError = String.valueOf(t);
            EggyMod.log("anim hold disabled: " + t);
            releaseLayer0(modelRef);
        }
    }

    /**
     * 爆破师 MOBA animation mode: layer 0 is driven from {@link SuMobaEgg} - its one-shot throw
     * clips (普攻 / 粘性炸弹 / 大招炸弹) while they run, otherwise airborne jump / vanilla
     * sprint ({@code moba_skill2}) / walk / idle with the model's own {@code moba_*} clips.
     */
    private static void tickSuMoba(Object model, Object player) throws Exception {
        updateSneak(model, player);
        suppressHand(model, player, true);

        if (GameRefs.getHealth(player) <= 0f) {
            releaseLayer0(model);
            return;
        }
        boolean moving = GameRefs.getX(player) != GameRefs.prevX(player)
                || GameRefs.getZ(player) != GameRefs.prevZ(player);
        // Mirror MmdSkin's own resolveLayer0State: when sprinting it resolves Sprint, and if we
        // mark anything else the state mismatch makes both sides re-transition every tick, which
        // keeps restarting the moba_skill2 loop around its first frames.
        boolean sprint = GameRefs.isSprinting(player) && !GameRefs.isSneaking(player);
        Object naturalState = sprint ? stateSprint : (moving ? stateWalk : stateIdle);
        String naturalKey = property(naturalState);

        Object es = mEntityState.invoke(model);
        Object[] states = (Object[]) fStateLayers.get(es);
        String[] keys = (String[]) fLayerKeys.get(es);
        if (markedState != null && (states[LOCO] != markedState || markedKey == null
                || !markedKey.equals(keys[LOCO]))) {
            appliedClip = null;
            appliedHandle = 0L;
            markedState = null;
            markedKey = null;
        }

        String clip = SuMobaEgg.oneShotClip();
        boolean loop = clip != null && SuMobaEgg.clipLoops();
        if (clip == null) {
            if (!GameRefs.isOnGround(player) && !GameRefs.isFlying(player)) {
                clip = SuMobaEgg.CLIP_JUMP;
            } else if (GameRefs.isSprinting(player)) {
                clip = SuMobaEgg.CLIP_SPRINT;
            } else {
                clip = moving ? SuMobaEgg.CLIP_WALK : SuMobaEgg.CLIP_IDLE;
            }
            loop = true;
        }
        long handle = animation(model, clip);
        if (handle == 0L) {
            releaseLayer0(model);
            return;
        }
        mark(model, naturalState, naturalKey);
        long seq = loop ? 0L : SuMobaEgg.animSeq();
        boolean replay = !clip.equals(appliedClip) || handle != appliedHandle
                || (seq != 0L && seq != lastThrowSeq);
        if (replay) {
            Object instance = mModelInstance.invoke(model);
            mSetLayerLoop.invoke(instance, (long) LOCO, loop);
            if (!clip.equals(appliedClip) && seq != 0L && lastThrowSeq != 0L
                    && lastThrowSeq != seq && mChangeAnim != null) {
                // Same one-shot clip restarted by a new throw: force the native layer back to frame 0.
                mChangeAnim.invoke(instance, handle, (long) LOCO);
            } else {
                mTransitionAnim.invoke(instance, handle, (long) LOCO, FADE);
            }
            if (!clip.equals(appliedClip)) {
                EggyMod.debug("su moba anim " + clip + " (natural " + naturalKey + ")");
            }
            appliedClip = clip;
            appliedHandle = handle;
        }
        lastThrowSeq = seq;
    }

    /**
     * True when the local player's active MmdSkin model lives in the {@code mgd} folder
     * (魔鬼蛋). The model is the single source of truth for devil egg mode: picking the model in
     * MmdSkin's own selector turns everything on, picking any other model turns it off.
     */
    static boolean isDevilPlayer(Object player) {
        if (player == null || !probe()) {
            return false;
        }
        try {
            String selected = selectedModelName(player);
            if (selected != null) {
                boolean devil = DevilEgg.MODEL_FOLDER.equals(lastSegment(selected));
                String seen = "selected=" + selected;
                if (!seen.equals(loggedModel)) {
                    loggedModel = seen;
                    EggyMod.log("model detect: selected=" + selected + " -> devil=" + devil);
                }
                return devil;
            }
            Object model = model(player);
            if (model == null) {
                return false;
            }
            String name = null;
            if (mManagedName != null) {
                try {
                    name = (String) mManagedName.invoke(model);
                } catch (Throwable ignored) {
                }
            }
            String dir = null;
            try {
                dir = (String) mModelDir.invoke(mModelInstance.invoke(model));
            } catch (Throwable ignored) {
            }
            boolean devil = DevilEgg.MODEL_FOLDER.equals(lastSegment(name))
                    || DevilEgg.MODEL_FOLDER.equals(lastSegment(dir));
            String seen = name + "|" + dir;
            if (!seen.equals(loggedModel)) {
                loggedModel = seen;
                EggyMod.log("model detect: name=" + name + " dir=" + dir + " -> devil=" + devil);
            }
            return devil;
        } catch (Throwable t) {
            return false;
        }
    }

    /** Currently selected MmdSkin model folder for the local player, or null. */
    public static String currentModelFolder(Object player) {
        if (player == null || !probe()) {
            return null;
        }
        try {
            String selected = selectedModelName(player);
            if (selected != null) {
                return lastSegment(selected);
            }
            Object model = model(player);
            if (model == null) {
                return null;
            }
            String dir = null;
            try {
                dir = (String) mModelDir.invoke(mModelInstance.invoke(model));
            } catch (Throwable ignored) {
            }
            return lastSegment(dir);
        } catch (Throwable t) {
            return null;
        }
    }

    private static String lastSegment(String path) {
        if (path == null || path.isEmpty()) {
            return "";
        }
        String norm = path.replace('\\', '/');
        while (norm.endsWith("/")) {
            norm = norm.substring(0, norm.length() - 1);
        }
        int slash = norm.lastIndexOf('/');
        return slash >= 0 ? norm.substring(slash + 1) : norm;
    }

    /** True when the local player's active MmdSkin model lives in the {@code dxhei} folder (蛋小黑). */
    static boolean isDxheiPlayer(Object player) {
        if (player == null || !probe()) {
            return false;
        }
        try {
            String selected = selectedModelName(player);
            if (selected != null) {
                boolean dxhei = DxheiEgg.MODEL_FOLDER.equals(lastSegment(selected));
                String seen = "selected=" + selected + "#dxhei";
                if (!seen.equals(loggedModel)) {
                    loggedModel = seen;
                    EggyMod.log("model detect: selected=" + selected + " -> dxhei=" + dxhei);
                }
                return dxhei;
            }
            Object model = model(player);
            if (model == null) {
                return false;
            }
            String name = null;
            if (mManagedName != null) {
                try {
                    name = (String) mManagedName.invoke(model);
                } catch (Throwable ignored) {
                }
            }
            String dir = null;
            try {
                dir = (String) mModelDir.invoke(mModelInstance.invoke(model));
            } catch (Throwable ignored) {
            }
            boolean dxhei = DxheiEgg.MODEL_FOLDER.equals(lastSegment(name))
                    || DxheiEgg.MODEL_FOLDER.equals(lastSegment(dir));
            String seen = name + "|" + dir + "#dxhei";
            if (!seen.equals(loggedModel)) {
                loggedModel = seen;
                EggyMod.log("model detect: name=" + name + " dir=" + dir + " -> dxhei=" + dxhei);
            }
            return dxhei;
        } catch (Throwable t) {
            return false;
        }
    }

    /**
     * 蛋小黑 animation mode: layer 0 is driven from {@link DxheiEgg} - its one-shot skill clips
     * while they run, otherwise airborne jump / walk / idle - same hard-cut approach as devil egg.
     */
    private static void tickDxhei(Object model, Object player) throws Exception {
        updateSneak(model, player);
        suppressHand(model, player, true);

        if (GameRefs.getHealth(player) <= 0f) {
            releaseLayer0(model);
            return;
        }
        boolean moving = GameRefs.getX(player) != GameRefs.prevX(player)
                || GameRefs.getZ(player) != GameRefs.prevZ(player);
        Object naturalState = moving ? stateWalk : stateIdle;
        String naturalKey = property(naturalState);

        Object es = mEntityState.invoke(model);
        Object[] states = (Object[]) fStateLayers.get(es);
        String[] keys = (String[]) fLayerKeys.get(es);
        if (markedState != null && (states[LOCO] != markedState || markedKey == null
                || !markedKey.equals(keys[LOCO]))) {
            appliedClip = null;
            appliedHandle = 0L;
            markedState = null;
            markedKey = null;
        }

        String clip = DxheiEgg.oneShotClip();
        if (clip == null) {
            if (!GameRefs.isOnGround(player) && !GameRefs.isFlying(player)) {
                clip = DxheiEgg.CLIP_JUMP;
            } else {
                clip = moving ? DxheiEgg.CLIP_WALK : DxheiEgg.CLIP_IDLE;
            }
        }
        long handle = animation(model, clip);
        if (handle == 0L) {
            releaseLayer0(model);
            return;
        }
        mark(model, naturalState, naturalKey);
        if (!clip.equals(appliedClip) || handle != appliedHandle) {
            Object instance = mModelInstance.invoke(model);
            mSetLayerLoop.invoke(instance, (long) LOCO, true);
            mTransitionAnim.invoke(instance, handle, (long) LOCO, FADE);
            if (!clip.equals(appliedClip)) {
                EggyMod.debug("dxhei anim " + clip + " (natural " + naturalKey + ")");
            }
            appliedClip = clip;
            appliedHandle = handle;
        }
    }

    /** True when the local player's active MmdSkin model lives in the {@code dxlan} folder (蛋小蓝). */
    static boolean isDxlanPlayer(Object player) {
        if (player == null || !probe()) {
            return false;
        }
        try {
            String selected = selectedModelName(player);
            if (selected != null) {
                boolean dxlan = DxlanEgg.MODEL_FOLDER.equals(lastSegment(selected));
                String seen = "selected=" + selected + "#dxlan";
                if (!seen.equals(loggedModel)) {
                    loggedModel = seen;
                    EggyMod.log("model detect: selected=" + selected + " -> dxlan=" + dxlan);
                }
                return dxlan;
            }
            Object model = model(player);
            if (model == null) {
                return false;
            }
            String name = null;
            if (mManagedName != null) {
                try {
                    name = (String) mManagedName.invoke(model);
                } catch (Throwable ignored) {
                }
            }
            String dir = null;
            try {
                dir = (String) mModelDir.invoke(mModelInstance.invoke(model));
            } catch (Throwable ignored) {
            }
            boolean dxlan = DxlanEgg.MODEL_FOLDER.equals(lastSegment(name))
                    || DxlanEgg.MODEL_FOLDER.equals(lastSegment(dir));
            String seen = name + "|" + dir + "#dxlan";
            if (!seen.equals(loggedModel)) {
                loggedModel = seen;
                EggyMod.log("model detect: name=" + name + " dir=" + dir + " -> dxlan=" + dxlan);
            }
            return dxlan;
        } catch (Throwable t) {
            return false;
        }
    }

    /**
     * 蛋小蓝 animation mode: layer 0 is driven from {@link DxlanEgg} - its one-shot attack / skill
     * clips while they run (restarted through the anim sequence counter), otherwise the floating
     * idle / walk clips. Hovering on water counts as grounded, so the jump clip is only used for
     * real jumps.
     */
    private static void tickDxlan(Object model, Object player) throws Exception {
        updateSneak(model, player);
        suppressHand(model, player, true);

        if (GameRefs.getHealth(player) <= 0f) {
            releaseLayer0(model);
            return;
        }
        boolean moving = GameRefs.getX(player) != GameRefs.prevX(player)
                || GameRefs.getZ(player) != GameRefs.prevZ(player);
        Object naturalState = moving ? stateWalk : stateIdle;
        String naturalKey = property(naturalState);

        Object es = mEntityState.invoke(model);
        Object[] states = (Object[]) fStateLayers.get(es);
        String[] keys = (String[]) fLayerKeys.get(es);
        if (markedState != null && (states[LOCO] != markedState || markedKey == null
                || !markedKey.equals(keys[LOCO]))) {
            appliedClip = null;
            appliedHandle = 0L;
            markedState = null;
            markedKey = null;
        }

        String clip = DxlanEgg.oneShotClip();
        boolean loop = clip == null;
        if (loop) {
            boolean inAir = !GameRefs.isOnGround(player) && !GameRefs.isFlying(player)
                    && !GameRefs.isTouchingWater(player);
            if (inAir) {
                clip = DxlanEgg.CLIP_JUMP;
            } else {
                clip = moving ? DxlanEgg.CLIP_WALK : DxlanEgg.CLIP_IDLE;
            }
        }
        long handle = animation(model, clip);
        if (handle == 0L) {
            releaseLayer0(model);
            return;
        }
        mark(model, naturalState, naturalKey);
        long seq = loop ? 0L : DxlanEgg.animSeq();
        boolean replay = !clip.equals(appliedClip) || handle != appliedHandle
                || (seq != 0L && seq != lastThrowSeq);
        if (replay) {
            Object instance = mModelInstance.invoke(model);
            mSetLayerLoop.invoke(instance, (long) LOCO, loop);
            if (!clip.equals(appliedClip) && seq != 0L && lastThrowSeq != 0L
                    && lastThrowSeq != seq && mChangeAnim != null) {
                mChangeAnim.invoke(instance, handle, (long) LOCO);
            } else {
                mTransitionAnim.invoke(instance, handle, (long) LOCO, FADE);
            }
            if (!clip.equals(appliedClip)) {
                EggyMod.debug("dxlan anim " + clip + " (natural " + naturalKey + ")");
            }
            appliedClip = clip;
            appliedHandle = handle;
        }
        lastThrowSeq = seq;
    }

    /**
     * 魔鬼蛋 animation mode: layer 0 is driven from {@link DevilEgg} - its three skills as
     * one-shot clips while they run, otherwise airborne jump / walk / idle - and death is left to
     * MmdSkin's own {@code die} mapping ({@code moba_mgd_die.vmd}). Everything is a hard cut and
     * the natural (Idle/Walk) pair is marked before each transition so MmdSkin's state machine
     * keeps skipping the layer while our clip plays.
     */
    private static void tickDevil(Object model, Object player) throws Exception {
        updateSneak(model, player);
        suppressHand(model, player, true);

        if (GameRefs.getHealth(player) <= 0f) {
            releaseLayer0(model);
            return;
        }
        boolean moving = GameRefs.getX(player) != GameRefs.prevX(player)
                || GameRefs.getZ(player) != GameRefs.prevZ(player);
        Object naturalState = moving ? stateWalk : stateIdle;
        String naturalKey = property(naturalState);

        Object es = mEntityState.invoke(model);
        Object[] states = (Object[]) fStateLayers.get(es);
        String[] keys = (String[]) fLayerKeys.get(es);
        if (markedState != null && (states[LOCO] != markedState || markedKey == null
                || !markedKey.equals(keys[LOCO]))) {
            appliedClip = null;
            appliedHandle = 0L;
            markedState = null;
            markedKey = null;
        }

        String clip = DevilEgg.oneShotClip();
        if (clip == null) {
            if (!GameRefs.isOnGround(player) && !GameRefs.isFlying(player)) {
                clip = DevilEgg.CLIP_JUMP;
            } else {
                clip = moving ? DevilEgg.CLIP_WALK : DevilEgg.CLIP_IDLE;
            }
        }
        long handle = animation(model, clip);
        if (handle == 0L) {
            releaseLayer0(model);
            return;
        }
        mark(model, naturalState, naturalKey);
        if (!clip.equals(appliedClip) || handle != appliedHandle) {
            Object instance = mModelInstance.invoke(model);
            mSetLayerLoop.invoke(instance, (long) LOCO, true);
            mTransitionAnim.invoke(instance, handle, (long) LOCO, FADE);
            if (!clip.equals(appliedClip)) {
                EggyMod.debug("devil anim " + clip + " (natural " + naturalKey + ")");
            }
            appliedClip = clip;
            appliedHandle = handle;
        }
    }

    /** Forget everything - called on world unload so a stale model reference cannot linger. */
    static void reset() {
        appliedModel = null;
        appliedClip = null;
        appliedHandle = 0L;
        markedState = null;
        markedKey = null;
        lastThrowSeq = 0L;
        handHeld = false;
        sneakClip = null;
        sneakHandle = 0L;
        sneakMarked = false;
        modelRef = null;
        playerRef = null;
        rescanIn = 0;
        loggedModel = "";
        AnimSpeed.clear();
    }

    /**
     * TaczHold rewrote a clip and dropped the animation library's handles; the layer has to be
     * transitioned onto the freshly loaded clip again.
     */
    static void onLibraryInvalidated() {
        appliedClip = null;
        appliedHandle = 0L;
        lastThrowSeq = 0L;
        sneakClip = null;
        sneakHandle = 0L;
    }

    static String probeStatus() {
        probe();
        return usable ? "ok" : ("n/a " + probeError);
    }

    // ------------------------------------------------------------- layer 0

    /**
     * If MmdSkin (or its custom-anim teardown) reset the layer behind our back, the clip we think
     * is playing is gone - force the next apply to transition again.
     */
    private static void checkLost(Object model) throws Exception {
        if (appliedClip == null) {
            return;
        }
        Object es = mEntityState.invoke(model);
        Object[] states = (Object[]) fStateLayers.get(es);
        String[] keys = (String[]) fLayerKeys.get(es);
        if (states[LOCO] != markedState || markedKey == null || !markedKey.equals(keys[LOCO])) {
            appliedClip = null;
            appliedHandle = 0L;
            markedState = null;
            markedKey = null;
        }
    }

    /** Writes the natural state MmdSkin resolves so its changeAnimationOnce skips this layer. */
    private static void mark(Object model, Object state, String key) throws Exception {
        Object es = mEntityState.invoke(model);
        Object[] states = (Object[]) fStateLayers.get(es);
        String[] keys = (String[]) fLayerKeys.get(es);
        states[LOCO] = state;
        keys[LOCO] = key;
        markedState = state;
        markedKey = key;
    }

    /** Hands layer 0 back to MmdSkin, which restores the natural clip on its next pass. */
    private static void releaseLayer0(Object model) {
        if (appliedClip == null || model == null) {
            appliedClip = null;
            appliedHandle = 0L;
            markedState = null;
            markedKey = null;
            return;
        }
        try {
            Object es = mEntityState.invoke(model);
            Object[] states = (Object[]) fStateLayers.get(es);
            String[] keys = (String[]) fLayerKeys.get(es);
            // Only undo our own mark: if MmdSkin already swapped the slot (Die, ElytraFly...) it
            // owns the layer and its key must not be cleared.
            if (states[LOCO] == markedState && markedKey != null && markedKey.equals(keys[LOCO])) {
                keys[LOCO] = null;
            }
            Object instance = mModelInstance.invoke(model);
            // A one-shot throw leaves the loop flag off; restore it before MmdSkin resumes.
            mSetLayerLoop.invoke(instance, (long) LOCO, true);
        } catch (Throwable ignored) {
            // Model went away (respawn, model reload). Nothing to restore.
        }
        appliedClip = null;
        appliedHandle = 0L;
        markedState = null;
        markedKey = null;
    }

    // ------------------------------------------------------------- layer 2 (sneak)

    /**
     * MmdSkin's {@code updateLayer2Animation} writes {@code (Sneak, "sneak")} whenever the player
     * is sneaking (and not crawling) and lets the mapped clip loop forever. Pre-writing that same
     * pair makes its {@code changeAnimationOnce} a no-op, so this method can pick the clip:
     * {@code walk} while moving, {@code sneak_idle} (one frozen frame) while standing still.
     */
    private static void updateSneak(Object model, Object player) throws Exception {
        Object es = mEntityState.invoke(model);
        Object[] states = (Object[]) fStateLayers.get(es);
        String[] keys = (String[]) fLayerKeys.get(es);
        boolean sneak = GameRefs.isSneaking(player) && !GameRefs.isCrawling(player);
        if (!sneak) {
            if (sneakMarked) {
                // Leaving the slot with key=null makes MmdSkin's clear branch drop layer 2.
                if (states[SNEAK] == stateSneak && SNEAK_KEY.equals(keys[SNEAK])) {
                    keys[SNEAK] = null;
                }
                sneakMarked = false;
                sneakClip = null;
                sneakHandle = 0L;
            }
            return;
        }
        if (sneakMarked && (states[SNEAK] != stateSneak || !SNEAK_KEY.equals(keys[SNEAK]))) {
            // Something reset the layer behind our back - treat it as gone and re-apply.
            sneakMarked = false;
            sneakClip = null;
            sneakHandle = 0L;
        }
        boolean moving = GameRefs.getX(player) != GameRefs.prevX(player)
                || GameRefs.getZ(player) != GameRefs.prevZ(player);
        String clip = moving ? SNEAK_WALK : SNEAK_IDLE;
        long handle = animation(model, clip);
        if (!sneakMarked) {
            boolean mmdOwned = states[SNEAK] == stateSneak && SNEAK_KEY.equals(keys[SNEAK]);
            states[SNEAK] = stateSneak;
            keys[SNEAK] = SNEAK_KEY;
            sneakMarked = true;
            if (mmdOwned) {
                // MmdSkin already put its own sneak mapping (animations.json "sneak" = walk.vmd)
                // on the layer - adopt it as-is.
                sneakClip = SNEAK_WALK;
                sneakHandle = animation(model, SNEAK_WALK);
            } else {
                sneakClip = null;
                sneakHandle = 0L;
            }
        }
        if (handle == 0L) {
            // The requested clip is missing (sneak_idle not extracted): keep whatever is playing.
            return;
        }
        if (!clip.equals(sneakClip) || handle != sneakHandle) {
            Object instance = mModelInstance.invoke(model);
            mSetLayerLoop.invoke(instance, (long) SNEAK, true);
            mTransitionAnim.invoke(instance, handle, (long) SNEAK, FADE);
            sneakClip = clip;
            sneakHandle = handle;
            EggyMod.debug("sneak " + (moving ? "walk" : SNEAK_IDLE) + " (moving=" + moving + ")");
        }
    }

    // ------------------------------------------------------------- layer 1

    /**
     * Holds layer 1 empty while a bomb is thrown.
     *
     * <p>The vanilla {@code use} of a bomb swings the main hand. While {@code handSwinging} is set
     * MmdSkin calls {@code updateHandAnimation} and would put {@code SwingRight} (mapping
     * {@code melee_attack}) on layer 1 - on top of our throw clip. Matching the (state, key) pair
     * it is about to write makes that call a no-op; the layer itself is cleared once when the
     * swing starts.</p>
     */
    private static void suppressHand(Object model, Object player, boolean guard) throws Exception {
        if (!guard) {
            handHeld = false;
            return;
        }
        boolean using = GameRefs.isUsingItem(player);
        boolean swinging = GameRefs.isHandSwinging(player);
        if ((!using && !swinging) || GameRefs.isSleeping(player)) {
            // MmdSkin's own clear branch runs when neither is set; nothing for us to hold.
            handHeld = false;
            return;
        }
        boolean off = MobaKeys.isOffHand(GameRefs.activeHand(player));
        Object state = using
                ? (off ? stateItemLeft : stateItemRight)
                : (off ? stateSwingLeft : stateSwingRight);
        String key = property(state);
        Object es = mEntityState.invoke(model);
        Object[] states = (Object[]) fStateLayers.get(es);
        String[] keys = (String[]) fLayerKeys.get(es);
        boolean dirty = keys[HAND] != null || states[HAND] != stateIdle;
        states[HAND] = state;
        keys[HAND] = key;
        if (!handHeld) {
            if (dirty) {
                Object instance = mModelInstance.invoke(model);
                mSetLayerLoop.invoke(instance, (long) HAND, true);
                mTransitionAnim.invoke(instance, 0L, (long) HAND, FADE);
            }
            handHeld = true;
            EggyMod.debug("bomb hand layer held empty (" + key + ")");
        }
    }

    // ------------------------------------------------------------- model lookup

    private static Object model(Object player) throws Exception {
        playerRef = player;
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
        // The player may still have the previously selected model in loadedModels after a
        // switch, so pick the one matching the currently selected model name when known.
        String want = selectedModelName(player);
        Object found = null;
        Object first = null;
        if (models != null) {
            for (Object candidate : models) {
                Object request = mRequestKey.invoke(candidate);
                if (request == null) {
                    continue;
                }
                if (!"PLAYER".equals(String.valueOf(mSubjectKind.invoke(request)))) {
                    continue;
                }
                if (!uuid.equals(String.valueOf(mSubjectId.invoke(request)))) {
                    continue;
                }
                if (first == null) {
                    first = candidate;
                }
                if (want != null) {
                    try {
                        if (want.equals(String.valueOf(mManagedName.invoke(candidate)))) {
                            found = candidate;
                            break;
                        }
                    } catch (Throwable ignored) {
                    }
                }
            }
        }
        if (found == null && want == null) {
            found = first;
        }
        modelRef = found;
        return found;
    }

    /**
     * The player's currently selected MmdSkin model folder, straight from MmdSkin's selector
     * config (a plain map lookup - no model acquisition, safe to call from the client tick).
     * Returns null when the config API is unavailable so callers can fall back to model state.
     */
    private static String selectedModelName(Object player) {
        if (mCfgInstance == null || mCfgGetPlayerModel == null || mEntityName == null) {
            return null;
        }
        try {
            Object name = mEntityName.invoke(player);
            if (name == null) {
                return null;
            }
            Object cfg = mCfgInstance.invoke(null);
            Object selected = mCfgGetPlayerModel.invoke(cfg, name);
            return selected instanceof String ? (String) selected : null;
        } catch (Throwable t) {
            return null;
        }
    }

    // ------------------------------------------------------------- helpers

    private static String property(Object state) throws Exception {
        return (String) fPropertyName.get(state);
    }

    private static long animation(Object model, String clip) throws Exception {
        long handle = (Long) mLibAnimation.invoke(mAnimationLibrary.invoke(model), clip);
        if (handle == 0L && warned.add(clip)) {
            EggyMod.debug("anim clip missing: anims/" + clip + ".vmd");
        }
        return handle;
    }

    /**
     * Clip length in ms, read from the VMD itself (max bone keyframe / 30 fps). The hand-over
     * fires on the first tick past this, so the whole clip plays before the cut.
     */
    private static long clipDurationMs(Object model, String clip) {
        try {
            String dir = (String) mModelDir.invoke(mModelInstance.invoke(model));
            if (dir == null || dir.isEmpty()) {
                return 1000L;
            }
            Path path = Paths.get(dir, "anims", clip + ".vmd");
            if (!Files.isRegularFile(path)) {
                path = Paths.get(dir, clip + ".vmd");
            }
            if (!Files.isRegularFile(path)) {
                return 1000L;
            }
            byte[] data = Files.readAllBytes(path);
            if (data.length < 54) {
                return 1000L;
            }
            int frames = readInt(data, 50);
            int last = 0;
            for (int i = 0; i < frames; i++) {
                int off = 54 + i * FRAME_SIZE;
                if (off + FRAME_SIZE > data.length) {
                    break;
                }
                // 15-byte bone name first, then the uint32 keyframe index.
                int frame = readInt(data, off + 15);
                if (frame > last) {
                    last = frame;
                }
            }
            long ms = Math.round(last / VMD_FPS * 1000.0);
            return Math.max(200L, ms);
        } catch (Throwable t) {
            return 1000L;
        }
    }

    private static int readInt(byte[] data, int off) {
        return (data[off] & 0xFF)
                | (data[off + 1] & 0xFF) << 8
                | (data[off + 2] & 0xFF) << 16
                | (data[off + 3] & 0xFF) << 24;
    }

    // ------------------------------------------------------------- binding

    private static boolean probe() {
        if (probed) {
            return usable;
        }
        probed = true;
        try {
            if (!GameRefs.hasBombBindings()) {
                throw new IllegalStateException("bomb bindings unavailable");
            }
            Class<?> runtimeClass = Class.forName("com.shiroha.mmdskin.render.bootstrap.ClientRenderRuntime");
            mRuntimeGet = runtimeClass.getMethod("get");
            mRepoOf = runtimeClass.getMethod("modelRepository");

            Class<?> repoClass = Class.forName("com.shiroha.mmdskin.model.runtime.ModelRepository");
            mLoadedModels = repoClass.getMethod("loadedModels");

            Class<?> keyClass = Class.forName("com.shiroha.mmdskin.model.runtime.ModelRequestKey");
            mSubjectKind = keyClass.getMethod("subjectKind");
            mSubjectId = keyClass.getMethod("subjectId");

            Class<?> modelClass = Class.forName("com.shiroha.mmdskin.model.runtime.ManagedModel");
            mRequestKey = modelClass.getMethod("requestKey");
            mManagedName = modelClass.getMethod("modelName");
            mEntityState = modelClass.getMethod("entityState");
            mModelInstance = modelClass.getMethod("modelInstance");
            mAnimationLibrary = modelClass.getMethod("animationLibrary");

            Class<?> libraryClass = Class.forName("com.shiroha.mmdskin.model.runtime.AnimationLibrary");
            mLibAnimation = libraryClass.getMethod("animation", String.class);

            Class<?> instanceClass = Class.forName("com.shiroha.mmdskin.model.runtime.ModelInstance");
            mTransitionAnim = instanceClass.getMethod("transitionAnim", long.class, long.class, float.class);
            try {
                mChangeAnim = instanceClass.getMethod("changeAnim", long.class, long.class);
            } catch (Throwable ignored) {
                mChangeAnim = null;
            }
            mSetLayerLoop = instanceClass.getMethod("setLayerLoop", long.class, boolean.class);
            mModelDir = instanceClass.getMethod("getModelDir");

            Class<?> stateClass = Class.forName("com.shiroha.mmdskin.player.runtime.EntityAnimState");
            fStateLayers = stateClass.getField("stateLayers");
            fLayerKeys = stateClass.getField("layerAnimationKeys");

            Class<?> stateEnum = Class.forName("com.shiroha.mmdskin.player.runtime.EntityAnimState$State");
            fPropertyName = stateEnum.getField("propertyName");
            stateIdle = stateEnum.getField("Idle").get(null);
            stateWalk = stateEnum.getField("Walk").get(null);
            stateSprint = stateEnum.getField("Sprint").get(null);
            stateSwingRight = stateEnum.getField("SwingRight").get(null);
            stateSwingLeft = stateEnum.getField("SwingLeft").get(null);
            stateItemRight = stateEnum.getField("ItemRight").get(null);
            stateItemLeft = stateEnum.getField("ItemLeft").get(null);
            stateSneak = stateEnum.getField("Sneak").get(null);

            mUuid = Class.forName("net.minecraft.world.entity.Entity").getMethod("m_20149_");
            mEntityName = Class.forName("net.minecraft.world.entity.Entity").getMethod("m_6302_");

            try {
                Class<?> cfgClass = Class.forName("com.shiroha.mmdskin.ui.config.ModelSelectorConfig");
                mCfgInstance = cfgClass.getMethod("getInstance");
                mCfgGetPlayerModel = cfgClass.getMethod("getPlayerModel", String.class);
            } catch (Throwable ignored) {
                mCfgInstance = null;
                mCfgGetPlayerModel = null;
            }

            usable = true;
        } catch (Throwable t) {
            usable = false;
            probeError = String.valueOf(t);
        }
        return usable;
    }
}
