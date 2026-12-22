package dev.skylyrics.ui;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.StringArgumentType;
import dev.skylyrics.SkyLyricsClient;
import dev.skylyrics.lyrics.LyricsManager;
import net.fabricmc.fabric.api.client.command.v2.ClientCommands;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.minecraft.network.chat.Component;

public final class Commands {
    private Commands() {}

    public static void register(CommandDispatcher<FabricClientCommandSource> d) {
        d.register(ClientCommands.literal("skylyrics")
                .executes(ctx -> {
                    SkyLyricsClient.openMenu = true;
                    return 1;
                })
                .then(ClientCommands.literal("song")
                        .then(ClientCommands.argument("query", StringArgumentType.greedyString())
                                .executes(ctx -> {
                                    String q = StringArgumentType.getString(ctx, "query");
                                    String[] p = q.split("\\s+-\\s+", 2);
                                    if (p.length < 2) {
                                        ctx.getSource().sendError(Component.literal("Format: /skylyrics song Artis - Judul"));
                                        return 0;
                                    }
                                    LyricsManager.search(p[0].trim(), p[1].trim());
                                    ctx.getSource().sendFeedback(Component.literal("Mencari lirik..."));
                                    return 1;
                                })))
                .then(ClientCommands.literal("play").executes(ctx -> {
                    LyricsManager.play();
                    return 1;
                }))
                .then(ClientCommands.literal("pause").executes(ctx -> {
                    LyricsManager.pause();
                    return 1;
                }))
                .then(ClientCommands.literal("stop").executes(ctx -> {
                    LyricsManager.stop();
                    return 1;
                })));
    }
}
