package dev.skylyrics.ui;

import dev.skylyrics.Config;
import dev.skylyrics.lyrics.LyricsManager;
import dev.skylyrics.sky.SkyDome;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;

import java.util.ArrayList;
import java.util.List;
import java.util.function.DoubleConsumer;
import java.util.function.Consumer;

/** Menu liquid-glass: Overview, Skies, Lyrics, HUD, Settings. */
public class SkyMenuScreen extends Screen {
    private enum Tab {
        OVERVIEW("Overview"), SKIES("Skies"), LYRICS("Lyrics"), HUD("HUD"), SETTINGS("Settings");
        final String label;

        Tab(String l) { label = l; }
    }

    private static final class Hit {
        final int x, y, w, h;
        final Runnable click;
        final DoubleConsumer drag;

        Hit(int x, int y, int w, int h, Runnable click, DoubleConsumer drag) {
            this.x = x;
            this.y = y;
            this.w = w;
            this.h = h;
            this.click = click;
            this.drag = drag;
        }

        boolean in(double px, double py) {
            return px >= x && px < x + w && py >= y && py < y + h;
        }
    }

    private static Tab tab = Tab.OVERVIEW;
    private static String lastArtist = "";
    private static String lastTitle = "";

    private final List<Hit> hits = new ArrayList<>();
    private Hit dragging;
    private int mx, my;
    private EditBox artistField, titleField;
    private EditBox typing; // field yang sedang diisi lewat keyboard mod

    public SkyMenuScreen() {
        super(Component.literal("Sky Lyrics"));
    }

