# Music Player

[English](README.md) | [简体中文](README.zh-CN.md)

Music Player is a client-side Fabric mod that turns Minecraft's built-in music, music discs, resource-pack albums, and local audio files into one playable library. Playback uses its own SDL audio stream instead of competing with Minecraft's OpenAL `SoundEngine` for a device or source.

The player does not start automatically. Open the interface when you want to listen, or control it entirely through client commands.

## Features

- Scans vanilla background/menu music and music discs.
- Loads data-driven albums from resource packs.
- Mounts local albums from `<game directory>/music_player` without building a resource pack.
- Plays Ogg Vorbis (`.ogg`), MP3 (`.mp3`), and FLAC (`.flac`).
- Provides title, composer, album, source, cover art, hierarchical registration paths, search, sorting, seeking, volume control, and four playback modes.
- Supports persistent user playlists when EnchantedUI is installed.
- Saves volume, playback mode, and playlists immediately to JSON.
- Remains usable through commands when EnchantedUI and Mod Menu are absent.
- Suppresses the now-playing toast while the player screen is open.
- Provides an in-game copyright and license viewer with project, third-party, and contribution notices.

## Requirements

- Minecraft `26.3-alpha.6` (the development workspace uses `26.3-snapshot-6`)
- Fabric Loader `0.19.3` or newer
- Fabric API
- Java 25

Optional integrations:

- EnchantedUI `0.4.3-dev` or newer: modern player screen and playlist editor
- Mod Menu `21.0.0-alpha.1` or newer: entry point from the mod list

EnchantedUI and Mod Menu are not required for command-based playback.

## Installation

1. Install Fabric Loader and Fabric API for the supported Minecraft version.
2. Put the Music Player JAR into the game's `mods` directory.
3. Optionally install compatible versions of EnchantedUI and Mod Menu.
4. Start the client. Music Player scans the active resources and the local `music_player` directory.

With EnchantedUI installed, open the player through Mod Menu or `/mp open`. Without it, use `/mp` or `/musicplayer`.

## Commands

Both `/mp` and `/musicplayer` expose the same client-side commands.

| Command | Description |
| --- | --- |
| `/mp` or `/mp status` | Show playback state, current track, volume, and mode. |
| `/mp open` | Open the player screen; available only with EnchantedUI. |
| `/mp play` | Start the library or toggle pause/resume. |
| `/mp play <track>` | Play the first exact or partial title, album, display-name, or ID match. |
| `/mp pause` / `/mp resume` / `/mp stop` | Control playback. |
| `/mp previous` / `/mp next` | Change tracks. |
| `/mp volume` | Show the saved player volume. |
| `/mp volume <0-100>` | Set and immediately save the player volume. |
| `/mp mode` | Show the current playback mode. |
| `/mp mode <sequential\|all_loop\|single_loop\|shuffle>` | Set and save the playback mode. |
| `/mp list` | List up to the first 20 available tracks. |
| `/mp playlist` | List user playlists. |
| `/mp playlist play <name>` | Play an available user playlist by name or ID. |
| `/mp reload` | Rescan active resources and the local music directory. |

Commands are local to the client and do not require server permissions.

## Adding music

There are two data-driven registration methods. Both use the same `album.json` schema:

- [Create a music resource pack](docs/resource-pack.md) for distributable albums managed by Minecraft's resource system.
- [Mount a local music directory](docs/external-library.md) for files stored directly under the game directory.

Only distribute audio and artwork for which you have the necessary rights.

## Automatic resource-pack generator

The Mod JAR is also a standalone executable. Drop any number of `.ogg`, `.mp3`, or `.flac` files (or folders) onto the JAR, or run:

```powershell
java -jar music_player-1.0-SNAPSHOT.jar --no-dialog <audio files or folders...>
```

The generator reads embedded title, album, composer/artist, disc, track, and artwork metadata; groups tracks by album; and copies the original audio without transcoding. By default it creates a timestamped directory next to the JAR with one ready-to-enable ZIP resource pack per album. Every pack receives Minecraft's root `pack.png` icon and its own `album.json`. An album-level or track-level cover is registered only when the source audio contains decodable embedded artwork.

Use `java -jar music_player-1.0-SNAPSHOT.jar --help` for output directory, namespace, pack name, pack format, overwrite, and dialog options. If the input contains exactly one album, `--output` may name its ZIP directly. The default resource-pack format is `94`, matching this project's current Minecraft target.

## Configuration

Settings are stored at:

```text
<game directory>/config/music_player/music_player.json
```

Example:

```json
{
  "version": 1,
  "volume": 80,
  "playbackMode": "ALL_LOOP",
  "playlists": [
    {
      "id": "0d607f78-76be-4a35-a12c-e578d2aa1748",
      "name": "Favorites",
      "tracks": [
        "minecraft:music/menu/menu1",
        "example:music_player/volume_one/album/first_track"
      ]
    }
  ]
}
```

Valid playback modes are `SEQUENTIAL`, `ALL_LOOP`, `SINGLE_LOOP`, and `SHUFFLE`. The mod writes this file automatically; editing it while the game is running is not recommended. Legacy `playlists.json` data is migrated on first load.

## Building

The EnchantedUI development artifact must be available in the local Maven repository used by this workspace. Then run:

```powershell
.\gradlew.bat build --no-daemon
```

The remapped mod JAR is written to `build/libs/`.

## License

Copyright © 2026 diaoyugan (钓鱼竿呀). Project-authored source code, documentation, translations, and original assets are licensed under the [GNU General Public License v3.0 or later](LICENSE.txt). See [Copyright and licensing](COPYRIGHT.md) for the exact scope, contribution terms, trademark disclaimer, and treatment of generated packs. Bundled libraries remain under their own licenses as listed in [Third-party notices](THIRD_PARTY_NOTICES.txt).

Before importing or sharing music, cover art, or other third-party material, check that your intended use is permitted. See the [copyright, acceptable use, and liability statement](DISCLAIMER.md#copyright-acceptable-use-and-limitation-of-liability) for resource-pack distribution and copyright reporting.
