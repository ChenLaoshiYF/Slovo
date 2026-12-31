# 词汐手表版

独立应用包 `studio.tingye.watch`，支持 Android 8.0（API 26）及以上的触屏设备。应用只使用系统控件和本地文件，无网络、后台服务和原生库依赖。学习进度保存在手表本机。

每组最多 8 词，先复习到期词，再补新词。点俄语单词或「看释义」翻面。「再练」将该词排到 2 分钟后，「认识」按连续答对次数排到 1、3、7、14、30、60 天后。每次选择后自动保存。系统返回键退出。

## 本地构建

在 PowerShell 中准备 JDK 17 或 21、Android SDK Platform 26 和 Build Tools 34.0.0。指定路径后执行

```powershell
./build.ps1 -Sdk $env:ANDROID_HOME -Java $env:JAVA_HOME
```

安装包位于 `build/Slovo-Watch.apk`。默认使用 `.local/watch-test.jks` 测试签名，覆盖安装需要保留同一签名。传入 `-Keystore` 可指定已有的签名密钥库，签名工具会提示输入口令。

词表位于 `assets/cards.txt`，每行包含俄语词、简短中文释义和词性提示，三项以空格分隔。进度以去除重音符的词形为键。更新词表时请保持词形唯一。
