package dev.skylyrics.sky;

import com.mojang.blaze3d.PrimitiveTopology;
import com.mojang.blaze3d.buffers.GpuBufferSlice;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.systems.RenderPass;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.GpuTextureView;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import dev.skylyrics.Config;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.StagedVertexBuffer;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import org.joml.Matrix4f;
import org.joml.Matrix4fc;
import org.joml.Vector3f;
import org.joml.Vector4f;

import java.util.OptionalDouble;
import java.util.Random;

/**
 * Langit custom (gradasi, bintang, aurora) berupa kubah di belakang terrain.
 * Memakai RenderPipeline resmi 26.2, tanpa panggilan OpenGL langsung (aman untuk Vulkan).
 */
public final class SkyDome {
    public record Preset(String name, int zenith, int mid, int horizon, int below,
                         int aurA, int aurB, float aurora, float stars) {}

    /** Indeks 0 = langit vanilla (kubah tidak digambar). */
    public static final Preset[] PRESETS = {
            new Preset("Vanilla", 0x3F7FE8, 0x6FA8F0, 0xBFDDF7, 0x1A2A40, 0, 0, 0f, 0f),
            new Preset("Aurora", 0x070B24, 0x151A4E, 0x2E2A70, 0x05061A, 0x39FFB0, 0xB45CFF, 1f, 1f),
            new Preset("Galaxy", 0x05031A, 0x1E0D52, 0x5B2290, 0x07041A, 0x6A5CFF, 0xFF5CD0, 0.55f, 1f),
            new Preset("Nebula", 0x0B0420, 0x3A1166, 0x8F2F9E, 0x0A0418, 0xFF5CD0, 0x5CE1FF, 0.9f, 0.8f),
            new Preset("Sunset", 0xC77A55, 0xE89A62, 0xF4C48A, 0x2A1A30, 0, 0, 0f, 0.1f),
            new Preset("Golden", 0x5A7DB8, 0xF2A65A, 0xFFE2A0, 0x3A2A20, 0, 0, 0f, 0f),
            new Preset("Pink", 0x7A6CD8, 0xF38FC8, 0xFFD1E6, 0x3A2A44, 0, 0, 0f, 0.1f),
            new Preset("Midnight", 0x02030C, 0x080C26, 0x141A44, 0x02030A, 0, 0, 0f, 1f)
    };

    private static final RenderPipeline PIPELINE = RenderPipelines.register(
            RenderPipeline.builder(RenderPipelines.DEBUG_FILLED_SNIPPET)
                    .withLocation(Identifier.fromNamespaceAndPath("skylyrics", "pipeline/sky"))
                    .build());

    private static final Vector4f COLOR_MODULATOR = new Vector4f(1f, 1f, 1f, 1f);
    private static final Vector3f MODEL_OFFSET = new Vector3f();
    private static final Matrix4f TEXTURE_MATRIX = new Matrix4f();
    private static StagedVertexBuffer staged;

    private static final float[] LATS = {-90, -55, -25, -10, 0, 8, 20, 36, 56, 76, 90};
    private static final int STARS = 160;
    private static final float[] SD = new float[STARS * 3];
    private static final float[] SU = new float[STARS * 3];
    private static final float[] SV = new float[STARS * 3];
    private static final float[] SS = new float[STARS];
    private static final float[] SP = new float[STARS];

    static {
        Random r = new Random(1337);
        for (int i = 0; i < STARS; i++) {
            double az = r.nextDouble() * Math.PI * 2;
            double y = -0.02 + r.nextDouble() * 1.02;
            double h = Math.sqrt(Math.max(0, 1 - y * y));
            float dx = (float) (h * Math.sin(az)), dy = (float) y, dz = (float) (h * Math.cos(az));
            float ux = dz, uz = -dx;
            float ul = (float) Math.sqrt(ux * ux + uz * uz);
            if (ul < 1e-4f) { ux = 1; uz = 0; ul = 1; }
            ux /= ul; uz /= ul;
            SD[i * 3] = dx; SD[i * 3 + 1] = dy; SD[i * 3 + 2] = dz;
            SU[i * 3] = ux; SU[i * 3 + 1] = 0; SU[i * 3 + 2] = uz;
            SV[i * 3] = dy * uz; SV[i * 3 + 1] = dz * ux - dx * uz; SV[i * 3 + 2] = -dy * ux;
            SS[i] = 0.0025f + r.nextFloat() * r.nextFloat() * 0.0065f;
            SP[i] = r.nextFloat() * 6.28f;
        }
    }

    private SkyDome() {}

    public static void close() {
        if (staged != null) {
            staged.close();
            staged = null;
        }
    }

