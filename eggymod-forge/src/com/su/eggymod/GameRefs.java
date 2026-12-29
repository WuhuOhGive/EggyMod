package com.su.eggymod;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.Collections;
import java.util.List;

/**
 * Every Minecraft access lives here, bound by 1.20.1 SRG names. Nothing else in the mod
 * touches game classes directly, so a mapping mistake only knocks out one feature instead of the
 * whole mod.
 *
 * <p>Client bindings are required; server bindings (rolling knockback / damage immunity) are best
 * effort and are skipped silently when they cannot be resolved.</p>
 */
public final class GameRefs {

    private static Class<?> mcClass;
    private static Class<?> entityClass;
    private static Class<?> livingClass;
    private static Class<?> clientPlayerClass;
    private static Class<?> serverPlayerClass;
    private static Class<?> playerAbilitiesClass;
    private static Class<?> vec3Class;
    private static Class<?> boxClass;

    private static Field fPlayer;
    private static Field fWorld;
    private static Field fVelY;
    private static Field fFlying;
    private static Field fTimeUntilRegen;
    private static Field fHandSwinging;

    private static Method mGetInstance;
    private static Method mIsSprinting;
    private static Method mIsOnGround;
    private static Method mGetX;
    private static Method mGetY;
    private static Method mGetZ;
    private static Method mGetYaw;
    private static Method mGetPitch;
    private static Method mSetYaw;
    private static Method mSetPitch;
    private static Method mGetHealth;
    private static Method mGetVelocity;
    private static Method mGetAbilities;
    private static Method mGetServer;

    private static Method mGetPlayerManager;
    private static Method mGetPlayerList;
    private static Method mGetWorld;
    private static Method mGetOtherEntities;
    private static Method mKnockback;
    private static Method mServerExecute;
    private static Constructor<?> cBox;

    private static Field fCurrentScreen;
    private static Method mGetWindow;
    private static Method mWindowHandle;
    private static Method mIsKeyPressed;

    private static Field fOptions;
    private static Field fAttackKey;
    private static Field fMouse;
    private static Method mKeyDown;
    private static Method mCursorLocked;
    private static Method mIsUsingItem;
    private static Method mIsRiding;
    private static Method mGetMainHand;
    private static Method mGetItem;
    private static Method mItemKey;

    // Optional: bomb pose / bomb guard (animation state replication, cooldown, sneak input, swap key).
    private static boolean bombBound;
    private static Method mIsFallFlying;
    private static Method mIsSleeping;
    private static Method mIsClimbing;
    private static Method mHasVehicle;
    private static Method mIsSwimming;
    private static Method mIsCrawling;
    private static Method mIsSneaking;
    private static Method mGetActiveHand;
    private static Method mStackGetItem;
    private static Method mGetCooldownManager;
    private static Method mIsCoolingDown;
    private static Field fPrevX;
    private static Field fPrevZ;
    private static Field fSwapHandsKey;
    private static Field fInput;
    private static Field fInputSneaking;
    // Optional: 魔鬼蛋 mode - key bindings, entity velocity/damage, particles/sounds.
    private static boolean devilBound;
    private static Field fUseKey;
    private static Field fSprintKey;
    private static Field fJumpKey;
    private static Field fInventoryKey;
    private static Field fDropKey;
    private static Field fSneakKey;
    private static Field fHotbarKeys;
    private static Field fVelX;
    private static Field fVelZ;
    private static Field fHorizontalCollision;
    private static Field fVelocityModified;
    private static Method mKeyIsDown;
    private static Method mEntityId;
    private static Method mEntityHeight;
    private static Method mSetVelocity3;
    private static Method mSetPos;
    private static Method mIsRemoved;
    private static Method mIsAliveEntity;
    private static Method mIsDeadLiving;
    private static Method mIsSpectator;
    private static Method mSetSprinting;
    private static Method mSetSneaking;
    private static Method mDamage;
    private static Method mGetDamageSources;
    private static Method mPlayerAttack;
    private static Method mSpawnParticles;
    private static Method mWorldPlaySound;
    private static Method mGetEntityById;
    private static Object particleExplosionEmitter;
    private static Object particleExplosion;
    private static Object soundExplode;
    private static Object soundCategoryPlayers;

    private GameRefs() {
    }

