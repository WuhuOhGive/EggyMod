package com.su.eggymod;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.world.phys.Vec3;

/**
 * Forge client GUI bridge (SRG names): draws the HUD overlay (floating damage numbers) and opens
 * the 属性界面 when the "=" key is pressed.
 */
public final class HudBridge {

    private HudBridge() {
    }

    public static void openStatsScreen() {
        try {
            Minecraft client = Minecraft.m_91087_();
            if (client != null && client.f_91080_ == null) {
                client.m_91152_(new StatsScreen());
            }
        } catch (Throwable t) {
            EggyMod.log("stats screen failed: " + t);
        }
    }

    public static void drawHud(GuiGraphics graphics, float partialTick) {
        if (graphics == null) {
            return;
        }
        Minecraft client = Minecraft.m_91087_();
        if (client == null || client.f_91074_ == null || client.f_91080_ != null) {
            return;
        }
        if (client.m_91268_() == null) {
            return;
        }
        int sw = client.m_91268_().m_85445_();
        int sh = client.m_91268_().m_85446_();
        if (sw <= 0 || sh <= 0) {
            return;
        }

        // MOBA mode: the vanilla hotbar is hidden (GuiMixin) and replaced by three skill slots
        // showing each skill's name and cooldown countdown.
        try {
            Font hudFont = client.f_91062_;
            if (hudFont != null && MobaMode.hideHungerBar()) {
                SkillHud.Slot[] slots = SkillHud.slots();
                if (slots != null) {
                    drawSkillSlots(graphics, hudFont, slots, sw, sh);
                }
            }
        } catch (Throwable ignored) {
        }

        try {
            GameRenderer renderer = client.f_91063_;
            Font font = client.f_91062_;
            String localUuid = CardRefs.uuidOf(client.f_91074_);
            if (renderer == null || font == null || localUuid == null) {
                return;
            }
            Camera camera = renderer.m_109153_();
            if (camera == null) {
                return;
            }
            Vec3 pos = camera.m_90583_();
            if (pos == null) {
                return;
            }
            double fov = 70.0D;
            try {
                Integer fovOption = client.f_91066_.m_231837_().m_231551_();
                if (fovOption != null) {
                    fov = fovOption.doubleValue();
                }
            } catch (Throwable ignored) {
            }
            float yaw = camera.m_90590_();
            float pitch = camera.m_90589_();
            DamagePopups.render(localUuid, pos.m_7096_(), pos.m_7098_(), pos.m_7094_(),
                    yaw, pitch, fov, sw, sh, (cx, cy, text, rgb, scale, alpha) -> {
                        int w = font.m_92895_(text);
                        PoseStack pose = graphics.m_280168_();
                        if (pose == null) {
                            return;
                        }
                        int a = Math.max(0, Math.min(255, Math.round(alpha * 255.0F)));
                        int color = (a << 24) | (rgb & 0xFFFFFF);
                        pose.m_85836_();
                        pose.m_85837_(cx, cy, 0.0D);
                        pose.m_85841_(scale, scale, 1.0F);
                        graphics.m_280056_(font, text, (int) Math.round(-w / 2.0D),
                                (int) Math.round(-font.f_92710_ / 2.0D), color, true);
                        pose.m_85849_();
                    });
        } catch (Throwable ignored) {
        }
    }

    private static final int SKILL_W = 54;
    private static final int SKILL_H = 26;
    private static final int SKILL_GAP = 8;
    private static final int SKILL_BOTTOM = 3;

    private static void drawSkillSlots(GuiGraphics graphics, Font font, SkillHud.Slot[] slots,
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
            graphics.m_280509_(x, y, x + SKILL_W, y + SKILL_H, bg);
            graphics.m_280509_(x, y, x + SKILL_W, y + 1, border);
            graphics.m_280509_(x, y + SKILL_H - 1, x + SKILL_W, y + SKILL_H, border);
            graphics.m_280509_(x, y, x + 1, y + SKILL_H, border);
            graphics.m_280509_(x + SKILL_W - 1, y, x + SKILL_W, y + SKILL_H, border);
            if (cool && s.totalMs > 0L) {
                // Cooldown shade drains from the bottom up as the timer runs out.
                int fillH = Math.max(1, Math.round((SKILL_H - 2) * s.fraction()));
                graphics.m_280509_(x + 1, y + SKILL_H - 1 - fillH, x + SKILL_W - 1, y + SKILL_H - 1,
                        0x99000000);
            }
            String num = String.valueOf(i + 1);
            graphics.m_280056_(font, num, x + 3, y + 3, hot ? 0xFF9BE9FF : 0xFFF2D27A, true);
            int nameColor = hot ? 0xFFBFF0FF : cool ? 0xFF98A0AC : 0xFFE6EAF2;
            graphics.m_280056_(font, s.name, x + 11, y + 3, nameColor, false);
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
            int tw = font.m_92895_(status);
            graphics.m_280056_(font, status, x + (SKILL_W - tw) / 2, y + 15, statusColor, true);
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
