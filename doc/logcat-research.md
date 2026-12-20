# 从 Android Studio Logcat 到 Logcat X

## 在哪里看原版

在 Android Studio 中连接设备并运行应用，打开 **View → Tool Windows → Logcat**。[官方图文教程](https://developer.android.com/studio/debug/logcat?hl=zh-cn)的图 1 展示主窗口，图 2 展示分屏，图 3 和图 4 分别展示查询提示与收藏，图 5 展示进程重启。

用户在一次调试中会切换几个窗口。Logcat X 可以让它们共享同一台选中设备。

| 原版入口 | 已有能力 | 独立版建议 |
| --- | --- | --- |
| [Logcat](https://developer.android.com/studio/debug/logcat) | 实时日志、过滤、堆栈、分屏、查询历史 | 日志占据主区域，顶部常驻设备和查询栏 |
| [Device Explorer](https://developer.android.com/studio/debug/device-file-explorer) | 浏览、上传、下载和打开设备文件 | 文件树按需展开，传输任务明确显示设备和路径 |
| [Running Devices](https://developer.android.com/studio/run/device#mirroring) | 镜像真机画面、交互、旋转和音量操作 | 先提供截图和常用按键，再评估嵌入投屏 |

## 哪些交互值得保留

- **追踪与阅读**。默认跟随最新日志。点击某行或向上滚动后保持阅读位置，点击回到底部恢复跟随。独立版可增加未读条数。暂停显示时仍在后台限量接收，缓存淘汰时给出提示。
- **识别日志**。原版提供不同 Tag 配色、日志等级、可配置字段和软换行。建议固定同一 Tag 的颜色，等级保留字母标识，错误行增加醒目标记。用户自定义高亮只改变外观，不改变过滤结果。
- **定位异常**。原版堆栈可跳转源码。独立版默认支持复制完整堆栈，配置源码目录后再考虑跳转。按事件保留多行异常，避免过滤时只剩一行错误。
- **并排排查**。原版每个分屏可独立选择设备、视图和查询。首版先做好单视图，后续让同设备的多个视图共享采集流，分别过滤。
- **反复复现**。原版支持补全、历史、收藏，以及进程结束和启动提示。应用重启后应保留查询与重启前的上下文。

## 过滤语法与预期

以下依据 [Logcat 查询说明](https://developer.android.com/studio/debug/logcat#key-value)整理，可用作后续兼容性测试。示例里的包名和标签都是虚构的。

| 查询 | 预期 |
| --- | --- |
| `package:com.example.shop level:WARN` | 包名匹配，等级为警告、错误或致命 |
| `process:com.example.shop:sync` | 按同步进程名筛选 |
| `tag:Cart tag:Pay level:ERROR` | Cart 或 Pay 中的错误及以上日志 |
| `message:timeout -tag:Heartbeat` | 消息含 timeout，排除 Tag 含 Heartbeat 的记录 |
| `tag~:^(Cart|Pay)$` | 正则精确匹配两个 Tag |
| `(tag:Pay | tag:Network) & age:5m` | 最近五分钟内两个标签的日志 |
| `is:crash` | Java 或原生应用崩溃 |
| `is:stacktrace` | 类似 Java 堆栈的记录，不限等级 |

容易误解的是隐式逻辑。相同键的多个正向条件默认取“或”，其他条件默认取“且”。显式运算时 `&` 优先于 `|`。例如 `tag:Cart | tag:Pay & level:ERROR` 会保留 Cart 的普通信息。要让等级约束两者，应给两个 Tag 加括号。

**建议分步兼容。** 首版先实现字段、等级、排除、正则与布尔组合，后续补齐时间和异常识别。无效表达式标出位置，保留上一次有效结果并提示当前生效的规则。

**独立版的应用范围。** 原版 `package:mine` 指向当前工程包含的包。Logcat X 没有这个工程上下文，建议用显式勾选的应用集合代替，并在界面展示集合。未选择时提示选择，不静默扩大到所有应用。

## 实现路径与风险

1. **设备与会话**。通过 [ADB](https://developer.android.com/tools/adb) 的 `adb devices -l` 枚举设备，区分可用、离线和待授权。所有设备操作绑定发起时的序列号。断开后保留旧日志并提示，禁止自动切到另一台设备执行未完成操作。
2. **采集与解析**。先验证 `adb -s SERIAL logcat -v threadtime`。根据[命令行文档](https://developer.android.com/tools/logcat)，该格式提供时间、PID、TID、等级、Tag 和消息。包名和进程名需要额外关联。按设备和进程生命周期维护映射，未知时留空，避免 PID 复用导致历史记录归错应用。
3. **存储与渲染**。采集、解析、过滤和界面刷新分开处理。使用有容量上限的内存缓存，批量刷新可见行。切换查询时重新过滤缓存，无需重新启动 adb。清空视图只影响本地显示，避免清除设备日志。
4. **截图联动**。执行 `adb -s SERIAL exec-out screencap -p`，程序按二进制读取 PNG。记录请求和完成时间，在日志流插入截图标记。设备与电脑时钟可能有偏差，标记表示抓取时间区间。导出前允许检查并移除敏感内容。
5. **文件访问**。优先支持共享目录，使用 adb pull 和 push 传输。普通设备上不可假定能访问其他应用的私有目录。权限不足时给出说明，覆盖文件前显示目标路径并确认。
6. **设备控制**。先验证返回、主页等基础操作。需要连续画面和键鼠控制时，可评估调用用户本机安装的 [scrcpy](https://github.com/Genymobile/scrcpy)。先验证独立窗口体验，再衡量嵌入式方案的维护和分发成本。

## 源码阅读入口

以下链接固定到特定历史提交，方便复查。实际行为以目标 Studio 版本的验证结果为准。

- [LogcatMainPanel.kt](https://android.googlesource.com/platform/tools/adt/idea/+/46f15ed241e3aa20f36962fbf9639c512f7be963/logcat/src/com/android/tools/idea/logcat/LogcatMainPanel.kt) 依赖 IntelliJ 编辑器、动作系统和界面线程。独立工具宜自行实现界面，避免引入整套 IDE。
- [LogcatFilterParser.kt](https://android.googlesource.com/platform/tools/adt/idea/+/32c64c35133307d38ebcf97f49ed3ec559c1888b/logcat/src/com/android/tools/idea/logcat/filters/LogcatFilterParser.kt) 可用于对照字段和查询解析。建议将兼容性用例独立于界面维护。

## 首个原型怎样验证

| 操作 | 通过条件 |
| --- | --- |
| 同时连接两台设备，在 A 上截图后立即切到 B | 截图只关联 A，B 的日志没有 A 的记录 |
| 应用崩溃并重新启动 | 原过滤条件仍生效，崩溃堆栈可回看，新进程日志可见 |
| 持续产生日志，向上阅读再回到底部 | 阅读位置稳定，恢复后显示最新行，缓存受限 |
| 在查询中输入错误的正则 | 提示错误，采集不中断 |
| 设备断线或拒绝授权 | 状态明确，操作停用，已有日志仍可导出 |

本文为文档和源码调研，以上验收场景尚未在真机执行。
