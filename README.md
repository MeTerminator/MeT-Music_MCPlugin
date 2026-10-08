# MeT-Music_MCPlugin

> 仅供学习交流使用，严禁大规模宣传本项目，若流量过大，将考虑限制使用。

一个基于 Paper 的 Minecraft 服务器点歌、共享播放队列与歌词展示插件。插件在服务端模拟播放进度并同步状态，本身不向 Minecraft 客户端推送真实音频。

![效果展示](.github/images/img1.png)

- **搜索与点歌**：支持 QQ 音乐和网易云音乐，按 QQ MID / 网易云歌曲 ID 添加到共享队列
- **歌词与进度**：使用 BossBar 为全体在线玩家实时显示歌词与播放进度
- **歌单浏览与播放**：按歌单 TID 查看歌曲，支持按序号播放
- **播放控制**：继续/暂停、下一首、清空队列、设置播放进度
- **状态上报**：首次启动自动生成匿名会话 ID（SID），在播放状态变化及播放期间上报状态

---

## 播放端

- 此插件不负责向 Minecraft 客户端播放音频。玩家可通过 `/mmusic sid` 打开配置的网页播放器，并使用同一 SID 接收播放状态。

## 兼容性与运行环境
- **服务器内核**：建议 Paper 1.20.x（`compileOnly io.papermc.paper:paper-api:1.20.1`，`api-version: 1.16` 对常见 Spigot/Paper 有较好兼容）
- **Java 版本**：Java 17（已在 `build.gradle` 设置 `sourceCompatibility/targetCompatibility`）

## 安装与快速开始
1. 从 Releases 下载或自行构建插件 jar。
2. 将 jar 放入服务器 `plugins/` 目录。
3. 启动服务器，插件会在 `plugins/MeT-Music/` 生成配置并分配 `sid`。
4. 进入游戏使用主命令 `/mmusic`（别名 `/music`）。

> 仅玩家可执行指令；控制台不可执行（见 `MusicCommand.onCommand()`）。

## 指令与用法
主命令：`/mmusic`（别名：`/music`）

- **帮助**
  - `/mmusic` 或 `/mmusic help` 或 `/mmusic 帮助`
- **指定平台播放并入队**
  - `/mmusic qq playmid <mid>`
  - `/mmusic netease playid <id>`
- **搜索歌曲**
  - `/mmusic qq search <关键字> [页码]`
  - `/mmusic netease search <关键字> [页码]`
  - 每页显示 10 条结果，可点击歌曲直接添加至共享播放队列
  - 多词关键字可直接使用空格分隔；仅最后一个参数在关键字后且为整数时才作为页码
- **播放搜索结果中的序号**
  - `/mmusic playsearch <序号>`（使用该玩家最近成功显示的搜索结果页及页面中显示的序号，自动沿用该页的平台）
- **查看歌单**
  - `/mmusic qq songlist <tid> [页码]`
  - `/mmusic netease songlist <id> [页码]`
  - 每页显示 10 首歌曲
- **播放歌单中的指定序号**
  - `/mmusic qq playsonglist <tid> <序号>`
  - `/mmusic netease playsonglist <id> <序号>`
- **查看共享播放队列**
  - `/mmusic playlist [页码]`
- **播放控制**
  - `/mmusic play` 继续播放
  - `/mmusic pause` 暂停播放
  - `/mmusic next` 下一首
  - `/mmusic clear` 清空播放队列
  - `/mmusic setseek <秒数>` 设置播放进度（带范围校验）
- **信息与显示**
  - `/mmusic songinfo` 查看当前歌曲信息
  - `/mmusic setbossbar` 切换歌词 BossBar 显示状态（对自己）
  - `/mmusic sid` 查看并点击复制当前 SID，或点击打开播放器链接

Tab 补全：提供一级命令和对应平台子命令，按输入前缀过滤。

搜索、歌单和直接点歌必须指定 `qq` 或 `netease`；旧的无平台命令会提示新用法。播放、暂停、下一首等控制命令保持不变，作用于全服混合队列。相同平台、相同 ID 不重复入队，不同平台的同名 ID 可以共存。暂停时使用 `setseek` 保持暂停。

## 配置
- 路径：`plugins/MeT-Music/config.yml`
- 首次启动自动写入：
  ```yml
  sid: <自动生成的UUID>
  player-url: 'https://music.met6.top:444/player/?sid={sid}'
  ```
- 说明：`sid` 为空时，插件会在首次启动时生成 UUID 并写回配置文件。它用于区分播放器会话和上报播放状态，通常无需手动修改。`player-url` 可配置播放器地址，其中所有 `{sid}` 都会替换为当前 SID。

