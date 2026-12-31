# 词汐 · iPhone 与 iPad

## 0.16.0（32）本机工程

应用图标恢复深湖绿色花体 ф。使用系统 TabView，阅读面板采用系统材质。使用支持 Swift 6.2 的 Xcode 26 和 iOS 26 SDK 构建时，运行时 iOS 26 的学习按钮走原生 glass 与 glassProminent，旧系统采用连续圆角和材质。开启降低透明度或工程灰阶会改用高对比处理。

本轮只做了 Swift 语法树、Xcode 工程、词库、资源、脚本语法、版本提取和模拟器选择规则检查。未在 macOS 编译，尚无本轮 iPhone、iPad 运行截图或已签名 IPA。后面的 0.15.1 是历史记录。

解压到 Mac 后在含 apple 目录的上级执行以下命令。需有 Xcode、命令行工具、Python 3 和对应的测试模拟器。使用专门测试的设备，UI 测试会写入练习记录。若要对照先后两个系统，分别将 SLOVO_IOS_MAJOR 指定为 18、26，运行后单独保存 evidence 目录。选择器找不到指定系统会直接退出。

```sh
bash apple/Tools/device-check.sh --check
bash apple/Tools/build-unsigned.sh simulator
SLOVO_IOS_MAJOR=26 SLOVO_DEVICE_KIND=iPad bash apple/Tools/ui-walk.sh
```

打包脚本从 Xcode 工程提取版本和构建号，并与生成的 Info.plist 逐项核对。默认选择已安装的最高版本运行时。若未配置构建机工作目录，成品位于 apple 同级的 dist 目录。设备用的未签名包仅作构建检查。

## 资源与历史版本

用 Xcode 16 或更新版本打开 `Slovo.xcodeproj`，选择共享方案 `Slovo` 和 iOS 17 以上模拟器。真机安装需先选择开发团队。工程内已包含学习资料，使用系统 SQLite、zlib、AVFoundation 与钥匙串。

- 学习页提供查词、斩词、六格速查、发音、36 关课程、100 道易错题和 120 个生活场景。
- 「词库 → 专业区」收录 26 个专业的 447 个重点术语。可跨专业或在单个专业内查找，点扬声器听读音，点词条收藏专业义项。词书自带 7,219 份录音，其他词句使用系统俄语语音。
- 陪练默认调用本机词典。用户可在设置里选择 DeepSeek 并配置自己的密钥，按服务商规则计费。

0.15.1（30）已使用 Xcode 16.4 编译 iOS 设备版和模拟器版，检查 16 份打包资源，在 iPhone 与 iPad 模拟器安装、启动并核对首页。设备版 IPA 未签名，需要配置开发团队、证书和描述文件后重新签名才能用于真机。Swift 课程逻辑测试覆盖 36 关 132 题、答错再练、星级及进度重载。模拟器逐关测试见 SlovoUITests.swift。苹果真机及使用真实密钥的联网回答尚未测试。

如需更新资源，可使用 Python 3.11 或以上运行 `python3 Tools/import_assets.py 路径/Slovo.apk`。导入脚本读取安卓包的词书、词典和音频，专业区仅提取 `core=1` 的双语术语。
