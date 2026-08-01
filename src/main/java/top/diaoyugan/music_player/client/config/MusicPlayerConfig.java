/*
 * SPDX-FileCopyrightText: 2026 diaoyugan (钓鱼竿呀)
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package top.diaoyugan.music_player.client.config;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonParseException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import top.diaoyugan.music_player.client.audio.PlaybackMode;

import java.io.IOException;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.UUID;

/** Persistent client settings and user playlists. Every mutation is saved immediately. */
public final class MusicPlayerConfig {

    private static final Logger LOGGER = LoggerFactory.getLogger("music_player");
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final int VERSION = 1;

    private final Path file;
    private final Path legacyPlaylistsFile;
    private int volume = 100;
    private PlaybackMode playbackMode = PlaybackMode.ALL_LOOP;
    private final List<UserPlaylist> playlists = new ArrayList<>();

    public MusicPlayerConfig(Path configDirectory) {
        this.file = configDirectory.resolve("music_player.json");
        this.legacyPlaylistsFile = configDirectory.resolve("playlists.json");
        load();
    }

    public synchronized Path file() {
        return file;
    }

    public synchronized int volume() {
        return volume;
    }

    public synchronized PlaybackMode playbackMode() {
        return playbackMode;
    }

    public synchronized List<UserPlaylist> playlists() {
        return List.copyOf(playlists);
    }

    public synchronized void setVolume(int value) {
        int clamped = Math.max(0, Math.min(100, value));
        if (volume != clamped) {
            volume = clamped;
            save();
        }
    }

    public synchronized void setPlaybackMode(PlaybackMode value) {
        PlaybackMode next = value == null ? PlaybackMode.ALL_LOOP : value;
        if (playbackMode != next) {
            playbackMode = next;
            save();
        }
    }

    public synchronized UserPlaylist createPlaylist(String name) {
        String clean = cleanName(name);
        if (clean == null) {
            return null;
        }
        UserPlaylist playlist = new UserPlaylist(UUID.randomUUID().toString(), clean, List.of());
        playlists.add(playlist);
        save();
        return playlist;
    }

    public synchronized boolean renamePlaylist(String id, String name) {
        String clean = cleanName(name);
        int index = indexOf(id);
        if (index < 0 || clean == null) {
            return false;
        }
        UserPlaylist old = playlists.get(index);
        playlists.set(index, new UserPlaylist(old.id(), clean, old.tracks()));
        save();
        return true;
    }

    public synchronized boolean deletePlaylist(String id) {
        int index = indexOf(id);
        if (index < 0) {
            return false;
        }
        playlists.remove(index);
        save();
        return true;
    }

    public synchronized boolean setPlaylistTracks(String id, List<String> trackIds) {
        int index = indexOf(id);
        if (index < 0) {
            return false;
        }
        UserPlaylist old = playlists.get(index);
        List<String> unique = List.copyOf(new LinkedHashSet<>(trackIds));
        playlists.set(index, new UserPlaylist(old.id(), old.name(), unique));
        save();
        return true;
    }

    private int indexOf(String id) {
        for (int index = 0; index < playlists.size(); index++) {
            if (playlists.get(index).id().equals(id)) {
                return index;
            }
        }
        return -1;
    }

    private void load() {
        if (Files.isRegularFile(file)) {
            loadCurrent();
            return;
        }
        if (Files.isRegularFile(legacyPlaylistsFile)) {
            loadLegacyPlaylists();
            save();
            LOGGER.info("Migrated legacy playlists from {} to {}", legacyPlaylistsFile, file);
        } else {
            save();
        }
    }

    private void loadCurrent() {
        try (Reader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
            SavedFile saved = GSON.fromJson(reader, SavedFile.class);
            if (saved == null) {
                return;
            }
            volume = Math.max(0, Math.min(100, saved.volume));
            try {
                playbackMode = saved.playbackMode == null
                        ? PlaybackMode.ALL_LOOP
                        : PlaybackMode.parse(saved.playbackMode);
            } catch (IllegalArgumentException exception) {
                LOGGER.warn("Unknown playback mode '{}' in {}; using ALL_LOOP", saved.playbackMode, file);
                playbackMode = PlaybackMode.ALL_LOOP;
            }
            importPlaylists(saved.playlists);
        } catch (IOException | JsonParseException exception) {
            LOGGER.error("Could not load music player config from {}", file, exception);
        }
    }

    private void loadLegacyPlaylists() {
        try (Reader reader = Files.newBufferedReader(legacyPlaylistsFile, StandardCharsets.UTF_8)) {
            LegacyFile saved = GSON.fromJson(reader, LegacyFile.class);
            if (saved != null) {
                importPlaylists(saved.playlists);
            }
        } catch (IOException | JsonParseException exception) {
            LOGGER.error("Could not migrate user playlists from {}", legacyPlaylistsFile, exception);
        }
    }

    private void importPlaylists(List<UserPlaylist> loaded) {
        if (loaded == null) {
            return;
        }
        LinkedHashSet<String> seen = new LinkedHashSet<>();
        for (UserPlaylist playlist : loaded) {
            String name = playlist == null ? null : cleanName(playlist.name());
            if (name == null) {
                continue;
            }
            String id = playlist.id() == null || playlist.id().isBlank()
                    ? UUID.randomUUID().toString() : playlist.id();
            if (seen.add(id)) {
                List<String> tracks = playlist.tracks() == null
                        ? List.of() : List.copyOf(new LinkedHashSet<>(playlist.tracks()));
                playlists.add(new UserPlaylist(id, name, tracks));
            }
        }
    }

    private void save() {
        SavedFile saved = new SavedFile(VERSION, volume, playbackMode.name(), List.copyOf(playlists));
        Path temporary = file.resolveSibling(file.getFileName() + ".tmp");
        try {
            Files.createDirectories(file.getParent());
            Files.writeString(temporary, GSON.toJson(saved), StandardCharsets.UTF_8);
            try {
                Files.move(temporary, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            } catch (AtomicMoveNotSupportedException ignored) {
                Files.move(temporary, file, StandardCopyOption.REPLACE_EXISTING);
            }
        } catch (IOException exception) {
            LOGGER.error("Could not save music player config to {}", file, exception);
        }
    }

    private static String cleanName(String name) {
        if (name == null) {
            return null;
        }
        String clean = name.strip();
        return clean.isEmpty() ? null : clean;
    }

    public record UserPlaylist(String id, String name, List<String> tracks) {}
    private record SavedFile(int version, int volume, String playbackMode, List<UserPlaylist> playlists) {}
    private record LegacyFile(int version, List<UserPlaylist> playlists) {}
}