    public static void render(PoseStack matrices) {
        Minecraft mc = Minecraft.getInstance();
        Config cfg = Config.I;
        if (mc.level == null || !cfg.skyOn) return;
        int index = Math.floorMod(cfg.skyPreset, PRESETS.length);
        if (index == 0) return;
        Preset p = PRESETS[index];

        if (staged == null) staged = new StagedVertexBuffer(() -> "skylyrics sky", RenderType.SMALL_BUFFER_SIZE);

        VertexFormat format = PIPELINE.getVertexFormatBinding(0);
        PrimitiveTopology primitive = PIPELINE.getPrimitiveTopology();
        StagedVertexBuffer.Draw draw = staged.appendDraw(format, primitive,
                primitive == PrimitiveTopology.QUADS ? RenderSystem.getProjectionType().vertexSorting() : null);
        VertexConsumer buffer = staged.getVertexBuilder(draw);

        Matrix4fc m = matrices.last().pose();
        // radius: di luar jangkauan terrain, di dalam far plane
        float radius = Math.max(96f, mc.options.renderDistance().get() * 16f * 2.4f);
        float time = ((System.nanoTime() / 1_000_000L) % 100_000_000L) / 1000f;

        gradient(buffer, m, p, radius);
        if (p.stars() > 0.03f) stars(buffer, m, time, p.stars(), radius * 0.93f);
        if (p.aurora() > 0f) aurora(buffer, m, p, time, radius * 0.90f);

        staged.upload();
        StagedVertexBuffer.ExecuteInfo info = staged.getExecuteInfo(draw);
        if (info != null) draw(mc, info);
        staged.endFrame();
    }

    private static void draw(Minecraft mc, StagedVertexBuffer.ExecuteInfo info) {
        GpuBufferSlice transforms = RenderSystem.getDynamicUniforms()
                .writeTransform(RenderSystem.getModelViewMatrixCopy(), COLOR_MODULATOR, MODEL_OFFSET, TEXTURE_MATRIX);
        RenderTarget target = mc.gameRenderer.mainRenderTarget();
        GpuTextureView color = target.getColorTextureView();
        if (color == null) return;

        try (RenderPass pass = RenderSystem.getDevice().createCommandEncoder().createRenderPass(
                () -> "skylyrics sky", color, java.util.Optional.empty(),
                target.getDepthTextureView(), OptionalDouble.empty())) {
            pass.setPipeline(PIPELINE);
            RenderSystem.bindDefaultUniforms(pass);
            pass.setUniform("DynamicTransforms", transforms);
            pass.setVertexBuffer(0, info.vertexBuffer().slice());
            pass.setIndexBuffer(info.indexBuffer(), info.indexType());
            pass.drawIndexed(info.indexCount(), 1, info.firstIndex(), info.baseVertex(), 0);
        }
    }

    // ---------- gradasi ----------
    private static void gradient(VertexConsumer b, Matrix4fc m, Preset p, float r) {
        int seg = 20;
        for (int i = 0; i < LATS.length - 1; i++) {
            int c0 = colorAt(LATS[i], p);
            int c1 = colorAt(LATS[i + 1], p);
            for (int j = 0; j < seg; j++) {
                float a0 = (float) (j * Math.PI * 2 / seg), a1 = (float) ((j + 1) * Math.PI * 2 / seg);
                band(b, m, r, LATS[i], LATS[i + 1], a0, a1, c0, c0, c1, c1);
            }
        }
    }

    private static int colorAt(float lat, Preset p) {
        if (lat <= -10f) return 0xFF000000 | p.below();
        if (lat < 0f) return lerp(p.below(), p.horizon(), (lat + 10f) / 10f);
        float t = lat / 90f;
        if (t < 0.25f) return lerp(p.horizon(), p.mid(), t / 0.25f);
        return lerp(p.mid(), p.zenith(), (t - 0.25f) / 0.75f);
    }

    // ---------- bintang ----------
    private static void stars(VertexConsumer b, Matrix4fc m, float time, float vis, float r) {
        for (int i = 0; i < STARS; i++) {
            float tw = 0.55f + 0.45f * (float) Math.sin(time * 2f + SP[i]);
            int a = (int) (Mth.clamp(vis * tw, 0f, 1f) * 255f);
            int col = (a << 24) | 0xFFFFFF;
            float s = SS[i] * r;
            float cx = SD[i * 3] * r, cy = SD[i * 3 + 1] * r, cz = SD[i * 3 + 2] * r;
            float ux = SU[i * 3] * s, uy = SU[i * 3 + 1] * s, uz = SU[i * 3 + 2] * s;
            float vx = SV[i * 3] * s, vy = SV[i * 3 + 1] * s, vz = SV[i * 3 + 2] * s;
            // dua sisi supaya tidak hilang karena culling; tanpa alokasi per frame
            raw(b, m, cx - ux - vx, cy - uy - vy, cz - uz - vz, col);
            raw(b, m, cx + ux - vx, cy + uy - vy, cz + uz - vz, col);
            raw(b, m, cx + ux + vx, cy + uy + vy, cz + uz + vz, col);
            raw(b, m, cx - ux + vx, cy - uy + vy, cz - uz + vz, col);
            raw(b, m, cx - ux + vx, cy - uy + vy, cz - uz + vz, col);
            raw(b, m, cx + ux + vx, cy + uy + vy, cz + uz + vz, col);
            raw(b, m, cx + ux - vx, cy + uy - vy, cz + uz - vz, col);
            raw(b, m, cx - ux - vx, cy - uy - vy, cz - uz - vz, col);
        }
    }

