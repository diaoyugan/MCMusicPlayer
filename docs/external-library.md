# Mounting a local music directory

[English](external-library.md) | [简体中文](external-library.zh-CN.md) | [Back to README](../README.md)

Music Player can scan albums directly from a `music_player` directory under the active Minecraft game directory. This is useful for a personal library, large files, or quick testing because no resource pack or `pack.mcmeta` is required.

This directory is a mount point managed by Music Player. It is not the same as `config/music_player`, which stores player settings.

## Find the game directory

The mount root is always:

```text
<game directory>/music_player
```

Common examples are:

```text
Official launcher: %APPDATA%/.minecraft/music_player
Development run:   <project>/run/music_player
Custom instance:   <instance directory>/music_player
```

Use the game directory selected by your launcher profile; it may not be the default `.minecraft` directory.

## Directory layout

The recommended layout mirrors the part of a resource pack below `music_player`:

```text
<game directory>/music_player/
└── albums/
    ├── personal_mix/
    │   ├── album.json
    │   ├── cover.png
    │   ├── first_track.ogg
    │   └── second_track.flac
    └── soundtrack/
        ├── album.json
        └── theme.mp3
```

Music Player recursively scans every `.json` file anywhere below the mount root. Keeping manifests below `albums/<album folder>/album.json` makes the library easy to move between local and resource-pack registration.

The mount root is created automatically on first scan.

## Album manifest

Local albums use the same fields and inheritance rules as resource-pack albums:

```json
{
  "name": "Personal Mix",
  "composer": "Various Artists",
  "source": "Local library",
  "cover": "cover.png",
  "tracks": [
    {
      "id": "first_track",
      "name": "First Track",
      "file": "first_track.ogg"
    },
    {
      "id": "second_track",
      "name": "Second Track",
      "composer": "Example Composer",
      "file": "second_track.flac"
    }
  ]
}
```

Album fields are `name`, `composer`/`artist`, `source`, `cover`, and `tracks`. Track fields are `id`, `name`, `file`, `composer`/`artist`, `source`, and `cover`. `name`, `tracks`, and each track's `name` and `file` are required. A track inherits omitted composer, source, and cover values from its album.

Supported audio extensions are `.ogg`, `.mp3`, and `.flac`. Use square PNG images for covers.

## Path and safety rules

- Relative audio and cover paths are resolved from the directory containing the manifest.
- Files may be organized in child or sibling directories as long as the resolved path remains inside `<game directory>/music_player`.
- Paths that escape the mount root through `..` are rejected.
- Full Minecraft resource IDs are for resource packs only and cannot be used for local files.
- A missing or unreadable file causes that album manifest to be skipped and logged.

For example, this is valid if both folders stay below the mount root:

```json
{
  "name": "Shared Audio Example",
  "cover": "../artwork/shared.png",
  "tracks": [
    {
      "id": "theme",
      "name": "Theme",
      "file": "../audio/theme.flac"
    }
  ]
}
```

## Stable IDs and playlists

The generated track ID includes the manifest's path relative to the mount root and the declared track ID. For:

```text
music_player/albums/personal_mix/album.json
```

with track ID `first_track`, the result is:

```text
music_player:music_player/albums/personal_mix/album/first_track
```

Renaming the manifest or its parent folders changes generated IDs. Keep paths and explicit track IDs stable so saved user playlists continue to resolve.

## Reloading changes

Run:

```text
/mp reload
```

after adding, removing, or editing local albums. Opening the EnchantedUI player does not rescan the library or interrupt the current track. A normal `F3+T` resource reload performs a full refresh as well.

An error in one album does not block other albums. Inspect `<game directory>/logs/latest.log` if an album is missing.

## Player settings are separate

Do not put playback settings in the mount root. Volume, playback mode, and user playlists are automatically stored at:

```text
<game directory>/config/music_player/music_player.json
```

No mount-list configuration file is required: adding a valid album manifest below `<game directory>/music_player` registers it automatically.

## Moving a local album into a resource pack

1. Copy the album folder under `assets/<namespace>/music_player/albums/`.
2. Add a version-appropriate `pack.mcmeta` at the pack root.
3. Keep relative paths in `album.json`, or update them if you reorganize files.
4. Enable the resource pack and remove/rename the local copy to avoid duplicate tracks.

See [Creating a music resource pack](resource-pack.md) for the complete packaging rules.
