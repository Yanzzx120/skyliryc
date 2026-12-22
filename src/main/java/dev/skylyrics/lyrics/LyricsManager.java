package dev.skylyrics.lyrics;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.skylyrics.Config;

import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Menyimpan lirik bersinkron (LRC) dan jam putar internal. Lirik diambil dari LRCLIB. */
public final class LyricsManager {
    public record Line(long ms, String text) {}

    private static final Pattern TS = Pattern.compile("\\[(\\d{1,3}):(\\d{2})(?:[.:](\\d{1,3}))?]");

    public static volatile List<Line> lines = List.of();
    public static volatile String title = "";
    public static volatile String artist = "";
    public static volatile String status = "Belum ada lagu. Buka tab Lyrics.";
    private static volatile long durationMs = 0;

    private static boolean playing = false;
    private static long baseMs = 0;
    private static long startNano = 0;

    private LyricsManager() {}

    public static synchronized boolean isPlaying() { return playing; }

    public static boolean isActive() { return isPlaying() && !lines.isEmpty(); }

    public static long durationMs() { return durationMs; }

    public static synchronized long rawPosition() {
        return playing ? baseMs + (System.nanoTime() - startNano) / 1_000_000L : baseMs;
    }

    public static synchronized void play() {
        if (lines.isEmpty() || playing) return;
        startNano = System.nanoTime();
        playing = true;
        status = "Memutar: " + title;
    }

    public static synchronized void pause() {
        if (!playing) return;
        baseMs = rawPosition();
        playing = false;
        status = "Dijeda";
    }

    public static synchronized void stop() {
        playing = false;
        baseMs = 0;
        if (!lines.isEmpty()) status = "Siap: " + title + ". Tekan Play bersamaan dengan lagumu.";
    }

    public static synchronized void seek(long ms) {
        baseMs = Math.max(0, ms);
        startNano = System.nanoTime();
    }

    public static void tick() {
        List<Line> l = lines;
        if (!isPlaying() || l.isEmpty()) return;
        long pos = rawPosition();
        long end = Math.max(l.get(l.size() - 1).ms() + 8000, durationMs + 2000);
        if (pos > end) {
            stop();
            status = "Selesai";
        }
    }

    public static int currentIndex() {
        List<Line> l = lines;
        if (l.isEmpty()) return -1;
        long t = rawPosition() + Config.I.offsetMs;
        int idx = -1;
        for (int i = 0; i < l.size(); i++) {
            if (l.get(i).ms() <= t) idx = i;
            else break;
        }
        return idx;
    }

    public static void search(String artistName, String trackName) {
        if (trackName == null || trackName.isBlank()) {
            status = "Isi judul lagu dulu.";
            return;
        }
        status = "Mencari lirik...";
        Thread t = new Thread(() -> {
            try {
                JsonObject hit = fetchBest(artistName == null ? "" : artistName.trim(), trackName.trim());
                if (hit == null) {
                    status = "Lirik bersinkron tidak ditemukan.";
                    return;
                }
                String synced = hit.get("syncedLyrics").getAsString();
                List<Line> parsed = parse(synced);
                if (parsed.isEmpty()) {
                    status = "Lirik kosong / tidak bersinkron.";
                    return;
                }
                synchronized (LyricsManager.class) {
                    playing = false;
                    baseMs = 0;
                }
                title = str(hit, "trackName", trackName);
                artist = str(hit, "artistName", artistName);
                durationMs = hit.has("duration") && !hit.get("duration").isJsonNull()
                        ? (long) (hit.get("duration").getAsDouble() * 1000) : 0;
                lines = parsed;
                status = "Siap: " + title + ". Tekan Play bersamaan dengan lagumu.";
            } catch (Exception e) {
                status = "Gagal: " + e.getClass().getSimpleName();
            }
        }, "SkyLyrics-Fetch");
        t.setDaemon(true);
        t.start();
    }

    private static String str(JsonObject o, String k, String def) {
        return o.has(k) && !o.get(k).isJsonNull() ? o.get(k).getAsString() : def;
    }

    private static JsonObject fetchBest(String artistName, String trackName) throws Exception {
        String enc = "track_name=" + URLEncoder.encode(trackName, StandardCharsets.UTF_8)
                + (artistName.isEmpty() ? "" : "&artist_name=" + URLEncoder.encode(artistName, StandardCharsets.UTF_8));
        try {
            String body = http("https://lrclib.net/api/get?" + enc);
            JsonObject o = JsonParser.parseString(body).getAsJsonObject();
            if (hasSynced(o)) return o;
        } catch (Exception ignored) {
        }
        String body = http("https://lrclib.net/api/search?" + enc);
        JsonElement el = JsonParser.parseString(body);
        if (el.isJsonArray()) {
            JsonArray arr = el.getAsJsonArray();
            for (JsonElement e : arr) {
                JsonObject o = e.getAsJsonObject();
                if (hasSynced(o)) return o;
            }
        }
        return null;
    }

    private static boolean hasSynced(JsonObject o) {
        return o.has("syncedLyrics") && !o.get("syncedLyrics").isJsonNull()
                && !o.get("syncedLyrics").getAsString().isBlank();
    }

    private static String http(String url) throws Exception {
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
        c.setRequestProperty("User-Agent", "SkyLyrics/1.0 (Minecraft Fabric mod)");
        c.setConnectTimeout(8000);
        c.setReadTimeout(12000);
        if (c.getResponseCode() != 200) throw new IllegalStateException("HTTP " + c.getResponseCode());
        try (InputStream in = c.getInputStream()) {
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    public static List<Line> parse(String lrc) {
        List<Line> out = new ArrayList<>();
        for (String raw : lrc.split("\\r?\\n")) {
            Matcher m = TS.matcher(raw);
            List<Long> stamps = new ArrayList<>();
            int end = 0;
            while (m.find() && m.start() == end) {
                long min = Long.parseLong(m.group(1));
                long sec = Long.parseLong(m.group(2));
                String f = m.group(3);
                long frac = 0;
                if (f != null) {
                    frac = Long.parseLong(f) * (f.length() == 1 ? 100 : f.length() == 2 ? 10 : 1);
                }
                stamps.add(min * 60_000 + sec * 1000 + frac);
                end = m.end();
            }
            if (stamps.isEmpty()) continue;
            String text = raw.substring(end).trim();
            for (long s : stamps) out.add(new Line(s, text));
        }
        out.sort(Comparator.comparingLong(Line::ms));
        return out;
    }
}