    // ---------- aurora ----------
    private static void aurora(VertexConsumer b, Matrix4fc m, Preset p, float time, float r) {
        int seg = 48;
        for (int j = 0; j < seg; j++) {
            float a0 = (float) (j * Math.PI * 2 / seg), a1 = (float) ((j + 1) * Math.PI * 2 / seg);
            float top0 = 40f + 7f * (float) Math.sin(a0 * 3 + time * 0.5f);
            float top1 = 40f + 7f * (float) Math.sin(a1 * 3 + time * 0.5f);
            int b0 = aurColor(p, a0, time, bright(a0, time) * p.aurora() * 0.65f);
            int b1 = aurColor(p, a1, time, bright(a1, time) * p.aurora() * 0.65f);
            // bawah terang, atas transparan
            vtx(b, m, r, 12f, a0, b0);
            vtx(b, m, r, 12f, a1, b1);
            vtx(b, m, r, top1, a1, b1 & 0x00FFFFFF);
            vtx(b, m, r, top0, a0, b0 & 0x00FFFFFF);
            vtx(b, m, r, top0, a0, b0 & 0x00FFFFFF);
            vtx(b, m, r, top1, a1, b1 & 0x00FFFFFF);
            vtx(b, m, r, 12f, a1, b1);
            vtx(b, m, r, 12f, a0, b0);
        }
    }

    private static float bright(float a, float t) {
        float s = 0.5f + 0.5f * (float) Math.sin(a * 5 + t * 0.35f + Math.sin(a * 2 + t * 0.2f) * 1.6);
        float f = 0.5f + 0.5f * (float) Math.sin(a * 13 - t * 0.5f);
        return (float) Math.pow(s, 1.5) * (0.55f + 0.45f * f);
    }

    private static int aurColor(Preset p, float a, float t, float alpha) {
        float k = 0.5f + 0.5f * (float) Math.sin(a * 1.5f + t * 0.1f);
        int rgb = lerp(p.aurA(), p.aurB(), k) & 0x00FFFFFF;
        int al = (int) (Mth.clamp(alpha, 0f, 1f) * 255f);
        return (al << 24) | rgb;
    }

    // ---------- util ----------
    private static void band(VertexConsumer b, Matrix4fc m, float r, float lat0, float lat1, float a0, float a1,
                             int c00, int c01, int c11, int c10) {
        vtx(b, m, r, lat0, a0, c00);
        vtx(b, m, r, lat0, a1, c01);
        vtx(b, m, r, lat1, a1, c11);
        vtx(b, m, r, lat1, a0, c10);
        vtx(b, m, r, lat1, a0, c10);
        vtx(b, m, r, lat1, a1, c11);
        vtx(b, m, r, lat0, a1, c01);
        vtx(b, m, r, lat0, a0, c00);
    }

    private static void vtx(VertexConsumer b, Matrix4fc m, float r, float lat, float az, int argb) {
        double la = Math.toRadians(lat);
        raw(b, m, (float) (r * Math.cos(la) * Math.sin(az)), (float) (r * Math.sin(la)),
                (float) (r * Math.cos(la) * Math.cos(az)), argb);
    }

    private static void raw(VertexConsumer b, Matrix4fc m, float x, float y, float z, int argb) {
        b.addVertex(m, x, y, z).setColor(((argb >> 16) & 255) / 255f, ((argb >> 8) & 255) / 255f,
                (argb & 255) / 255f, ((argb >>> 24) & 255) / 255f);
    }

    private static int lerp(int a, int b, float t) {
        t = Mth.clamp(t, 0f, 1f);
        int r = (int) (((a >> 16) & 255) + ((((b >> 16) & 255) - ((a >> 16) & 255)) * t));
        int g = (int) (((a >> 8) & 255) + ((((b >> 8) & 255) - ((a >> 8) & 255)) * t));
        int bl = (int) ((a & 255) + (((b & 255) - (a & 255)) * t));
        return 0xFF000000 | (r << 16) | (g << 8) | bl;
    }
}
