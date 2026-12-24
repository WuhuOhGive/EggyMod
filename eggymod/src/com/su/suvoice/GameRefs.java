package com.su.suvoice;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.Collections;
import java.util.List;

/**
 * Every Minecraft access lives here, bound by 1.20.1 intermediary names, so a mapping slip knocks
 * out one feature instead of the whole mod.
 *
 * <p>The core bindings are required; the jump-key, sprint, health and entity-scan bindings are best
 * effort and simply stay unavailable if the game renamed them. A missing jump key falls back to
 * "left the ground with upward speed"; a missing sprint flag mutes the roll set; a missing health
 * getter mutes the hurt set; a missing entity scan mutes the hit set.</p>
 */
public final class GameRefs {

    private static Class<?> mcClass;
    private static Class<?> entityClass;
    private static Class<?> clientPlayerClass;
    private static Class<?> playerAbilitiesClass;
    private static Class<?> vec3Class;

    private static Field fPlayer;
    private static Field fWorld;
    private static Field fVelY;
    private static Field fFlying;

    private static Method mGetInstance;
    private static Method mIsOnGround;
    private static Method mGetVelocity;
    private static Method mGetAbilities;

    private static Field fCurrentScreen;
    private static Method mGetWindow;
    private static Method mWindowHandle;
    private static Method mIsKeyPressed;

    private static Field fOptions;
    private static Field fJumpKey;
    private static Method mKeyPressed;

    private static Method mIsSprinting;
    private static Method mHorizontalLength;
    private static Method mGetHealth;

    private static Method mGetX;
    private static Method mGetY;
    private static Method mGetZ;
    private static Method mHasVehicle;
    private static Method mGetOtherEntities;
    private static Constructor<?> cBox;
    private static Class<?> livingClass;

    private GameRefs() {
    }

    /** Required for anything to work. Returns false when the core classes cannot be bound. */
    public static boolean bindClient() {
        try {
            mcClass = Class.forName("net.minecraft.class_310");              // MinecraftClient
            entityClass = Class.forName("net.minecraft.class_1297");         // Entity
            clientPlayerClass = Class.forName("net.minecraft.class_746");    // ClientPlayerEntity
            playerAbilitiesClass = Class.forName("net.minecraft.class_1656");// PlayerAbilities
            vec3Class = Class.forName("net.minecraft.class_243");            // Vec3d

            fPlayer = mcClass.getField("field_1724");                        // player
            fWorld = mcClass.getField("field_1687");                         // world
            fVelY = vec3Class.getField("field_1351");                        // Vec3d.y
            fFlying = playerAbilitiesClass.getField("field_7479");           // flying

            mGetInstance = mcClass.getMethod("method_1551");                 // getInstance()
            mIsOnGround = entityClass.getMethod("method_24828");             // isOnGround()
            mGetVelocity = entityClass.getMethod("method_18798");            // getVelocity()
            mGetAbilities = clientPlayerClass.getMethod("method_31549");     // getAbilities()

            // Optional: opening the settings screen and reading the fallback key.
            try {
                fCurrentScreen = mcClass.getField("field_1755");             // currentScreen
                mGetWindow = mcClass.getMethod("method_22683");              // getWindow()
                Class<?> windowClass = Class.forName("net.minecraft.class_1041");
                mWindowHandle = windowClass.getMethod("method_4490");        // getHandle()
                Class<?> inputClass = Class.forName("net.minecraft.class_3675");
                mIsKeyPressed = inputClass.getMethod("method_15987",         // isKeyPressed
                        long.class, int.class);
            } catch (Throwable t) {
                SuVoice.log("no input bindings (" + t + "), F10 stays closed");
            }

            // Optional: tells a real jump apart from a knockback or a ledge.
            try {
                fOptions = mcClass.getField("field_1690");                    // options
                Class<?> optionsClass = Class.forName("net.minecraft.class_315");
                fJumpKey = optionsClass.getField("field_1903");               // jumpKey
                Class<?> keyClass = Class.forName("net.minecraft.class_304");
                mKeyPressed = keyClass.getMethod("method_1434");              // isPressed()
                SuVoice.debug("jump key binding resolved");
            } catch (Throwable t) {
                SuVoice.log("no jump-key binding (" + t + "), using the velocity test only");
            }

            // Optional: the sprint flag is what the roll voice keys off. Without it the roll set
            // simply stays silent instead of misfiring on every tick.
            try {
                mIsSprinting = entityClass.getMethod("method_5624");          // isSprinting()
                mHorizontalLength = vec3Class.getMethod("method_37267");      // horizontalLength()
                SuVoice.debug("sprint binding resolved");
            } catch (Throwable t) {
                mIsSprinting = null;
                mHorizontalLength = null;
                SuVoice.log("no sprint binding (" + t + "), roll voices disabled");
            }

            // Optional: a dropping health bar is the only client-side evidence of taking damage
            // that covers every source, so the hurt voice keys off it.
            try {
                livingClass = Class.forName("net.minecraft.class_1309"); // LivingEntity
                mGetHealth = livingClass.getMethod("method_6032");            // getHealth()
                SuVoice.debug("health binding resolved");
            } catch (Throwable t) {
                mGetHealth = null;
                SuVoice.log("no health binding (" + t + "), hurt voices disabled");
            }

            // Optional: the entity scan behind the hit voice. Same query the egg mod uses to find
            // what its roll should knock away, so the two agree on what "bumped into" means.
            try {
                livingClass = Class.forName("net.minecraft.class_1309");      // LivingEntity
                Class<?> worldClass = Class.forName("net.minecraft.class_1937");// World
                Class<?> boxClass = Class.forName("net.minecraft.class_238"); // Box
                mGetX = entityClass.getMethod("method_23317");                // getX()
                mGetY = entityClass.getMethod("method_23318");                // getY()
                mGetZ = entityClass.getMethod("method_23321");                // getZ()
                mHasVehicle = entityClass.getMethod("method_5765");           // hasVehicle()
                mGetOtherEntities = worldClass.getMethod("method_8335",       // getOtherEntities
                        entityClass, boxClass);
                cBox = boxClass.getConstructor(double.class, double.class, double.class,
                        double.class, double.class, double.class);
                SuVoice.debug("entity scan binding resolved");
            } catch (Throwable t) {
                mGetOtherEntities = null;
                SuVoice.log("no entity scan binding (" + t + "), hit voices disabled");
            }
            return true;
        } catch (Throwable t) {
            SuVoice.log("cannot bind Minecraft classes: " + t);
            return false;
        }
    }

