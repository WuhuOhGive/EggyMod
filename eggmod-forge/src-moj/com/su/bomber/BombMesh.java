package com.su.bomber;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;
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
 * 8 floats per vertex (x, y, z, u, v, nx, ny, nz) plus a u32 index buffer.
 */
public final class BombMesh {
    private static final Logger LOGGER = LoggerFactory.getLogger("bomber/mesh");
    private static final ResourceLocation MESH_ID = new ResourceLocation(BomberMod.MOD_ID, "models/bomb.mesh");
    public static final ResourceLocation TEXTURE = new ResourceLocation(BomberMod.MOD_ID, "textures/entity/bomb.png");

    private static final int HEADER = 12;
    private static final int FLOATS_PER_VERTEX = 8;

    private static BombMesh instance;
    private static boolean failed;
    private static RenderType bombLayer;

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
        try (InputStream in = Minecraft.getInstance().getResourceManager()
                .getResourceOrThrow(MESH_ID).open()) {
            bytes = in.readAllBytes();
        }

        if (bytes.length < HEADER) {
            throw new IOException("mesh too short: " + bytes.length + " bytes");
        }
        if (bytes[0] != 'B' || bytes[1] != 'M' || bytes[2] != '0' || bytes[3] != '1') {
            throw new IOException("bad mesh magic");
        }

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
     * lightmap + overlay), except the texture is bound with bilinear filtering (blur=true).
     */
    private static RenderType layer() {
        RenderType layer = bombLayer;
        if (layer == null) {
            layer = RenderType.create("bomber_bomb",
                    DefaultVertexFormat.NEW_ENTITY,
                    VertexFormat.Mode.TRIANGLES,
                    256, true, false,
                    BomberRenderTypes.bombState(TEXTURE));
            bombLayer = layer;
        }
        return layer;
    }

    public void render(PoseStack matrices, MultiBufferSource provider, int light, int overlay,
                       float scale, float alpha) {
        if (this.vertices.length == 0) {
            return;
        }
        VertexConsumer buffer = provider.getBuffer(layer());
        PoseStack.Pose entry = matrices.last();
        Matrix4f position = entry.pose();
        Matrix3f normal = entry.normal();

        for (int index : this.indices) {
            int base = index * FLOATS_PER_VERTEX;
            buffer.vertex(position,
                            this.vertices[base] * scale,
                            this.vertices[base + 1] * scale,
                            this.vertices[base + 2] * scale)
                    .color(1.0F, 1.0F, 1.0F, alpha)
                    .uv(this.vertices[base + 3], this.vertices[base + 4])
                    .overlayCoords(overlay)
                    .uv2(light)
                    .normal(normal, this.vertices[base + 5], this.vertices[base + 6], this.vertices[base + 7])
                    .endVertex();
        }
    }
}