    /** Required for anything to work. Returns false when the core game classes cannot be bound. */
    public static boolean bindClient() {
        try {
            mcClass = Class.forName("net.minecraft.client.Minecraft");              // MinecraftClient
            entityClass = Class.forName("net.minecraft.world.entity.Entity");         // Entity
            livingClass = Class.forName("net.minecraft.world.entity.LivingEntity");         // LivingEntity
            clientPlayerClass = Class.forName("net.minecraft.client.player.LocalPlayer");    // ClientPlayerEntity
            playerAbilitiesClass = Class.forName("net.minecraft.world.entity.player.Abilities");// PlayerAbilities
            vec3Class = Class.forName("net.minecraft.world.phys.Vec3");            // Vec3d

            fPlayer = mcClass.getField("f_91074_");
            fWorld = mcClass.getField("f_91073_");
            fVelY = vec3Class.getField("f_82480_");                        // Vec3d.y
            fFlying = playerAbilitiesClass.getField("f_35935_");           // flying

            mGetInstance = mcClass.getMethod("m_91087_");                 // getInstance()
            mIsSprinting = entityClass.getMethod("m_20142_");             // isSprinting()
            mIsOnGround = entityClass.getMethod("m_20096_");             // isOnGround()
            mGetX = entityClass.getMethod("m_20185_");                   // getX()
            mGetY = entityClass.getMethod("m_20186_");                   // getY()
            mGetZ = entityClass.getMethod("m_20189_");                   // getZ()
            mGetYaw = entityClass.getMethod("m_146908_");                 // getYaw()
            mGetPitch = entityClass.getMethod("m_146909_");               // getXRot()
            mSetYaw = entityClass.getMethod("m_146922_", float.class);    // setYRot(float)
            mSetPitch = entityClass.getMethod("m_146926_", float.class);  // setXRot(float)
            mGetHealth = livingClass.getMethod("m_21223_");               // getHealth()
            mGetVelocity = entityClass.getMethod("m_20184_");            // getVelocity()
            mGetAbilities = clientPlayerClass.getMethod("m_150110_");     // getAbilities()
            // Optional: keeps the swing layer alive, see SwingHold.
            try {
                fHandSwinging = livingClass.getDeclaredField("f_20911_");   // handSwinging
                fHandSwinging.setAccessible(true);
            } catch (Throwable t) {
                EggyMod.log("no handSwinging field (" + t + "), item swing hold disabled");
            }
            // Optional: only needed by the fallback that drives rolling combat from the client.
            try {
                mGetServer = mcClass.getMethod("m_91092_");               // getServer()
            } catch (Throwable t) {
                EggyMod.log("no client->server handle (" + t + "), combat fallback unavailable");
            }
            // Optional: opening the config screen and reading the F9 key.
            try {
                fCurrentScreen = mcClass.getField("f_91080_");             // currentScreen
                mGetWindow = mcClass.getMethod("m_91268_");              // getWindow()
                Class<?> windowClass = Class.forName("com.mojang.blaze3d.platform.Window");
                mWindowHandle = windowClass.getMethod("m_85439_");        // getHandle()
                Class<?> inputClass = Class.forName("com.mojang.blaze3d.platform.InputConstants");
                mIsKeyPressed = inputClass.getMethod("m_84830_",         // isKeyPressed
                        long.class, int.class);
            } catch (Throwable t) {
                EggyMod.log("no input bindings (" + t + "), F9 stays closed");
            }
            // Optional: only used to explain a left click that cannot break a block.
            try {
                fOptions = mcClass.getField("f_91066_");                    // options
                Class<?> optionsClass = Class.forName("net.minecraft.client.Options");
                fAttackKey = optionsClass.getField("f_92096_");             // attackKey
                Class<?> keyClass = Class.forName("net.minecraft.client.KeyMapping");
                mKeyDown = keyClass.getMethod("m_90857_");                 // isPressed()
                mIsUsingItem = livingClass.getMethod("m_6117_");          // isUsingItem()
                mGetMainHand = livingClass.getMethod("m_21205_");          // getMainHandStack()
                Class<?> stackClass = Class.forName("net.minecraft.world.item.ItemStack");
                mGetItem = stackClass.getMethod("m_41720_");               // getItem()
                Class<?> itemClass = Class.forName("net.minecraft.world.item.Item");
                mItemKey = itemClass.getMethod("m_5524_");                // getTranslationKey()
                mIsRiding = clientPlayerClass.getMethod("m_108637_");       // isRiding()
                fMouse = mcClass.getField("f_91067_");                      // mouse
                Class<?> mouseClass = Class.forName("net.minecraft.client.MouseHandler");
                mCursorLocked = mouseClass.getMethod("m_91600_");          // isCursorLocked()
            } catch (Throwable t) {
                EggyMod.log("no click diagnostics (" + t + ")");
            }
            bindBombRefs();
            bindDevilRefs();
            return true;
        } catch (Throwable t) {
            EggyMod.log("cannot bind Minecraft classes: " + t);
            return false;
        }
    }

