package dev.skylyrics.ui;

import dev.skylyrics.Config;
import dev.skylyrics.lyrics.LyricsManager;
import net.minecraft.ChatFormatting;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;

/** HUD kaca: pill "now playing", pill FPS, dan pill koordinat. */
public final class Hud {
    private Hud() {}

    private static long windowStart = System.nanoTime();
    private static int frames = 0;
    private static int fps = 0;

    public static void render(GuiGraphicsExtractor c, DeltaTracker dt) {
        long now = System.nanoTime();
        frames++;
        if (now - windowStart >= 500_000_000L) {
            fps = (int) (frames * 1_000_000_000L / (now - windowStart));
            frames = 0;
            windowStart = now;
        }

        Minecraft mc = Minecraft.getInstance();
        Config cfg = Config.I;
        if (!cfg.hudOn || mc.player == null) return;
        Font font = mc.font;
        int sw = c.guiWidth();
        boolean song = !LyricsManager.lines.isEmpty();

        int ph = song ? 26 : 16;
        int pw = song ? Math.max(100, Math.min(190, sw - 120)) : Math.min(120, sw - 120);
        int px = (sw - pw) / 2, py = 4;
        Glass.pill(c, px, py, pw, ph, 0.9f);

        if (song) {
            int ax = px + 7, ay = py + (ph - 14) / 2;
            Glass.gradientRounded(c, ax, ay, 14, 14, 4, 0xFFB45CFF, 0xFFD060E8, 0xFFFF5CD0);
            int tx = px + 26;
            int tw = pw - 36;
            String t = font.plainSubstrByWidth(LyricsManager.title, tw);
            c.text(font, Component.literal(t).withStyle(ChatFormatting.BOLD), tx, py + 4, 0xFFFFFFFF, true);
            String sub = LyricsManager.artist + (LyricsManager.isPlaying() ? "" : "  (dijeda)");
            small(c, font, font.plainSubstrByWidth(sub, (int) (tw / 0.75f)), tx, py + 13, 0xFFD8D2F0);
            if (cfg.showProgress) {
                long dur = LyricsManager.durationMs();
                float f = dur > 0 ? Math.min(1f, LyricsManager.rawPosition() / (float) dur) : 0f;
                int by = py + ph - 6;
                Glass.rounded(c, tx, by, tw, 2, 1, Glass.white(60));
                if (f > 0f) Glass.rounded(c, tx, by, Math.max(2, (int) (tw * f)), 2, 1, Glass.white(235));
            }
        } else {
            String s = font.plainSubstrByWidth("Sky Lyrics  /skylyrics", pw - 10);
            c.text(font, s, px + (pw - font.width(s)) / 2, py + 4, 0xFFFFFFFF, true);
        }

        if (cfg.showFps) {
            String f = fps + " fps";
            int fw = font.width(f) + 14;
            int fx = px + pw + 5, fy = py + (ph - 16) / 2;
            Glass.pill(c, fx, fy, fw, 16, 0.9f);
            c.text(font, f, fx + 7, fy + 4, 0xFFFFFFFF, true);
        }

        if (cfg.showCoords) {
            String xyz = mc.player.getBlockX() + "  " + mc.player.getBlockY() + "  " + mc.player.getBlockZ();
            int cw = font.width(xyz) + 14;
            Glass.pill(c, (sw - cw) / 2, py + ph + 3, cw, 14, 0.8f);
            c.text(font, xyz, (sw - cw) / 2 + 7, py + ph + 6, 0xFFFFFFFF, true);
        }
    }

    private static void small(GuiGraphicsExtractor c, Font font, String s, int x, int y, int color) {
        c.pose().pushMatrix();
        c.pose().translate((float) x, (float) y);
        c.pose().scale(0.75f, 0.75f);
        c.text(font, s, 0, 0, color, true);
        c.pose().popMatrix();
    }
}
