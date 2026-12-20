# Windows 打包与 GitHub 发布

## 构建安装包

在 Windows x64 上使用完整的 JDK 21，确保 `JAVA_HOME` 指向包含 `jlink.exe` 和 `jpackage.exe` 的 JDK。首次构建需要联网下载依赖和 WiX。关闭从构建目录启动的 Logcat X，再从仓库根目录执行以下 PowerShell 命令。

```powershell
Set-Location project
.\gradlew.bat windowsRelease
```

版本号来自 [gradle.properties](../project/gradle.properties)。更新版本时使用三段数字，例如 `0.1.1`。保留 [build.gradle.kts](../project/build.gradle.kts) 里的 Windows 升级 UUID，以便识别后续版本。

以 0.1.0 为例，构建任务运行测试，并将两个文件放在仓库根目录下的 `tmp/releases/v0.1.0/`。

- `LogcatX-0.1.0-windows-x64.exe` 是安装包，包含 Java 运行环境。不要单独上传 app 目录里的启动程序。
- `LogcatX-0.1.0-windows-x64.exe.sha256` 是校验文件。用 `Get-FileHash -Algorithm SHA256` 读取安装包摘要，与文件中的第一段比对。

## 发布前检查

1. 检查 [开源清单](open-source-checklist.md)，确认许可证、第三方声明和公开内容。构建产物保留在已忽略的 tmp 目录。
2. 在干净的 Windows x64 环境测试安装、启动、无设备提示、ADB 连接和卸载。安装包不含 ADB，用户可安装 [Android SDK Platform-Tools](https://developer.android.com/tools/releases/platform-tools)，把目录加入 PATH，或将 ADB_PATH 设为 adb.exe 的完整路径。
3. 当前构建未签名。若另行签名，先签名再重新生成校验文件。确保上传的文件与经过测试的文件一致。
4. 将对应源码和图标提交并推送到 GitHub，核对目标提交与构建内容一致。

## 发布到 GitHub

1. 打开 [新建 Release](https://github.com/pixel-proccess/LogcatX/releases/new)，选择或创建标签 `v0.1.0`，目标指向已验证的提交。
2. 标题可用 `Logcat X v0.1.0 for Windows`，正文参考 [英文发布说明](release-notes-v0.1.0.md)。将安装包和校验文件都拖入附件区。
3. 保存草稿并核对版本、附件、平台和已知限制。首次试用可勾选预发布选项。确认后点击 **Publish release**。
4. 从 [Releases](https://github.com/pixel-proccess/LogcatX/releases) 下载附件并再次核对摘要。

参考 [GitHub Releases 官方文档](https://docs.github.com/en/repositories/releasing-projects-on-github/managing-releases-in-a-repository) 和 [Compose Desktop 原生打包文档](https://www.jetbrains.com/help/kotlin-multiplatform-dev/compose-native-distribution.html)。
