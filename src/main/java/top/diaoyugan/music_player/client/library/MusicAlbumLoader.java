/*
 * SPDX-FileCopyrightText: 2026 diaoyugan (钓鱼竿呀)
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package top.diaoyugan.music_player.client.library;

import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.TextureContents;
import net.minecraft.client.renderer.texture.TextureProvider2d;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.io.Reader;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Stream;

public final class MusicAlbumLoader {

    private static final Logger LOGGER = LoggerFactory.getLogger("music_player");
    private static final Gson GSON = new Gson();
    private static final String ALBUM_ROOT = "music_player/albums";
    private static final Identifier DEFAULT_ARTWORK =
            Identifier.withDefaultNamespace("textures/item/music_disc_13.png");

    private final Minecraft minecraft;
    private final Set<Identifier> externalTextures = new HashSet<>();

    public MusicAlbumLoader(Minecraft minecraft) {
        this.minecraft = minecraft;
    }

    public List<MusicTrack> load(ResourceManager resources, Path externalRoot) {
        releaseExternalTextures();
        List<MusicTrack> tracks = new ArrayList<>();
        loadResourceAlbums(resources, tracks);
        loadExternalAlbums(externalRoot, tracks);
        return tracks;
    }

    private void loadResourceAlbums(ResourceManager resources, List<MusicTrack> output) {
        resources.listResources(ALBUM_ROOT, id -> id.getPath().endsWith(".json"))
                .entrySet().stream()
                .sorted(java.util.Map.Entry.comparingByKey())
                .forEach(entry -> {
                    try (Reader reader = entry.getValue().openAsReader()) {
                        JsonObject album = GSON.fromJson(reader, JsonObject.class);
                        parseResourceAlbum(entry.getKey(), album, output);
                    } catch (IOException | JsonParseException | IllegalArgumentException exception) {
                        LOGGER.error("Could not load music album {}", entry.getKey(), exception);
                    }
                });
    }

    private void parseResourceAlbum(Identifier manifestId, JsonObject json, List<MusicTrack> output) {
        String albumName = requiredString(json, "name");
        String albumKey = "resource:" + manifestId;
        String defaultComposer = optionalString(json, "composer", optionalString(json, "artist", ""));
        String defaultSource = optionalString(json, "source", null);
        Identifier defaultCover = resolveResource(manifestId, optionalString(json, "cover", null));
        JsonArray tracks = requiredArray(json, "tracks");
        for (int index = 0; index < tracks.size(); index++) {
            JsonObject track = tracks.get(index).getAsJsonObject();
            String trackId = optionalString(track, "id", Integer.toString(index));
            Identifier audio = resolveResource(manifestId, requiredString(track, "file"));
            requireSupportedAudio(audio.getPath());
            Identifier cover = resolveResource(manifestId, optionalString(track, "cover", null));
            output.add(new MusicTrack(
                    customId(manifestId.getNamespace(), manifestId.getPath(), trackId),
                    audio,
                    null,
                    Component.literal(requiredString(track, "name")),
                    Component.literal(optionalString(track, "composer", optionalString(track, "artist", defaultComposer))),
                    Component.literal(albumName),
                    customSource(
                            optionalString(track, "source", defaultSource),
                            "music_player.source.resource_pack", "Resource packs"
                    ),
                    albumKey,
                    albumKey,
                    cover != null ? cover : defaultCover != null ? defaultCover : DEFAULT_ARTWORK,
                    MusicTrack.Kind.RESOURCE_PACK
            ));
        }
    }

    private void loadExternalAlbums(Path root, List<MusicTrack> output) {
        try {
            Files.createDirectories(root);
            try (Stream<Path> files = Files.walk(root)) {
                files.filter(Files::isRegularFile)
                        .filter(path -> path.getFileName().toString().endsWith(".json"))
                        .sorted(Comparator.comparing(Path::toString))
                        .forEach(path -> {
                            try (Reader reader = Files.newBufferedReader(path)) {
                                JsonObject album = GSON.fromJson(reader, JsonObject.class);
                                parseExternalAlbum(root, path, album, output);
                            } catch (IOException | JsonParseException | IllegalArgumentException exception) {
                                LOGGER.error("Could not load external music album {}", path, exception);
                            }
                        });
            }
        } catch (IOException exception) {
            LOGGER.error("Could not scan external music directory {}", root, exception);
        }
    }

    private void parseExternalAlbum(Path root, Path manifest, JsonObject json, List<MusicTrack> output)
            throws IOException {
        String albumName = requiredString(json, "name");
        String relativeManifest = root.relativize(manifest).toString().replace('\\', '/');
        String albumKey = "external:" + relativeManifest;
        String defaultComposer = optionalString(json, "composer", optionalString(json, "artist", ""));
        String defaultSource = optionalString(json, "source", null);
        Identifier defaultCover = loadExternalCover(root, manifest, optionalString(json, "cover", null));
        JsonArray tracks = requiredArray(json, "tracks");
        for (int index = 0; index < tracks.size(); index++) {
            JsonObject track = tracks.get(index).getAsJsonObject();
            String trackId = optionalString(track, "id", Integer.toString(index));
            Path audio = resolveExternal(root, manifest, requiredString(track, "file"));
            requireSupportedAudio(audio.getFileName().toString());
            if (!Files.isRegularFile(audio)) {
                throw new IOException("Missing audio file " + audio);
            }
            Identifier cover = loadExternalCover(root, manifest, optionalString(track, "cover", null));
            output.add(new MusicTrack(
                    customId("music_player", relativeManifest, trackId),
                    null,
                    audio,
                    Component.literal(requiredString(track, "name")),
                    Component.literal(optionalString(track, "composer", optionalString(track, "artist", defaultComposer))),
                    Component.literal(albumName),
                    customSource(
                            optionalString(track, "source", defaultSource),
                            "music_player.source.external", "External files"
                    ),
                    albumKey,
                    albumKey,
                    cover != null ? cover : defaultCover != null ? defaultCover : DEFAULT_ARTWORK,
                    MusicTrack.Kind.EXTERNAL
            ));
        }
    }

    private Identifier loadExternalCover(Path root, Path manifest, String value) throws IOException {
        if (value == null || value.isBlank()) {
            return null;
        }
        Path cover = resolveExternal(root, manifest, value);
        if (!Files.isRegularFile(cover)) {
            throw new IOException("Missing cover image " + cover);
        }
        Identifier textureId = Identifier.fromNamespaceAndPath(
                "music_player",
                "external_covers/" + Integer.toUnsignedString(cover.toString().hashCode(), 16)
        );
        if (externalTextures.add(textureId)) {
            minecraft.getTextureManager().registerProvider(textureId, new TextureProvider2d() {
                @Override
                public TextureContents prepareState(ResourceManager resources, Identifier id) throws IOException {
                    try (InputStream input = Files.newInputStream(cover)) {
                        return new TextureContents(NativeImage.read(input), null);
                    }
                }
            });
        }
        return textureId;
    }

    private void releaseExternalTextures() {
        for (Identifier id : externalTextures) {
            minecraft.getTextureManager().release(id);
        }
        externalTextures.clear();
    }

    private static Identifier resolveResource(Identifier manifest, String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        if (value.indexOf(':') >= 0) {
            return Identifier.parse(value);
        }
        String manifestPath = manifest.getPath();
        int separator = manifestPath.lastIndexOf('/');
        String parent = separator >= 0 ? manifestPath.substring(0, separator + 1) : "";
        return Identifier.fromNamespaceAndPath(manifest.getNamespace(), normalizeResourcePath(parent + value));
    }

    private static Path resolveExternal(Path root, Path manifest, String value) throws IOException {
        Path resolved = manifest.getParent().resolve(value).normalize().toAbsolutePath();
        Path safeRoot = root.normalize().toAbsolutePath();
        if (!resolved.startsWith(safeRoot)) {
            throw new IOException("Album path escapes music_player directory: " + value);
        }
        return resolved;
    }

    private static String normalizeResourcePath(String value) {
        List<String> parts = new ArrayList<>();
        for (String part : value.replace('\\', '/').split("/")) {
            if (part.isEmpty() || part.equals(".")) {
                continue;
            }
            if (part.equals("..")) {
                if (parts.isEmpty()) {
                    throw new IllegalArgumentException("Resource path escapes namespace root: " + value);
                }
                parts.removeLast();
            } else {
                parts.add(part);
            }
        }
        return String.join("/", parts);
    }

    private static Identifier customId(String namespace, String manifest, String trackId) {
        String raw = manifest.replace("music_player/albums/", "")
                .replace(".json", "") + "/" + trackId;
        String safe = raw.toLowerCase(java.util.Locale.ROOT).replaceAll("[^a-z0-9/._-]", "_");
        return Identifier.fromNamespaceAndPath(namespace, "music_player/" + safe);
    }

    private static String requiredString(JsonObject object, String name) {
        String value = optionalString(object, name, null);
        if (value == null || value.isBlank()) {
            throw new JsonParseException("Missing non-empty string '" + name + "'");
        }
        return value;
    }

    private static Component customSource(String value, String translationKey, String fallback) {
        return value == null || value.isBlank()
                ? Component.translatableWithFallback(translationKey, fallback)
                : Component.literal(value);
    }

    private static void requireSupportedAudio(String fileName) {
        String lower = fileName.toLowerCase(java.util.Locale.ROOT);
        if (!lower.endsWith(".ogg") && !lower.endsWith(".mp3") && !lower.endsWith(".flac")) {
            throw new JsonParseException("Unsupported audio format: " + fileName);
        }
    }

    private static String optionalString(JsonObject object, String name, String fallback) {
        JsonElement element = object.get(name);
        return element == null || element.isJsonNull() ? fallback : element.getAsString();
    }

    private static JsonArray requiredArray(JsonObject object, String name) {
        JsonElement element = object.get(name);
        if (element == null || !element.isJsonArray()) {
            throw new JsonParseException("Missing array '" + name + "'");
        }
        return element.getAsJsonArray();
    }
}
