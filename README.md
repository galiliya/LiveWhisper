# LiveWhisper

Android 实时内录字幕应用。捕获手机正在播放的直播或视频音频（TikTok / X Space / YouTube 等），结合本地离线语音识别（或可选云端 Whisper）与多大模型自动切换翻译，以极简深色悬浮窗实时显示双语字幕。

## 分支说明

- **`main`（默认 · 全语种通用版 `LiveWhisper`）**：
  - 默认支持「自动检测」原声语言（英 / 日 / 韩 / 泰 / 西 / 阿 / 俄等 99 语种），内置多语种离线 `whisper-base (int8)`。
  - 包名：`com.livewhisper.subtitle`
- **`thai`（泰语直播深度定制版 `CB's Whispers`）**：
  - 专为泰语直播调优，内置泰语 Zipformer Transducer + `bpe.vocab` 人名热词加权、泰语口语 Prompt 与人名/术语表。
  - 包名：`whisper.app.livesubtitle.zipformer`

## 核心特性

- **夜间深色极简 UI**：纯黑 OLED 底层、分组卡片与 0.5dp 极细分割线，单手底部操作热区。
- **一键自动开录**：授权录屏后直接弹出字幕窗并开始识别，无需额外悬浮球。
- **悬浮字幕窗交互**：
  - 顶栏一体化控制：`识别中 / 已暂停` 胶囊、居中拖动抓手、`双语 / 仅译文`、`锁定（点击穿透）`、`关闭`。
  - 原文秒上屏 + 译文按序原地更新，历史可滚动并支持「回到底部」，横竖屏自动适配并记忆窗口大小与位置。
  - 支持三档字幕字号（小 / 标准 / 大）。
- **多模型优先级与自动容错**：
  - 支持自由添加、排序多个 OpenAI 兼容翻译模型（内置 Groq / Google Gemini / 智谱 GLM / 阿里百炼 / DeepSeek / OpenAI / 自定义）。
  - 一键拉取过滤轻量模型、一键实测延迟与译文；遇 `429` 限流或额度不足自动冷却并无缝切换下一顺位。
- **可选云端高精度识别**：支持开启 Groq Whisper / OpenAI Whisper / 自定义兼容接口，关闭或异常时自动无缝回退本地离线模型。

## 构建说明

1. 克隆仓库后，按 [MODELS.md](MODELS.md) 下载对应的 `.onnx` 离线模型文件放到 `app/src/main/assets/`。
2. 在项目根目录 `local.properties` 配置本机 Android SDK 路径（`sdk.dir=...`）。
3. 使用 JDK 17 编译：
   ```bash
   ./gradlew assembleDebug
   ```

## 开源致谢

本项目基于 MIT 协议的开源项目 [Whisper-Live-Subtitle](https://github.com/botbahlul/Whisper-Live-Subtitle) 与 [sherpa-onnx](https://github.com/k2-fsa/sherpa-onnx) 二次开发。
