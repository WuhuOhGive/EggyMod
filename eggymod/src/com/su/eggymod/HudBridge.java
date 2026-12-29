package com.su.eggymod;

import net.minecraft.class_1041;
import net.minecraft.class_243;
import net.minecraft.class_310;
import net.minecraft.class_327;
import net.minecraft.class_332;
import net.minecraft.class_4184;
import net.minecraft.class_4587;
import net.minecraft.class_7172;
import net.minecraft.class_757;

/**
 * Fabric client GUI bridge: draws the HUD overlay (floating damage numbers) and opens the
 * 属性界面 when the "=" key is pressed.
 */
public final class HudBridge {

    private HudBridge() {
    }

    public static void openStatsScreen() {
        try {
            class_310 client = class_310.method_1551();
            if (client != null && client.field_1755 == null) {
                client.method_1507(new StatsScreen());
            }
        } catch (Throwable t) {
            EggyMod.log("stats screen failed: " + t);
        }
    }

    public static void drawHud(class_332 ctx, float tickDelta) {
        if (ctx == null) {
            return;
        }
        class_310 client = class_310.method_1551();
        if (client == null || client.field_1724 == null || client.field_1755 != null) {
            return;
        }
        class_1041 window = client.method_22683();
        if (window == null) {
            return;
        }
        int sw = window.method_4486();
        int sh = window.method_4502();
        if (sw <= 0 || sh <= 0) {
            return;
        }

        try {
            class_757 renderer = client.field_1773;
            class_327 font = client.field_1772;
            String localUuid = CardRefs.uuidOf(client.field_1724);
            if (renderer == null || font == null || localUuid == null) {
                return;
            }
            class_4184 camera = renderer.method_19418();
            if (camera == null) {
                return;
            }
            class_243 pos = camera.method_19326();
            if (pos == null) {
                return;
            }
            double fov = 70.0D;
            try {
                class_7172<?> fovOption = client.field_1690.method_41808();
                Object fovValue = fovOption == null ? null : fovOption.method_41753();
                if (fovValue instanceof Number) {
                    fov = ((Number) fovValue).doubleValue();
                }
            } catch (Throwable ignored) {
            }
            float yaw = camera.method_19330();
            float pitch = camera.method_19329();
            DamagePopups.render(localUuid, pos.field_1352, pos.field_1351, pos.field_1350,
                    yaw, pitch, fov, sw, sh, (cx, cy, text, rgb, scale, alpha) -> {
                        int w = font.method_1727(text);
                        class_4587 matrices = ctx.method_51448();
                        if (matrices == null) {
                            return;
                        }
                        int a = Math.max(0, Math.min(255, Math.round(alpha * 255.0F)));
                        int color = (a << 24) | (rgb & 0xFFFFFF);
                        matrices.method_22903();
                        matrices.method_22904(cx, cy, 0.0D);
                        matrices.method_22905(scale, scale, 1.0F);
                        ctx.method_25303(font, text, (int) Math.round(-w / 2.0D),
                                (int) Math.round(-font.field_2000 / 2.0D), color);
                        matrices.method_22909();
                    });
        } catch (Throwable ignored) {
        }
    }
}
