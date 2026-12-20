[English](README.md) · **简体中文** · [版本发布](https://github.com/pixel-proccess/LogcatX/releases) · [反馈问题](https://github.com/pixel-proccess/LogcatX/issues)

# ![Logcat X](doc/brand/logcatx-logo.svg)

**从千头万绪中，找到最关键的那根线。**

![纺织工从千丝万缕中拈出一根青色的线，丝线延伸成一行日志](doc/brand/mill.png)

## 为什么做 Logcat X

我有时会想，谁会是那个关掉最后一个 IDE 的人？我觉得，这一天也许并不遥远。

AI 正在接手许多原本由程序员完成的工作。我也常常想，它会不会有一天取代我们当中的大多数人？每当想起这件事，我眼前总会浮现一位站在机器前的纺织工。

工业革命的浪潮里，手摇的珍妮纺纱机逐渐让位给蒸汽驱动的机器，许多人也失去了赖以谋生的工作。后来，珍妮纺纱机走进了历史。当年轰鸣的蒸汽机，也走进了历史。我相信，今天的 AI 终有一天也会走进博物馆。

可你想，在成千上万根飞快移动的纱线里，有一根忽然松了。总得有人看出是哪一根，伸手把它拈出来，再顺着它，一寸寸找到断头的地方。

我熟悉那种感觉。应用卡住了，屏幕上成千上万行日志飞快滚过。那行醒目的红字告诉我，上传失败了。真正让我明白原因的，却是几秒钟前一行不起眼的记录。

![清晨的开发者在屏幕前，沿着同一根青色的线找到关键日志](doc/brand/debugger.png)

现在我已经不用 Android Studio 写代码了，却还常常为了一样东西打开它。那就是 **Logcat**。有时候我只想接上手机，复现一次问题，顺着那几行日志往回找，根本不需要打开整个工程。

于是我做了 Logcat X。我想传下去的，是那份在千头万绪中仔细分辨的耐心，也是知道该顺着哪一根线追下去的判断力。愿这件小工具，能帮你早一点找到自己的线头。

— WOIOIOW

## 独立使用的 Android 日志工具

Logcat X 把实时日志、应用信息和设备文件放在同一个桌面窗口里。它通过 Android 调试桥（ADB）连接设备，无需打开 Android Studio。

| 你想做的事 | Logcat X 的支持情况 |
| --- | --- |
| **读取设备日志** | 切换已授权的设备，实时查看分级着色的日志，组合筛选条件，在多个标签中对照、暂停、标记和导出。 |
| **边操作手机边看日志** | 在日志旁的设备画面上点击、长按或拖动滑动。可使用返回、主页、最近任务键，也可将当前画面保存为 PNG。 |
| **查看应用信息** | 查看当前 Android 用户已安装的应用，区分系统应用和用户安装的应用，按包名、名称、版本、用户或 UID 排序，查看权限清单。 |
| **浏览设备目录** | 从设备根目录浏览，查看权限，上传下载文件，重命名或删除文件和文件夹，直接进入应用缓存。 |
| **使用快捷操作** | 从应用跳到相关日志、导出 APK、复用收藏的查询、回到标记的日志行。 |

## 开始使用

前往[版本发布页](https://github.com/pixel-proccess/LogcatX/releases)下载 Windows EXE、Linux DEB 或 macOS DMG，或[从源码运行](#从源码运行)。安装包自带 Java 运行环境。Logcat X 内置 Windows x64、Linux x86-64 和 macOS（Intel 与 Apple 芯片）三套 ADB。

1. 启动 Logcat X。程序依次检查 `ADB_PATH`、`local.properties` 中的 `adb.path`、Android SDK 目录和 `PATH`。找不到可执行文件时，自动将当前平台的内置 ADB 解压到用户缓存目录并校验，无需联网下载。可在 **Device** 页面查看实际使用的 ADB 路径。
2. 在手机上开启 USB 调试，连接电脑并确认授权。程序约每两秒检查一次设备列表，首次优先选择在线设备。使用顶部下拉框按型号和序列号切换。断线后保留当前日志，等待原设备重连。
3. 首次读取最近约 300 条记录，然后持续采集。所有标签共享当前设备的采集流，最多缓存 5000 条。切换到另一台设备会清空旧设备的本地缓存和标记，重要记录请先导出。
4. 在设置中选择 **Follow latest**（跟随最新）或 **Keep position**（停在当前位置），也可以使用工具栏的向下箭头切换。选择会跨重启保存。固定位置时继续接收新日志，超出 5000 条缓存的旧行会被淘汰。需要保留当前显示内容时，可单独暂停该标签。
5. 拖动右侧竖线调整设备面板宽度，选中日志后拖动详情上方的横线调整高度。

右侧面板通过 ADB 传输 H.264 视频流，长边最高 1280 像素，帧率上限为 60 fps，实际帧率随屏幕内容变化和设备性能而变。按下、移动和松开鼠标时，操作会即时发送到设备。部分手机需要额外开启 USB 调试安全权限。相机按钮保存当前视频帧。

打开投屏面板时，程序会在设备的 `/data/local/tmp/` 下临时运行内置的 scrcpy 服务端，无需安装应用。音频和自动剪贴板同步均已关闭。切换到设备信息或收起面板即可停止投屏。

关闭主窗口时，可选择 **Minimize to tray**（最小化到托盘）或 **Exit**（退出）。托盘模式下继续采集日志，暂停投屏。右键托盘图标可打开或退出程序。可勾选记住选择，之后在 **Settings** 中更改。桌面不支持系统托盘时，会使用普通最小化。

### 顺着一次上传失败往回找

先输入 `message:timeout`，点击匹配的日志行查看详情。再按 **+** 打开第二个标签，用网络库的标签过滤，例如 `tag:OkHttp`。对照两边的时间戳，看看请求发出去了没有，服务器有没有回包。

点星标可以收藏查询，点旗帜可以标记日志，在 **Favorites** 里可以重新打开。收藏与标记在本次会话内有效。重要日志请及时导出，分享前先检查敏感信息。

### 缩小日志范围

| 筛选方式 | 示例 |
| --- | --- |
| 标签和最低级别 | `tag:SyncWorker level:WARN` |
| 进程和消息内容 | `package:com.example.app message:timeout` |
| 排除某个标签 | `level:ERROR -tag:Network` |

空格表示同时满足，前缀 `-` 表示排除，也可以直接输入关键词。暂不支持括号、正则表达式和逻辑或。

进程下拉框整体滚动。可复选用户安装、系统应用、系统服务和其他进程，筛选日志和候选项。勾选具体进程后，只显示这些进程的日志，已选项按勾选顺序集中在分类下方。取消最后一个进程后恢复分类筛选，点击 **All processes**（全部进程）清空两种选择。进程分类优先通过包名识别应用，无法匹配时参考 UID，系统服务分类为估算。归属不明的日志保留在「其他进程」中。

进程名来自设备的进程表，短命进程、已退出的进程或权限受限时可能无法解析。`package:` 在真机模式下按此进程名匹配。日志只缓存在内存中，手动导出前请检查敏感内容。

## 应用管理

左侧四格图标打开当前 Android 用户的安装包列表。蓝色盾牌表示系统应用，绿色人形表示用户安装。分类由设备包管理器提供，无需启动应用或产生日志。顶部图标可按分类筛选，搜索框支持应用名称、包名和 UID。用户列是 Android 用户编号，UID 是该用户下的应用标识。

点击包名、应用名称、版本、用户或 UID 表头可排序，再次点击反转方向。当前用户只有一个时，用户列下的值相同。

| 行末图标 | 操作 |
| --- | --- |
| 终端 | 查看该包及其 `:子进程` 的日志 |
| 下载 | 导出单个 APK，或将基础 APK 和分包打包成 ZIP，不包含应用数据 |
| 文件夹 | 浏览内部或外部缓存目录。内部目录使用 `run-as`，通常仅调试版应用允许访问 |
| 钥匙 | 搜索应用声明的权限，查看当前用户的授予状态。此处不修改权限，也不代表所有运行时访问策略 |

进入或刷新应用页时，程序将构建自 `project/src/device/java/AppLabels.java` 的临时 JAR 发送至设备的 `/data/local/tmp/`，通过 ADB 读取应用显示名、版本名称及权限清单。无需安装 APK。读取结束后自动清理，连接中断可能导致临时文件残留。系统不支持时仍显示包名和版本代码，权限状态可能显示为未知。其他 Android 用户或工作资料中的独立安装项不在当前清单内。

## 文件管理

**Files**（文件）默认从设备根目录 `/` 开始。点击文件夹进入子目录，或在地址栏输入绝对路径后按回车。工具栏保留了共享存储 `/sdcard` 的快捷入口。**Access** 显示当前操作身份的读（`r`）、写（`w`）和执行或进入目录（`x`）权限，悬停可查看说明。

右键点击文件可选择本地下载位置，右键点击可写文件夹可直接向该目录上传文件。在可写目录下，右键点击普通文件或文件夹还可重命名和删除。重命名不会覆盖同名项，覆盖上传、覆盖下载和删除均需确认。**删除文件夹会永久删除其中的所有内容。** 切换设备会取消当前传输，断开连接可能在目标目录留下临时文件。

应用列表的文件夹图标直接跳转到文件管理。内部缓存不可读时自动尝试外部缓存，可用锁和存储卡图标手动切换。可见目录和读写能力取决于设备权限，部分应用没有创建外部缓存目录。

## 从源码运行

Logcat X 使用 Kotlin/JVM 和 Compose Desktop，已在 Windows 上连接真机验证。建议使用 JDK 21，设置好 `JAVA_HOME`。用 IntelliJ IDEA 打开 `project/`，或在该目录下运行仓库自带的 Gradle Wrapper。首次构建需要联网下载 Gradle 和依赖。

| 操作 | Windows PowerShell | macOS / Linux |
| --- | --- | --- |
| 启动 | `.\gradlew.bat run` | `sh gradlew run` |
| 构建并测试 | `.\gradlew.bat clean build` | `sh gradlew clean build` |
| 在目标系统打包 | `.\gradlew.bat packageExe` | `sh gradlew packageDmg` / `sh gradlew packageDeb` |
| 生成 Windows x64 安装包和校验文件 | `.\gradlew.bat windowsRelease` | 仅限 Windows |

## 鸣谢

[内置 ADB](project/src/main/resources/adb) 来自 Android [SDK Platform-Tools](https://developer.android.com/tools/releases/platform-tools) 37.0.3。各平台压缩包均保留原始 `NOTICE.txt` 和版本信息。

感谢 Genymobile 和 [scrcpy 项目贡献者](https://github.com/Genymobile/scrcpy)。Logcat X 内置未经修改的官方 [scrcpy-server v5.1](https://github.com/Genymobile/scrcpy/releases/tag/v5.1)，使用其 Android 屏幕采集、H.264 编码和输入注入功能。该组件采用 [Apache License 2.0](project/src/main/resources/scrcpy/LICENSE)。桌面端用 Kotlin 实现了 [scrcpy 视频与控制协议](https://github.com/Genymobile/scrcpy/blob/v5.1/doc/develop.md)，并通过 [JavaCPP Presets](https://github.com/bytedeco/javacpp-presets) 调用 [FFmpeg](https://ffmpeg.org/) 解码和转换颜色。

## 接下来

以后，我希望能在同一个日志窗口里，通过 SSH 查看 Linux 日志，通过串口接收嵌入式开发板的输出。

[分享调试经历或反馈问题](https://github.com/pixel-proccess/LogcatX/issues) · [参与贡献](CONTRIBUTING.md) · [Windows 打包](doc/windows-release.md) · [设计调研](doc/logcat-research.md)

`project/` 存放工程，`doc/` 存放文档，`tmp/` 存放本地临时文件。开源许可证待定。Logcat X 是独立项目，与 Google 和 Android Studio 团队无隶属关系。
