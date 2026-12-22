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

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

/** Adapts the dependency-free persistent playlist model to EnchantedUI. */
final class MusicPlaylistControllerAdapter implements UIMusicPlaylistController {

    private final MusicPlayerConfig config;
    private final List<UIMusicTrack> allTracks;
    private final Set<String> availableTrackIds;
    private final UIState<List<PlaylistEntry>> entries = UIState.of(List.of());
    private final UIState<PlaylistSelection> selected = UIState.of(null);
    private final UIBinding<List<UIMusicPlaylist>> playlists =
            entries.map(values -> values.stream().map(PlaylistEntry::playlist).toList());
    private final UIBinding<UIMusicPlaylist> selectedPlaylist =
            selected.map(selection -> {
                PlaylistEntry entry = selection == null ? null : findPlaylist(selection.id());
                return entry == null ? null : entry.playlist();
            });
    private final UIState<List<UIMusicTrack>> selectedTracks = UIState.of(List.of());
    private final UIBinding<List<UIMusicTrack>> availableTracks;

    MusicPlaylistControllerAdapter(MusicPlayerConfig config, List<UIMusicTrack> allTracks) {
        this.config = config;
        this.allTracks = List.copyOf(allTracks);
        this.availableTrackIds = this.allTracks.stream()
                .map(UIMusicTrack::id).collect(Collectors.toUnmodifiableSet());
        this.availableTracks = UIBinding.constant(this.allTracks);
        rebuild(null);
    }

    @Override public UIBinding<List<UIMusicPlaylist>> playlists() { return playlists; }
    @Override public UIBinding<UIMusicPlaylist> selectedPlaylist() { return selectedPlaylist; }
    @Override public UIBinding<List<UIMusicTrack>> availableTracks() { return availableTracks; }
    @Override public UIBinding<List<UIMusicTrack>> tracksInSelectedPlaylist() { return selectedTracks; }

    @Override
    public void select(UIMusicPlaylist playlist) {
        updateSelection(playlist == null ? null : findPlaylist(playlist.id()));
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
        PlaylistEntry entry = playlist == null ? null : findPlaylist(playlist.id());
        if (entry == null) {
            return;
        }
        Set<String> newSelection = tracks.stream().map(UIMusicTrack::id)
                .collect(Collectors.toCollection(LinkedHashSet::new));
        List<String> savedTracks = new ArrayList<>(entry.saved().tracks());
        savedTracks.removeIf(id -> availableTrackIds.contains(id) && !newSelection.contains(id));
        newSelection.removeAll(savedTracks);
        savedTracks.addAll(newSelection);
        if (config.setPlaylistTracks(entry.saved().id(), savedTracks)) {
            rebuild(entry.saved().id());
        }
    }

    private void rebuild(String preferredSelection) {
        String selectedId = preferredSelection != null ? normalizeId(preferredSelection)
                : selected.get() == null ? null : selected.get().id();
        // The persisted entry includes the name and membership, while UIMusicPlaylist compares IDs only.
        entries.set(config.playlists().stream().map(saved -> {
            Set<String> trackIds = Set.copyOf(saved.tracks());
            UIMusicPlaylist playlist = new UIMusicPlaylist(
                    normalizeId(saved.id()), Component.literal(saved.name()), track -> trackIds.contains(track.id()), true
            );
            return new PlaylistEntry(saved, playlist);
        }).toList());
        updateSelection(findPlaylist(selectedId));
    }

    private void updateSelection(PlaylistEntry entry) {
        selectedTracks.set(entry == null
                ? List.of() : allTracks.stream().filter(entry.playlist().includes()).toList());
        selected.set(entry == null ? null : new PlaylistSelection(entry.playlist().id(), entry.saved().name()));
    }

    private PlaylistEntry findPlaylist(String id) {
        return entries.get().stream().filter(entry -> entry.playlist().id().equals(id)).findFirst().orElse(null);
    }

    private static String normalizeId(String id) {
        return "user:" + id;
    }

    private static String rawId(String id) {
        return id.startsWith("user:") ? id.substring("user:".length()) : id;
    }

    private record PlaylistEntry(MusicPlayerConfig.UserPlaylist saved, UIMusicPlaylist playlist) {
    }

    private record PlaylistSelection(String id, String name) {
    }
}