## 外部接口与隐私说明
插件会访问以下接口（域名 `https://music.met6.top:444`）：
- 获取歌曲地址、信息与时长：`/api/web/song/url/v1?id=<id>&level=<level>&platform=<platform>`
- 获取歌词（LRC）：`/api/v1/lrc?mid=<id>&platform=<platform>`
- 搜索：`/api/web/cloudsearch?keywords=<encoded>&limit=<n>&offset=<n>&type=1&platform=<platform>`
- 歌单详情与曲目：`/api/web/playlist/detail?id=<id>&platform=<platform>`、`/api/web/playlist/track/all?id=<id>&limit=<n>&offset=<n>&platform=<platform>`
- 播放状态上报：`/api/v1/collect/feedback/mcplugin`

其中 `platform` 为 `qq` / `netease`，请求音质分别为 `hq` / `exhigh`。歌单曲目按最多 100 首分批读取，页面仍显示 10 首。不可播放（空 URL）或无有效时长的歌曲不会加入队列，名称、专辑和歌手为空时使用占位文字。本地音乐的字符串 ID 和相对地址也可处理。

上报字段示例（见 `ApiClient.reportPlaybackStatus()`）：
- `event`：play/pause/progress
- `sessionId`：服务器匿名会话 ID（来自 `config.yml` 的 `sid`）
- `userId`：当前固定为 `null`
- `songMid`：QQ MID 或网易云歌曲 ID 字符串
- `songSource`：`qqmusic` / `netease`
- `status`：播放状态布尔值
- `currentTime`：当前进度（秒）
- `systemTime`：系统时间戳

开始播放、继续播放、暂停和跳转进度时会立即提交上报；播放期间约每 10 秒上报一次 `progress`。清空队列、队列结束和插件关闭时会发送当前歌曲的暂停状态。网络上报按顺序执行，设置连接和读取超时；关闭插件时最多等待 5 秒完成待发送上报。

网易云同步播放需要已部署支持 `songSource=netease` 的后端及网页播放器；接口返回空播放地址时通常是资源不可用或上游权限限制，插件会提示点歌失败。

如需停用上报或更换接口，请修改源码常量并自行构建。

## 构建与开发
本仓库已包含 Gradle Wrapper。

- **构建**
  ```bash
  ./gradlew build
  ```
  `build` 包含回归测试；单独运行测试可使用 `./gradlew test`。测试使用本地模拟 HTTP 接口和 Bukkit mock，不上报线上播放状态。

  产物位于 `build/libs/*.jar`

- **本地测试运行**（需准备 Paper 服务端）
  `build.gradle` 使用了 `xyz.jpenilla.run-paper`：
  ```groovy
  tasks {
      runServer {
          minecraftVersion("1.20")
      }
  }
  ```
  启动本地测试服务端：
  ```bash
  ./gradlew runServer
  ```

- **主要源码结构**
  - 插件主类：`src/main/java/top/met6/metmusic/MetMusicPlugin.java`
  - 指令处理：`src/main/java/top/met6/metmusic/command/MusicCommand.java`
  - 播放管理：`src/main/java/top/met6/metmusic/manager/MusicPlaybackManager.java`
  - 歌词 BossBar：`src/main/java/top/met6/metmusic/bossbar/LyricBossbarDisplay.java`
  - 对外 API：`src/main/java/top/met6/metmusic/api/ApiClient.java`
  - 数据模型：`src/main/java/top/met6/metmusic/data/`
  - 插件清单：`src/main/resources/plugin.yml`（主命令 `mmusic`；别名 `music`）

## 贡献指南
- **讨论与问题**：请先在 Issues 中搜索，若没有重复再新建，附上详细复现步骤与日志。
- **开发环境**：JDK 17，推荐使用 IntelliJ IDEA。编码 UTF-8。
- **分支策略**：
  - 功能分支：`feature/<short-desc>`
  - 修复分支：`fix/<short-desc>`
- **提交规范**：推荐使用 Conventional Commits，例如：
  - `feat: 支持播放搜索结果序号`
  - `fix: 修复歌词进度越界导致的 NPE`
- **代码风格**：保持一致的 Java 风格，避免无意义的重排与格式化改动。
- **PR 要求**：
  - 描述改动动机与效果，截图或日志更佳
  - 关联相关 Issue（如有）
  - 新增/变更功能应同步更新 `README.md`
  - 通过基本构建与自测（`./gradlew build`、必要时 `./gradlew runServer`）

## 已知限制
- 不在客户端播放真实音频，仅基于歌词时间轴与 BossBar 做可视化。
- 需要外网访问 `music.met6.top:444`。
- 播放队列为全服共享的双平台队列；相同平台、相同歌曲 ID 不会重复入队。
- `playsearch` 仅使用该玩家最近查看的搜索结果页，序号与页面中显示的全局序号一致。
- 歌单首次读取时会一次获取全部歌曲并缓存在内存中；插件运行期间不会自动刷新该歌单缓存。

## 许可证
本项目使用 **MIT License** 开源，详见 `LICENSE`。

## 致谢
- Paper & Spigot 团队
- Gson（JSON 解析）
- 所有为本项目提出建议与贡献的朋友
