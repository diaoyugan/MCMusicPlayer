/*
 * SPDX-FileCopyrightText: 2026 diaoyugan (钓鱼竿呀)
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package top.diaoyugan.music_player.client.ui;

import net.minecraft.network.chat.Component;
import top.diaoyugan.enchanted_ui.api.client.gui.music.UIMusicPlaylist;
import top.diaoyugan.enchanted_ui.api.client.gui.music.UIMusicPlaylistController;
import top.diaoyugan.enchanted_ui.api.client.gui.music.UIMusicTrack;
import top.diaoyugan.enchanted_ui.api.client.gui.state.UIBinding;
import top.diaoyugan.enchanted_ui.api.client.gui.state.UIState;
import top.diaoyugan.music_player.client.config.MusicPlayerConfig;

import java.util.List;
import java.util.Set;

/** Adapts the dependency-free persistent playlist model to EnchantedUI. */
final class MusicPlaylistControllerAdapter implements UIMusicPlaylistController {

    private final MusicPlayerConfig config;
    private final List<UIMusicTrack> allTracks;
    private final UIState<List<UIMusicPlaylist>> playlists = UIState.of(List.of());
    private final UIState<UIMusicPlaylist> selected = UIState.of(null);
    private final UIState<List<UIMusicTrack>> selectedTracks = UIState.of(List.of());
    private final UIBinding<List<UIMusicTrack>> availableTracks;

    MusicPlaylistControllerAdapter(MusicPlayerConfig config, List<UIMusicTrack> allTracks) {
        this.config = config;
        this.allTracks = List.copyOf(allTracks);
        this.availableTracks = UIBinding.constant(this.allTracks);
        rebuild(null);
    }

    @Override public UIBinding<List<UIMusicPlaylist>> playlists() { return playlists; }
    @Override public UIBinding<UIMusicPlaylist> selectedPlaylist() { return selected; }
    @Override public UIBinding<List<UIMusicTrack>> availableTracks() { return availableTracks; }
    @Override public UIBinding<List<UIMusicTrack>> tracksInSelectedPlaylist() { return selectedTracks; }

    @Override
    public void select(UIMusicPlaylist playlist) {
        selected.set(findPlaylist(playlist == null ? null : playlist.id()));
        updateSelectedTracks();
    }

    @Override
    public void create(String name) {
        MusicPlayerConfig.UserPlaylist created = config.createPlaylist(name);
        if (created != null) {
            rebuild(created.id());
        }
    }

    @Override
    public void rename(UIMusicPlaylist playlist, String name) {
        if (playlist != null && config.renamePlaylist(rawId(playlist.id()), name)) {
            rebuild(rawId(playlist.id()));
        }
    }

    @Override
    public void delete(UIMusicPlaylist playlist) {
        if (playlist != null && config.deletePlaylist(rawId(playlist.id()))) {
            rebuild(null);
        }
    }

    @Override
    public void setTracks(UIMusicPlaylist playlist, List<UIMusicTrack> tracks) {
        if (playlist != null && config.setPlaylistTracks(
                rawId(playlist.id()), tracks.stream().map(UIMusicTrack::id).toList()
        )) {
            rebuild(rawId(playlist.id()));
        }
    }

    private void rebuild(String preferredSelection) {
        String selectedId = preferredSelection != null
                ? normalizeId(preferredSelection)
                : selected.get() == null ? null : selected.get().id();
        playlists.set(config.playlists().stream().map(entry -> {
            Set<String> ids = Set.copyOf(entry.tracks());
            return new UIMusicPlaylist(
                    normalizeId(entry.id()), Component.literal(entry.name()),
                    track -> ids.contains(track.id()), true
            );
        }).toList());
        selected.set(findPlaylist(selectedId));
        updateSelectedTracks();
    }

    private void updateSelectedTracks() {
        UIMusicPlaylist playlist = selected.get();
        selectedTracks.set(playlist == null
                ? List.of() : allTracks.stream().filter(playlist.includes()).toList());
    }

    private UIMusicPlaylist findPlaylist(String id) {
        if (id == null) {
            return null;
        }
        String normalized = normalizeId(id);
        return playlists.get().stream().filter(value -> value.id().equals(normalized)).findFirst().orElse(null);
    }

    private static String normalizeId(String id) {
        return id.startsWith("user:") ? id : "user:" + id;
    }

    private static String rawId(String id) {
        return id.startsWith("user:") ? id.substring("user:".length()) : id;
    }
}
