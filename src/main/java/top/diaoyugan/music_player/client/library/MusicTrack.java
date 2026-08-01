/*
 * SPDX-FileCopyrightText: 2026 diaoyugan (钓鱼竿呀)
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package top.diaoyugan.music_player.client.library;

import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;

public record MusicTrack(
        Identifier id,
        Identifier audioResource,
        Path audioFile,
        Component title,
        Component composer,
        Component album,
        Component source,
        String albumId,
        String registrationPathId,
        Identifier artwork,
        Kind kind
) implements Comparable<MusicTrack> {

    public enum Kind {
        VANILLA_MUSIC,
        MUSIC_DISC,
        RESOURCE_PACK,
        EXTERNAL
    }

    public static MusicTrack fromVanillaResource(Identifier resourceId) {
        String path = resourceId.getPath();
        String soundPath = path.substring("sounds/".length(), path.length() - ".ogg".length());
        Identifier soundId = Identifier.fromNamespaceAndPath(resourceId.getNamespace(), soundPath);
        Kind kind = path.startsWith("sounds/records/") ? Kind.MUSIC_DISC : Kind.VANILLA_MUSIC;
        Component displayName = vanillaDisplayName(resourceId, soundId, kind);
        String resolved = displayName.getString();
        int separator = resolved.indexOf(" - ");
        Component title = Component.literal(separator >= 0 ? resolved.substring(separator + 3) : resolved);
        Component composer = Component.literal(separator >= 0 ? resolved.substring(0, separator) : "Minecraft");
        Component album = kind == Kind.MUSIC_DISC
                ? Component.translatableWithFallback("music_player.playlist.discs", "Music discs")
                : Component.translatableWithFallback("music_player.playlist.background", "Background music");
        Component source = Component.translatableWithFallback("music_player.source.vanilla", "Vanilla file scan");
        String registrationPathId = kind == Kind.MUSIC_DISC ? "vanilla:discs" : "vanilla:background";
        Identifier artwork;
        if (kind == Kind.MUSIC_DISC) {
            String discName = soundId.getPath().substring("records/".length()).replace('/', '_');
            artwork = Identifier.fromNamespaceAndPath(
                    soundId.getNamespace(),
                    "textures/item/music_disc_" + discName + ".png"
            );
        } else {
            artwork = Identifier.withDefaultNamespace("textures/item/music_disc_13.png");
        }
        return new MusicTrack(
                soundId, resourceId, null, title, composer, album, source,
                kind == Kind.MUSIC_DISC ? "builtin:discs" : "builtin:background", registrationPathId,
                artwork, kind
        );
    }

    public InputStream open(ResourceManager resources) throws IOException {
        if (audioFile != null) {
            return Files.newInputStream(audioFile);
        }
        Resource resource = resources.getResource(audioResource)
                .orElseThrow(() -> new IOException("Missing resource " + audioResource));
        return resource.open();
    }

    public String fileName() {
        return audioFile != null ? audioFile.getFileName().toString() : audioResource.getPath();
    }

    public Component displayName() {
        String composerName = composer.getString();
        return composerName.isBlank()
                ? title
                : Component.literal(composerName + " - " + title.getString());
    }

    public boolean isMusicDisc() {
        return kind == Kind.MUSIC_DISC;
    }

    public boolean isVanillaMusic() {
        return kind == Kind.VANILLA_MUSIC;
    }

    private static Component vanillaDisplayName(Identifier resourceId, Identifier soundId, Kind kind) {
        String languageKey;
        if (kind == Kind.MUSIC_DISC) {
            String discName = soundId.getPath().substring("records/".length()).replace('/', '.');
            languageKey = "jukebox_song." + soundId.getNamespace() + "." + discName;
        } else {
            languageKey = soundId.toShortLanguageKey().replace('/', '.');
        }
        if (Language.getInstance().has(languageKey)) {
            return Component.translatable(languageKey);
        }

        String path = soundId.getPath();
        String fileName = path.substring(path.lastIndexOf('/') + 1);
        String[] words = fileName.replace('-', '_').split("_");
        StringBuilder title = new StringBuilder();
        for (String word : words) {
            if (word.isEmpty()) {
                continue;
            }
            if (!title.isEmpty()) {
                title.append(' ');
            }
            title.append(word.substring(0, 1).toUpperCase(Locale.ROOT));
            title.append(word.substring(1));
        }
        return Component.literal(title.isEmpty() ? resourceId.toString() : title.toString());
    }

    @Override
    public int compareTo(MusicTrack other) {
        int albumOrder = album.getString().compareToIgnoreCase(other.album.getString());
        return albumOrder != 0 ? albumOrder : title.getString().compareToIgnoreCase(other.title.getString());
    }
}
