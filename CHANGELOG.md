# Changelog

All notable changes to **LiveWhisper** (`main`) and **CB's Whispers** (`thai`) are documented in this file.

---

## 未发布

- 2026-12-16 · main / thai · 字幕窗支持隐形边缘拖拽。左右调宽、上下调高、四角自由缩放，固定对边，保留中心手势与双指缩放（RotatingOverlay、GlobalOverlay、OverlayPose、CaptionStyle、OverlayPoseTest）。

---

## v1.2.6 · 2026-12-16 (thai)

- 双击字幕显示或隐藏工具栏，工具栏不透明度可单独调节。背景设为 0% 并隐藏工具栏后，正常跟随时只显示字幕（CaptionStyle、create_overlay_translation_text、overlay_subtitle_window.xml、strings.xml）。
- 移除常驻缩放箭头。双指缩放浮窗，长按拖动，直接滑动翻看历史。单击字幕仍可打开精听菜单。支持旋转后的尺寸限制和位置记忆（CaptionScrollView、RotatingOverlay、GlobalOverlay、OverlayPose、OverlayPoseTest）。
- 移除字幕显示范围、应用选择界面和使用情况访问权限（ForegroundFilter、AndroidManifest.xml、MainActivity、dialog_translation_settings.xml）。
- 更新发版流程和版本号（AGENTS.md、app/build.gradle，versionCode 19）。

---

## v1.2.5 · 2026-12-16 (thai)

- 字幕浮窗支持四向独立旋转、分方向记忆尺寸和位置、收起后恢复到最新字幕，优化锁定穿透（GlobalOverlay、RotatingOverlay、OverlayPose、create_overlay_translation_text、overlay_subtitle_window.xml）。
- 支持背景和文字独立不透明度、预设、描边和阴影（CaptionStyle、CaptionText、item_overlay_subtitle.xml）。
- 可选仅在指定前台应用显示，本地判断，默认关闭（ForegroundFilter、MainActivity、dialog_translation_settings.xml、AndroidManifest.xml）。

---

## [v1.2.4] - 2026-12-14
- `thai`：离线泰语恢复 450 ms 静音、4.8 秒长句参数，保留 6.5 秒连续讲话保护、三线程 Zipformer 和重叠去重。云端断句不变（AudioCaptureService.java）。
- `thai`：独立短答不与残句合并，泰中常见应答本地直译，尊重用户词典并保留两句原文上下文。根据明确线索提示直播打字、活动场地和演奏语境（SpeechJoiner.java、LLMTranslate.java、ThaiScene.java）。
- `thai`：增加短答和语境回归测试（ThaiHybridTest.java）；app/build.gradle 升级到 1.2.4（versionCode 17）。

---

## [v1.2.3] - 2026-12-14
- thai：保留独立短答，按音频边界、音高变化和后句活动决定合并；限制积压、慢云识别退避、单配置首译检查（AudioCaptureService、LiveSpeech、CloudAsr、LLMTranslate）。
- thai：新增可选长句临时中文预览，同一字幕行转正、隔离历史；拆分会话状态，暂停收尾，原声滚动缓存（SpeechWindow、LiveSession、MainActivity、create_overlay_mic_button、create_overlay_translation_text、ReviewAudio、SubtitleReview、dialog_translation_settings.xml、strings.xml、RECOGNIZING_STATUS）。更新单测与 app/build.gradle。

---

## [v1.2.2] - 2026-12-14
### Changed
- `thai`：首次识别后优先提交原文，保留短句合并。疑难句仅等待本地备选最多 350 ms，超时按主句翻译，忽略迟到结果；按首次耗时和采样长度预估补识别成本，跳过高开销片段，缩小触发范围（`AudioCaptureService.java`、`ThaiCandidate.java`）。
- 离线泰语断句静音调整为 400 ms，长句从 4 秒起寻找停顿，保留 6.5 秒连续讲话保护；实时 Zipformer 使用 3 线程。云端断句、手动精听和翻译池不变。
- 增加等待预算及耗时预估测试（`ThaiCandidateTest.java`），`app/build.gradle` 升至 1.2.2（versionCode 15）。

---

