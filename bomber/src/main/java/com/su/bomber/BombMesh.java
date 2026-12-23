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

/**
 * The baked Bomb.glb geometry, streamed straight into a vertex buffer as triangles.
 *
 * Minecraft has no glTF loader and converting a 736 triangle mesh into cubes would
 * butcher it, so the glb is pre-baked by tools/glb_to_mesh.py into a flat float array:
 * 8 floats per vertex (x, y, z, u, v, nx, ny, nz) plus a u32 index buffer.
 * The model is already centred on its own origin and scaled to one block tall.
 */
@Environment(EnvType.CLIENT)
public final class BombMesh {
    private static final Logger LOGGER = LoggerFactory.getLogger("bomber/mesh");
    private static final Identifier MESH_ID = BomberMod.id("models/bomb.mesh");
    public static final Identifier TEXTURE = BomberMod.id("textures/entity/bomb.png");

    private static final int HEADER = 12;
    private static final int FLOATS_PER_VERTEX = 8;

    private static BombMesh instance;
    private static boolean failed;
    private static RenderLayer bombLayer;

    private final float[] vertices;
    private final int[] indices;

    private BombMesh(float[] vertices, int[] indices) {
        this.vertices = vertices;
        this.indices = indices;
    }

    public static BombMesh get() {
        if (instance == null && !failed) {
            try {
                instance = load();
            } catch (Exception e) {
                failed = true;
                LOGGER.error("Could not load {}", MESH_ID, e);
            }
        }
        return instance;
    }

    private static BombMesh load() throws IOException {
        byte[] bytes;
        try (InputStream in = MinecraftClient.getInstance().getResourceManager()
                .getResourceOrThrow(MESH_ID).getInputStream()) {
            bytes = in.readAllBytes();
        }

        if (bytes.length < HEADER) {
            throw new IOException("mesh too short: " + bytes.length + " bytes");
        }
        if (bytes[0] != 'B' || bytes[1] != 'M' || bytes[2] != '0' || bytes[3] != '1') {
            throw new IOException("bad mesh magic");
        }

        // Little endian on disk: DataInputStream would read a vertex count of 1.6 billion.
        ByteBuffer buffer = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN);
        buffer.position(4);
        int vertexCount = buffer.getInt();
        int indexCount = buffer.getInt();

        if (vertexCount <= 0 || vertexCount > 200_000 || indexCount <= 0 || indexCount > 1_200_000) {
            throw new IOException("implausible mesh header: " + vertexCount + " verts, " + indexCount + " indices");
        }
        int expected = HEADER + vertexCount * FLOATS_PER_VERTEX * 4 + indexCount * 4;
        if (bytes.length != expected) {
            throw new IOException("mesh size mismatch: got " + bytes.length + ", expected " + expected);
        }

        float[] vertices = new float[vertexCount * FLOATS_PER_VERTEX];
        for (int i = 0; i < vertices.length; i++) {
            vertices[i] = buffer.getFloat();
        }
        int[] indices = new int[indexCount];
        for (int i = 0; i < indexCount; i++) {
            indices[i] = buffer.getInt();
        }

        LOGGER.info("Bomb mesh loaded: {} vertices, {} triangles", vertexCount, indexCount / 3);
        return new BombMesh(vertices, indices);
    }

    /**
     * Same phases as vanilla's {@code getEntityCutoutNoCull} (cutout alpha test, no culling,
     * lightmap + overlay), except the texture is bound with <b>bilinear</b> filtering.
     *
     * <p>That one flag is the version of the "bomb looks shattered: holes and stretched
     * triangles" bug that survived after the 3D-handheld revert. Vanilla entity layers sample
     * nearest + no mipmap; a 512 px diffuse painted onto 40-120 screen pixels then threw away
     * ~15 of every 16 texels, so the sphere read as sprinkled confetti. Paired with the
     * 128 px baked texture (tools/glb_to_mesh.py) and the screen-space size it is seen at,
     * bilinear is sharp up close and smooth at throwing distance.</p>
     */
    private static RenderLayer layer() {
        RenderLayer layer = bombLayer;
        if (layer == null) {
            layer = RenderLayer.of("bomber_bomb",
                    VertexFormats.POSITION_COLOR_TEXTURE_OVERLAY_LIGHT_NORMAL,
                    VertexFormat.DrawMode.TRIANGLES,
                    256, true, false,
                    RenderLayer.MultiPhaseParameters.builder()
                            .program(RenderPhase.ENTITY_CUTOUT_NONULL_PROGRAM)
                            .texture(new RenderPhase.Texture(TEXTURE, true, false))
                            .transparency(RenderPhase.NO_TRANSPARENCY)
                            .cull(RenderPhase.DISABLE_CULLING)
                            .lightmap(RenderPhase.ENABLE_LIGHTMAP)
                            .overlay(RenderPhase.ENABLE_OVERLAY_COLOR)
                            .build(true));
            bombLayer = layer;
        }
        return layer;
    }

    public void render(MatrixStack matrices, VertexConsumerProvider provider, int light, int overlay,
                       float scale, float alpha) {
        if (this.vertices.length == 0) {
            return;
        }
        VertexConsumer buffer = provider.getBuffer(layer());
        MatrixStack.Entry entry = matrices.peek();
        Matrix4f position = entry.getPositionMatrix();
        Matrix3f normal = entry.getNormalMatrix();

        for (int index : this.indices) {
            int base = index * FLOATS_PER_VERTEX;
            buffer.vertex(position,
                            this.vertices[base] * scale,
                            this.vertices[base + 1] * scale,
                            this.vertices[base + 2] * scale)
                    .color(1.0F, 1.0F, 1.0F, alpha)
                    .texture(this.vertices[base + 3], this.vertices[base + 4])
                    .overlay(overlay)
                    .light(light)
                    .normal(normal, this.vertices[base + 5], this.vertices[base + 6], this.vertices[base + 7])
                    .next();
        }
    }
}
