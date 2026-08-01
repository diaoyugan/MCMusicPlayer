/*
 * SPDX-FileCopyrightText: 2026 diaoyugan (钓鱼竿呀)
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package top.diaoyugan.music_player.client.command;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import top.diaoyugan.music_player.client.audio.PlaybackMode;
import top.diaoyugan.music_player.client.audio.SdlMusicPlayer;
import top.diaoyugan.music_player.client.config.MusicPlayerConfig;
import top.diaoyugan.music_player.client.library.MusicTrack;

import java.lang.reflect.Constructor;
import java.util.List;
import java.util.Locale;

import static net.fabricmc.fabric.api.client.command.v2.ClientCommands.argument;
import static net.fabricmc.fabric.api.client.command.v2.ClientCommands.literal;

/** Client-only command surface that remains available without EnchantedUI or ModMenu. */
public final class MusicPlayerCommands {

    private MusicPlayerCommands() {
    }

    public static void register(SdlMusicPlayer player, MusicPlayerConfig config) {
        ClientCommandRegistrationCallback.EVENT.register((dispatcher, registryAccess) -> {
            dispatcher.register(command("musicplayer", player, config));
            dispatcher.register(command("mp", player, config));
        });
    }

    private static LiteralArgumentBuilder<FabricClientCommandSource> command(
            String name, SdlMusicPlayer player, MusicPlayerConfig config
    ) {
        LiteralArgumentBuilder<FabricClientCommandSource> root = literal(name)
                .executes(context -> status(context.getSource(), player));

        root.then(literal("status").executes(context -> status(context.getSource(), player)));
        root.then(literal("play")
                .executes(context -> {
                    player.setPlaybackQueue(player.playlist());
                    player.playFirstOrTogglePause();
                    return ok(context.getSource(), "Playback toggled");
                })
                .then(argument("track", StringArgumentType.greedyString()).executes(context ->
                        playTrack(context.getSource(), player, StringArgumentType.getString(context, "track")))));
        root.then(literal("pause").executes(context -> {
            player.pause();
            return ok(context.getSource(), "Playback paused");
        }));
        root.then(literal("resume").executes(context -> {
            if (!player.isRunning()) {
                player.playFirstOrTogglePause();
            } else {
                player.resume();
            }
            return ok(context.getSource(), "Playback resumed");
        }));
        root.then(literal("stop").executes(context -> {
            player.stop();
            return ok(context.getSource(), "Playback stopped");
        }));
        root.then(literal("next").executes(context -> {
            player.next();
            return ok(context.getSource(), "Skipped to next track");
        }));
        root.then(literal("previous").executes(context -> {
            player.previous();
            return ok(context.getSource(), "Skipped to previous track");
        }));
        root.then(literal("volume")
                .executes(context -> ok(context.getSource(), "Volume: " + player.volumePercent() + "%"))
                .then(argument("percent", IntegerArgumentType.integer(0, 100)).executes(context -> {
                    int volume = IntegerArgumentType.getInteger(context, "percent");
                    player.setVolumePercent(volume);
                    return ok(context.getSource(), "Volume set to " + volume + "% (saved)");
                })));

        LiteralArgumentBuilder<FabricClientCommandSource> mode = literal("mode")
                .executes(context -> ok(context.getSource(), "Playback mode: " + player.playbackMode().name()));
        for (PlaybackMode value : PlaybackMode.values()) {
            mode.then(literal(value.name().toLowerCase(Locale.ROOT)).executes(context -> {
                player.setPlaybackMode(value);
                return ok(context.getSource(), "Playback mode set to " + value.name() + " (saved)");
            }));
        }
        root.then(mode);

        root.then(literal("reload").executes(context -> {
            player.refreshPlaylist();
            return ok(context.getSource(), "Music library reloaded: " + player.playlist().size() + " tracks");
        }));
        root.then(literal("list").executes(context -> listTracks(context.getSource(), player)));
        root.then(literal("playlist")
                .executes(context -> listPlaylists(context.getSource(), config))
                .then(literal("play")
                        .then(argument("name", StringArgumentType.greedyString()).executes(context ->
                                playPlaylist(context.getSource(), player, config,
                                        StringArgumentType.getString(context, "name"))))));

        if (FabricLoader.getInstance().isModLoaded("enchanted_ui")) {
            root.then(literal("open").executes(context -> openUi(context.getSource())));
        }
        return root;
    }