    public static Object playerOf(Object client) throws Exception {
        return fPlayer.get(client);
    }

    public static Object worldOf(Object client) throws Exception {
        return fWorld.get(client);
    }

    public static Object newClient() {
        try {
            return mGetInstance.invoke(null);
        } catch (Throwable t) {
            return null;
        }
    }

    public static boolean isOnGround(Object entity) throws Exception {
        return (Boolean) mIsOnGround.invoke(entity);
    }

    public static double velocityY(Object entity) throws Exception {
        return (Double) fVelY.get(mGetVelocity.invoke(entity));
    }

    public static boolean isFlying(Object clientPlayer) throws Exception {
        Object abilities = mGetAbilities.invoke(clientPlayer);
        return abilities != null && fFlying.getBoolean(abilities);
    }

    /** False when the sprint binding did not resolve; the roll trigger checks this first. */
    public static boolean hasSprint() {
        return mIsSprinting != null;
    }

    public static boolean isSprinting(Object entity) throws Exception {
        return (Boolean) mIsSprinting.invoke(entity);
    }

    /**
     * Horizontal speed in blocks per tick. Missing binding reads as "moving", so a mapping slip
     * costs the speed test rather than the whole feature.
     */
    public static double horizontalSpeed(Object entity) {
        if (mHorizontalLength == null) {
            return 1.0D;
        }
        try {
            return (Double) mHorizontalLength.invoke(mGetVelocity.invoke(entity));
        } catch (Throwable t) {
            return 1.0D;
        }
    }

    // --------------------------------------------------------------- health

    /** False when the health binding did not resolve; the hurt trigger checks this first. */
    public static boolean hasHealth() {
        return mGetHealth != null;
    }

    public static float health(Object entity) throws Exception {
        return (Float) mGetHealth.invoke(entity);
    }

    // ----------------------------------------------------------- entity scan

    /** False when the entity scan did not resolve; the hit trigger checks this first. */
    public static boolean hasEntityScan() {
        return mGetOtherEntities != null && cBox != null && mGetX != null && mGetY != null
                && mGetZ != null && mHasVehicle != null && livingClass != null;
    }

    /** True while the player is on a horse, a pig, a boat - the mount itself would count as a hit. */
    public static boolean hasVehicle(Object entity) throws Exception {
        return (Boolean) mHasVehicle.invoke(entity);
    }

    /** True for anything the egg mod's roll would knock away: a {@code LivingEntity}. */
    public static boolean isLiving(Object entity) {
        return livingClass != null && livingClass.isInstance(entity);
    }

    /**
     * Everything in the world whose bounding box touches the cube built around the player's feet,
     * the player themself excluded. Deliberately a cube rather than a sphere: it is the same query
     * and the same numbers the egg mod uses for its knockback, so a voice never fires for a mob
     * the roll did not actually reach.
     */
    public static List<?> entitiesAround(Object world, Object except, double diameter,
                                         double height) throws Exception {
        double x = (Double) mGetX.invoke(except);
        double y = (Double) mGetY.invoke(except);
        double z = (Double) mGetZ.invoke(except);
        Object box = cBox.newInstance(x - diameter, y - 0.1, z - diameter,
                x + diameter, y + height, z + diameter);
        Object found = mGetOtherEntities.invoke(world, except, box);
        return found instanceof List ? (List<?>) found : Collections.emptyList();
    }

    // --------------------------------------------------------------- input

    public static boolean hasJumpKey() {
        return fOptions != null && fJumpKey != null && mKeyPressed != null;
    }

    /** True while the jump input is held. Only usable when {@link #hasJumpKey()}. */
    public static boolean isJumpPressed(Object client) {
        if (!hasJumpKey()) {
            return false;
        }
        try {
            Object options = fOptions.get(client);
            Object key = options == null ? null : fJumpKey.get(options);
            return key != null && (Boolean) mKeyPressed.invoke(key);
        } catch (Throwable t) {
            return false;
        }
    }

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
}