    /**
     * Bindings for the bomb pose / bomb guard. Kept apart from the core so a single missing method
     * only switches those two features off instead of taking the whole mod down.
     */
    private static void bindBombRefs() {
        try {
            mIsFallFlying = livingClass.getMethod("m_21255_");            // isFallFlying()
            mIsSleeping = livingClass.getMethod("m_5803_");              // isSleeping()
            mIsClimbing = livingClass.getMethod("m_6147_");              // isClimbing()
            mHasVehicle = entityClass.getMethod("m_20159_");              // hasVehicle()
            mIsSwimming = entityClass.getMethod("m_6069_");              // isSwimming()
            mIsCrawling = entityClass.getMethod("m_20143_");             // isCrawling()
            mIsSneaking = entityClass.getMethod("m_6144_");              // isSneaking()
            mGetActiveHand = livingClass.getMethod("m_7655_");           // getActiveHand()
            fPrevX = entityClass.getField("f_19854_");                     // prevX
            fPrevZ = entityClass.getField("f_19856_");                     // prevZ
            Class<?> playerClass = Class.forName("net.minecraft.world.entity.player.Player");
            mGetCooldownManager = playerClass.getMethod("m_36335_");      // getItemCooldownManager()
            Class<?> cooldownClass = Class.forName("net.minecraft.world.item.ItemCooldowns");
            Class<?> itemClass = Class.forName("net.minecraft.world.item.Item");
            mIsCoolingDown = cooldownClass.getMethod("m_41519_", itemClass); // isCoolingDown(Item)
            mStackGetItem = Class.forName("net.minecraft.world.item.ItemStack").getMethod("m_41720_"); // getItem()
            // The main-hand accessors normally come from the click diagnostics block above; bind
            // them here too so bomb detection and the pose never depend on those succeeding.
            if (mGetMainHand == null) {
                mGetMainHand = livingClass.getMethod("m_21205_");         // getMainHandStack()
            }
            if (mGetItem == null) {
                mGetItem = Class.forName("net.minecraft.world.item.ItemStack").getMethod("m_41720_");
            }
            if (mItemKey == null) {
                mItemKey = Class.forName("net.minecraft.world.item.Item").getMethod("m_5524_");
            }
            if (mIsUsingItem == null) {
                mIsUsingItem = livingClass.getMethod("m_6117_");         // isUsingItem()
            }
            fSwapHandsKey = Class.forName("net.minecraft.client.Options").getField("f_92093_"); // swapHandsKey
            fInput = clientPlayerClass.getField("f_108618_");               // ClientPlayerEntity.input
            fInputSneaking = Class.forName("net.minecraft.client.player.Input").getField("f_108573_"); // Input.sneaking
            bombBound = true;
        } catch (Throwable t) {
            bombBound = false;
            EggyMod.log("bomb pose/guard bindings unavailable: " + t);
        }
    }

    public static boolean hasBombBindings() {
        return bombBound;
    }

    /** Rolling knockback and immunity, only usable inside an integrated (single player) server. */
    public static boolean bindServer() {
        try {
            Class<?> serverClass = Class.forName("net.minecraft.client.server.IntegratedServer");     // MinecraftServer
            Class<?> playerManagerClass = Class.forName("net.minecraft.server.players.PlayerList"); // PlayerManager
            serverPlayerClass = Class.forName("net.minecraft.server.level.ServerPlayer");         // ServerPlayerEntity
            boxClass = Class.forName("net.minecraft.world.phys.AABB");                   // Box
            Class<?> worldClass = Class.forName("net.minecraft.world.level.Level");       // World

            mGetPlayerManager = serverClass.getMethod("m_6846_");   // getPlayerManager()
            mGetPlayerList = playerManagerClass.getMethod("m_11314_"); // getPlayerList()
            mGetWorld = entityClass.getMethod("m_9236_");          // getWorld()
            mGetOtherEntities = worldClass.getMethod("m_45933_", entityClass, boxClass);
            mKnockback = livingClass.getMethod("m_147240_",
                    double.class, double.class, double.class);          // takeKnockback(strength, x, z)
            fTimeUntilRegen = entityClass.getField("f_19802_");       // timeUntilRegen
            fTimeUntilRegen.setAccessible(true);
            cBox = boxClass.getConstructor(double.class, double.class, double.class,
                    double.class, double.class, double.class);
            return true;
        } catch (Throwable t) {
            EggyMod.log("rolling combat unavailable: " + t);
            return false;
        }
    }

    /** Marker class of the MMD Skin build merged into this jar (see build.py). */
    private static final String EMBEDDED_MMD_SKIN = "com.shiroha.mmdskin.MmdSkin";

