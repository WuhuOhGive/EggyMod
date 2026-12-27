package com.su.eggymod;

import net.minecraft.class_1041;
import net.minecraft.class_243;
import net.minecraft.class_310;
import net.minecraft.class_312;
import net.minecraft.class_327;
import net.minecraft.class_332;
import net.minecraft.class_4184;
import net.minecraft.class_4587;
import net.minecraft.class_7172;
import net.minecraft.class_7172;
import net.minecraft.class_757;

/**
 * Fabric client GUI bridge: draws the HUD overlay (三横杠 button + damage numbers), handles clicks
 * on the button and opens the 属性界面.
 */
public final class HudBridge {

    public static final int BTN_SIZE = 22;
    public static final int BTN_MARGIN = 6;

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

    public static void onMousePress(class_312 mouse, int button, int action) {
        if (mouse == null || button != 0 || action != 1) {
            return;
        }
        class_310 client = class_310.method_1551();
        if (client == null || client.field_1724 == null || client.field_1755 != null) {
            return;
        }
        int sw;
        int sh;
        try {
            class_1041 window = client.method_22683();
            if (window == null) {
                return;
            }
            sw = window.method_4486();
            sh = window.method_4502();
        } catch (Throwable t) {
            return;
        }
        double mx = mouse.method_1603();
        double my = mouse.method_1604();
        int bx = sw - BTN_SIZE - BTN_MARGIN;
        int by = buttonY(sh);
        if (mx >= bx && mx <= bx + BTN_SIZE && my >= by && my <= by + BTN_SIZE) {
            openStatsScreen();
        }
    }

    /** Vertical position of the 三横杠 button: centred on the right edge of the screen. */
    public static int buttonY(int screenHeight) {
        return Math.max(BTN_MARGIN, (screenHeight - BTN_SIZE) / 2);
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
        double mx = 0.0D;
        double my = 0.0D;
        try {
            if (client.field_1729 != null) {
                mx = client.field_1729.method_1603();
                my = client.field_1729.method_1604();
            }
        } catch (Throwable ignored) {
        }
        int bx = sw - BTN_SIZE - BTN_MARGIN;
        int by = buttonY(sh);
        boolean hover = mx >= bx && mx <= bx + BTN_SIZE && my >= by && my <= by + BTN_SIZE;
        ctx.method_25294(bx - 1, by - 1, bx + BTN_SIZE + 1, by + BTN_SIZE + 1,
                hover ? 0xFFFFD54F : 0xFF4A5266);
        ctx.method_25294(bx, by, bx + BTN_SIZE, by + BTN_SIZE,
                hover ? 0xE020242E : 0xB0141820);
        int barColor = hover ? 0xFFFFE08A : 0xFFF2F4F8;
        for (int i = 0; i < 3; i++) {
            int barY = by + 6 + i * 4;
            ctx.method_25294(bx + 4, barY, bx + BTN_SIZE - 4, barY + 2, barColor);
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
