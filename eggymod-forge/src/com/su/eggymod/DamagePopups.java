package com.su.eggymod;

import java.util.List;
import java.util.Locale;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Floating damage numbers ("打出了多少伤害") shown next to a creature the local player damaged.
 *
 * <p>Entries are recorded wherever damage is actually applied (the integrated server thread in
 * single player) and rendered by the HUD overlay on the client thread; the two threads only share
 * this thread-safe list. Screen positions are projected from the world position with the live
 * camera (position, yaw, pitch, FOV), so the numbers stay next to the creature in first and third
 * person and with any FOV setting.</p>
 */
public final class DamagePopups {

    private static final long LIFETIME_MS = 950L;
    private static final int MAX_ENTRIES = 400;

    public static final class Popup {
        public final String attacker;
        public final double x;
        public final double y;
        public final double z;
        public final float amount;
        public final boolean crit;
        public final long born;
        public final double jitterX;
        public final double jitterZ;

        Popup(String attacker, double x, double y, double z, float amount, boolean crit,
              long born, double jitterX, double jitterZ) {
            this.attacker = attacker;
            this.x = x;
            this.y = y;
            this.z = z;
            this.amount = amount;
            this.crit = crit;
            this.born = born;
            this.jitterX = jitterX;
            this.jitterZ = jitterZ;
        }
    }

    /** Callback used by the platform HUD to draw one already-positioned number. */
    public interface Painter {
        void text(double centerX, double centerY, String text, int rgb, float scale, float alpha);
    }

    private static final List<Popup> ENTRIES = new CopyOnWriteArrayList<>();

    private DamagePopups() {
    }

    /** Called after damage was applied: {@code victim} is the entity that lost health. */
    public static void record(String attackerUuid, Object victim, float amount, boolean crit) {
        if (attackerUuid == null || victim == null || amount <= 0.01F) {
            return;
        }
        try {
            double x = GameRefs.getX(victim);
            double y = GameRefs.getY(victim);
            double z = GameRefs.getZ(victim);
            double h = GameRefs.entityHeight(victim);
            long now = System.currentTimeMillis();
            prune(now);
            if (ENTRIES.size() >= MAX_ENTRIES) {
                ENTRIES.remove(0);
            }
            ENTRIES.add(new Popup(attackerUuid, x, y + h + 0.10D, z, amount, crit, now,
                    (Math.random() - 0.5D) * 0.45D, (Math.random() - 0.5D) * 0.45D));
        } catch (Throwable ignored) {
        }
    }

    private static void prune(long now) {
        for (int i = ENTRIES.size() - 1; i >= 0; i--) {
            if (now - ENTRIES.get(i).born > LIFETIME_MS) {
                ENTRIES.remove(i);
            }
        }
    }

    public static void clear() {
        ENTRIES.clear();
    }

    /** Formats a damage number: whole values without decimals, otherwise one decimal digit. */
    public static String format(float amount) {
        float clamped = Math.max(0.0F, amount);
        float rounded = Math.round(clamped * 10.0F) / 10.0F;
        if (Math.abs(rounded - Math.round(rounded)) < 0.05F) {
            return Long.toString(Math.round(rounded));
        }
        return String.format(Locale.ROOT, "%.1f", rounded);
    }

    /**
     * Projects a world point to GUI coordinates. Returns false when the point is behind the
     * camera. {@code out[0]}/{@code out[1]} receive the scaled screen coordinates.
     */
    public static boolean project(double wx, double wy, double wz,
                                  double camX, double camY, double camZ,
                                  float yaw, float pitch, double fovDeg,
                                  int scaledW, int scaledH, double[] out) {
        double dx = wx - camX;
        double dy = wy - camY;
        double dz = wz - camZ;
        double yawR = Math.toRadians(yaw);
        double pitchR = Math.toRadians(pitch);
        double sinY = Math.sin(yawR);
        double cosY = Math.cos(yawR);
        double sinP = Math.sin(pitchR);
        double cosP = Math.cos(pitchR);
        // Minecraft camera basis: forward = (-sinY*cosP, -sinP, cosY*cosP)
        double fx = -sinY * cosP;
        double fy = -sinP;
        double fz = cosY * cosP;
        // right = (-cosY, 0, -sinY)
        double vx = dx * (-cosY) + dz * (-sinY);
        // up = (-sinY*sinP, cosP, cosY*sinP)
        double vy = dx * (-sinY * sinP) + dy * cosP + dz * (cosY * sinP);
        double vz = dx * fx + dy * fy + dz * fz;
        if (vz <= 0.05D) {
            return false;
        }
        double focal = 1.0D / Math.tan(Math.toRadians(fovDeg) * 0.5D);
        double aspect = scaledW / (double) Math.max(1, scaledH);
        double ndcX = (vx / vz) * (focal / aspect);
        double ndcY = (vy / vz) * focal;
        out[0] = (ndcX * 0.5D + 0.5D) * scaledW;
        out[1] = (0.5D - ndcY * 0.5D) * scaledH;
        return true;
    }

    /** Renders every live popup belonging to {@code localUuid} through the platform painter. */
    public static void render(String localUuid, double camX, double camY, double camZ,
                              float yaw, float pitch, double fovDeg,
                              int scaledW, int scaledH, Painter painter) {
        if (localUuid == null || ENTRIES.isEmpty()) {
            return;
        }
        long now = System.currentTimeMillis();
        double[] out = new double[2];
        for (Popup p : ENTRIES) {
            if (!localUuid.equals(p.attacker)) {
                continue;
            }
            long age = now - p.born;
            if (age < 0L || age > LIFETIME_MS) {
                continue;
            }
            float t = age / (float) LIFETIME_MS;
            double rise = 0.95D * (1.0D - (1.0D - t) * (1.0D - t));
            double wx = p.x + p.jitterX;
            double wy = p.y + rise;
            double wz = p.z + p.jitterZ;
            if (!project(wx, wy, wz, camX, camY, camZ, yaw, pitch, fovDeg,
                    scaledW, scaledH, out)) {
                continue;
            }
            double sx = out[0];
            double sy = out[1];
            if (sx < -60.0D || sx > scaledW + 60.0D || sy < -40.0D || sy > scaledH + 40.0D) {
                continue;
            }
            float alpha = t < 0.68F ? 1.0F : Math.max(0.0F, (1.0F - t) / 0.32F);
            float scale = p.crit ? 1.5F : 1.0F;
            int rgb = p.crit ? 0xFF9A2E : 0xFFFFFF;
            painter.text(sx, sy, format(p.amount), rgb, scale, alpha);
        }
    }
}