    public static boolean mmdskinPresent() {
        return modPresent("mmdskin") || classPresent(EMBEDDED_MMD_SKIN);
    }

    /** True when a class can be loaded, without initializing it. */
    private static boolean classPresent(String name) {
        try {
            Class.forName(name, false, GameRefs.class.getClassLoader());
            return true;
        } catch (Throwable t) {
            return false;
        }
    }

    /** True when another mod is loaded; false when the mod list is not up yet. */
    public static boolean modPresent(String id) {
        try {
            return net.minecraftforge.fml.ModList.get() != null
                    && net.minecraftforge.fml.ModList.get().isLoaded(id);
        } catch (Throwable t) {
            return false;
        }
    }

    /** The dependency version for the startup line, e.g. "1.0.5-1.20.1"; "?" if unreadable. */
    public static String mmdskinVersion() {
        if (modPresent("mmdskin")) {
            return modVersion("mmdskin");
        }
        return classPresent(EMBEDDED_MMD_SKIN) ? "1.0.5 (bundled)" : "missing";
    }

    /** Friendly version string of any loaded mod, or "missing" when it is not installed. */
    public static String modVersion(String id) {
        try {
            net.minecraftforge.fml.ModList list = net.minecraftforge.fml.ModList.get();
            if (list == null) {
                return "?";
            }
            return list.getModContainerById(id)
                    .map(container -> container.getModInfo().getVersion().toString())
                    .orElse("missing");
        } catch (Throwable t) {
            return "?";
        }
    }

    // ------------------------------------------------------------- client side

    public static Object playerOf(Object client) throws Exception {
        return fPlayer.get(client);
    }

    public static Object worldOf(Object client) throws Exception {
        return fWorld.get(client);
    }

    public static Object newClient() throws Exception {
        return mGetInstance.invoke(null);
    }

    public static boolean isSprinting(Object entity) throws Exception {
        return (Boolean) mIsSprinting.invoke(entity);
    }

    public static boolean isOnGround(Object entity) throws Exception {
        return (Boolean) mIsOnGround.invoke(entity);
    }

    public static double getX(Object entity) throws Exception {
        return (Double) mGetX.invoke(entity);
    }

    public static double getY(Object entity) throws Exception {
        return (Double) mGetY.invoke(entity);
    }

    public static double getZ(Object entity) throws Exception {
        return (Double) mGetZ.invoke(entity);
    }

    /** Body yaw in degrees: 0 looks towards +Z (south), 90 towards -X (west). */
    public static float getYaw(Object entity) throws Exception {
        return (Float) mGetYaw.invoke(entity);
    }

    public static float getPitch(Object entity) throws Exception {
        return (Float) mGetPitch.invoke(entity);
    }

    public static void setYaw(Object entity, float yaw) throws Exception {
        if (mSetYaw != null) {
            mSetYaw.invoke(entity, yaw);
        }
    }

    public static void setPitch(Object entity, float pitch) throws Exception {
        if (mSetPitch != null) {
            mSetPitch.invoke(entity, pitch);
        }
    }

    public static float getHealth(Object living) throws Exception {
        return (Float) mGetHealth.invoke(living);
    }

    public static double velocityY(Object entity) throws Exception {
        return (Double) fVelY.get(mGetVelocity.invoke(entity));
    }

    public static boolean isFlying(Object clientPlayer) throws Exception {
        Object abilities = mGetAbilities.invoke(clientPlayer);
        return abilities != null && fFlying.getBoolean(abilities);
    }

    // ------------------------------------------------------------- swing timing

    public static boolean hasSwingBindings() {
        return fHandSwinging != null;
    }

    /** True while the game considers a hand swing to be running (6 ticks by default). */
    public static boolean isHandSwinging(Object living) throws Exception {
        return fHandSwinging.getBoolean(living);
    }

    public static void setHandSwinging(Object living, boolean value) throws Exception {
        fHandSwinging.setBoolean(living, value);
    }

    // ------------------------------------------------------------- input / screen

    public static boolean hasScreenBindings() {
        return fCurrentScreen != null && mIsKeyPressed != null && mGetWindow != null
                && mWindowHandle != null;
    }

    /** True while any screen (inventory, chat, our own) is on top. */
    public static boolean hasScreenOpen(Object client) {
        if (fCurrentScreen == null) {
            return false;
        }
        try {
            return fCurrentScreen.get(client) != null;
        } catch (Throwable t) {
            return false;
        }
    }

    public static boolean isKeyPressed(Object client, int keyCode) throws Exception {
        Object window = mGetWindow.invoke(client);
        if (window == null) {
            return false;
        }
        long handle = (Long) mWindowHandle.invoke(window);
        return handle != 0L && (Boolean) mIsKeyPressed.invoke(null, handle, keyCode);
    }

