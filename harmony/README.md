# 词汐 · HarmonyOS

## 0.16.0（32）验证边界

本轮共用湖绿花体 ф、风景和透光圆角控件。已用本机 OpenHarmony 26 SDK（26.0.0.38）适配副本，按 default 设备类型构建。在 OpenHarmony 7.0.0.39 的 1280 × 800 模拟器上安装专用调试签名包，实走 36 关 132 题，包含答错、强制退出和恢复进度。保留了 75 张过程图及题库、签名、安装记录。此配置与下面的商用 HarmonyOS NEXT 项目须区分。调试包只适用对应模拟器，另有未签名包。当前没有华为商用签名和真机测试。

## 商用 SDK 工程

使用 DevEco Studio 打开本目录。工程采用 ArkTS、ArkUI 和 Stage 模型，最低 HarmonyOS NEXT API 12。选择本地匹配的 HarmonyOS SDK，在 Signing Configs 里配置自己的调试签名后可运行 entry。命令行环境可执行 `hvigorw assembleHap --mode module -p module=entry@default -p product=default`。应用标识是 `studio.tingye.reader`，正式发布前需核实鸿蒙应用标识和签名归属。

## 0.15.1（30）验证范围

已将键盘避让设置移到页面加载完成后。当前机器缺少匹配的商业 HarmonyOS SDK 和华为签名材料，未生成华为手机安装包。另交付的 OpenHarmony API 26 适配工程已在 QEMU 测试启动、36 关和通关后重开，两种工程的设备配置和签名不同。

## 可用范围

- 「学习」点搜索栏进入全屏查词，输入框上方列出候选词，支持中文释义、俄语前缀和已收录名词的变格词形。单击六格表中的一行可以查看对应的俄语疑问词和用法。
- 搜索栏下可直接进入「中文学俄语」「易错点」和「生活指南」。6 个阶段共 36 关，包含 108 道双向选译题、24 道语法填空。100 组易错辨析按主题选择，120 段生活对话轻触展开中译和回复。关卡、练习位置及最近浏览的场景分别保存在本机。
- 「专业词库」按 26 个专业收录 447 条中俄核心术语。可以从首页搜索，也可以进入分类按中文、俄文检索。俄语查询兼容大小写、重音和 ё / е。这一版仅打包核心术语。
- 「斩词」优先排到期词，再按词书顺序选新词。学习记录按词条写入本机 Preferences。已学词在各书之间共享。这个客户端目前采用按答题表现调整间隔的简化排程。
- 「陪练」支持通义千问中国大陆 API 和 DeepSeek API。密钥仅在当前运行期间使用，切换服务会清空密钥和对话。每次发送附带本次关联词条和最多四轮历史。等待时可以停止请求。离线查词、看例句、放录音、复习均可独立使用。
- 窗口宽度达到 760 vp 时切换为双栏布局，最大内容宽度 1,120 vp。已声明 phone、tablet、2in1 设备类型。Android 版的拍照识别和本机大模型尚未移植到本端。

## 数据检查

运行 `node tools/sync-study.mjs` 可从同一仓库的 Android 资源同步课程。加 `--check` 只核对差异。已打包的课程不依赖网络。

运行 `python tools/sync-professions.py` 可用 Python 3.11 以上版本从 Android 的 `professions.bin` 导出核心术语。加 `--check` 可直接核对两端数据。

工程已含可直接读取的资源。可在本目录使用 Node.js 24 运行 `node tools/check.mjs`，复核书目、词条、音频边界、词形查询、记忆间隔和对话上下文。更新词库时可用 Python 3.11 或更新版本运行 `python tools/prepare.py <Slovo-0.13.0-ARM64.apk>`，只在开发机转换同项目已有数据。运行时由 ArkTS 读取本地资源。

## 数据来源

- 书目来自词汐自编的 21 册学习词表，7,219 个不同词条。读音是项目内的 [Piper Denis](https://huggingface.co/rhasspy/piper-voices/blob/v1.0.0/ru/ru_RU/denis/medium/MODEL_CARD) 俄语合成录音。
- 释义和词形基于[中文维基词典](https://zh.wiktionary.org/)、[Kaikki](https://kaikki.org/zhwiktionary/%E4%BF%84%E8%AF%AD/index.html) 及 [OpenRussian](https://en.openrussian.org/)，简繁转换、提取、重排数据按 [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0/) 提供。
- [Tatoeba](https://tatoeba.org/) 例句沿用 [CC BY 2.0 FR](https://creativecommons.org/licenses/by/2.0/fr/)，词卡列出源句和已有译文的编号。访问 https://tatoeba.org/zh-cn/sentences/show/ 后拼接编号可查贡献者。机译和推测读音在界面单独标出。
- 涅瓦河照片来自 [Vitali Adutskevich](https://www.pexels.com/photo/17792377/)，依照 [Pexels License](https://www.pexels.com/license/) 使用。
