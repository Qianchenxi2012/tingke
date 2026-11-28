# 听刻 · 宣传短片

`film.html` 是一个在浏览器里播放的短片：9 个场景、约 60 秒，浅色纸感底，跟着四个样片（术力口 / 爵士）走完
「记录 → 写一句 → 出片 → 手账 → 时光机 → 海报 → 边界 → 片尾」。

## 怎么播放

双击 `film.html`，或拖进 Chrome / Edge。点一下屏幕开始（浏览器要求一次手势才能出声）。

| 键 | 作用 |
|---|---|
| 空格 | 暂停 / 继续 |
| M | 静音 |
| F | 全屏 |
| R | 从头重播 |

右下角有静音与全屏按钮，底部细线是进度。

## 关于声音

BGM 是用 Web Audio 现场合成的，不引用任何外部音频文件，所以没有版权问题：

- 和声 Fmaj9 → Cmaj9 → Dm9 → Bb6/9，每段 12.5 秒
- 三角波铺底（低通 1150Hz）+ 正弦低音 + 稀疏琴音（每拍 40% 概率）
- 卷积混响用程序生成的脉冲响应
- 18.2s 与 37.4s 各有一段极轻的噪声上扬，对应「出片」与「海报」

想换曲子，改 `audioStart()` 里的 `chords` 与 `beat` 即可。

## 导出成 MP4（已支持，一条命令）

```bash
./tools/build-mp4.sh
```

它做两件事：

1. `tools/render-frames.mjs` —— 用 Chrome DevTools Protocol 驱动一个无头 Chrome，
   把页面的时间轴用 `window.__seek(t)` 定在每一帧的准确时刻，再逐帧截图。
   **不用录屏**，所以 1920×1080 下文字依然锐利，54 秒 1620 帧约 6 分钟。
2. `tools/make-bgm.py` —— 用 Python 重新合成与页面里完全一致的那首曲子，输出 `promo/bgm.wav`。
   同样的和声与织体，但采样级可控，不会因为实时合成有抖动。

最后 ffmpeg 把 PNG 序列 + WAV 合成 H.264 MP4（CRF 17，yuv420p，AAC 192k）。

### 依赖

```bash
winget install --id Gyan.FFmpeg --exact
```

需要 Node 18+（用到内置 `WebSocket`）与 Python 3.10+。

### 单独跑某一步

```bash
node tools/render-frames.mjs 54 30 promo/frames promo/film.html   # 渲染帧
python tools/make-bgm.py                                          # 合成 BGM
./tools/build-mp4.sh                                              # 合成 MP4
```

### 为什么不用录屏

录屏只能拿到视口的实际像素（浏览器窗口边框、缩放、掉帧都会进画面），
而且 `animator_duration_scale` 一旦不为 1，动画会被系统跳过，录出来是跳的。
CDP 逐帧 seek 的方式每帧都是确定的，同一份代码每次跑出来的结果一致。

## 画面里的东西

- 场景 1、2、3 的卡片是按 App 的真实版式用 CSS 复刻的（白边、胶带、水彩封面、纸条、标签、记下来按钮），
  这样样片可以选具体的歌，而不是"未在播放"的空态。
- 场景 4、5、6 用的是真机截图（手账画布、时光机、海报），已 base64 内联进 HTML。
  所以 `film.html` 是单文件，换机器、发给人都不用带 assets 目录。
- 所有动效只用 transform / opacity，避免重排导致的掉帧。

## 自检方式

`?still=N` 只显示第 N 个场景并停在终态，用于截图核对排版（本项目就是用无头 Chrome 逐场景截的）。