## [v1.2.1] - 2026-12-14
### Changed
- `thai`：开启智能纠错的离线泰中大模型字幕对疑难句最多补识别一次。连续讲话强制断开后尝试带前句解码，按时间戳与句首对齐。积压、超时或对齐失败沿用原文（`AudioCaptureService.java`、`SpeechWindow.java`）。
- 两个可信候选随同一次翻译请求发送。对齐后称呼冲突时使用代词，明确换人、否定或数字冲突保留主句。补充比较、借用、转交和归属提示，手动精听也分隔并列归属。保留原始字幕、三线程及两句原文上下文（`ThaiCandidate.java`、`LLMTranslate.java`）。
- 新增候选和缓冲区回归测试（`ThaiCandidateTest.java`），`app/build.gradle` 升至 1.2.1（versionCode 14）。

---

## [v1.2.0] - 2026-12-13
### Changed
- `thai`：翻译高级设置新增自动、单人直播、多人直播、影视剧场景，按原文匹配节目、粉圈和礼物术语，兼容模型分解形式的泰文元音，区分并列归属，取消默认多人假设（`ThaiScene.java`、`MainActivity.java`、`dialog_translation_settings.xml`、`strings.xml`）。
- 扩展归属、亲属、量词、混杂英文和残句检查。可疑译文先显示，可用紧邻后句原文异步复核，沿用三线程与每分钟四次上限（`TranslationQuality.java`、`LLMTranslate.java`）。
- 按称呼、连接词和未完成的英文片段短暂等待，保留独立回答和问句（`SpeechJoiner.java`、`AudioCaptureService.java`）。
- 新增本地识别候选选择、单句重译对比。可选 Whisper Tiny 英文候选实验默认关闭，不自动覆盖字幕（`SubtitleHistory.java`、`SubtitleReview.java`）。补充 `ThaiSceneTest.java`，`app/build.gradle` 升至 1.2.0（versionCode 13）。

## [v1.1.1] - 2026-12-13
### Fixed
- `thai`：单句菜单增加「指定人名重译」，从词典选择这句确认听到的名字。只作用于本次翻译，保留原始识别文字，不写入实时上下文（`SubtitleReview.java`、`NameLexicon.java`、`LLMTranslate.java`）。
- 紧接猜声音问题的两种误识别增加语境检查，未确认时不指定人物，手动确认后本地预览声音归属问句，不调用 API。补充回归测试（`TranslationQuality.java`、`ReviewTest.java`），升级到 1.1.1（versionCode 12，`app/build.gradle`）。

---

## [v1.1.0] - 2026-12-13
### Added
- `thai`：点击浮窗字幕或从主界面字幕历史选择任意一句，支持精听重译、仅重译、听原声、复制、对比选择和恢复原版。导出跟随选择（`SubtitleReview.java`、`SubtitleHistory.java`、`MainActivity.java`、`create_overlay_translation_text.java`、`strings.xml`）。
- 默认在应用私有临时文件缓存本次播放音频，每小时约 115 MB，可关闭或清除。停止监听后可回听，新会话或进程退出清理。精听使用独立本地识别器，回放排除自身采集（`AudioCaptureService.java`、`ReviewAudio.java`）。
- 主动重译向当前可用的大模型发送文字候选、最多前 6 后 4 句识别原文，一次请求可能产生费用。实时翻译仍用两句原文和三线程（`LLMTranslate.java`）。新增选择、上下文及缓存测试（`ReviewTest.java`），升级至 1.1.0（versionCode 11，`app/build.gradle`）。

---

## [v1.0.9] - 2026-12-13
### Changed
- `thai`：离线泰语长句从 4.8 秒起优先在短停顿断开，保留 6.5 秒保护。用最近音频补足句首最多 160 ms、句尾最多 64 ms，强制提交后重置检测状态并保持时间轴连续（`AudioCaptureService.java`、`SpeechWindow.java`）。
- 泰中字幕区分礼称、自称和明确亲属，按句提示 Bonus、奖金和片尾字幕等多义词（`TranslationQuality.java`）。
- DeepSeek 官方直连连续两次网络连接失败时，如有可用备用模型，短暂让备用模型接替。记录失败阶段与异常类型，不增加重试或权限（`LLMTranslate.java`、`TranslationDiagnostics.java`）。
- 增加断句、称谓和网络恢复测试（`ThaiSessionTest.java`），版本升级至 1.0.9（versionCode 10，`app/build.gradle`）。

---