    // ------------------------------------------------------------- click diagnostics

    public static boolean hasClickBindings() {
        return fOptions != null && fAttackKey != null && mKeyDown != null && mGetMainHand != null;
    }

    /**
     * Attack key state. {@code wasPressed()} would consume the press and steal the click from the
     * game, so only the held state is read.
     */
    public static boolean isAttackPressed(Object client) throws Exception {
        Object options = fOptions.get(client);
        Object key = options == null ? null : fAttackKey.get(options);
        return key != null && (Boolean) mKeyDown.invoke(key);
    }

    public static boolean isCursorLocked(Object client) {
        if (mCursorLocked == null || fMouse == null) {
            return true;
        }
        try {
            Object mouse = fMouse.get(client);
            return mouse == null || (Boolean) mCursorLocked.invoke(mouse);
        } catch (Throwable t) {
            return true;
        }
    }

    /** True while an item is being used (eating, bow, aiming a gun the vanilla way). */
    public static boolean isUsingItem(Object living) throws Exception {
        return mIsUsingItem != null && (Boolean) mIsUsingItem.invoke(living);
    }

    public static boolean isRiding(Object entity) throws Exception {
        return mIsRiding != null && (Boolean) mIsRiding.invoke(entity);
    }

    /** Main hand item translation key, e.g. {@code item.tacz.modern_kinetic_gun}; "?" if unknown. */
    public static String mainHandKey(Object living) {
        if (mGetMainHand == null) {
            return "?";
        }
        try {
            Object stack = mGetMainHand.invoke(living);
            Object item = stack == null ? null : mGetItem.invoke(stack);
            Object key = item == null ? null : mItemKey.invoke(item);
            return key == null ? "?" : key.toString();
        } catch (Throwable t) {
            return "?";
        }
    }

    // ------------------------------------------------------------- bomb pose / guard

    public static boolean isFallFlying(Object living) throws Exception {
        return (Boolean) mIsFallFlying.invoke(living);
    }

    public static boolean isSleeping(Object living) throws Exception {
        return (Boolean) mIsSleeping.invoke(living);
    }

    public static boolean isClimbing(Object living) throws Exception {
        return (Boolean) mIsClimbing.invoke(living);
    }

    public static boolean hasVehicle(Object entity) throws Exception {
        return (Boolean) mHasVehicle.invoke(entity);
    }

    public static boolean isSwimming(Object entity) throws Exception {
        return (Boolean) mIsSwimming.invoke(entity);
    }

    public static boolean isCrawling(Object entity) throws Exception {
        return (Boolean) mIsCrawling.invoke(entity);
    }

    public static boolean isSneaking(Object entity) throws Exception {
        return (Boolean) mIsSneaking.invoke(entity);
    }

    /** Which hand the living entity prefers for item use / swings ({@code Hand} enum constant). */
    public static Object activeHand(Object living) throws Exception {
        return mGetActiveHand.invoke(living);
    }

    /** Entity.prevX - the x MmdSkin compares against when it decides walk vs idle. */
    public static double prevX(Object entity) throws Exception {
        return fPrevX.getDouble(entity);
    }

    /** Entity.prevZ - see {@link #prevX}. */
    public static double prevZ(Object entity) throws Exception {
        return fPrevZ.getDouble(entity);
    }

    /** The main-hand Item instance, or null when the hand is empty / the stack has no item. */
    public static Object mainHandItem(Object living) throws Exception {
        Object stack = mGetMainHand.invoke(living);
        return stack == null ? null : mStackGetItem.invoke(stack);
    }

    /** True while the item's own cooldown is running (set by {@code Item.use} on the client too). */
    public static boolean isCoolingDown(Object player, Object item) throws Exception {
        if (item == null) {
            return false;
        }
        Object manager = mGetCooldownManager.invoke(player);
        return manager != null && (Boolean) mIsCoolingDown.invoke(manager, item);
    }

    /** GameOptions.swapHandsKey - the key binding whose wasPressed() we suppress while holding a bomb. */
    public static Object swapHandsKey(Object client) throws Exception {
        if (fOptions == null || fSwapHandsKey == null) {
            return null;
        }
        Object options = fOptions.get(client);
        return options == null ? null : fSwapHandsKey.get(options);
    }

    /**
     * Clears Input.sneaking from outside the keyboard mixin. Used as a belt-and-braces fallback so
     * MmdSkin's sneak layer (which reads isSneaking()) cannot show even if the mixin is absent.
     */
    public static void clearSneakInput(Object player) {
        if (fInput == null || fInputSneaking == null || player == null) {
            return;
        }
        try {
            Object input = fInput.get(player);
            if (input != null) {
                fInputSneaking.setBoolean(input, false);
            }
        } catch (Throwable ignored) {
        }
    }

