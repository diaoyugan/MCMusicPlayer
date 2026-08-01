/*
 * SPDX-FileCopyrightText: 2026 diaoyugan (钓鱼竿呀)
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package top.diaoyugan.music_player.client;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.resource.v1.ResourceLoader;
import net.fabricmc.fabric.api.resource.v1.reloader.SimpleReloadListener;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.resources.ResourceManager;
import net.fabricmc.loader.api.FabricLoader;
import org.jspecify.annotations.NonNull;
import top.diaoyugan.music_player.client.audio.SdlMusicPlayer;
import top.diaoyugan.music_player.client.command.MusicPlayerCommands;
import top.diaoyugan.music_player.client.config.MusicPlayerConfig;

public final class MusicPlayerClient implements ClientModInitializer {

    private static final MusicPlayerConfig CONFIG = new MusicPlayerConfig(
            FabricLoader.getInstance().getConfigDir().resolve("music_player")
    );
    private static final SdlMusicPlayer PLAYER = new SdlMusicPlayer(CONFIG);

    public static SdlMusicPlayer player() {
        return PLAYER;
    }

    public static MusicPlayerConfig config() {
        return CONFIG;
    }
    @Override
    public void onInitializeClient() {
        MusicPlayerCommands.register(PLAYER, CONFIG);
        ResourceLoader.get(PackType.CLIENT_RESOURCES).registerReloadListener(
                Identifier.fromNamespaceAndPath("music_player", "albums"),
                new SimpleReloadListener<ResourceManager>() {
                    @Override
                    protected @NonNull ResourceManager prepare(@NonNull SharedState state) {
                        return state.resourceManager();
                    }

                    @Override
                    protected void apply(@NonNull ResourceManager manager, @NonNull SharedState state) {
                        PLAYER.refreshPlaylist(manager);
                    }
                }
        );
        ClientLifecycleEvents.CLIENT_STARTED.register(PLAYER::initialize);
        ClientLifecycleEvents.CLIENT_STOPPING.register(client -> PLAYER.close());

        // The SDL player replaces Minecraft's background-music scheduler. Other
        // sounds (blocks, mobs, UI, records, etc.) continue through SoundEngine.
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            if (PLAYER.isRunning()) {
                client.getMusicManager().stopPlaying();
            }
        });
    }

}
