package com.su.eggymod;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.MouseHandler;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.world.phys.Vec3;

/**
 * Forge client GUI bridge (SRG names): draws the HUD overlay (三横杠 button + damage numbers),
 * handles clicks on the button and opens the 属性界面.
 */
public final class HudBridge {

    public static final int BTN_SIZE = 22;
    public static final int BTN_MARGIN = 6;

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

    public static void onMousePress(MouseHandler mouse, int button, int action) {
        if (mouse == null || button != 0 || action != 1) {
            return;
        }
        Minecraft client = Minecraft.m_91087_();
        if (client == null || client.f_91074_ == null || client.f_91080_ != null) {
            return;
        }
        int sw;
        int sh;
        try {
            if (client.m_91268_() == null) {
                return;
            }
            sw = client.m_91268_().m_85445_();
            sh = client.m_91268_().m_85446_();
        } catch (Throwable t) {
            return;
        }
        double mx = mouse.m_91589_();
        double my = mouse.m_91594_();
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
        double mx = 0.0D;
        double my = 0.0D;
        try {
            if (client.f_91067_ != null) {
                mx = client.f_91067_.m_91589_();
                my = client.f_91067_.m_91594_();
            }
        } catch (Throwable ignored) {
        }
        int bx = sw - BTN_SIZE - BTN_MARGIN;
        int by = buttonY(sh);
        boolean hover = mx >= bx && mx <= bx + BTN_SIZE && my >= by && my <= by + BTN_SIZE;
        graphics.m_280509_(bx - 1, by - 1, bx + BTN_SIZE + 1, by + BTN_SIZE + 1,
                hover ? 0xFFFFD54F : 0xFF4A5266);
        graphics.m_280509_(bx, by, bx + BTN_SIZE, by + BTN_SIZE,
                hover ? 0xE020242E : 0xB0141820);
        int barColor = hover ? 0xFFFFE08A : 0xFFF2F4F8;
        for (int i = 0; i < 3; i++) {
            int barY = by + 6 + i * 4;
            graphics.m_280509_(bx + 4, barY, bx + BTN_SIZE - 4, barY + 2, barColor);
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
