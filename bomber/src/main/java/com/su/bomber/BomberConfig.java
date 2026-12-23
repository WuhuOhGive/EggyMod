package com.su.bomber;

import net.fabricmc.loader.api.FabricLoader;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import java.util.Properties;

/**
 * Player-tunable settings, stored in {@code config/bomber.properties} and edited in game with
 * {@link BomberConfigScreen} (F8).
 *
 * <p>Everything lives in static fields. In single player the integrated server runs in the
 * same JVM and class loader as the client, so moving a slider changes the server-side
 * blast range / fuse from the very next throw. On a dedicated server the server's own
 * copy of the properties file decides gameplay values, while a client's copy only affects
 * how the held item and the thrown bomb are drawn.</p>
 *
 * <p>Not configurable: damage (the ultimate bomb always deals 1.5× a TNT blast and the
 * tracking bomb half of one) and the bomb sizes, which are fixed constants baked into the
 * renderers: held 1.00×, thrown 2.00×, tracking bomb 1.00×. The blast-range slider only
 * changes how big the explosion is.</p>
 */
public final class BomberConfig {
    private static final Logger LOGGER = LoggerFactory.getLogger("bomber/config");

    /** Blast range slider: fed straight to the explosion's power (vanilla TNT = 4.0). */
    public static final float RANGE_MIN = 1.0F;
    public static final float RANGE_MAX = 10.0F;
    public static final float RANGE_STEP = 0.5F;
    public static final float RANGE_DEFAULT = 4.0F;

    public static final int FUSE_MIN = 10;
    public static final int FUSE_MAX = 200;
    public static final int FUSE_DEFAULT = 55;

    /** Held-item offset in model pixels (1 px = 1/16 block), along the item's own local axes. */
    public static final float HOLD_OFFSET_MIN = -40.0F;
    public static final float HOLD_OFFSET_MAX = 40.0F;
    public static final float HOLD_OFFSET_DEFAULT = 0.0F;

    /** Extra X/Y/Z rotation of the held item, in degrees, applied after the model display. */
    public static final float HOLD_ROT_MIN = -180.0F;
    public static final float HOLD_ROT_MAX = 180.0F;
    public static final float HOLD_ROT_STEP = 5.0F;
    public static final float HOLD_ROT_DEFAULT = 0.0F;

    /** Tracking bomb search radius; its size and damage are fixed constants. */
    public static final float TRACKING_RADIUS_MIN = 4.0F;
    public static final float TRACKING_RADIUS_MAX = 48.0F;
    public static final float TRACKING_RADIUS_STEP = 1.0F;
    public static final float TRACKING_RADIUS_DEFAULT = 16.0F;

    public static float explosionRange = RANGE_DEFAULT;
    public static int fuseTicks = FUSE_DEFAULT;

    public static float holdOffsetX = HOLD_OFFSET_DEFAULT;
    public static float holdOffsetY = HOLD_OFFSET_DEFAULT;
    public static float holdOffsetZ = HOLD_OFFSET_DEFAULT;
    public static float holdRotX = HOLD_ROT_DEFAULT;
    public static float holdRotY = HOLD_ROT_DEFAULT;
    public static float holdRotZ = HOLD_ROT_DEFAULT;

    public static float trackingRadius = TRACKING_RADIUS_DEFAULT;

    private BomberConfig() {
    }

    public static Path path() {
        return FabricLoader.getInstance().getConfigDir().resolve("bomber.properties");
    }

    /** Reads the properties file (creating it with defaults if missing) and clamps everything. */
    public static void load() {
        resetToDefaults();
        Path file = path();
        if (!Files.isRegularFile(file)) {
            save();
            return;
        }

        Properties props = new Properties();
        try (Reader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
            props.load(reader);
        } catch (IOException e) {
            LOGGER.warn("Could not read {}, using defaults", file, e);
            return;
        }

        // explosion_range replaced explosion_power (same number, renamed when the slider stopped
        // changing damage). Keep reading the old key so existing configs survive the upgrade.
        explosionRange = props.containsKey("explosion_range")
                ? readFloat(props, "explosion_range", RANGE_DEFAULT)
                : readFloat(props, "explosion_power", RANGE_DEFAULT);
        fuseTicks = Math.round(readFloat(props, "fuse_ticks", FUSE_DEFAULT));
        holdOffsetX = readFloat(props, "hold_offset_x", HOLD_OFFSET_DEFAULT);
        holdOffsetY = readFloat(props, "hold_offset_y", HOLD_OFFSET_DEFAULT);
        holdOffsetZ = readFloat(props, "hold_offset_z", HOLD_OFFSET_DEFAULT);
        holdRotX = readFloat(props, "hold_rot_x", HOLD_ROT_DEFAULT);
        holdRotY = readFloat(props, "hold_rot_y", HOLD_ROT_DEFAULT);
        holdRotZ = readFloat(props, "hold_rot_z", HOLD_ROT_DEFAULT);
        trackingRadius = readFloat(props, "tracking_radius", TRACKING_RADIUS_DEFAULT);
        // Old size keys (hold_scale / thrown_scale / tracking_scale) are gone: sizes are now
        // fixed constants, so those keys are ignored on load and dropped on the next save.

        clampAll();
        // Rewrite in the canonical layout so missing keys get filled in and typos corrected.
        save();
    }

