# 挂载本地音乐目录

[English](external-library.md) | [简体中文](external-library.zh-CN.md) | [返回 README](../README.zh-CN.md)

Music Player 可以直接扫描当前 Minecraft 游戏目录下的 `music_player` 文件夹。个人音乐库、大体积文件或快速测试不需要资源包和 `pack.mcmeta`，适合使用此方式。

这个文件夹是 Music Player 管理的音乐挂载点，不要与保存播放器设置的 `config/music_player` 混淆。

## 确认游戏目录

挂载根目录始终是：

```text
<游戏目录>/music_player
```

常见示例：

```text
官方启动器：%APPDATA%/.minecraft/music_player
开发环境：  <项目目录>/run/music_player
自定义实例：<实例目录>/music_player
```

应以启动器配置中实际选择的游戏目录为准，它不一定是默认 `.minecraft`。

## 目录结构

建议沿用资源包中 `music_player` 之后的结构：

```text
<游戏目录>/music_player/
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

Music Player 会递归扫描挂载根目录下的每个 `.json` 文件。统一使用 `albums/<专辑目录>/album.json`，以后就能更方便地在本地挂载和资源包注册之间迁移。

首次扫描时会自动创建挂载根目录。

## 专辑清单

本地专辑与资源包专辑使用相同的字段和继承规则：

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

专辑字段包括 `name`、`composer`/`artist`、`source`、`cover` 和 `tracks`；曲目字段包括 `id`、`name`、`file`、`composer`/`artist`、`source` 和 `cover`。专辑的 `name`、`tracks` 以及每首曲目的 `name`、`file` 必填。曲目未填写的作曲家、来源和封面会从专辑继承。

支持 `.ogg`、`.mp3` 和 `.flac` 音频；封面建议使用正方形 PNG。

## 路径与安全规则

- 相对音频和封面路径以清单所在目录为基准。
- 可以将文件放在子目录或相邻目录，但解析后的路径必须仍位于 `<游戏目录>/music_player` 内。
- 使用 `..` 越过挂载根目录的路径会被拒绝。
- 完整 Minecraft 资源 ID 只适用于资源包，不能用于本地文件。
- 文件缺失或无法读取时，该专辑清单会被跳过并写入日志。

例如，只要两个文件夹都没有离开挂载根目录，以下写法就是合法的：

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

## 稳定 ID 与用户歌单

最终曲目 ID 包含清单相对挂载根目录的路径和声明的曲目 ID。对于：

```text
music_player/albums/personal_mix/album.json
```

其中 `first_track` 的最终 ID 为：

```text
music_player:music_player/albums/personal_mix/album/first_track
```

重命名清单或上级目录会改变最终 ID。保持路径和显式曲目 ID 不变，已保存的用户歌单才能继续正确匹配。

## 重新扫描

添加、删除或修改本地专辑后执行：

```text
/mp reload
```

打开 EnchantedUI 播放器不会重新扫描音乐库，也不会中断当前曲目。正常按 `F3+T` 重载资源则会执行完整刷新。

一个专辑发生错误不会阻止其他专辑加载。如果专辑没有出现，请查看 `<游戏目录>/logs/latest.log`。

## 播放器设置位于其他目录

不要把播放器设置放在音乐挂载根目录。音量、播放模式和用户歌单会自动保存到：

```text
<游戏目录>/config/music_player/music_player.json
```

无需额外编写“挂载列表”配置文件：只要在 `<游戏目录>/music_player` 下放入合法专辑清单，播放器就会自动注册。

## 将本地专辑迁移到资源包

1. 将专辑目录复制到 `assets/<命名空间>/music_player/albums/` 下。
2. 在资源包根目录添加符合目标版本的 `pack.mcmeta`。
3. 保留 `album.json` 中的相对路径；如果重新整理了文件则同步修改路径。
4. 启用资源包，并删除或重命名本地副本，避免同一音乐重复出现。

完整打包规则见[制作音乐资源包](resource-pack.zh-CN.md)。
