/*
 * SPDX-FileCopyrightText: 2026 diaoyugan (钓鱼竿呀)
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package top.diaoyugan.music_player.client.ui;

import net.minecraft.network.chat.Component;
import top.diaoyugan.enchanted_ui.api.client.gui.music.UIPlaybackMode;
import top.diaoyugan.enchanted_ui.api.client.gui.music.UIPlaybackState;
import top.diaoyugan.enchanted_ui.api.client.gui.music.UIMusicPlayerModel;
import top.diaoyugan.enchanted_ui.api.client.gui.music.UIMusicPlaylist;
import top.diaoyugan.enchanted_ui.api.client.gui.music.UIMusicPlaylistController;
import top.diaoyugan.enchanted_ui.api.client.gui.music.UIMusicRegistrationPath;
import top.diaoyugan.enchanted_ui.api.client.gui.music.UIMusicSortOption;
import top.diaoyugan.enchanted_ui.api.client.gui.music.UIMusicTrack;
import top.diaoyugan.enchanted_ui.api.client.gui.state.UIBinding;
import top.diaoyugan.enchanted_ui.api.client.gui.state.UIState;
import top.diaoyugan.music_player.client.audio.PlaybackMode;
import top.diaoyugan.music_player.client.audio.SdlMusicPlayer;
import top.diaoyugan.music_player.client.config.MusicPlayerConfig;
import top.diaoyugan.music_player.client.library.MusicTrack;

import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Collectors;

final class MusicPlayerUiModel implements UIMusicPlayerModel {

    private final SdlMusicPlayer player;
    private final List<UIMusicTrack> allTracks;
    private final Map<String, MusicTrack> tracksById;
    private final UIState<List<UIMusicTrack>> visibleTracks;
    private final UIBinding<List<UIMusicPlaylist>> playlists;
    private final UIState<List<UIMusicRegistrationPath>> registrationPaths;
    private final MusicPlaylistControllerAdapter playlistStore;
    private final UIState<UIMusicTrack> selected;
    private final UIState<UIMusicTrack> current = UIState.of(null);
    private final UIState<UIPlaybackState> playback = UIState.of(UIPlaybackState.STOPPED);
    private final UIState<UIPlaybackMode> playbackMode;
    private final UIState<UIMusicSortOption> sort = UIState.of(UIMusicSortOption.DEFAULT);
    private final UIState<Double> progress = UIState.of(0.0D);
    private final UIState<Duration> duration = UIState.of(Duration.ZERO);
    private final UIState<Double> volume;
    private String activeUserPlaylistId;

    MusicPlayerUiModel(SdlMusicPlayer player, MusicPlayerConfig config) {
        this.player = player;
        tracksById = player.playlist().stream().collect(Collectors.toUnmodifiableMap(
                track -> track.id().toString(),
                Function.identity()
        ));
        allTracks = player.playlist().stream().map(MusicPlayerUiModel::toUiTrack).toList();
        visibleTracks = UIState.of(allTracks);
        List<UIMusicPlaylist> builtInPlaylists = builtInPlaylists();
        playlistStore = new MusicPlaylistControllerAdapter(config, allTracks);
        UIBinding<List<UIMusicPlaylist>> userPlaylists = playlistStore.playlists();
        playlists = userPlaylists.map(values -> {
            List<UIMusicPlaylist> combined = new ArrayList<>(builtInPlaylists.size() + values.size());
            combined.addAll(builtInPlaylists);
            combined.addAll(values);
            return List.copyOf(combined);
        });
        registrationPaths = UIState.of(buildRegistrationPaths());
        selected = UIState.of(allTracks.isEmpty() ? null : allTracks.getFirst());
        playbackMode = UIState.of(toUiMode(player.playbackMode()));
        volume = UIState.of(player.volumePercent() / 100.0D);
        userPlaylists.subscribe(this::refreshActivePlaylist);
        tick();
    }

    @Override public UIBinding<List<UIMusicTrack>> tracks() { return visibleTracks; }
    @Override public UIBinding<List<UIMusicPlaylist>> playlists() { return playlists; }
    @Override public UIBinding<List<UIMusicRegistrationPath>> registrationPaths() { return registrationPaths; }
    @Override public UIMusicPlaylistController playlistController() { return playlistStore; }
    @Override public UIBinding<UIMusicTrack> selectedTrack() { return selected; }
    @Override public UIBinding<UIMusicTrack> currentTrack() { return current; }
    @Override public UIBinding<UIPlaybackState> playbackState() { return playback; }
    @Override public UIBinding<UIPlaybackMode> playbackMode() { return playbackMode; }
    @Override public UIBinding<UIMusicSortOption> sort() { return sort; }
    @Override public UIBinding<Double> progress() { return progress; }
    @Override public UIBinding<Duration> duration() { return duration; }
    @Override public UIBinding<Double> volume() { return volume; }

    @Override
    public void select(UIMusicTrack track) {
        selected.set(track);
    }

    @Override
    public void play(UIMusicTrack track) {
        MusicTrack internal = internal(track);
        if (internal == null) {
            return;
        }
        selected.set(track);
        updatePlaybackQueue(visibleTracks.get());
        player.play(internal);
        tick();
    }

    @Override public void previous() { player.previous(); }
    @Override
    public void togglePlayback() {
        if (!player.isRunning()) {
            updatePlaybackQueue(visibleTracks.get());
        }
        player.playFirstOrTogglePause();
    }
    @Override public void next() { player.next(); }
    @Override public void seek(double value) { player.seek(value); }

    @Override
    public void playbackMode(UIPlaybackMode value) {
        if (value == null) {
            return;
        }
        playbackMode.set(value);
        player.setPlaybackMode(fromUiMode(value));
    }

    @Override
    public void sort(UIMusicSortOption value) {
        if (value == null) {
            return;
        }
        sort.set(value);
        updatePlaybackQueue(visibleTracks.get());
    }

    @Override
    public void volume(double value) {
        double clamped = Math.max(0.0D, Math.min(1.0D, value));
        volume.set(clamped);
        player.setVolumePercent((int) Math.round(clamped * 100.0D));
    }

    @Override
    public void selectRegistrationPath(UIMusicRegistrationPath path) {
        if (path != null) {
            activeUserPlaylistId = null;
            applyFilter(allTracks.stream().filter(path.includes()).toList());
        }
    }

    @Override
    public void selectPlaylist(UIMusicPlaylist playlist) {
        if (playlist != null) {
            activeUserPlaylistId = playlist.userCreated() ? playlist.id() : null;
            applyFilter(allTracks.stream().filter(playlist.includes()).toList());
        }
    }

    private void refreshActivePlaylist(List<UIMusicPlaylist> userPlaylists) {
        if (activeUserPlaylistId == null) {
            return;
        }
        UIMusicPlaylist playlist = userPlaylists.stream()
                .filter(value -> value.id().equals(activeUserPlaylistId)).findFirst().orElse(null);
        if (playlist == null) {
            activeUserPlaylistId = null;
        }
        List<UIMusicTrack> filtered = playlist == null
                ? allTracks : allTracks.stream().filter(playlist.includes()).toList();
        if (!filtered.equals(visibleTracks.get())) {
            applyFilter(filtered);
        }
    }

    void tick() {
        MusicTrack internal = player.currentTrack();
        UIMusicTrack uiTrack = internal == null ? null : findUiTrack(internal.id().toString());
        setIfChanged(current, uiTrack);
        UIPlaybackState state = !player.isRunning()
                ? UIPlaybackState.STOPPED
                : player.isPaused() ? UIPlaybackState.PAUSED : UIPlaybackState.PLAYING;
        setIfChanged(playback, state);
        double newProgress = player.progress();
        if (Math.abs(progress.get() - newProgress) > 0.0005D) {
            progress.set(newProgress);
        }
        setIfChanged(duration, player.duration());
    }

    private List<UIMusicPlaylist> builtInPlaylists() {
        return List.of(
                new UIMusicPlaylist(
                        "all",
                        Component.translatableWithFallback("music_player.playlist.all", "All tracks"),
                        track -> true
                ),
                new UIMusicPlaylist(
                        "background",
                        Component.translatableWithFallback("music_player.playlist.background", "Background music"),
                        track -> track.registrationPathId().equals("vanilla:background")
                ),
                new UIMusicPlaylist(
                        "menu",
                        Component.translatableWithFallback("music_player.playlist.menu", "Menu music"),
                        track -> track.id().contains(":music/menu/")
                ),
                new UIMusicPlaylist(
                        "discs",
                        Component.translatableWithFallback("music_player.playlist.discs", "Music discs"),
                        track -> track.registrationPathId().equals("vanilla:discs")
                )
        );
    }

    private List<UIMusicRegistrationPath> buildRegistrationPaths() {
        List<UIMusicRegistrationPath> paths = new ArrayList<>();
        paths.add(path(
                "vanilla", null,
                Component.translatableWithFallback("music_player.registration.vanilla", "Vanilla file scan"),
                UIMusicRegistrationPath.Kind.ROOT,
                track -> track.registrationPathId().startsWith("vanilla:")
        ));
        paths.add(path(
                "vanilla:background", "vanilla",
                Component.translatableWithFallback("music_player.playlist.background", "Background music"),
                UIMusicRegistrationPath.Kind.ALBUM,
                track -> track.registrationPathId().equals("vanilla:background")
        ));
        paths.add(path(
                "vanilla:discs", "vanilla",
                Component.translatableWithFallback("music_player.playlist.discs", "Music discs"),
                UIMusicRegistrationPath.Kind.ALBUM,
                track -> track.registrationPathId().equals("vanilla:discs")
        ));
        addCustomRegistrationPaths(paths, MusicTrack.Kind.RESOURCE_PACK, "resource", "music_player.registration.resource_pack", "Resource packs");
        addCustomRegistrationPaths(paths, MusicTrack.Kind.EXTERNAL, "external", "music_player.registration.external", "External files");
        return List.copyOf(paths);
    }

    private void addCustomRegistrationPaths(
            List<UIMusicRegistrationPath> paths,
            MusicTrack.Kind kind,
            String rootId,
            String translationKey,
            String fallback
    ) {
        Map<String, MusicTrack> albums = new LinkedHashMap<>();
        player.playlist().stream()
                .filter(track -> track.kind() == kind)
                .forEach(track -> albums.putIfAbsent(track.registrationPathId(), track));
        if (albums.isEmpty()) {
            return;
        }
        paths.add(path(
                rootId, null,
                Component.translatableWithFallback(translationKey, fallback),
                UIMusicRegistrationPath.Kind.ROOT,
                uiTrack -> {
                    MusicTrack track = tracksById.get(uiTrack.id());
                    return track != null && track.kind() == kind;
                }
        ));
        albums.forEach((registrationId, example) -> paths.add(path(
                registrationId, rootId, example.album(), UIMusicRegistrationPath.Kind.ALBUM,
                track -> track.registrationPathId().equals(registrationId)
        )));
    }

    private static UIMusicRegistrationPath path(
            String id,
            String parentId,
            Component name,
            UIMusicRegistrationPath.Kind kind,
            java.util.function.Predicate<UIMusicTrack> includes
    ) {
        return new UIMusicRegistrationPath(id, parentId, name, kind, includes);
    }

    private void applyFilter(List<UIMusicTrack> filtered) {
        visibleTracks.set(filtered);
        updatePlaybackQueue(filtered);
        if (filtered.isEmpty() || !filtered.contains(selected.get())) {
            selected.set(filtered.isEmpty() ? null : filtered.getFirst());
        }
    }

    private void updatePlaybackQueue(List<UIMusicTrack> uiTracks) {
        List<UIMusicTrack> sorted = new ArrayList<>(uiTracks);
        sorted.sort(sort.get().comparator());
        player.setPlaybackQueue(sorted.stream().map(this::internal).filter(Objects::nonNull).toList());
    }

    private MusicTrack internal(UIMusicTrack track) {
        return track == null ? null : tracksById.get(track.id());
    }

    private UIMusicTrack findUiTrack(String id) {
        return allTracks.stream().filter(track -> track.id().equals(id)).findFirst().orElse(null);
    }

    private static UIMusicTrack toUiTrack(MusicTrack track) {
        return new UIMusicTrack(
                track.id().toString(),
                track.title(),
                track.composer(),
                track.album(),
                track.source(),
                track.artwork(),
                track.registrationPathId()
        );
    }

    private static <T> void setIfChanged(UIState<T> state, T value) {
        if (!Objects.equals(state.get(), value)) {
            state.set(value);
        }
    }

    private static UIPlaybackMode toUiMode(PlaybackMode mode) {
        return UIPlaybackMode.valueOf(mode.name());
    }

    private static PlaybackMode fromUiMode(UIPlaybackMode mode) {
        return PlaybackMode.valueOf(mode.name());
    }
}