    /** Writes the current values back to {@code config/bomber.properties}. */
    public static void save() {
        clampAll();
        Path file = path();
        try {
            Files.createDirectories(file.getParent());
            try (Writer out = Files.newBufferedWriter(file, StandardCharsets.UTF_8)) {
                out.write("# Bomber 配置 —— 游戏里按 F8 打开设置面板，关掉面板时整份重写这里\n");
                out.write("# 也可以直接手改这个文件，重启游戏后生效\n\n");

                out.write("# 爆炸范围（原版 TNT = 4.0；1.0 ~ 10.0），只影响爆炸大小；\n");
                out.write("# 大招炸弹伤害固定为原版 TNT 爆炸伤害的 1.5 倍，不随这里变化；\n");
                out.write("# 大招炸弹扔出去时总是带向上的偏置（向上抛弧线，低头扔也不会往脚下砸）\n");
                out.write("explosion_range=" + fmt(explosionRange, 2) + "\n\n");

                out.write("# 延迟爆炸时长 / 引信，tick（20 tick = 1 秒；10 ~ 200）\n");
                out.write("fuse_ticks=" + fuseTicks + "\n\n");

                out.write("# 投掷冷却固定写死在模组里：大招炸弹无冷却，跟踪炸弹 5 tick\n\n");

                out.write("# 炸弹大小已固定写死在模组里，不再可调：\n");
                out.write("# 手持 1.00×、大招炸弹投掷后 2.00×、跟踪炸弹 1.00×\n\n");

                out.write("# 手里拿着的大招炸弹：在物品模型原有显示基础上追加的变换（第一/三人称生效）\n");
                out.write("# 位置，像素（1 像素 = 1/16 格；-40 ~ 40），沿物品自身 X / Y / Z 轴\n");
                out.write("hold_offset_x=" + fmt(holdOffsetX, 2) + "\n");
                out.write("hold_offset_y=" + fmt(holdOffsetY, 2) + "\n");
                out.write("hold_offset_z=" + fmt(holdOffsetZ, 2) + "\n");
                out.write("# 角度，度（-180 ~ 180），依次绕 X、Y、Z 轴旋转\n");
                out.write("hold_rot_x=" + fmt(holdRotX, 2) + "\n");
                out.write("hold_rot_y=" + fmt(holdRotY, 2) + "\n");
                out.write("hold_rot_z=" + fmt(holdRotZ, 2) + "\n\n");

                out.write("# 跟踪炸弹（小炸弹）：扔出去后自动追踪附近的生物，优先最近的敌对生物；\n");
                out.write("# 接触生物时只炸那一个（不破坏方块、不伤及周边生物），伤害固定为 TNT 爆炸伤害的一半，\n");
                out.write("# 大小固定 1.00×\n");
                out.write("# 跟踪半径，格（4 ~ 48），只锁定这个范围内的生物\n");
                out.write("tracking_radius=" + fmt(trackingRadius, 0) + "\n");
            }
        } catch (IOException e) {
            LOGGER.warn("Could not write {}", file, e);
        }
    }

    public static void resetToDefaults() {
        explosionRange = RANGE_DEFAULT;
        fuseTicks = FUSE_DEFAULT;
        holdOffsetX = HOLD_OFFSET_DEFAULT;
        holdOffsetY = HOLD_OFFSET_DEFAULT;
        holdOffsetZ = HOLD_OFFSET_DEFAULT;
        holdRotX = HOLD_ROT_DEFAULT;
        holdRotY = HOLD_ROT_DEFAULT;
        holdRotZ = HOLD_ROT_DEFAULT;
        trackingRadius = TRACKING_RADIUS_DEFAULT;
        clampAll();
    }

    public static void clampAll() {
        explosionRange = clamp(explosionRange, RANGE_MIN, RANGE_MAX);
        fuseTicks = Math.max(FUSE_MIN, Math.min(FUSE_MAX, fuseTicks));
        holdOffsetX = clamp(holdOffsetX, HOLD_OFFSET_MIN, HOLD_OFFSET_MAX);
        holdOffsetY = clamp(holdOffsetY, HOLD_OFFSET_MIN, HOLD_OFFSET_MAX);
        holdOffsetZ = clamp(holdOffsetZ, HOLD_OFFSET_MIN, HOLD_OFFSET_MAX);
        holdRotX = clamp(holdRotX, HOLD_ROT_MIN, HOLD_ROT_MAX);
        holdRotY = clamp(holdRotY, HOLD_ROT_MIN, HOLD_ROT_MAX);
        holdRotZ = clamp(holdRotZ, HOLD_ROT_MIN, HOLD_ROT_MAX);
        trackingRadius = clamp(trackingRadius, TRACKING_RADIUS_MIN, TRACKING_RADIUS_MAX);
    }

    private static float readFloat(Properties props, String key, float fallback) {
        String raw = props.getProperty(key);
        if (raw == null) {
            return fallback;
        }
        try {
            return Float.parseFloat(raw.trim());
        } catch (NumberFormatException e) {
            LOGGER.warn("Ignoring bad {}='{}' in bomber.properties (expected a number)", key, raw);
            return fallback;
        }
    }

    private static float clamp(float v, float min, float max) {
        if (Float.isNaN(v)) {
            return min;
        }
        return Math.max(min, Math.min(max, v));
    }

    private static String fmt(float value, int decimals) {
        return String.format(Locale.ROOT, "%." + decimals + "f", value);
    }
}
