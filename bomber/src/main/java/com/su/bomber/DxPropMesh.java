package com.su.bomber;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.RenderPhase;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.VertexFormat;
import net.minecraft.client.render.VertexFormats;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.Identifier;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Loader / renderer for the DXM1 prop meshes (salted fish, jack-in-the-box): several submeshes,
 * each with its own bilinear-filtered texture, and an optional per-vertex animation track.
 */
@Environment(EnvType.CLIENT)
public final class DxPropMesh {
    private static final Logger LOGGER = LoggerFactory.getLogger("bomber/propmesh");
    private static final int FLOATS_PER_VERTEX = 8;
    private static final Map<String, DxPropMesh> CACHE = new HashMap<>();
    private static final Map<Identifier, RenderLayer> LAYERS = new HashMap<>();

    private final List<Sub> subs;
    private final int frameCount;

    private static final class Sub {
        Identifier texture;
        int[] indices;
        float[] verts;
        float[][] frames;
        float[] alphaFrames;
    }

    private DxPropMesh(List<Sub> subs, int frameCount) {
        this.subs = subs;
        this.frameCount = frameCount;
    }

    public static DxPropMesh get(String name) {
        DxPropMesh mesh = CACHE.get(name);
        if (mesh == null) {
            try {
                mesh = load(name);
                CACHE.put(name, mesh);
            } catch (Exception e) {
                LOGGER.error("Could not load prop mesh {}", name, e);
                CACHE.put(name, null);
            }
        }
        return mesh;
    }

    public int getFrameCount() {
        return this.frameCount;
    }

    private static String readStr(ByteBuffer buf) {
        int len = buf.getInt();
        byte[] b = new byte[len];
        buf.get(b);
        return new String(b, StandardCharsets.UTF_8);
    }

