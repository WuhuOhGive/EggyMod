package com.su.eggymod;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.Collections;
import java.util.List;

/**
 * Every Minecraft access lives here, bound by 1.20.1 intermediary names. Nothing else in the mod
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
            mcClass = Class.forName("net.minecraft.class_310");              // MinecraftClient
            entityClass = Class.forName("net.minecraft.class_1297");         // Entity
            livingClass = Class.forName("net.minecraft.class_1309");         // LivingEntity
            clientPlayerClass = Class.forName("net.minecraft.class_746");    // ClientPlayerEntity
            playerAbilitiesClass = Class.forName("net.minecraft.class_1656");// PlayerAbilities
            vec3Class = Class.forName("net.minecraft.class_243");            // Vec3d

            fPlayer = mcClass.getField("field_1724");
            fWorld = mcClass.getField("field_1687");
            fVelY = vec3Class.getField("field_1351");                        // Vec3d.y
            fFlying = playerAbilitiesClass.getField("field_7479");           // flying

            mGetInstance = mcClass.getMethod("method_1551");                 // getInstance()
            mIsSprinting = entityClass.getMethod("method_5624");             // isSprinting()
            mIsOnGround = entityClass.getMethod("method_24828");             // isOnGround()
            mGetX = entityClass.getMethod("method_23317");                   // getX()
            mGetY = entityClass.getMethod("method_23318");                   // getY()
            mGetZ = entityClass.getMethod("method_23321");                   // getZ()
            mGetYaw = entityClass.getMethod("method_36454");                 // getYaw()
            mGetPitch = entityClass.getMethod("method_36455");               // getPitch()
            mSetYaw = entityClass.getMethod("method_36456", float.class);    // setYaw(float)
            mSetPitch = entityClass.getMethod("method_36457", float.class);  // setPitch(float)
            mGetHealth = livingClass.getMethod("method_6032");               // getHealth()
            mGetVelocity = entityClass.getMethod("method_18798");            // getVelocity()
            mGetAbilities = clientPlayerClass.getMethod("method_31549");     // getAbilities()
            // Optional: keeps the swing layer alive, see SwingHold.
            try {
                fHandSwinging = livingClass.getDeclaredField("field_6252");   // handSwinging
                fHandSwinging.setAccessible(true);
            } catch (Throwable t) {
                EggyMod.log("no handSwinging field (" + t + "), item swing hold disabled");
            }
            // Optional: only needed by the fallback that drives rolling combat from the client.
            try {
                mGetServer = mcClass.getMethod("method_1576");               // getServer()
            } catch (Throwable t) {
                EggyMod.log("no client->server handle (" + t + "), combat fallback unavailable");
            }
            // Optional: opening the config screen and reading the F9 key.
            try {
                fCurrentScreen = mcClass.getField("field_1755");             // currentScreen
                mGetWindow = mcClass.getMethod("method_22683");              // getWindow()
                Class<?> windowClass = Class.forName("net.minecraft.class_1041");
                mWindowHandle = windowClass.getMethod("method_4490");        // getHandle()
                Class<?> inputClass = Class.forName("net.minecraft.class_3675");
                mIsKeyPressed = inputClass.getMethod("method_15987",         // isKeyPressed
                        long.class, int.class);
            } catch (Throwable t) {
                EggyMod.log("no input bindings (" + t + "), F9 stays closed");
            }
            // Optional: only used to explain a left click that cannot break a block.
            try {
                fOptions = mcClass.getField("field_1690");                    // options
                Class<?> optionsClass = Class.forName("net.minecraft.class_315");
                fAttackKey = optionsClass.getField("field_1886");             // attackKey
                Class<?> keyClass = Class.forName("net.minecraft.class_304");
                mKeyDown = keyClass.getMethod("method_1434");                 // isPressed()
                mIsUsingItem = livingClass.getMethod("method_6115");          // isUsingItem()
                mGetMainHand = livingClass.getMethod("method_6047");          // getMainHandStack()
                Class<?> stackClass = Class.forName("net.minecraft.class_1799");
                mGetItem = stackClass.getMethod("method_7909");               // getItem()
                Class<?> itemClass = Class.forName("net.minecraft.class_1792");
                mItemKey = itemClass.getMethod("method_7876");                // getTranslationKey()
                mIsRiding = clientPlayerClass.getMethod("method_3144");       // isRiding()
                fMouse = mcClass.getField("field_1729");                      // mouse
                Class<?> mouseClass = Class.forName("net.minecraft.class_312");
                mCursorLocked = mouseClass.getMethod("method_1613");          // isCursorLocked()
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
            mIsFallFlying = livingClass.getMethod("method_6128");            // isFallFlying()
            mIsSleeping = livingClass.getMethod("method_6113");              // isSleeping()
            mIsClimbing = livingClass.getMethod("method_6101");              // isClimbing()
            mHasVehicle = entityClass.getMethod("method_5765");              // hasVehicle()
            mIsSwimming = entityClass.getMethod("method_5681");              // isSwimming()
            mIsCrawling = entityClass.getMethod("method_20448");             // isCrawling()
            mIsSneaking = entityClass.getMethod("method_5715");              // isSneaking()
            mGetActiveHand = livingClass.getMethod("method_6058");           // getActiveHand()
            fPrevX = entityClass.getField("field_6014");                     // prevX
            fPrevZ = entityClass.getField("field_5969");                     // prevZ
            Class<?> playerClass = Class.forName("net.minecraft.class_1657");
            mGetCooldownManager = playerClass.getMethod("method_7357");      // getItemCooldownManager()
            Class<?> cooldownClass = Class.forName("net.minecraft.class_1796");
            Class<?> itemClass = Class.forName("net.minecraft.class_1792");
            mIsCoolingDown = cooldownClass.getMethod("method_7904", itemClass); // isCoolingDown(Item)
            mStackGetItem = Class.forName("net.minecraft.class_1799").getMethod("method_7909"); // getItem()
            // The main-hand accessors normally come from the click diagnostics block above; bind
            // them here too so bomb detection and the pose never depend on those succeeding.
            if (mGetMainHand == null) {
                mGetMainHand = livingClass.getMethod("method_6047");         // getMainHandStack()
            }
            if (mGetItem == null) {
                mGetItem = Class.forName("net.minecraft.class_1799").getMethod("method_7909");
            }
            if (mItemKey == null) {
                mItemKey = Class.forName("net.minecraft.class_1792").getMethod("method_7876");
            }
            if (mIsUsingItem == null) {
                mIsUsingItem = livingClass.getMethod("method_6115");         // isUsingItem()
            }
            fSwapHandsKey = Class.forName("net.minecraft.class_315").getField("field_1831"); // swapHandsKey
            fInput = clientPlayerClass.getField("field_3913");               // ClientPlayerEntity.input
            fInputSneaking = Class.forName("net.minecraft.class_744").getField("field_3903"); // Input.sneaking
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
            Class<?> serverClass = Class.forName("net.minecraft.class_1132");     // MinecraftServer
            Class<?> playerManagerClass = Class.forName("net.minecraft.class_3324"); // PlayerManager
            serverPlayerClass = Class.forName("net.minecraft.class_3222");         // ServerPlayerEntity
            boxClass = Class.forName("net.minecraft.class_238");                   // Box
            Class<?> worldClass = Class.forName("net.minecraft.class_1937");       // World

            mGetPlayerManager = serverClass.getMethod("method_3760");   // getPlayerManager()
            mGetPlayerList = playerManagerClass.getMethod("method_14571"); // getPlayerList()
            mGetWorld = entityClass.getMethod("method_37908");          // getWorld()
            mGetOtherEntities = worldClass.getMethod("method_8335", entityClass, boxClass);
            mKnockback = livingClass.getMethod("method_6005",
                    double.class, double.class, double.class);          // takeKnockback(strength, x, z)
            fTimeUntilRegen = entityClass.getField("field_6008");       // timeUntilRegen
            fTimeUntilRegen.setAccessible(true);
            cBox = boxClass.getConstructor(double.class, double.class, double.class,
                    double.class, double.class, double.class);
            return true;
        } catch (Throwable t) {
            EggyMod.log("rolling combat unavailable: " + t);
            return false;
        }
    }

    public static boolean mmdskinPresent() {
        return modPresent("mmdskin") || classPresent(EMBEDDED_MMD_SKIN);
    }

    /** Marker class of the MMD Skin build bundled inside this jar. */
    private static final String EMBEDDED_MMD_SKIN = "com.shiroha.mmdskin.fabric.MmdSkinFabric";

    /** True when a class can be loaded, without initializing it. */
    private static boolean classPresent(String name) {
        try {
            Class.forName(name, false, GameRefs.class.getClassLoader());
            return true;
        } catch (Throwable t) {
            return false;
        }
    }

    /** True when another mod is loaded; false when the loader API itself is unavailable. */
    public static boolean modPresent(String id) {
        try {
            Class<?> loaderType = Class.forName("net.fabricmc.loader.api.FabricLoader");
            Object loader = loaderType.getMethod("getInstance").invoke(null);
            return (Boolean) loaderType.getMethod("isModLoaded", String.class).invoke(loader, id);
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
            Class<?> loaderType = Class.forName("net.fabricmc.loader.api.FabricLoader");
            Object loader = loaderType.getMethod("getInstance").invoke(null);
            Object optional = loaderType.getMethod("getModContainer", String.class)
                    .invoke(loader, id);
            Object container = Class.forName("java.util.Optional")
                    .getMethod("orElse", Object.class).invoke(optional, (Object) null);
            if (container == null) {
                return "missing";
            }
            // Every step on the interface, never on the implementation class: those are not public.
            Object metadata = Class.forName("net.fabricmc.loader.api.ModContainer")
                    .getMethod("getMetadata").invoke(container);
            Object version = Class.forName("net.fabricmc.loader.api.metadata.ModMetadata")
                    .getMethod("getVersion").invoke(metadata);
            return (String) Class.forName("net.fabricmc.loader.api.Version")
                    .getMethod("getFriendlyString").invoke(version);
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
                mServerExecute = server.getClass().getMethod("method_3742", Runnable.class);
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
            Class<?> optionsClass = Class.forName("net.minecraft.class_315");
            Class<?> keyClass = Class.forName("net.minecraft.class_304");
            mKeyIsDown = keyClass.getMethod("method_1434");                 // KeyBinding.isPressed()
            fUseKey = optionsClass.getField("field_1904");
            fSprintKey = optionsClass.getField("field_1867");
            fJumpKey = optionsClass.getField("field_1903");
            fInventoryKey = optionsClass.getField("field_1822");
            fDropKey = optionsClass.getField("field_1869");
            fSneakKey = optionsClass.getField("field_1832");
            fHotbarKeys = optionsClass.getField("field_1852");

            fVelX = vec3Class.getField("field_1352");
            fVelZ = vec3Class.getField("field_1350");
            fHorizontalCollision = entityClass.getField("field_5976");
            fVelocityModified = entityClass.getField("field_6037");

            mEntityId = entityClass.getMethod("method_5628");               // getId()
            mEntityHeight = entityClass.getMethod("method_17682");          // getHeight()
            mSetVelocity3 = entityClass.getMethod("method_18800", double.class, double.class, double.class);
            mSetPos = entityClass.getMethod("method_23327", double.class, double.class, double.class);
            mIsRemoved = entityClass.getMethod("method_31481");
            mIsAliveEntity = entityClass.getMethod("method_5805");
            mIsSpectator = entityClass.getMethod("method_7325");
            mSetSprinting = entityClass.getMethod("method_5728", boolean.class);
            mSetSneaking = entityClass.getMethod("method_5660", boolean.class);
            mIsDeadLiving = livingClass.getMethod("method_29504");

            Class<?> damageSourceClass = Class.forName("net.minecraft.class_1282");
            mDamage = livingClass.getMethod("method_5643", damageSourceClass, float.class);
            Class<?> worldClass = Class.forName("net.minecraft.class_1937");
            mGetDamageSources = worldClass.getMethod("method_48963");
            mGetEntityById = worldClass.getMethod("method_8469", int.class);
            mPlayerAttack = Class.forName("net.minecraft.class_8109")
                    .getMethod("method_48802", playerClassOf());

            Class<?> particleEffectClass = Class.forName("net.minecraft.class_2394");
            mSpawnParticles = Class.forName("net.minecraft.class_3218").getMethod("method_14199",
                    particleEffectClass, double.class, double.class, double.class, int.class,
                    double.class, double.class, double.class, double.class);
            Class<?> soundEventClass = Class.forName("net.minecraft.class_3414");
            Class<?> soundCategoryClass = Class.forName("net.minecraft.class_3419");
            mWorldPlaySound = worldClass.getMethod("method_43128", playerClassOf(),
                    double.class, double.class, double.class, soundEventClass, soundCategoryClass,
                    float.class, float.class);
            Class<?> particleTypesClass = Class.forName("net.minecraft.class_2398");
            particleExplosionEmitter = particleTypesClass.getField("field_11221").get(null);
            particleExplosion = particleTypesClass.getField("field_11236").get(null);
            soundExplode = Class.forName("net.minecraft.class_3417").getField("field_15152").get(null);
            soundCategoryPlayers = soundCategoryClass.getField("field_15248").get(null);
            devilBound = true;
        } catch (Throwable t) {
            devilBound = false;
            EggyMod.log("devil mode bindings unavailable: " + t);
        }
    }

    private static Class<?> playerClassOf() throws ClassNotFoundException {
        return Class.forName("net.minecraft.class_1657");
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
        return (String) entityClass.getMethod("method_5845").invoke(entity);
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
            return (Boolean) entityClass.getMethod("method_5799").invoke(entity);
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
            return (Boolean) entityClass.getMethod("method_5869").invoke(entity);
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

    /** LivingEntity a mob is currently targeting (getAttacking), or null. */
    public static Object attackTargetOf(Object entity) {
        if (entity == null) {
            return null;
        }
        try {
            return entity.getClass().getMethod("method_5968").invoke(entity);
        } catch (Throwable t) {
            return null;
        }
    }

    /** Forget whatever a mob is targeting / attacking (setTarget(null), setAttacking(null/false)). */
    public static void clearAttackTarget(Object entity) {
        if (entity == null) {
            return;
        }
        // The parameter types differ from the shadowed field type (setAttacking takes PlayerEntity
        // in 1.20.1), so look the single-argument overloads up by name rather than by descriptor.
        try {
            for (java.lang.reflect.Method m : entity.getClass().getMethods()) {
                if (m.getName().equals("method_5980") && m.getParameterCount() == 1) {
                    m.invoke(entity, (Object) null);
                    break;
                }
            }
        } catch (Throwable ignored) {
        }
        try {
            for (java.lang.reflect.Method m : entity.getClass().getMethods()) {
                if (m.getName().equals("method_29505") && m.getParameterCount() == 1) {
                    m.invoke(entity, (Object) null);
                    break;
                }
            }
        } catch (Throwable ignored) {
        }
        try {
            entity.getClass().getMethod("method_19540", boolean.class).invoke(entity, false);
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
