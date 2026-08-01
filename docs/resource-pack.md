# Creating a music resource pack

[English](resource-pack.md) | [简体中文](resource-pack.zh-CN.md) | [Back to README](../README.md)

Music Player discovers album manifests through Minecraft's client resource system. This is the recommended method for albums you want to distribute as a pack, combine with other packs, or override using normal resource-pack priority.

To generate this structure automatically from tagged audio files, see [Automatic resource-pack generator](../README.md#automatic-resource-pack-generator).

## Directory layout

Choose a lowercase resource namespace unique to your pack. Every JSON file below `assets/<namespace>/music_player/albums/` is treated as an album manifest; `album.json` is the recommended conventional name.

```text
ExampleMusicPack/
├── pack.mcmeta
└── assets/
    └── example/
        └── music_player/
            └── albums/
                └── volume_one/
                    ├── album.json
                    ├── cover.png
                    ├── first_track.ogg
                    ├── second_track.mp3
                    └── third_track.flac
```

For the Minecraft version currently targeted by this project, a minimal `pack.mcmeta` is:

```json
{
  "pack": {
    "pack_format": 94,
    "min_format": [94, 0],
    "max_format": [94, 0],
    "description": "Example Music Player album"
  }
}
```

Pack format numbers change between Minecraft versions. Use the format required by the exact game version for which you are publishing the pack.

## Album manifest

Create `album.json` using UTF-8:

```json
{
  "name": "Volume One",
  "composer": "Example Composer",
  "source": "Example Music Pack",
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
      "composer": "Guest Composer",
      "file": "second_track.mp3",
      "cover": "second_track.png"
    },
    {
      "id": "third_track",
      "name": "Third Track",
      "artist": "Example Artist",
      "source": "Deluxe Edition",
      "file": "example:music_player/audio/third_track.flac"
    }
  ]
}
```

## Fields

| Location | Field | Required | Meaning |
| --- | --- | --- | --- |
| Album | `name` | Yes | Album and sidebar registration-path name. |
| Album | `composer` | No | Default composer for tracks. `artist` is accepted as an alias. |
| Album | `source` | No | Default source label. Falls back to “Resource packs”. |
| Album | `cover` | No | Default cover image for tracks. Use a square PNG. |
| Album | `tracks` | Yes | Array of track objects; it may be empty. |
| Track | `id` | Recommended | Stable ID within the album. If omitted, the zero-based array index is used. |
| Track | `name` | Yes | Displayed track title. |
| Track | `file` | Yes | `.ogg`, `.mp3`, or `.flac` audio resource. |
| Track | `composer` | No | Overrides the album composer. `artist` is accepted as an alias. |
| Track | `source` | No | Overrides the album source. |
| Track | `cover` | No | Overrides the album cover. |

Relative `file` and `cover` paths are resolved from the manifest's directory. A full Minecraft resource ID such as `example:music_player/audio/song.ogg` is also accepted. Relative `..` components may move within the namespace but cannot escape its root.

If no cover is declared, Music Player uses Minecraft's built-in music-disc artwork.

## Stable track IDs

Use a unique, permanent `id` for each track. User playlists store the generated full track ID, so changing the namespace, manifest path, or track ID makes the old entry temporarily unavailable.

For this manifest:

```text
assets/example/music_player/albums/volume_one/album.json
```

and track ID `first_track`, the generated ID is:

```text
example:music_player/volume_one/album/first_track
```

Unsupported characters are lowercased/replaced with `_`. Explicit lowercase IDs containing `a-z`, `0-9`, `_`, `-`, or `.` are the safest choice.

## Install and reload

1. Keep `pack.mcmeta` and `assets` at the root of the folder or ZIP; do not wrap them in an extra directory.
2. Put the folder or ZIP in `<game directory>/resourcepacks`.
3. Enable it in Minecraft's Resource Packs screen.
4. Use `/mp reload` after editing, or reload resources normally with `F3+T`.

An error in one manifest does not prevent other albums from loading. Check `logs/latest.log` for the manifest path and exact error.

## Packaging checklist

- The manifest is valid UTF-8 JSON with no comments or trailing commas.
- The namespace and resource paths use Minecraft-compatible lowercase characters.
- Every referenced audio and cover file exists with the exact case used in JSON.
- Audio uses `.ogg`, `.mp3`, or `.flac`; cover art is a square PNG.
- Track IDs remain stable across releases.
- You have permission to redistribute every included audio and image file.
