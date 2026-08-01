# 制作音乐资源包

[English](resource-pack.md) | [简体中文](resource-pack.zh-CN.md) | [返回 README](../README.zh-CN.md)

Music Player 通过 Minecraft 客户端资源系统发现专辑清单。需要对外分发专辑、与其他资源包组合，或利用原版资源包优先级进行覆盖时，建议使用此方式。

如果希望直接从带标签的音频自动生成以下结构，请参阅[自动资源包生成器](../README.zh-CN.md#自动资源包生成器)。

## 目录结构

先选择一个仅含小写合法字符且不与其他项目冲突的资源命名空间。`assets/<命名空间>/music_player/albums/` 下的每个 JSON 文件都会被当作专辑清单；推荐统一命名为 `album.json`。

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

当前项目所对应 Minecraft 版本的最简 `pack.mcmeta` 为：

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

资源包格式号会随 Minecraft 版本变化。正式发布时，请使用目标游戏版本要求的格式号。

## 专辑清单

使用 UTF-8 编码创建 `album.json`：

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

## 字段

| 位置 | 字段 | 必填 | 含义 |
| --- | --- | --- | --- |
| 专辑 | `name` | 是 | 专辑名称，同时作为侧栏注册路径名称。 |
| 专辑 | `composer` | 否 | 曲目的默认作曲家；也接受 `artist` 作为别名。 |
| 专辑 | `source` | 否 | 默认来源标签；省略时显示“资源包”。 |
| 专辑 | `cover` | 否 | 曲目的默认封面；建议使用正方形 PNG。 |
| 专辑 | `tracks` | 是 | 曲目对象数组，可以为空。 |
| 曲目 | `id` | 建议填写 | 专辑内稳定 ID；省略时使用从 0 开始的数组序号。 |
| 曲目 | `name` | 是 | 显示的歌名。 |
| 曲目 | `file` | 是 | `.ogg`、`.mp3` 或 `.flac` 音频资源。 |
| 曲目 | `composer` | 否 | 覆盖专辑作曲家；也接受 `artist` 作为别名。 |
| 曲目 | `source` | 否 | 覆盖专辑来源。 |
| 曲目 | `cover` | 否 | 覆盖专辑封面。 |

相对 `file` 和 `cover` 路径以清单所在目录为基准。也可以使用 `example:music_player/audio/song.ogg` 这样的完整 Minecraft 资源 ID。相对路径中的 `..` 可以在当前命名空间内移动，但不能越过命名空间根目录。

如果没有声明封面，播放器会使用 Minecraft 内置的音乐唱片图案。

## 稳定曲目 ID

请为每首曲目填写唯一且长期不变的 `id`。用户歌单保存的是最终生成的完整曲目 ID，因此修改命名空间、清单路径或曲目 ID 后，旧歌单项会暂时无法匹配。

对于以下清单：

```text
assets/example/music_player/albums/volume_one/album.json
```

其中 `first_track` 的最终 ID 为：

```text
example:music_player/volume_one/album/first_track
```

不支持的字符会被转为小写或替换为 `_`。主动使用只包含 `a-z`、`0-9`、`_`、`-`、`.` 的小写 ID 最稳妥。

## 安装与重新载入

1. 确保 `pack.mcmeta` 和 `assets` 位于文件夹或 ZIP 根层级，不要额外套一层目录。
2. 将文件夹或 ZIP 放入 `<游戏目录>/resourcepacks`。
3. 在 Minecraft 的资源包界面启用它。
4. 修改后使用 `/mp reload`，或按 `F3+T` 正常重载资源。

一个清单发生错误不会影响其他专辑加载。可在 `logs/latest.log` 中查看清单路径和具体错误。

## 打包检查

- 清单是合法的 UTF-8 JSON，不含注释或尾随逗号。
- 命名空间和资源路径只使用 Minecraft 允许的小写字符。
- 每个音频和封面文件都存在，且文件名大小写与 JSON 完全一致。
- 音频为 `.ogg`、`.mp3` 或 `.flac`，封面为正方形 PNG。
- 后续版本保持曲目 ID 不变。
- 已获得分发所有音频和图片的许可。
