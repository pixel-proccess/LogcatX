# Logcat X

Logcat X is a standalone Android debugging tool built with Kotlin and Compose Desktop. Stream and filter live Logcat output across multiple processes, inspect installed apps and their permissions, and transfer files over ADB without opening Android Studio.

Logcat X 是一款开发中的桌面日志与设备调试工具。首版面向 Android，后续计划支持 Linux 和嵌入式设备。

设计上，各类设备共用日志视图、搜索、标记和导出功能。设备操作按实际能力显示，例如连接无屏开发板时，界面可将投屏区域留给日志。

**当前版本支持通过 ADB 自动识别和切换设备、查看已安装应用、浏览和传输文件、实时查看 Logcat。** 使用 Kotlin/JVM 和 Compose Desktop，已在 Windows 上进行真机验证。投屏、截图和设备按键仍为演示功能。开源许可证待定。

![Logcat X 在 Windows 上的演示模式](doc/ui/compose-windows.png)

## 运行桌面程序

建议使用 JDK 21，设置好 `JAVA_HOME`。用 IntelliJ IDEA 打开 `project/`，或在该目录下运行仓库自带的 Gradle Wrapper。首次构建需要联网下载 Gradle 和依赖。

| 操作 | Windows PowerShell | macOS / Linux |
| --- | --- | --- |
| 启动 | `.\gradlew.bat run` | `sh gradlew run` |
| 构建并测试 | `.\gradlew.bat clean build` | `sh gradlew clean build` |

## 连接 Android 设备

1. 安装 [Android SDK Platform Tools](https://developer.android.com/tools/releases/platform-tools)。可将 `adb` 所在目录加入 PATH，或设置 `ADB_PATH` 指向可执行文件。也可以在 `project/local.properties` 写入本机绝对路径，例如 `adb.path=C:/Android/platform-tools/adb.exe`。程序还会检查 Android SDK 环境变量和常见安装目录。
2. 在手机上开启 USB 调试，连接电脑并确认授权。程序约每两秒检查一次设备列表，首次优先选择在线设备。使用顶部下拉框按型号和序列号切换。断线后保留当前日志，等待原设备重连。
3. 首次读取最近约 300 条记录，然后持续采集。所有标签共享当前设备的采集流，最多缓存 5000 条。切换到另一台设备会清空旧设备的本地缓存和标记，重要记录请先导出。
4. 在设置中选择「跟随最新」或「停在当前位置」，也可以使用工具栏的向下箭头切换。选择会跨重启保存。固定位置时继续接收新日志，超出 5000 条缓存的旧行会被淘汰。需要保留当前显示内容时，可单独暂停该标签。
5. 拖动右侧竖线调整设备面板宽度，选中日志后拖动详情上方的横线调整高度。

进程下拉框整体滚动。可复选用户安装、系统应用、系统服务和其他进程，筛选日志和候选项。勾选具体进程后，只显示这些进程的日志，已选项按勾选顺序集中在分类下方。取消最后一个进程后恢复分类筛选，点击「全部进程」清空两种选择。进程分类优先通过包名识别应用，无法匹配时参考 UID，系统服务分类为估算。归属不明的日志保留在「其他进程」中。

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

从「文件」进入共享存储 `/sdcard`。点击文件夹进入子目录，或在地址栏输入绝对路径后按回车。工具栏可上传单个文件，文件行右侧可下载。遇到重名文件需要确认覆盖。切换设备会取消当前传输，断开连接可能在目标目录留下临时文件。

应用列表的文件夹图标直接跳转到文件管理。内部缓存不可读时自动尝试外部缓存，可用锁和存储卡图标手动切换。可见目录和读写能力取决于设备权限，部分应用没有创建外部缓存目录。

## 试用演示模式

在顶部设备列表选择带「演示」的设备。选择「ADB 自动检测」可回到真实设备。

1. 在过滤栏输入 `tag:SyncWorker -message:retry`，查看上传超时的错误。点击日志行展开或复制堆栈。
2. 点击星标收藏查询，或在详情栏点击旗帜标记日志。左侧「收藏」可重新打开它们，关闭程序后重置。
3. 点击加号新建标签，输入 `tag:OkHttp`，再切回第一个标签对照查看。点击「导出」可将当前筛选结果写入本地文件。

支持关键词、`tag:`、`package:`、`message:`、`level:` 和 `-` 排除。空格表示同时满足。括号、正则和逻辑运算符尚未实现。以下流程和路线描述后续目标。

## 首版 Android 使用流程（计划）

1. 连接手机或模拟器，选择设备和目标应用。
2. 输入 `package:com.example.shop (tag:Cart | tag:Checkout) level:WARN`，只看购物车和结算相关的警告及以上日志。
3. 复现问题，一键截图。日志中留下时间标记，便于回看截图前后的事件。
4. 导出选中的日志，按需从同一台设备下载相关文件。

## 开发路线

| 阶段 | 目标 | 验收场景 |
| --- | --- | --- |
| 1 · 实时日志 | 设备选择、过滤、着色、跟随滚动、截图、导出 | 两台设备同时连接，截图和日志始终来自选中的设备 |
| 2 · 文件与操作 | 文件浏览和传输、返回键、主页键、常用过滤收藏 | 复现问题后，无需切换工具即可下载文件 |
| 3 · 联动调试 | 评估投屏控制、分屏对比、离线日志回放 | 操作设备的同时，对照查看两组日志 |
| 后续 · 多类设备 | 评估通过 SSH 读取 Linux 日志、通过串口接收开发板输出 | 在同一日志界面切换不同来源，保留原始文本并支持搜索和导出 |

## 仓库导航

- [桌面交互原型](doc/ui/index.html)（下载后用浏览器打开） · [主界面预览](doc/ui/main.png) · [小屏布局](doc/ui/compact.png) · [过滤视图](doc/ui/focus.png)
- [Android Studio 调研与 Logcat X 设计建议](doc/logcat-research.md)
- [参与贡献](CONTRIBUTING.md) · [项目规则](AGENTS.md)
- [首次公开前检查](doc/open-source-checklist.md)
- `doc/` 存放文档，`project/` 存放工程，`tmp/` 存放本地临时文件。

Logcat X 是独立项目，与 Google 和 Android Studio 团队无隶属关系。
