# AGENTS.md — LiveWhisper / CB's Whispers 项目交接与开发规范

本文件为所有接手本项目的 AI 助手与开发者提供统一架构说明、硬性约束及发布流程。**任何代码修改前请务必先完整阅读本文件。**

---

## 1. 项目概览与双分支结构

- **GitHub 仓库**：`https://github.com/galiliya/LiveWhisper`（Public）
- **Git 提交署名**：`gali <galiliya@users.noreply.github.com>`（已在本地 `.git/config` 配置，切勿改回旧用户名）
- **双分支定位（同一套 UI 与翻译引擎，面向不同目标群体，包名独立）**：

| 分支 | App 名称 | `applicationId` | 内置离线 ASR 模型 | 特色能力 |
| :--- | :--- | :--- | :--- | :--- |
| **`main`** | **LiveWhisper** | `com.livewhisper.subtitle` | `whisper-base`（int8，支持 99 语种自动检测） | 通用全语种实时字幕、通用人名/术语提示词 |
| **`thai`** | **CB's Whispers** | `whisper.app.livesubtitle.zipformer` | `sherpa-onnx-zipformer-thai-2024-06-20` + `whisper-tiny` | 泰语直播专用、内建泰圈人名与 CP 称呼词典 (`NameLexicon.java`)、泰语 Few-shot 翻译示例 |

> **注意**：两条分支均是独立 App，修改通用逻辑（如翻译并发、防幻觉、UI、CloudASR、VAD 参数）时，**原则上需同步应用到 `main` 和 `thai` 两个分支**（除非明确说明仅限泰语版）。

---

## 2. 本地环境与关键目录

- **工程根目录**：`E:\gitProject\LiveWhisper`
- **JDK**：`E:\Software\jdk-17.0.11`（`JAVA_HOME`）
- **Android SDK**：`E:\Software\AD_SDK`（`ANDROID_HOME`，ADB 位于 `E:\Software\AD_SDK\platform-tools\adb.exe`）
- **编译命令**：
  ```powershell
  $env:JAVA_HOME='E:\Software\jdk-17.0.11'
  $env:ANDROID_HOME='E:\Software\AD_SDK'
  .\gradlew.bat assembleRelease --no-daemon
  ```
- **签名文件（已 gitignore，禁止提交）**：
  - `keystore.properties`
  - `app/release-keystore.jks`
- **本地模型归档（已 gitignore）**：`_models_cache/`
  - `_models_cache/main/whisper/base-{encoder,decoder}.int8.onnx`
  - `_models_cache/thai/pathumma/{encoder,decoder,joiner}.int8.onnx`（对应 `sherpa-onnx-zipformer-thai-2024-06-20`，**切勿混入旧版模型**）
  - `_models_cache/thai/whisper/tiny-{encoder,decoder}.int8.onnx`
  - `_models_cache/silero_vad.onnx`
- **本地 Release APK 归档（已 gitignore）**：`_releases/`

---

## 3. 核心架构与硬性开发约束

### 3.1 技术栈与 UI 约束
- **Java + XML View 体系**（`minSdk 29`, `compileSdk 33`, `targetSdk 33`），**不使用 Jetpack Compose**，不新增第三方 UI 库。
- 深色夜间 SwiftUI 风格浮窗与主界面，支持点击穿透锁定、横竖屏自适应与位置记忆、三档字号、双语/仅中文切换。
- 保留现有 View ID 与交互流畅性，不增加多余操作步骤。

### 3.2 ASR 与资源文件安全红线（极易踩坑）
1. **词表与文本资产必须保持纯 `LF` 换行符**：
   - `.gitattributes` 已锁定 `app/src/main/assets/** -text`。
   - `tokens.txt`、`bpe.vocab`、`base-tokens.txt`、`tiny-tokens.txt` 若出现 `\r\n`（CRLF），`sherpa-onnx` C++ 底层在初始化时会直接调用 `exit(-1)`（`status=255`）导致启动字幕瞬间闪退！
   - 打包前务必确认文本类资产 `hasCR=False`。
