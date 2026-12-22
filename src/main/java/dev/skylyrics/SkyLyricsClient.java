package dev.skylyrics;

import com.mojang.blaze3d.platform.InputConstants;
import dev.skylyrics.lyrics.LyricsHud;
import dev.skylyrics.lyrics.LyricsManager;
import dev.skylyrics.sky.SkyDome;
import dev.skylyrics.ui.Commands;
import dev.skylyrics.ui.Hud;
import dev.skylyrics.ui.SkyMenuScreen;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.minecraft.client.KeyMapping;
import net.minecraft.resources.Identifier;

public class SkyLyricsClient implements ClientModInitializer {
    public static KeyMapping menuKey;
    public static volatile boolean openMenu = false;

    @Override
    public void onInitializeClient() {
        Config.load();

        KeyMapping.Category category = KeyMapping.Category.register(Identifier.fromNamespaceAndPath("skylyrics", "main"));
        menuKey = KeyMappingHelper.registerKeyMapping(new KeyMapping(
                "key.skylyrics.menu", InputConstants.Type.KEYBOARD, InputConstants.KEY_RSHIFT, category));

        // Langit custom (digambar sekali per frame setelah terrain translucent)
        LevelRenderEvents.AFTER_TRANSLUCENT_TERRAIN.register(ctx -> SkyDome.render(ctx.poseStack()));
        ClientLifecycleEvents.CLIENT_STOPPING.register(client -> SkyDome.close());

        // Lirik melayang + HUD kaca
        HudElementRegistry.attachElementBefore(VanillaHudElements.CHAT,
                Identifier.fromNamespaceAndPath("skylyrics", "hud"),
                (graphics, deltaTracker) -> {
                    LyricsHud.render(graphics, deltaTracker);
                    Hud.render(graphics, deltaTracker);
                });

        ClientTickEvents.END_CLIENT_TICK.register(mc -> {
            while (menuKey.consumeClick()) openMenu = true;
            if (openMenu && mc.player != null) {
                openMenu = false;
                mc.gui.setScreen(new SkyMenuScreen());
            }
            LyricsManager.tick();
        });

        ClientCommandRegistrationCallback.EVENT.register((dispatcher, buildContext) -> Commands.register(dispatcher));
    }
}