    private static DxPropMesh load(String name) throws IOException {
        Identifier id = BomberMod.id("models/" + name + ".mesh");
        byte[] bytes;
        try (InputStream in = MinecraftClient.getInstance().getResourceManager()
                .getResourceOrThrow(id).getInputStream()) {
            bytes = in.readAllBytes();
        }
        boolean dxm2 = bytes.length > 4 && bytes[3] == '2';
        if (bytes.length < 12 || bytes[0] != 'D' || bytes[1] != 'X' || bytes[2] != 'M'
                || (bytes[3] != '1' && bytes[3] != '2')) {
            throw new IOException("bad DXM mesh: " + id);
        }
        ByteBuffer buf = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN);
        buf.position(4);
        int frameCount = buf.getInt();
        int subCount = buf.getInt();
        String[] names = new String[subCount];
        String[] texes = new String[subCount];
        int[] vcounts = new int[subCount];
        int[] icounts = new int[subCount];
        boolean[] animated = new boolean[subCount];
        boolean[] alphaAnimated = new boolean[subCount];
        for (int i = 0; i < subCount; i++) {
            names[i] = readStr(buf);
            texes[i] = readStr(buf);
            vcounts[i] = buf.getInt();
            icounts[i] = buf.getInt();
            animated[i] = buf.get() != 0;
            if (dxm2) {
                alphaAnimated[i] = buf.get() != 0;
            }
        }
        List<Sub> subs = new ArrayList<>();
        for (int i = 0; i < subCount; i++) {
            Sub sub = new Sub();
            sub.texture = BomberMod.id(texes[i]);
            sub.indices = new int[icounts[i]];
            for (int k = 0; k < sub.indices.length; k++) {
                sub.indices[k] = buf.getInt();
            }
            sub.verts = new float[vcounts[i] * FLOATS_PER_VERTEX];
            for (int k = 0; k < sub.verts.length; k++) {
                sub.verts[k] = buf.getFloat();
            }
            if (animated[i] && frameCount > 0) {
                sub.frames = new float[frameCount][vcounts[i] * 3];
                for (int f = 0; f < frameCount; f++) {
                    for (int k = 0; k < sub.frames[f].length; k++) {
                        sub.frames[f][k] = buf.getFloat();
                    }
                }
            }
            if (dxm2 && alphaAnimated[i] && frameCount > 0) {
                sub.alphaFrames = new float[frameCount];
                for (int f = 0; f < frameCount; f++) {
                    sub.alphaFrames[f] = buf.getFloat();
                }
            }
            subs.add(sub);
        }
        return new DxPropMesh(subs, frameCount);
    }

    private static RenderLayer layer(Identifier texture) {
        RenderLayer layer = LAYERS.get(texture);
        if (layer == null) {
            if (texture.getPath().contains("/dxlan_")) {
                // 蛋小蓝 skill props rely on semi-transparent textures / baked opacity tracks,
                // so they must be alpha-blended (translucent) instead of alpha-tested cutout.
                layer = RenderLayer.of("bomber_prop_translucent",
                        VertexFormats.POSITION_COLOR_TEXTURE_OVERLAY_LIGHT_NORMAL,
                        VertexFormat.DrawMode.TRIANGLES,
                        256, true, true,
                        RenderLayer.MultiPhaseParameters.builder()
                                .program(RenderPhase.ENTITY_TRANSLUCENT_PROGRAM)
                                .texture(new RenderPhase.Texture(texture, true, false))
                                .transparency(RenderPhase.TRANSLUCENT_TRANSPARENCY)
                                .cull(RenderPhase.DISABLE_CULLING)
                                .lightmap(RenderPhase.ENABLE_LIGHTMAP)
                                .overlay(RenderPhase.ENABLE_OVERLAY_COLOR)
                                .build(true));
            } else {
                layer = RenderLayer.of("bomber_prop",
                        VertexFormats.POSITION_COLOR_TEXTURE_OVERLAY_LIGHT_NORMAL,
                        VertexFormat.DrawMode.TRIANGLES,
                        256, true, false,
                        RenderLayer.MultiPhaseParameters.builder()
                                .program(RenderPhase.ENTITY_CUTOUT_NONULL_PROGRAM)
                                .texture(new RenderPhase.Texture(texture, true, false))
                                .transparency(RenderPhase.NO_TRANSPARENCY)
                                .cull(RenderPhase.DISABLE_CULLING)
                                .lightmap(RenderPhase.ENABLE_LIGHTMAP)
                                .overlay(RenderPhase.ENABLE_OVERLAY_COLOR)
                                .build(true));
            }
            LAYERS.put(texture, layer);
        }
        return layer;
    }

    /**
     * Renders the mesh. {@code frame} < 0 draws the static (frame 0) pose; animated submeshes
     * use {@code frame} clamped to the baked range.
     */
    public void render(MatrixStack matrices, VertexConsumerProvider provider, int light, int overlay,
                       float scale, int frame, float alpha) {
        MatrixStack.Entry entry = matrices.peek();
        Matrix4f position = entry.getPositionMatrix();
        Matrix3f normal = entry.getNormalMatrix();
        for (Sub sub : this.subs) {
            VertexConsumer buffer = provider.getBuffer(layer(sub.texture));
            float[] framePos = null;
            if (sub.frames != null && frame >= 0) {
                int f = Math.max(0, Math.min(sub.frames.length - 1, frame));
                framePos = sub.frames[f];
            }
            float subAlpha = alpha;
            if (sub.alphaFrames != null && sub.alphaFrames.length > 0) {
                int af = Math.max(0, Math.min(sub.alphaFrames.length - 1, frame < 0 ? 0 : frame));
                subAlpha *= sub.alphaFrames[af];
            }
            for (int index : sub.indices) {
                int base = index * FLOATS_PER_VERTEX;
                float x;
                float y;
                float z;
                if (framePos != null) {
                    x = framePos[index * 3];
                    y = framePos[index * 3 + 1];
                    z = framePos[index * 3 + 2];
                } else {
                    x = sub.verts[base];
                    y = sub.verts[base + 1];
                    z = sub.verts[base + 2];
                }
                buffer.vertex(position, x * scale, y * scale, z * scale)
                        .color(1.0F, 1.0F, 1.0F, subAlpha)
                        .texture(sub.verts[base + 3], sub.verts[base + 4])
                        .overlay(overlay)
                        .light(light)
                        .normal(normal, sub.verts[base + 5], sub.verts[base + 6], sub.verts[base + 7])
                        .next();
            }
        }
    }
}