2. **分支切换必须同步替换 `.onnx` 模型**：
   - 由于 `*.onnx` 被 `.gitignore` 忽略且文件超过 GitHub 100 MB 限制，切换 `main` ↔ `thai` 时必须从 `_models_cache/` 同步对应分支的 `.onnx` 到 `app/src/main/assets/`：
     - 切到 `main`：移除 `assets/pathumma` 与 `assets/whisper/tiny-*.onnx`，放入 `assets/whisper/base-*.onnx`。
     - 切到 `thai`：移除 `assets/whisper/base-*.onnx`，放入 `assets/pathumma/*.onnx` 与 `assets/whisper/tiny-*.onnx`。
   - 开发结束后，**默认把本地工作区切回 `main` 分支**并保持 `git status` 干净。

### 3.3 大模型翻译并发与防幻觉规范
- **必须保持并发翻译池**（`LLMTranslate.TRANSLATE_POOL`，当前为 3 线程）：严禁改成单线程串行阻塞队列，否则单句网络抖动会拖慢整屏字幕。
- **严禁将大模型历史译文喂回上下文**：`LLMTranslate.RECENT_SOURCES` 仅在派发翻译瞬间同步截取**最近 2 句原始 ASR 文本**，以单轮 `system` + `user` 形式发送（明确区分 `【上文参考】` 与 `【当前句】`），`temperature = 0.1`。

### 3.4 安全与隐私红线
- **严禁向 Git 仓库提交**任何密钥、签名文件或用户私密 Key：
  - `*.jks`、`*.keystore`、`keystore.properties`
  - `*.onnx`
  - 用户测试过的 Groq / Gemini / GitHub Token（GitHub Token 只通过 `git -c "http.extraHeader=..."` 临时传入，**严禁写入 `.git/config`**）。
- **GitHub Release 标题必须使用纯英文**（例如 `LiveWhisper v1.0.3`），正文可用中英双语说明；截图/宣传图中禁止出现中文。

---

## 4. 日常开发与发版

日常修改只记录到 CHANGELOG.md 的「未发布」区，进行本地构建、测试和必要的本地提交。测试包单独存放，不覆盖正式归档。默认不递增版本号、不推送、不打 Tag、不创建 GitHub Release。

**只有用户明确要求发版时**，才将本次待发布的改动合并为一个版本，并按以下顺序执行：

1. **记录修改日志**：
   - 在 `CHANGELOG.md` 顶部新增本次版本条目，写明变更日期、涉及分支（`main` / `thai`）、具体修复/新增点与涉及文件。
2. **递增版本号**：
   - 修改 `app/build.gradle` 中的 `versionCode`（每次 `+1`）和 `versionName`（按语义化版本递增，如 `1.0.2` → `1.0.3`）。
   - 确保可直接覆盖安装上一版，无需用户卸载重装。
3. **编译校验（双分支按需）**：
   - 运行 `.\gradlew.bat assembleRelease --no-daemon` 确认构建通过，将签名 APK 复制到 `_releases/` 并按 `<App>-v<Version>-release.apk` 命名。
   - 若用户手机已连接 ADB，先用 `adb install -r` 安装并抓取 `logcat` 实测确认无崩溃、功能正常。
4. **规范 Git 提交与推送**：
   - Commit Message 使用 Conventional Commits 格式（如 `fix: ...`、`feat: ...`、`chore: ...`）。
   - 推送对应分支（`main` / `thai`）及新版本 Tag（如 `v1.0.3`）到 `origin`。
5. **同步 GitHub Release**：
   - 若用户提供了有效 GitHub Token，创建对应 Tag 的 GitHub Release（英文标题 `LiveWhisper vX.Y.Z`）并上传最新签名 APK；若无可用 Token，则明确告知用户本地已生成的 APK 路径及待推送提交。