    @Override
    protected void init() {
        artistField = new EditBox(font, 0, 0, 100, 12, Component.literal("Artist"));
        titleField = new EditBox(font, 0, 0, 100, 12, Component.literal("Title"));
        for (EditBox f : new EditBox[]{artistField, titleField}) {
            f.setBordered(false);
            f.setMaxLength(60);
            addWidget(f);
        }
        artistField.setValue(lastArtist);
        titleField.setValue(lastTitle);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void onClose() {
        lastArtist = artistField.getValue();
        lastTitle = titleField.getValue();
        Config.save();
        super.onClose();
    }

    // ------------------------------------------------------------------ render
    @Override
    public void extractRenderState(GuiGraphicsExtractor c, int mouseX, int mouseY, float delta) {
        mx = mouseX;
        my = mouseY;
        hits.clear();
        extractBackground(c, mouseX, mouseY, delta);

        int pw = Math.min(width - 16, 430), ph = Math.min(height - 12, 250);
        int px = (width - pw) / 2, py = (height - ph) / 2;
        Glass.panel(c, px, py, pw, ph, 14, 1.0f);

        int sw = 88;
        c.text(font, Component.literal("Sky Lyrics").withStyle(ChatFormatting.BOLD), px + 12, py + 11, 0xFFFFFFFF, true);
        int ty = py + 28;
        for (Tab t : Tab.values()) {
            final Tab tt = t;
            button(c, px + 8, ty, sw - 8, 18, t.label, t == tab, () -> {
                tab = tt;
                setFocused(null);
                artistField.setFocused(false);
                titleField.setFocused(false);
            });
            ty += 21;
        }

        int cx = px + sw + 12, cy = py + 12, cw = pw - sw - 24, ch = ph - 24;
        artistField.visible = false;
        titleField.visible = false;

        if (typing != null) {
            hits.clear(); // tab samping dinonaktifkan selama mengetik
            keyboard(c, px, py, pw, ph);
            return;
        }

        if (tab == Tab.OVERVIEW) overview(c, cx, cy, cw);
        else if (tab == Tab.SKIES) skies(c, cx, cy, cw, ch);
        else if (tab == Tab.LYRICS) lyrics(c, cx, cy, cw, delta);
        else if (tab == Tab.HUD) hudTab(c, cx, cy, cw);
        else settings(c, cx, cy, cw);
    }

    private void overview(GuiGraphicsExtractor c, int x, int y, int w) {
        Config cfg = Config.I;
        c.text(font, Component.literal("Overview").withStyle(ChatFormatting.BOLD), x, y, 0xFFFFFFFF, true);
        y += 14;
        String now = LyricsManager.lines.isEmpty() ? "Belum ada lagu" : LyricsManager.title + " - " + LyricsManager.artist;
        c.text(font, font.plainSubstrByWidth(now, w), x, y, 0xFFCFC8FF, true);
        y += 16;
        toggle(c, x, y, w, "Custom sky", cfg.skyOn, () -> cfg.skyOn = !cfg.skyOn);
        y += 18;
        toggle(c, x, y, w, "Lirik di langit", cfg.lyricsOn, () -> cfg.lyricsOn = !cfg.lyricsOn);
        y += 18;
        toggle(c, x, y, w, "HUD kaca", cfg.hudOn, () -> cfg.hudOn = !cfg.hudOn);
        y += 24;
        wrap(c, "Putar lagu di Spotify/YouTube, buka tab Lyrics, cari lagunya, lalu tekan Play bersamaan dengan lagumu.",
                x, y, w, 0xFFB8B2D8);
    }

    private void skies(GuiGraphicsExtractor c, int x, int y, int w, int h) {
        Config cfg = Config.I;
        c.text(font, Component.literal("Skies").withStyle(ChatFormatting.BOLD), x, y, 0xFFFFFFFF, true);
        toggle(c, x + w - 110, y - 1, 110, "Custom sky", cfg.skyOn, () -> cfg.skyOn = !cfg.skyOn);
        int gy = y + 20, gap = 6;
        int cardW = (w - gap * 3) / 4;
        int cardH = Math.max(30, Math.min(64, (h - 20 - gap) / 2));
        for (int i = 0; i < SkyDome.PRESETS.length; i++) {
            final int idx = i;
            SkyDome.Preset p = SkyDome.PRESETS[i];
            int cx = x + (i % 4) * (cardW + gap);
            int cy = gy + (i / 4) * (cardH + gap);
            Glass.gradientRounded(c, cx, cy, cardW, cardH, 7,
                    0xFF000000 | p.zenith(), 0xFF000000 | p.mid(), 0xFF000000 | p.horizon());
            boolean sel = cfg.skyPreset == i;
            boolean hov = mx >= cx && mx < cx + cardW && my >= cy && my < cy + cardH;
            Glass.ring(c, cx, cy, cardW, cardH, 7, sel ? 1.4f : (hov ? 1.0f : 0.5f));
            if (sel) Glass.ring(c, cx - 1, cy - 1, cardW + 2, cardH + 2, 8, 1.2f);
            c.text(font, font.plainSubstrByWidth(p.name(), cardW - 8), cx + 5, cy + cardH - 12, 0xFFFFFFFF, true);
            hits.add(new Hit(cx, cy, cardW, cardH, () -> {
                cfg.skyPreset = idx;
                cfg.skyOn = true;
            }, null));
        }
    }

    private void lyrics(GuiGraphicsExtractor c, int x, int y, int w, float delta) {
        Config cfg = Config.I;
        int half = (w - 6) / 2;
        c.text(font, "Artist", x, y, 0xFFB8B2D8, true);
        c.text(font, "Title", x + half + 6, y, 0xFFB8B2D8, true);
        y += 11;
        Glass.panel(c, x, y, half, 16, 6, 0.6f);
        Glass.panel(c, x + half + 6, y, half, 16, 6, 0.6f);
        artistField.setX(x + 6);
        artistField.setY(y + 4);
        artistField.setWidth(half - 12);
        titleField.setX(x + half + 12);
        titleField.setY(y + 4);
        titleField.setWidth(half - 12);
        artistField.visible = true;
        titleField.visible = true;
        hits.add(new Hit(x, y, half, 16, () -> openKeyboard(artistField), null));
        hits.add(new Hit(x + half + 6, y, half, 16, () -> openKeyboard(titleField), null));
        y += 21;

        int bw = (w - 12) / 3;
        button(c, x, y, bw, 18, "Cari", false, this::doSearch);
        button(c, x + bw + 6, y, bw, 18, LyricsManager.isPlaying() ? "Pause" : "Play", false,
                () -> { if (LyricsManager.isPlaying()) LyricsManager.pause(); else LyricsManager.play(); });
        button(c, x + 2 * (bw + 6), y, bw, 18, "Stop", false, LyricsManager::stop);
        y += 23;

        c.text(font, font.plainSubstrByWidth(LyricsManager.status, w), x, y, 0xFFCFC8FF, true);
        y += 14;

        String off = String.format("Offset: %+.1fs", cfg.offsetMs / 1000f);
        c.text(font, off, x, y + 5, 0xFFFFFFFF, true);
        int ow = 34;
        button(c, x + w - ow * 2 - 6, y, ow, 16, "-0.5", false, () -> cfg.offsetMs -= 500);
        button(c, x + w - ow, y, ow, 16, "+0.5", false, () -> cfg.offsetMs += 500);
        y += 21;

        toggle(c, x, y, w, "Lirik di langit", cfg.lyricsOn, () -> cfg.lyricsOn = !cfg.lyricsOn);
        y += 18;

        c.text(font, "Warna", x, y + 2, 0xFFFFFFFF, true);
        for (int i = 0; i < Config.PALETTE.length; i++) {
            final int idx = i;
            int sx = x + w - (Config.PALETTE.length - i) * 16;
            Glass.rounded(c, sx, y, 12, 12, 6, 0xFF000000 | Config.PALETTE[i]);
            if (cfg.lyricColor == i) Glass.ring(c, sx - 2, y - 2, 16, 16, 8, 1.4f);
            hits.add(new Hit(sx - 2, y - 2, 16, 16, () -> cfg.lyricColor = idx, null));
        }

        artistField.extractRenderState(c, mx, my, delta);
        titleField.extractRenderState(c, mx, my, delta);
    }

    private void hudTab(GuiGraphicsExtractor c, int x, int y, int w) {
        Config cfg = Config.I;
        c.text(font, Component.literal("HUD").withStyle(ChatFormatting.BOLD), x, y, 0xFFFFFFFF, true);
        y += 18;
        toggle(c, x, y, w, "HUD kaca aktif", cfg.hudOn, () -> cfg.hudOn = !cfg.hudOn);
        y += 18;
        toggle(c, x, y, w, "Pill FPS", cfg.showFps, () -> cfg.showFps = !cfg.showFps);
        y += 18;
        toggle(c, x, y, w, "Progress lagu", cfg.showProgress, () -> cfg.showProgress = !cfg.showProgress);
        y += 18;
        toggle(c, x, y, w, "Pill koordinat", cfg.showCoords, () -> cfg.showCoords = !cfg.showCoords);
    }

    private void settings(GuiGraphicsExtractor c, int x, int y, int w) {
        Config cfg = Config.I;
        c.text(font, Component.literal("Settings").withStyle(ChatFormatting.BOLD), x, y, 0xFFFFFFFF, true);
        y += 16;
        slider(c, x, y, w, "Glass", cfg.glass, 0.5f, 1.6f, v -> cfg.glass = v);
        y += 25;
        slider(c, x, y, w, "Ukuran lirik", cfg.lyricScale, 0.6f, 2.0f, v -> cfg.lyricScale = v);
        y += 25;
        slider(c, x, y, w, "Tinggi lirik", cfg.lyricHeight, 12f, 55f, v -> cfg.lyricHeight = v);
        y += 27;
        button(c, x, y, 90, 18, "Reset", false, () -> {
            Config.I = new Config();
        });
    }

    // ------------------------------------------------------------------ keyboard
    private void openKeyboard(EditBox field) {
        typing = field;
        field.visible = true;
        setFocused(field);
        field.setFocused(true);
    }

    private void keyboard(GuiGraphicsExtractor c, int px, int py, int pw, int ph) {
        Glass.panel(c, px, py, pw, ph, 14, 1.6f);
        String name = typing == artistField ? "Artist" : "Title";
        c.text(font, name + ": " + typing.getValue() + "_", px + 10, py + 10, 0xFFFFFFFF, true);
        String[] rows = {"1234567890", "qwertyuiop", "asdfghjkl", "zxcvbnm'-."};
        int gap = 3;
        int kw = (pw - 16 - gap * 9) / 10;
        int kh = Math.max(14, Math.min(28, (ph - 30 - gap * 5) / 5));
        int y = py + 26;
        for (String row : rows) {
            int x = px + (pw - (row.length() * (kw + gap) - gap)) / 2;
            for (char ch : row.toCharArray()) {
                String key = String.valueOf(ch);
                button(c, x, y, kw, kh, key, false, () -> typing.setValue(typing.getValue() + key));
                x += kw + gap;
            }
            y += kh + gap;
        }
        int bw = (pw - 16 - gap * 2) / 3;
        button(c, px + 8, y, bw, kh, "Spasi", false, () -> typing.setValue(typing.getValue() + " "));
        button(c, px + 8 + bw + gap, y, bw, kh, "Hapus", false, () -> {
            String v = typing.getValue();
            if (!v.isEmpty()) typing.setValue(v.substring(0, v.length() - 1));
        });
        button(c, px + 8 + 2 * (bw + gap), y, bw, kh, "Selesai", true, () -> {
            typing.setFocused(false);
            setFocused(null);
            typing = null;
        });
    }

    // ------------------------------------------------------------------ actions
    private void doSearch() {
        lastArtist = artistField.getValue();
        lastTitle = titleField.getValue();
        LyricsManager.search(lastArtist, lastTitle);
    }

    // ------------------------------------------------------------------ widgets
    private void button(GuiGraphicsExtractor c, int x, int y, int w, int h, String label, boolean active, Runnable r) {
        boolean hov = mx >= x && mx < x + w && my >= y && my < y + h;
        int rad = Math.min(7, h / 2);
        Glass.panel(c, x, y, w, h, rad, active ? 1.6f : 0.6f);
        if (hov) Glass.rounded(c, x + 1, y + 1, w - 2, h - 2, Math.max(0, rad - 1), Glass.white(26));
        if (active) Glass.rounded(c, x + 1, y + 1, w - 2, h - 2, Math.max(0, rad - 1), Glass.white(34));
        int tw = font.width(label);
        c.text(font, label, x + (w - tw) / 2, y + (h - 8) / 2 + 1, 0xFFFFFFFF, true);
        hits.add(new Hit(x, y, w, h, r, null));
    }

    private void toggle(GuiGraphicsExtractor c, int x, int y, int w, String label, boolean on, Runnable flip) {
        c.text(font, label, x, y + 3, 0xFFFFFFFF, true);
        int sx = x + w - 26;
        Glass.rounded(c, sx, y, 26, 13, 6, on ? Glass.argb(215, 52, 199, 89) : Glass.white(70));
        Glass.ring(c, sx, y, 26, 13, 6, 0.6f);
        int kx = on ? sx + 26 - 12 : sx + 1;
        Glass.rounded(c, kx, y + 1, 11, 11, 5, 0xFFFFFFFF);
        hits.add(new Hit(x, y - 2, w, 17, flip, null));
    }

    private void slider(GuiGraphicsExtractor c, int x, int y, int w, String label, float v, float min, float max, Consumer<Float> set) {
        c.text(font, label + ": " + String.format("%.2f", v), x, y, 0xFFFFFFFF, true);
        int ty = y + 11;
        Glass.rounded(c, x, ty + 2, w, 4, 2, Glass.white(60));
        float f = Mth.clamp((v - min) / (max - min), 0f, 1f);
        int kx = x + (int) (f * (w - 8));
        Glass.rounded(c, x, ty + 2, Math.max(4, kx - x + 4), 4, 2, Glass.white(170));
        Glass.rounded(c, kx, ty, 8, 8, 4, 0xFFFFFFFF);
        final int fx = x, fw = w;
        hits.add(new Hit(x, ty - 3, w, 14, null, mxv -> {
            float nf = Mth.clamp((float) ((mxv - fx - 4) / (fw - 8)), 0f, 1f);
            set.accept(min + nf * (max - min));
        }));
    }

    private int wrap(GuiGraphicsExtractor c, String s, int x, int y, int w, int color) {
        StringBuilder line = new StringBuilder();
        for (String word : s.split(" ")) {
            String next = line.length() == 0 ? word : line + " " + word;
            if (font.width(next) > w && line.length() > 0) {
                c.text(font, line.toString(), x, y, color, true);
                y += 10;
                line = new StringBuilder(word);
            } else {
                line = new StringBuilder(next);
            }
        }
        if (line.length() > 0) c.text(font, line.toString(), x, y, color, true);
        return y + 10;
    }

    // ------------------------------------------------------------------ input
    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        double x = event.x(), y = event.y();
        for (int i = hits.size() - 1; i >= 0; i--) {
            Hit h = hits.get(i);
            if (h.in(x, y)) {
                if (h.click != null) h.click.run();
                if (h.drag != null) {
                    dragging = h;
                    h.drag.accept(x);
                }
                return true;
            }
        }
        return super.mouseClicked(event, doubleClick);
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
        if (dragging != null && dragging.drag != null) {
            dragging.drag.accept(event.x());
            return true;
        }
        return super.mouseDragged(event, dx, dy);
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        if (dragging != null) {
            dragging = null;
            Config.save();
        }
        return super.mouseReleased(event);
    }
}