    // ------------------------------------------------------------- server side

    public static List<?> getPlayerList(Object server) {
        if (mGetPlayerManager == null) {
            return Collections.emptyList();
        }
        try {
            Object manager = mGetPlayerManager.invoke(server);
            Object list = mGetPlayerList.invoke(manager);
            return list instanceof List ? (List<?>) list : Collections.emptyList();
        } catch (Throwable t) {
            return Collections.emptyList();
        }
    }

    public static Object getWorld(Object entity) throws Exception {
        return mGetWorld.invoke(entity);
    }

    /** The integrated server, or null while no world is loaded. */
    public static Object serverOf(Object client) {
        if (mGetServer == null) {
            return null;
        }
        try {
            return mGetServer.invoke(client);
        } catch (Throwable t) {
            return null;
        }
    }

    /**
     * Queues a task on the server thread. Used only when the fabric server tick event does not
     * reach us, so the combat still runs where it must - on the server thread, never on ours.
     */
    public static boolean submitToServer(Object server, Runnable task) {
        if (server == null) {
            return false;
        }
        try {
            if (mServerExecute == null) {
                mServerExecute = server.getClass().getMethod("m_129946_", Runnable.class);
            }
            mServerExecute.invoke(server, task);
            return true;
        } catch (Throwable t) {
            return false;
        }
    }

    public static List<?> getOtherEntities(Object world, Object except, Object box) throws Exception {
        Object list = mGetOtherEntities.invoke(world, except, box);
        return list instanceof List ? (List<?>) list : Collections.emptyList();
    }

    public static Object newBox(double minX, double minY, double minZ,
                                double maxX, double maxY, double maxZ) throws Exception {
        return cBox.newInstance(minX, minY, minZ, maxX, maxY, maxZ);
    }

    public static void knockback(Object living, double strength, double dirX, double dirZ) throws Exception {
        mKnockback.invoke(living, strength, dirX, dirZ);
    }

    public static void setInvulnerableFrames(Object entity, int frames) {
        if (fTimeUntilRegen == null) {
            return;
        }
        try {
            fTimeUntilRegen.setInt(entity, frames);
        } catch (Throwable ignored) {
        }
    }

    /** Current invulnerability-frame counter, or -1 when it cannot be read. */
    public static int invulnerableFrames(Object entity) {
        if (fTimeUntilRegen == null) {
            return -1;
        }
        try {
            return fTimeUntilRegen.getInt(entity);
        } catch (Throwable t) {
            return -1;
        }
    }

    public static boolean isLiving(Object entity) {
        return livingClass != null && livingClass.isInstance(entity);
    }

    public static boolean isServerPlayer(Object entity) {
        return serverPlayerClass != null && serverPlayerClass.isInstance(entity);
    }

    public static boolean hasServerBindings() {
        return mGetPlayerList != null && mGetOtherEntities != null && mKnockback != null;
    }
    // ------------------------------------------------------------- 魔鬼蛋 / devil egg mode

