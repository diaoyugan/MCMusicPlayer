# Music Player

[English](README.md) | [简体中文](README.zh-CN.md)

Music Player 是一个纯客户端 Fabric Mod，可将 Minecraft 原版音乐、音乐唱片、资源包专辑和本地音频整理到同一个可播放音乐库中。播放器使用独立的 SDL 音频流，不会与 Minecraft 基于 OpenAL 的 `SoundEngine` 抢占设备或音源。

播放器不会在游戏启动后自动播放。需要时可以打开播放器界面，也可以只使用客户端命令控制。

## 功能

- 扫描原版背景/菜单音乐和音乐唱片。
- 从资源包加载数据驱动专辑。
- 直接挂载 `<游戏目录>/music_player` 下的本地专辑，无需制作资源包。
- 支持 Ogg Vorbis（`.ogg`）、MP3（`.mp3`）和 FLAC（`.flac`）。
- 提供歌名、作曲家、专辑、来源、封面、分层注册路径、搜索、排序、进度跳转、音量控制和四种播放模式。
- 安装 EnchantedUI 后可使用持久化用户歌单及歌单编辑器。
- 音量、播放模式和用户歌单修改后立即保存到 JSON。
- 未安装 EnchantedUI 和 Mod Menu 时仍可通过命令完整控制播放。
- 播放器界面打开时不弹出“正在播放”Toast。
- 提供游戏内版权与授权查看器，展示项目、第三方组件和贡献授权声明。

## 运行要求

- Minecraft `26.3-alpha.6`（开发环境使用 `26.3-snapshot-6`）
- Fabric Loader `0.19.3` 或更高版本
- Fabric API
- Java 25

可选集成：

- EnchantedUI `0.4.3-dev` 或更高版本：现代化播放器界面和歌单编辑器
- Mod Menu `21.0.0-alpha.1` 或更高版本：从 Mod 列表进入播放器

只使用命令播放时不需要安装 EnchantedUI 或 Mod Menu。

## 安装

1. 为受支持的 Minecraft 版本安装 Fabric Loader 和 Fabric API。
2. 将 Music Player JAR 放入游戏的 `mods` 目录。
3. 根据需要安装兼容版本的 EnchantedUI 和 Mod Menu。
4. 启动客户端。Music Player 会扫描当前启用的资源和本地 `music_player` 目录。

安装 EnchantedUI 后，可从 Mod Menu 或使用 `/mp open` 打开播放器；未安装时使用 `/mp` 或 `/musicplayer`。

## 命令

`/mp` 和 `/musicplayer` 是完全相同的纯客户端命令。

| 命令 | 说明 |
| --- | --- |
| `/mp` 或 `/mp status` | 显示播放状态、当前曲目、音量和播放模式。 |
| `/mp open` | 打开播放器界面；仅安装 EnchantedUI 后可用。 |
| `/mp play` | 开始播放音乐库，或切换暂停/继续状态。 |
| `/mp play <曲目>` | 按歌名、专辑、显示名称或 ID 查找第一个完全/部分匹配项并播放。 |
| `/mp pause` / `/mp resume` / `/mp stop` | 控制播放。 |
| `/mp previous` / `/mp next` | 切换曲目。 |
| `/mp volume` | 查看已保存的播放器音量。 |
| `/mp volume <0-100>` | 设置并立即保存播放器音量。 |
| `/mp mode` | 查看当前播放模式。 |
| `/mp mode <sequential\|all_loop\|single_loop\|shuffle>` | 设置并保存播放模式。 |
| `/mp list` | 列出音乐库前 20 首可用曲目。 |
| `/mp playlist` | 列出用户歌单。 |
| `/mp playlist play <名称>` | 按名称或 ID 播放当前可用的用户歌单。 |
| `/mp reload` | 重新扫描已启用资源和本地音乐目录。 |

这些命令只在客户端执行，不需要服务器权限。

## 添加音乐

播放器提供两种数据驱动注册方式，两者使用相同的 `album.json` 格式：

- [制作音乐资源包](docs/resource-pack.zh-CN.md)：制作可分发、由 Minecraft 资源系统管理的专辑。
- [挂载本地音乐目录](docs/external-library.zh-CN.md)：直接读取游戏目录中的音频文件。

请只分发你有权使用的音频和封面。

## 自动资源包生成器

Mod JAR 同时也是一个可独立运行的程序。可以将任意数量的 `.ogg`、`.mp3`、`.flac` 文件或文件夹拖到 JAR 上，也可以执行：

```powershell
java -jar music_player-1.0-SNAPSHOT.jar --no-dialog <音频文件或文件夹...>
```

生成器会读取内嵌的歌名、专辑、作曲家/艺术家、碟片号、曲目号和图片元数据，按专辑分组，并且不转码地复制原始音频。默认会在 JAR 所在目录创建带时间戳的输出文件夹，一张专辑生成一个可直接启用的 ZIP 资源包。每个包都有 Minecraft 资源包根目录使用的 `pack.png` 和自己的 `album.json`。只有源音频确实包含可解码的内嵌图片时，才会注册专辑或曲目封面；没有内嵌封面时不会写入 `cover` 字段。

执行 `java -jar music_player-1.0-SNAPSHOT.jar --help` 可查看输出目录、命名空间、资源包名称、格式号、覆盖和弹窗选项。输入仅包含一张专辑时，`--output` 也可以直接指定 ZIP 文件。默认资源包格式号为 `94`，与当前项目目标版本一致。

## 配置

设置保存在：

```text
<游戏目录>/config/music_player/music_player.json
```

示例：

```json
{
  "version": 1,
  "volume": 80,
  "playbackMode": "ALL_LOOP",
  "playlists": [
    {
      "id": "0d607f78-76be-4a35-a12c-e578d2aa1748",
      "name": "我的收藏",
      "tracks": [
        "minecraft:music/menu/menu1",
        "example:music_player/volume_one/album/first_track"
      ]
    }
  ]
}
```

播放模式可填写 `SEQUENTIAL`、`ALL_LOOP`、`SINGLE_LOOP` 或 `SHUFFLE`。此文件由 Mod 自动写入，不建议在游戏运行时手动修改。旧版 `playlists.json` 会在首次载入时自动迁移。

## 构建

构建前需确保当前工作区所需的 EnchantedUI 开发版本已发布到本地 Maven 仓库，然后运行：

```powershell
.\gradlew.bat build --no-daemon
```

重映射后的 Mod JAR 位于 `build/libs/`。

## 许可证

版权所有 © 2026 diaoyugan（钓鱼竿呀）。项目原创的源代码、文档、翻译和美术资源使用 [GNU General Public License v3.0 或更高版本](LICENSE.txt)许可。授权范围、贡献条款、商标免责声明和生成资源包的权利说明见[版权与授权声明](COPYRIGHT.md)，内置第三方库仍遵循[第三方软件声明](THIRD_PARTY_NOTICES.txt)列出的各自协议。

导入或分享音乐、封面及其他第三方素材前，请确认相应用途已获许可或具有其他合法依据。资源包分发、责任限制和版权投诉渠道见[版权声明、使用规范与责任限制](DISCLAIMER.md)。
