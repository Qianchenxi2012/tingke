# 听刻 · Android Demo

在**不做任何截图、不做截图识别**的前提下，读取系统正在播放的媒体会话，自己画一张
「纯净播放卡」：没有状态栏、没有导航栏、没有平台 UI、没有别人的弹窗 —— 因为它一个像素都不是截来的。

这是产品规划（见 `docs/01-产品规划与可行性分析.md`）里 **「路径 ③ 渲染纯净卡」** 的技术验证 Demo。

> **界面已重构为手账风**：底部导航三页（记录 / 手账 / 设置），三套可选纸样（马卡龙 / 小清新 / 水粉），
> 记录以拍立得卡片 + 胶带 + 纸条呈现。设计数值与验收口径见 `docs/03-视觉基线.md`。

---

## 它做了什么

| 能力 | 实现方式 |
|---|---|
| 读取当前播放的歌 / 视频 | `MediaSessionManager.getActiveSessions()` |
| 歌名、歌手 / UP主、专辑、时长 | `MediaMetadata` 的 TITLE / ARTIST / ALBUM / DURATION |
| 封面 | `METADATA_KEY_ALBUM_ART` / `ART` / `DISPLAY_ICON`，读出后降采样到 512px |
| 播放进度 | `PlaybackState.position` + `(now - lastPositionUpdateTime) × speed` 外推，每秒刷新 |
| 秒数显示 | `3:07 / 5:25` + `第 3 分 7 秒` 双呈现 |
| 片段范围 | 「标记片段起点」→ 再「记下来」，落成 `1:20 – 1:45 · 25 秒` |
| 来源平台 | 由包名推断（B站 / 网易云 / QQ音乐 / 酷狗 / 酷我 / 喜马拉雅 / Apple Music / Spotify / YouTube） |
| 编辑 / 删除单条 | 长按手账里的卡片；删除会连带清掉该条封面 |
| 导出卡片为图片 | 用 `GraphicsLayer` 把卡片自身录成 PNG，走系统分享，不涉及截屏权限 |
| 桌面小组件 | 2×2，显示最近一条，点一下继续记 |
| 卡片 | 纯 Compose 自绘，宽度自适应 260–440dp |

**B站 特别处理**：B站 把 UP主 放在 `DISPLAY_SUBTITLE`（形如「某某UP主 · 12.3万播放」）或 `ARTIST` 里，
所以先洗掉「播放 / 弹幕 / 点赞」这类噪声再取作者；分P 读 `TRACK_NUMBER` / `NUM_TRACKS`，
大于 1 时卡片右上角显示 `P3/12`；直播或未上报时长时显示「时长未知」，进度条退化为静态轨道。

## 它刻意没做

- ❌ 截屏 / MediaProjection / 无障碍服务
- ❌ 读取通知内容（`NotificationListenerService` 是空实现，只为拿授权）
- ❌ 网络请求、上传、云同步
- ❌ 图片存储（封面只在内存里，落库只存文字字段）

## 运行

1. 用 Android Studio 打开本目录（Gradle 8.9 / AGP 8.6.1 / Kotlin 2.0.21 / compileSdk 35）。
2. 真机运行（模拟器没有别的 App 在播放，读不到会话）。
3. 首次进入会看到「还需要一步」—— 点按钮进入 **设置 → 通知使用权 → 听刻**，打开开关（部分机型叫「通知使用权限」/「通知读取权限」）。
4. 回到 App，先去网易云音乐或 B站 播一首歌，再切回来看卡片。

命令行：

```bash
./gradlew assembleDebug
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

### 本机环境（已配置好，仅记录备查）

| 项 | 位置 |
|---|---|
| Android SDK | `D:\Android\AndroidSDK`（API 35 + Build-Tools 35.0.0 + Platform-Tools 37.0.1） |
| Gradle 用户目录 | `D:\Android\gradle-home`（`GRADLE_USER_HOME`，依赖与 wrapper 发行包都落这里） |
| JDK | `C:\Program Files\Java\jdk-21.0.10`（**不要用 jdk-22**，AGP 8.6 不支持） |
| 项目 SDK 声明 | `local.properties` 的 `sdk.dir=D:\Android\AndroidSDK`（已 gitignore） |

环境变量 `ANDROID_HOME` / `ANDROID_SDK_ROOT` / `GRADLE_USER_HOME` 已写到用户级，改完需**重启 Android Studio** 才生效。
首次 Sync 会下载 Gradle 8.9 发行包（约 130 MB）到 `D:\Android\gradle-home\wrapper\dists`，之后不再下载。


## 权限说明

只有一个敏感权限：**通知使用权**（`BIND_NOTIFICATION_LISTENER_SERVICE`）。

Android 从 4.3 起就不允许普通应用直接读取别家的播放状态，`MediaSessionManager.getActiveSessions()`
要求调用方是一个已授权的 `NotificationListenerService`。这是唯一的路，也是唯一需要用户手动开的东西。
本应用的该 Service 是空类，不覆写任何回调，因此不会接触通知内容。

## 关于「华为右拉菜单」

华为侧边面板 / 服务卡片的可用宽度通常在 **300–340dp**，且容器高度受限、背景多为深色。
所以卡片不是按全屏页面设计的：

- 主体信息压在 3 行以内（封面 + 标题 + 作者 + 平台角标）；
- `< 300dp` 自动切紧凑布局：封面 44dp、标题单行、隐去「第 X 分 Y 秒」与页脚；
- `>= 380dp` 才展开到 68dp 封面和更松的间距；
- 无投影、只有 0.5dp 描边，贴在面板上不会出现「卡片叠卡片」的脏边。

Demo 里用滑杆模拟容器宽度（260–440dp），可以直接看到在 300dp 窄容器下的实际效果。
真正把卡片塞进华为侧边栏需要做 **服务卡片（AppWidget / Glance）**，属于下一步。

## 已知限制

1. **轮询间隔 1 秒**：`MediaSessionManager` 没有跨进程元数据回调，只能定时读。切歌最多延迟 1 秒。
2. **进度可能不准**：部分 App 不上报 position（一直是 0），或上报后不更新 `lastPositionUpdateTime`，此时进度会停在原地 —— 这是数据源问题，不是算法问题。
3. **部分 App 拿不到封面**：取决于对方是否把 artwork 放进 MediaMetadata。
4. **OEM 会杀后台**：华为/小米等对通知使用权服务有清理策略，授权后仍可能失效，回来后 App 会重新检查并提示。
5. **DRM / 直播**：直播无时长；受 DRM 保护的音视频可能没有任何元数据。
6. **不能跨 App 拿到「你在听哪个歌单」**：那是各家的私有数据，不在 MediaSession 里。

## 下一步

- [ ] 服务卡片（Glance）版本，真正挂进侧边栏 / 桌面
- [ ] 分享菜单接收入口（`ACTION_SEND`，双端稳定）
- [ ] 封面落盘 + SQLite，做时间线持久化
- [ ] 卡片导出为图片（`Picture` / Canvas 截图自身，不涉及系统截屏）
- [ ] 卡片主题（3 套起步）