    private static void bindDevilRefs() {
        try {
            Class<?> optionsClass = Class.forName("net.minecraft.client.Options");
            Class<?> keyClass = Class.forName("net.minecraft.client.KeyMapping");
            mKeyIsDown = keyClass.getMethod("m_90857_");                 // KeyBinding.isPressed()
            fUseKey = optionsClass.getField("f_92095_");
            fSprintKey = optionsClass.getField("f_92091_");
            fJumpKey = optionsClass.getField("f_92089_");
            fInventoryKey = optionsClass.getField("f_92092_");
            fDropKey = optionsClass.getField("f_92094_");
            fSneakKey = optionsClass.getField("f_92090_");
            fHotbarKeys = optionsClass.getField("f_92056_");

            fVelX = vec3Class.getField("f_82479_");
            fVelZ = vec3Class.getField("f_82481_");
            fHorizontalCollision = entityClass.getField("f_19862_");
            fVelocityModified = entityClass.getField("f_19864_");

            mEntityId = entityClass.getMethod("m_19879_");               // getId()
            mEntityHeight = entityClass.getMethod("m_20206_");          // getHeight()
            mSetVelocity3 = entityClass.getMethod("m_20334_", double.class, double.class, double.class);
            mSetPos = entityClass.getMethod("m_20343_", double.class, double.class, double.class);
            mIsRemoved = entityClass.getMethod("m_213877_");
            mIsAliveEntity = entityClass.getMethod("m_6084_");
            mIsSpectator = entityClass.getMethod("m_5833_");
            mSetSprinting = entityClass.getMethod("m_6858_", boolean.class);
            mSetSneaking = entityClass.getMethod("m_20260_", boolean.class);
            mIsDeadLiving = livingClass.getMethod("m_21224_");

            Class<?> damageSourceClass = Class.forName("net.minecraft.world.damagesource.DamageSource");
            mDamage = livingClass.getMethod("m_6469_", damageSourceClass, float.class);
            Class<?> worldClass = Class.forName("net.minecraft.world.level.Level");
            mGetDamageSources = worldClass.getMethod("m_269111_");
            mGetEntityById = worldClass.getMethod("m_6815_", int.class);
            mPlayerAttack = Class.forName("net.minecraft.world.damagesource.DamageSources")
                    .getMethod("m_269075_", playerClassOf());

            Class<?> particleEffectClass = Class.forName("net.minecraft.core.particles.ParticleOptions");
            mSpawnParticles = Class.forName("net.minecraft.server.level.ServerLevel").getMethod("m_8767_",
                    particleEffectClass, double.class, double.class, double.class, int.class,
                    double.class, double.class, double.class, double.class);
            Class<?> soundEventClass = Class.forName("net.minecraft.sounds.SoundEvent");
            Class<?> soundCategoryClass = Class.forName("net.minecraft.sounds.SoundSource");
            mWorldPlaySound = worldClass.getMethod("m_6263_", playerClassOf(),
                    double.class, double.class, double.class, soundEventClass, soundCategoryClass,
                    float.class, float.class);
            Class<?> particleTypesClass = Class.forName("net.minecraft.core.particles.ParticleTypes");
            particleExplosionEmitter = particleTypesClass.getField("f_123812_").get(null);
            particleExplosion = particleTypesClass.getField("f_123813_").get(null);
            soundExplode = Class.forName("net.minecraft.sounds.SoundEvents").getField("f_11913_").get(null);
            soundCategoryPlayers = soundCategoryClass.getField("PLAYERS").get(null);
            devilBound = true;
        } catch (Throwable t) {
            devilBound = false;
            EggyMod.log("devil mode bindings unavailable: " + t);
        }
    }

    private static Class<?> playerClassOf() throws ClassNotFoundException {
        return Class.forName("net.minecraft.world.entity.player.Player");
    }

    public static boolean hasDevilBindings() {
        return devilBound;
    }

    private static Object keyBindingOf(Object client, Field field) {
        if (client == null || field == null) {
            return null;
        }
        try {
            Object options = fOptions == null ? null : fOptions.get(client);
            return options == null ? null : field.get(options);
        } catch (Throwable t) {
            return null;
        }
    }

    private static boolean keyHeld(Object client, Field field) {
        Object key = keyBindingOf(client, field);
        if (key == null || mKeyIsDown == null) {
            return false;
        }
        try {
            return (Boolean) mKeyIsDown.invoke(key);
        } catch (Throwable t) {
            return false;
        }
    }

    public static boolean isUseKeyHeld(Object client) {
        return keyHeld(client, fUseKey);
    }

    public static boolean isSprintKeyHeld(Object client) {
        return keyHeld(client, fSprintKey);
    }

    public static boolean isJumpKeyHeld(Object client) {
        return keyHeld(client, fJumpKey);
    }

    /** True for the key bindings 魔鬼蛋 mode swallows: inventory, drop, swap-off-hand, sneak, hotbar. */
    public static boolean isDevilBlockedKey(Object keyBinding) {
        if (keyBinding == null || !devilBound) {
            return false;
        }
        try {
            Object client = newClient();
            if (client == null) {
                return false;
            }
            if (keyBinding == keyBindingOf(client, fSwapHandsKey)
                    || keyBinding == keyBindingOf(client, fInventoryKey)
                    || keyBinding == keyBindingOf(client, fDropKey)
                    || keyBinding == keyBindingOf(client, fSneakKey)) {
                return true;
            }
            Object hotbar = keyBindingOf(client, fHotbarKeys);
            if (hotbar instanceof Object[]) {
                for (Object key : (Object[]) hotbar) {
                    if (key == keyBinding) {
                        return true;
                    }
                }
            }
        } catch (Throwable ignored) {
        }
        return false;
    }

    public static String uuidOf(Object entity) throws Exception {
        return (String) entityClass.getMethod("m_20149_").invoke(entity);
    }

    public static int entityId(Object entity) throws Exception {
        return (Integer) mEntityId.invoke(entity);
    }

    public static float entityHeight(Object entity) throws Exception {
        return (Float) mEntityHeight.invoke(entity);
    }