## [v1.0.8] - 2026-12-13
### Fixed
- `thai`：DeepSeek 官方 HTTPS 直连关闭思考，输出上限调整为 300 tokens，默认预设更新为 `deepseek-flash`。自定义官方地址同样生效，其他供应商保留原参数与顺序（`LLMTranslate.java`）。
- 翻译日志区分 HTTP 成功与正文可用，记录结束原因、输入、输出和推理 token 数（缺失用 -1）。分会话统计非复核请求的空回复率与字幕备用接替率，不记录原文、译文或密钥（`TranslationDiagnostics.java`、`TranslationDiagnosticsTest.java`）。
- 升级至 1.0.8（versionCode 9，`app/build.gradle`）。

---

## [v1.0.7] - 2026-12-13
### Fixed
- `main` / `thai`：简中翻译按句提示泰语集数、季数和影视词汇。结合看剧语境处理 EP17 的两种近音误识别，只规范化翻译输入，保留原始字幕。单一集数误译为同数时间时尝试本地修正，数字冲突沿用有限复核（`ThaiMediaTerms.java`、`LLMTranslate.java`、`TranslationQuality.java`）。
- 新增集数、时间和混合单位回归测试（`ThaiMediaTermsTest.java`），升级至 1.0.7（versionCode 8，`app/build.gradle`）。

---

## [v1.0.6] - 2026-12-13
### Changed
- `main` / `thai`：泰语连续讲话超过约 6.5 秒时提交当前语音，优先利用较早的停顿，降低长段等待（`AudioCaptureService.java`、`SpeechJoiner.java`）。
- 按当前原文提供泰语短语、付费对象与称呼提示，检查时间词误译、异常称谓和疑似角色颠倒。泰语版移除无关姓名示例，补充完整姓名参考（`LLMTranslate.java`、`TranslationQuality.java`、`TranslationQualityTest.java`）。
- NVIDIA 明确返回 `DEGRADED` 且无法调用时，该模型冷却 90 秒。按已配置顺序选择其他可用模型，保留每句一次复核限制（`LLMTranslate.java`）。
- 版本升级到 1.0.6（versionCode 7，`app/build.gradle`），包含未单独发布的 1.0.5 改动。

---

## [v1.0.5] - 2026-12-12
### Changed
- `main` / `thai`：优化泰语直播口语、问句、称谓和未完句的翻译提示，区分 GLM 与 NVIDIA。泰语版保留原文，按句提供词典参考（`LLMTranslate.java`、`NameLexicon.java`）。
- 泰语断句采用 450 ms 静音、280 ms 最短语音和 6 秒目标时长，短连接词最多等 480 ms。对相邻未完句允许下一模型结合后文独立复核，仍限每句一次、每分钟四次，可能增加 API 用量（`AudioCaptureService.java`、`SpeechJoiner.java`）。
- 增加英中文混杂、长片段重复、口语直译与数量异常检测，记录复核结果，补充回归测试（`TranslationQuality.java`、`TranslationQualityTest.java`）。升级到 1.0.5（versionCode 6，`app/build.gradle`）。

---

## [v1.0.4] - 2026-12-12
### Added
- `main` / `thai`：高级设置新增智能译文纠错，默认开启。可疑译文由下一可用模型按原文独立重译，最多一次，每分钟最多 4 次，可能产生额外费用。保留 3 线程与最近两句原文，针对 Nemotron 3.5 Bolt 和泰语数字、称谓调整提示（`LLMTranslate.java`、`TranslationQuality.java`、`MainActivity.java`、`dialog_translation_settings.xml`、`strings.xml`）。
- 增加语音片段、识别排队、推理和字幕返回耗时统计，短连接词有限等待合并（`AudioCaptureService.java`、`SpeechJoiner.java`）。

- `thai`：泰语 Zipformer 断句静音阈值调整为 320 ms，最短语音 220 ms，目标最长语音 5 秒。切换其他语言使用原参数（`AudioCaptureService.java`）。

### Fixed
- `main` / `thai`：新会话清空历史和翻译上下文，停止后保留在途译文，纠错按原编号更新，不强制滚动旧字幕（`create_overlay_translation_text.java`、`AudioCaptureService.java`）。
- 修复 Google 自动检测模式将嵌套响应和语言代码显示为字幕的问题（`AudioCaptureService.java`）。
- 版本升级至 1.0.4（versionCode 5，`app/build.gradle`）。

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
