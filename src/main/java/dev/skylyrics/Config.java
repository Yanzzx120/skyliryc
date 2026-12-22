package dev.skylyrics;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.fabricmc.loader.api.FabricLoader;

import java.nio.file.Files;
import java.nio.file.Path;

public final class Config {
    public static final int[] PALETTE = {0xFFFFFF, 0xFFC8F0, 0xCDB4FF, 0xA8EEFF, 0xFFE08A};

    public boolean skyOn = true;
    public boolean hudOn = true;
    public boolean showFps = true;
    public boolean showProgress = true;
    public boolean showCoords = false;
    public boolean lyricsOn = true;
    public int skyPreset = 1;
    public int lyricColor = 2;
    public float lyricScale = 1f;
    public float lyricHeight = 28f;
    public float glass = 1f;
    public long offsetMs = 0;

    public static Config I = new Config();
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    private static Path path() {
        return FabricLoader.getInstance().getConfigDir().resolve("skylyrics.json");
    }

    public static void load() {
        try {
            Path p = path();
            if (Files.exists(p)) {
                Config c = GSON.fromJson(Files.readString(p), Config.class);
                if (c != null) I = c;
            }
        } catch (Exception ignored) {
        }
    }

    public static void save() {
        try {
            Files.writeString(path(), GSON.toJson(I));
        } catch (Exception ignored) {
        }
    }
}