    public static double velocityX(Object entity) throws Exception {
        return fVelX.getDouble(mGetVelocity.invoke(entity));
    }

    public static double velocityZ(Object entity) throws Exception {
        return fVelZ.getDouble(mGetVelocity.invoke(entity));
    }

    public static boolean isRemoved(Object entity) throws Exception {
        return (Boolean) mIsRemoved.invoke(entity);
    }

    public static boolean isAliveEntity(Object entity) throws Exception {
        return (Boolean) mIsAliveEntity.invoke(entity);
    }

    public static boolean isDeadLiving(Object entity) throws Exception {
        return (Boolean) mIsDeadLiving.invoke(entity);
    }

    public static boolean isSpectator(Object entity) throws Exception {
        return (Boolean) mIsSpectator.invoke(entity);
    }

    /** True while the entity touches water (also true at the surface). */
    public static boolean isTouchingWater(Object entity) {
        if (entity == null || entityClass == null) {
            return false;
        }
        try {
            return (Boolean) entityClass.getMethod("m_20069_").invoke(entity);
        } catch (Throwable t) {
            return false;
        }
    }

    /** True while the entity is fully under water (eyes submerged). */
    public static boolean isSubmergedInWater(Object entity) {
        if (entity == null || entityClass == null) {
            return false;
        }
        try {
            return (Boolean) entityClass.getMethod("m_5842_").invoke(entity);
        } catch (Throwable t) {
            return false;
        }
    }

    public static boolean isHorizontalCollision(Object entity) throws Exception {
        return fHorizontalCollision.getBoolean(entity);
    }

    public static void setSprinting(Object entity, boolean sprinting) throws Exception {
        mSetSprinting.invoke(entity, sprinting);
    }

    public static void setSneaking(Object entity, boolean sneaking) throws Exception {
        mSetSneaking.invoke(entity, sneaking);
    }

    public static void setVelocity(Object entity, double x, double y, double z) throws Exception {
        mSetVelocity3.invoke(entity, x, y, z);
        markVelocityChanged(entity);
    }

    public static void setPos(Object entity, double x, double y, double z) throws Exception {
        mSetPos.invoke(entity, x, y, z);
    }

    public static void markVelocityChanged(Object entity) {
        if (fVelocityModified == null) {
            return;
        }
        try {
            fVelocityModified.setBoolean(entity, true);
        } catch (Throwable ignored) {
        }
    }

    public static Object entityById(Object world, int id) {
        if (mGetEntityById == null || world == null) {
            return null;
        }
        try {
            return mGetEntityById.invoke(world, id);
        } catch (Throwable t) {
            return null;
        }
    }

    /** A player-attack damage source so kills / knockback credit the devil egg player. */
    public static Object playerAttackSource(Object world, Object player) throws Exception {
        Object sources = mGetDamageSources.invoke(world);
        return mPlayerAttack.invoke(sources, player);
    }

    public static boolean hurtEntity(Object living, Object damageSource, float amount) throws Exception {
        return (Boolean) mDamage.invoke(living, damageSource, amount);
    }

    /** LivingEntity a mob is currently targeting (Mob.getTarget), or null. */
    public static Object attackTargetOf(Object entity) {
        if (entity == null) {
            return null;
        }
        try {
            return entity.getClass().getMethod("m_5448_").invoke(entity);
        } catch (Throwable t) {
            return null;
        }
    }

    /** Forget whatever a mob is targeting / attacking (Mob.setTarget(null) + setAggressive(false)). */
    public static void clearAttackTarget(Object entity) {
        if (entity == null) {
            return;
        }
        try {
            for (java.lang.reflect.Method m : entity.getClass().getMethods()) {
                if (m.getName().equals("m_6710_") && m.getParameterCount() == 1) {
                    m.invoke(entity, (Object) null);
                    break;
                }
            }
        } catch (Throwable ignored) {
        }
        try {
            entity.getClass().getMethod("m_21561_", boolean.class).invoke(entity, false);
        } catch (Throwable ignored) {
        }
    }

    /** Explosion particles + boom sound at a point, sent to every client by the server world. */
    public static void explosionFx(Object world, double x, double y, double z) {
        try {
            mSpawnParticles.invoke(world, particleExplosionEmitter, x, y, z, 1, 0.0, 0.0, 0.0, 0.0);
            mSpawnParticles.invoke(world, particleExplosion, x, y, z, 8, 0.45, 0.45, 0.45, 0.0);
            mWorldPlaySound.invoke(world, null, x, y, z, soundExplode, soundCategoryPlayers, 1.4F, 0.85F);
        } catch (Throwable t) {
            EggyMod.debug("explosion fx failed: " + t);
        }
    }
}