    private static int status(FabricClientCommandSource source, SdlMusicPlayer player) {
        String state = !player.isRunning() ? "stopped" : player.isPaused() ? "paused" : "playing";
        String track = player.currentTrack() == null ? "none" : player.currentTrack().displayName().getString();
        return ok(source, "Music Player: " + state + " | " + track + " | "
                + player.volumePercent() + "% | " + player.playbackMode().name());
    }

    private static int playTrack(FabricClientCommandSource source, SdlMusicPlayer player, String query) {
        MusicTrack found = findTrack(player.playlist(), query);
        if (found == null) {
            return error(source, "No track matched: " + query);
        }
        player.setPlaybackQueue(player.playlist());
        player.play(found);
        return ok(source, "Playing: " + found.displayName().getString());
    }

    private static MusicTrack findTrack(List<MusicTrack> tracks, String query) {
        String needle = query.strip().toLowerCase(Locale.ROOT);
        MusicTrack partial = null;
        for (MusicTrack track : tracks) {
            String title = track.title().getString().toLowerCase(Locale.ROOT);
            String display = track.displayName().getString().toLowerCase(Locale.ROOT);
            String id = track.id().toString().toLowerCase(Locale.ROOT);
            if (title.equals(needle) || display.equals(needle) || id.equals(needle)) {
                return track;
            }
            if (partial == null && (title.contains(needle) || display.contains(needle)
                    || track.album().getString().toLowerCase(Locale.ROOT).contains(needle) || id.contains(needle))) {
                partial = track;
            }
        }
        return partial;
    }

    private static int listTracks(FabricClientCommandSource source, SdlMusicPlayer player) {
        List<MusicTrack> tracks = player.playlist();
        source.sendFeedback(Component.literal("Music library: " + tracks.size() + " tracks"));
        tracks.stream().limit(20).forEach(track ->
                source.sendFeedback(Component.literal("- " + track.displayName().getString()
                        + " [" + track.album().getString() + "]")));
        if (tracks.size() > 20) {
            source.sendFeedback(Component.literal("… and " + (tracks.size() - 20) + " more; use /mp play <name>"));
        }
        return tracks.size();
    }

    private static int listPlaylists(FabricClientCommandSource source, MusicPlayerConfig config) {
        List<MusicPlayerConfig.UserPlaylist> playlists = config.playlists();
        source.sendFeedback(Component.literal("User playlists: " + playlists.size()));
        playlists.forEach(playlist -> source.sendFeedback(Component.literal(
                "- " + playlist.name() + " (" + playlist.tracks().size() + " tracks)"
        )));
        return playlists.size();
    }

    private static int playPlaylist(
            FabricClientCommandSource source, SdlMusicPlayer player, MusicPlayerConfig config, String name
    ) {
        MusicPlayerConfig.UserPlaylist selected = config.playlists().stream()
                .filter(value -> value.name().equalsIgnoreCase(name.strip()) || value.id().equals(name.strip()))
                .findFirst().orElse(null);
        if (selected == null) {
            return error(source, "Unknown playlist: " + name);
        }
        List<MusicTrack> tracks = player.playlist().stream()
                .filter(track -> selected.tracks().contains(track.id().toString())).toList();
        if (tracks.isEmpty()) {
            return error(source, "Playlist has no currently available tracks: " + selected.name());
        }
        player.setPlaybackQueue(tracks);
        player.play(tracks.getFirst());
        return ok(source, "Playing playlist: " + selected.name() + " (" + tracks.size() + " tracks)");
    }

    private static int openUi(FabricClientCommandSource source) {
        try {
            Class<?> type = Class.forName("top.diaoyugan.music_player.client.ui.MusicPlayerScreen");
            Constructor<?> constructor = type.getConstructor(Screen.class);
            source.getClient().setScreenAndShow((Screen) constructor.newInstance(source.getClient().gui.screen()));
            return 1;
        } catch (ReflectiveOperationException | LinkageError exception) {
            return error(source, "EnchantedUI player screen is unavailable: " + exception.getClass().getSimpleName());
        }
    }

    private static int ok(FabricClientCommandSource source, String message) {
        source.sendFeedback(Component.literal(message));
        return 1;
    }

    private static int error(FabricClientCommandSource source, String message) {
        source.sendError(Component.literal(message));
        return 0;
    }
}
