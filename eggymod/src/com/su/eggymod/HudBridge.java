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

        // MOBA mode: the vanilla hotbar is hidden (InGameHudMixin) and replaced by three skill
        // slots showing each skill's name and cooldown countdown.
        try {
            class_327 hudFont = client.field_1772;
            if (hudFont != null && MobaMode.hideHungerBar()) {
                SkillHud.Slot[] slots = SkillHud.slots();
                if (slots != null) {
                    drawSkillSlots(ctx, hudFont, slots, sw, sh);
                }
            }
        } catch (Throwable ignored) {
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

    private static final int SKILL_W = 54;
    private static final int SKILL_H = 26;
    private static final int SKILL_GAP = 8;
    private static final int SKILL_BOTTOM = 3;

    private static void drawSkillSlots(class_332 ctx, class_327 font, SkillHud.Slot[] slots,
                                       int sw, int sh) {
        int total = slots.length * SKILL_W + (slots.length - 1) * SKILL_GAP;
        int x0 = (sw - total) / 2;
        int y0 = sh - SKILL_H - SKILL_BOTTOM;
        for (int i = 0; i < slots.length; i++) {
            SkillHud.Slot s = slots[i];
            int x = x0 + i * (SKILL_W + SKILL_GAP);
            int y = y0;
            boolean cool = s.cooling();
            boolean hot = s.active;
            int border = hot ? 0xFF7FE0FF : cool ? 0xFF5A6270 : 0xFFF2D27A;
            int bg = hot ? 0xC0122633 : 0xC0101520;
            ctx.method_25294(x, y, x + SKILL_W, y + SKILL_H, bg);
            ctx.method_25294(x, y, x + SKILL_W, y + 1, border);
            ctx.method_25294(x, y + SKILL_H - 1, x + SKILL_W, y + SKILL_H, border);
            ctx.method_25294(x, y, x + 1, y + SKILL_H, border);
            ctx.method_25294(x + SKILL_W - 1, y, x + SKILL_W, y + SKILL_H, border);
            if (cool && s.totalMs > 0L) {
                // Cooldown shade drains from the bottom up as the timer runs out.
                int fillH = Math.max(1, Math.round((SKILL_H - 2) * s.fraction()));
                ctx.method_25294(x + 1, y + SKILL_H - 1 - fillH, x + SKILL_W - 1, y + SKILL_H - 1,
                        0x99000000);
            }
            String num = String.valueOf(i + 1);
            ctx.method_25303(font, num, x + 3, y + 3, hot ? 0xFF9BE9FF : 0xFFF2D27A);
            int nameColor = hot ? 0xFFBFF0FF : cool ? 0xFF98A0AC : 0xFFE6EAF2;
            ctx.method_25303(font, s.name, x + 11, y + 3, nameColor);
            String status;
            int statusColor;
            if (cool && s.totalMs > 0L) {
                status = seconds(s.remainingMs);
                statusColor = hot ? 0xFF9BE9FF : 0xFFFFFFFF;
            } else if (hot) {
                status = "生效";
                statusColor = 0xFF9BE9FF;
            } else {
                status = "就绪";
                statusColor = 0xFFF2D27A;
            }
            int tw = font.method_1727(status);
            ctx.method_25303(font, status, x + (SKILL_W - tw) / 2, y + 15, statusColor);
        }
    }

    private static String seconds(long ms) {
        double sec = Math.max(0.05D, ms / 1000.0D);
        if (sec >= 10.0D) {
            return String.valueOf((long) Math.ceil(sec));
        }
        return String.format(java.util.Locale.ROOT, "%.1f", sec);
    }
}
