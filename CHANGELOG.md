# Changelog

All notable changes to **LiveWhisper** (`main`) and **CB's Whispers** (`thai`) are documented in this file.

---

## [v1.0.3] - 2026-12-11
### Fixed
- `main` / `thai`：字幕窗拖动、缩放与旋转均限制在安全区；移除字幕窗拖到底部关闭的行为（`GlobalOverlay.java`、`create_overlay_translation_text.java`）。

### Added
- `main` / `thai`：顶栏一键贴边收起，识别继续运行；主界面可保存本次双语 TXT 至 Downloads 或复制全文（`MainActivity.java`、`SubtitleHistory.java`、主界面与悬浮窗布局）。
- `main` / `thai`：新增 NVIDIA NIM、GitHub Models 预设，调整 Groq 推荐模型（`LLMTranslate.java`）；版本升级至 1.0.3（versionCode 4）。

---

## [v1.0.2] - 2026-12-10
### Fixed
- **泰语版启动字幕闪退修复（`thai`）**：修正分支切换时误解压旧版模型导致与 `zipformer-thai-2024-06-20` 词表不匹配的崩溃，恢复正确 `sherpa-onnx-zipformer-thai-2024-06-20`（`encoder/decoder/joiner.int8.onnx`）。
- **词表换行符崩溃修复（`main` & `thai`）**：修复 Windows Git 自动将 `tokens.txt`、`bpe.vocab`、`base-tokens.txt`、`tiny-tokens.txt` 转为 `CRLF` 导致 `sherpa-onnx` 初始化退出（`status=255`）的问题；在 `.gitattributes` 中锁定 `app/src/main/assets/** -text`。
- **仓库归档与交接规范（`main` & `thai`）**：工程正式归档至 `E:\gitProject\LiveWhisper`，新增 `AGENTS.md` 与 `CHANGELOG.md` 规范。

### Changed
- 版本号升级至 `1.0.2`（`versionCode 3`）。
- 清理 `main` 分支残留的未用 `app/src/main/assets/pathumma/` 词表目录。

---

## [v1.0.1] - 2026-12-09
### Fixed
- **翻译防串台与防幻觉升级（`main` & `thai`）**：`LLMTranslate.java` 不再回传大模型历史译文作为对话上下文，改为派发瞬间同步截取最近 2 句原始识别文本；保持 3 线程并发池不阻塞；单轮 `system` + `user` 隔离语境与当前句，`temperature` 降至 `0.1`（`thai` 分支保留 `guy` / `bank哥` / `copter弟` 示例）。
- **云端识别人名匹配增强（`thai`）**：`NameLexicon.java` 新增英文/泰英混排不区分大小写正则匹配，支持 `P'Bank`、`P Bank`、`pbank`、`พี่ Bank` → `bank哥` 及 `N'Copter`、`น้อง Copter` → `copter弟`。

### Changed
- 版本号升级至 `1.0.1`（`versionCode 2`）。

---

## [v1.0.0] - 2026-12-08
### Added
- **通用多语种版 `LiveWhisper`（`main`）**：内置 `whisper-base` 离线模型，支持 99 语种自动检测、SwiftUI 风格深色悬浮窗、点击穿透锁定、三档字号与横竖屏自适应。
- **泰语专用版 `CB's Whispers`（`thai`）**：内置泰语离线识别模型 + `NameLexicon` 泰圈人名/CP 词典。
- **多供应商顺位容灾与测速**：支持 Groq、Google Gemini、智谱 GLM、阿里百炼、DeepSeek、OpenAI 及自定义 OpenAI 兼容端点，支持一键拉取模型列表、实时延迟测速与按顺位自动切换。
- **可选云端高精度 ASR（`CloudAsr`）**：支持 Groq / OpenAI / 自定义 Whisper 接口，限流自动冷却并回退本地识别。
