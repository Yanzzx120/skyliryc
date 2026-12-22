package dev.skylyrics.lyrics;

import dev.skylyrics.Config;
import net.minecraft.ChatFormatting;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Random;

/**
 * Lirik "melayang di langit": tiap baris dipaku ke arah tertentu di dunia (yaw/pitch),
 * lalu diproyeksikan ke layar sesuai arah kamera. Digambar lewat HUD supaya aman di backend OpenGL maupun Vulkan.
 */
public final class LyricsHud {
    private static final class Floating {
        final String[] rows;
        final float yaw, pitch, roll, life;
        final long born = System.nanoTime();

        Floating(String[] rows, float yaw, float pitch, float roll, float life) {
            this.rows = rows;
            this.yaw = yaw;
            this.pitch = pitch;
            this.roll = roll;
            this.life = life;
        }
    }

    private static final List<Floating> ACTIVE = new ArrayList<>();
    private static final Random RNG = new Random();
    private static int lastIdx = -2;

    private LyricsHud() {}

    public static void render(GuiGraphicsExtractor g, DeltaTracker dt) {
        Minecraft mc = Minecraft.getInstance();
        Config cfg = Config.I;
        if (mc.player == null) return;
        if (!cfg.lyricsOn || !LyricsManager.isActive()) {
            ACTIVE.clear();
            lastIdx = -2;
            return;
        }

        float pt = dt.getGameTimeDeltaPartialTick(false);
        float camYaw = mc.player.getViewYRot(pt);
        float camPitch = mc.player.getViewXRot(pt);

        int idx = LyricsManager.currentIndex();
        if (idx != lastIdx) {
            lastIdx = idx;
            if (idx >= 0) spawn(camYaw, idx);
        }

        int w = g.guiWidth(), h = g.guiHeight();
        double fovY = Math.toRadians(mc.options.fov().get());
        float f = (float) ((h / 2.0) / Math.tan(fovY / 2.0));

        // basis kamera
        double yc = Math.toRadians(camYaw), pc = Math.toRadians(camPitch);
        double fx = -Math.sin(yc) * Math.cos(pc), fy = -Math.sin(pc), fz = Math.cos(yc) * Math.cos(pc);
        double rx = -Math.cos(yc), ry = 0, rz = -Math.sin(yc);
        double ux = ry * fz - rz * fy, uy = rz * fx - rx * fz, uz = rx * fy - ry * fx;

        Font font = mc.font;
        int rgb = Config.PALETTE[Math.floorMod(cfg.lyricColor, Config.PALETTE.length)];
        long now = System.nanoTime();

        Iterator<Floating> it = ACTIVE.iterator();
        while (it.hasNext()) {
            Floating fl = it.next();
            float age = (now - fl.born) / 1_000_000_000f;
            if (age > fl.life) {
                it.remove();
                continue;
            }
            float alpha = Math.min(1f, Math.min(age / 0.5f, (fl.life - age) / 1.0f));
            int a = (int) (Mth.clamp(alpha, 0f, 1f) * 255);
            if (a < 6) continue;

            double drift = age * 0.8; // melayang naik pelan (derajat)
            double yt = Math.toRadians(fl.yaw), pt2 = Math.toRadians(fl.pitch - drift);
            double dx = -Math.sin(yt) * Math.cos(pt2), dy = -Math.sin(pt2), dz = Math.cos(yt) * Math.cos(pt2);
            double cx = dx * rx + dy * ry + dz * rz;
            double cy = dx * ux + dy * uy + dz * uz;
            double cz = dx * fx + dy * fy + dz * fz;
            if (cz < 0.15) continue;

            float sx = (float) (w / 2.0 + f * cx / cz);
            float sy = (float) (h / 2.0 - f * cy / cz);
            float pop = 0.9f + 0.1f * Math.min(1f, age / 0.5f);
            float sc = Math.min(2.2f, (float) (cfg.lyricScale * f / 85.0 * pop / Math.max(0.5, cz)));

            g.pose().pushMatrix();
            g.pose().translate(sx, sy);
            g.pose().rotate((float) Math.toRadians(fl.roll));
            g.pose().scale(sc, sc);
            int n = fl.rows.length;
            for (int i = 0; i < n; i++) {
                Component t = Component.literal(fl.rows[i]).withStyle(ChatFormatting.BOLD);
                int tw = font.width(t);
                int y = Math.round((i - (n - 1) / 2f) * 11f) - 4;
                g.text(font, t, -tw / 2, y, (a << 24) | rgb, true);
            }
            g.pose().popMatrix();
        }
    }

    private static void spawn(float camYaw, int idx) {
        List<LyricsManager.Line> l = LyricsManager.lines;
        if (idx < 0 || idx >= l.size()) return;
        LyricsManager.Line line = l.get(idx);
        if (line.text().isBlank()) return;
        long next = idx + 1 < l.size() ? l.get(idx + 1).ms() : line.ms() + 5000;
        float life = Mth.clamp((next - line.ms()) / 1000f + 1.2f, 2.5f, 9f);

        float side = (idx % 2 == 0 ? -1f : 1f);
        float yaw = camYaw + side * (6f + RNG.nextFloat() * 22f);
        float pitch = -(Config.I.lyricHeight + (idx % 3) * 5f + RNG.nextFloat() * 3f);
        float roll = (RNG.nextFloat() - 0.5f) * 14f;
        ACTIVE.add(new Floating(split(line.text()), yaw, pitch, roll, life));
    }

    private static String[] split(String s) {
        if (s.length() <= 28) return new String[]{s};
        int mid = s.length() / 2;
        int best = -1;
        for (int d = 0; d < mid; d++) {
            if (mid - d >= 0 && s.charAt(mid - d) == ' ') { best = mid - d; break; }
            if (mid + d < s.length() && s.charAt(mid + d) == ' ') { best = mid + d; break; }
        }
        if (best < 0) return new String[]{s};
        return new String[]{s.substring(0, best).trim(), s.substring(best).trim()};
    }
}
