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
}
