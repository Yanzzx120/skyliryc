package dev.skylyrics.ui;

import dev.skylyrics.Config;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.util.Mth;

/** Helper menggambar efek "liquid glass" transparan ala iOS: tint gelap tipis, kilau putih di atas, dan rim light. */
public final class Glass {
    private Glass() {}

    public static int argb(int a, int r, int g, int b) {
        return (cl(a) << 24) | (cl(r) << 16) | (cl(g) << 8) | cl(b);
    }

    private static int cl(int v) {
        return v < 0 ? 0 : Math.min(v, 255);
    }

    public static int white(int a) {
        return argb(a, 255, 255, 255);
    }

    static int inset(int row, int h, int r) {
        int d = Math.min(row, h - 1 - row);
        if (d >= r) return 0;
        double dy = r - d - 0.5;
        return (int) Math.round(r - Math.sqrt(Math.max(0, (double) r * r - dy * dy)));
    }

    public static void rounded(GuiGraphicsExtractor c, int x, int y, int w, int h, int r, int color) {
        if (w <= 0 || h <= 0) return;
        r = Math.max(0, Math.min(r, Math.min(w, h) / 2));
        for (int i = 0; i < r; i++) {
            int in = inset(i, h, r);
            c.fill(x + in, y + i, x + w - in, y + i + 1, color);
            c.fill(x + in, y + h - 1 - i, x + w - in, y + h - i, color);
        }
        c.fill(x, y + r, x + w, y + h - r, color);
    }

    public static int lerpColor(int a, int b, float t) {
        t = Mth.clamp(t, 0f, 1f);
        int aa = (int) (((a >>> 24) & 255) + (((b >>> 24) & 255) - ((a >>> 24) & 255)) * t);
        int rr = (int) (((a >> 16) & 255) + (((b >> 16) & 255) - ((a >> 16) & 255)) * t);
        int gg = (int) (((a >> 8) & 255) + (((b >> 8) & 255) - ((a >> 8) & 255)) * t);
        int bb = (int) ((a & 255) + ((b & 255) - (a & 255)) * t);
        return argb(aa, rr, gg, bb);
    }

    public static void gradientRounded(GuiGraphicsExtractor c, int x, int y, int w, int h, int r, int top, int mid, int bottom) {
        r = Math.max(0, Math.min(r, Math.min(w, h) / 2));
        for (int row = 0; row < h; row++) {
            float f = row / (float) Math.max(1, h - 1);
            int col = f < 0.5f ? lerpColor(top, mid, f * 2f) : lerpColor(mid, bottom, (f - 0.5f) * 2f);
            int in = inset(row, h, r);
            c.fill(x + in, y + row, x + w - in, y + row + 1, col);
        }
    }

    /** Panel kaca: strength s mengalikan kekuatan efek. */
    public static void panel(GuiGraphicsExtractor c, int x, int y, int w, int h, int r, float s) {
        if (w < 4 || h < 4) return;
        r = Math.max(0, Math.min(r, Math.min(w, h) / 2));
        float k = Config.I.glass * s;
        rounded(c, x, y, w, h, r, argb((int) (46 * k), 8, 10, 28));
        for (int row = 0; row < h; row++) {
            float f = row / (float) Math.max(1, h - 1);
            float a = 14f + 34f * Math.max(0f, 1f - f * 2.4f) + 10f * Math.max(0f, (f - 0.88f) / 0.12f);
            int in = inset(row, h, r);
            c.fill(x + in, y + row, x + w - in, y + row + 1, white((int) (a * k)));
        }
        ring(c, x, y, w, h, r, k);
    }

    public static void pill(GuiGraphicsExtractor c, int x, int y, int w, int h, float s) {
        panel(c, x, y, w, h, h / 2, s);
    }

    /** Garis tepi 1px: terang di atas, redup di sisi, agak terang di bawah. */
    public static void ring(GuiGraphicsExtractor c, int x, int y, int w, int h, int r, float k) {
        if (h < 4 || w < 4) return;
        r = Math.max(0, Math.min(r, Math.min(w, h) / 2));
        for (int row = 0; row < h; row++) {
            float f = row / (float) (h - 1);
            float a = f < 0.5f ? Mth.lerp(f * 2f, 200f, 70f) : Mth.lerp((f - 0.5f) * 2f, 70f, 130f);
            int col = white((int) (a * Math.min(1.4f, k)));
            int o = inset(row, h, r);
            if (row == 0 || row == h - 1) {
                c.fill(x + o, y + row, x + w - o, y + row + 1, col);
                continue;
            }
            int b = 1 + inset(row - 1, h - 2, Math.max(0, r - 1));
            if (b <= o) b = o + 1;
            c.fill(x + o, y + row, x + b, y + row + 1, col);
            c.fill(x + w - b, y + row, x + w - o, y + row + 1, col);
        }
    }
}
