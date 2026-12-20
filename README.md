**English** · [Simplified Chinese](README.zh-CN.md) · [Releases](https://github.com/pixel-proccess/LogcatX/releases) · [Issues](https://github.com/pixel-proccess/LogcatX/issues)

# ![Logcat X](doc/brand/logcatx-logo.svg)

**Find the thread that matters.**

![A mill worker picks a single turquoise thread out of a tangle. It becomes a line of logs.](doc/brand/mill.png)

## Why I built Logcat X

I sometimes wonder who will close the last IDE. I suspect that day is closer than we think.

AI is already taking over work that programmers used to do. I wonder whether it will eventually replace most of us. When I think about what might survive that change, I picture a textile worker in a mill.

The hand-cranked spinning jenny gave way to machines driven by steam. Jobs disappeared. The jenny became a piece of history, and so did the steam engines that once seemed so modern. I believe the AI we use today will have its turn in a museum, too.

But picture a single strand going slack among a thousand moving threads. Someone has to notice which one, reach in, and follow it back to where it broke.

I know that feeling. An app freezes. Thousands of lines fly past. The error in red tells me the upload failed. A quiet line a few seconds earlier tells me why.

![At dawn, a developer follows the same thread to a single log entry.](doc/brand/debugger.png)

I no longer use Android Studio to write code, but I kept opening it for one thing I loved about it, **Logcat**. I wanted to plug in a phone, reproduce a problem, and follow a clue without opening an entire project.

That’s why I built Logcat X. What I want to pass on is the patience to look closely and the judgment to know which thread to follow. I hope this little tool helps you find yours a little sooner.

— WOIOIOW

## A standalone Logcat for Android

Logcat X brings live logs, app information and device files into one desktop window. It connects over Android Debug Bridge (ADB) and works independently of Android Studio.

| What you want to do | Support in Logcat X |
| --- | --- |
| **Read device logs** | Switch between authorized devices, stream color-coded logs, combine filters, compare tabs, pause, flag and export entries. |
| **Watch and control the phone** | **Planned.** Mirror the live screen beside the logs, operate the phone from your desktop and see which lines appear after each tap. |
| **Inspect apps** | Search installed apps for the current Android user, distinguish system and user-installed apps, sort by package, name, version, user or UID, and check permissions. |
| **Browse files** | Open accessible folders, upload or download individual files and jump directly to an app’s cache. |
| **Keep shortcuts close** | Jump from an app to its logs, export its APKs, reopen a saved query or return to a flagged entry. |

## Get started

Check [Releases](https://github.com/pixel-proccess/LogcatX/releases) for Windows builds, or [build from source](#build-from-source). The Windows x64 installer includes Java. You need ADB and a connected Android device or emulator to collect logs.

1. Install [Android SDK Platform-Tools](https://developer.android.com/tools/releases/platform-tools). Add the directory containing `adb` to your `PATH`, or set `ADB_PATH` to the executable’s full path. When running from source, you can also set `adb.path=C:/Android/platform-tools/adb.exe` in `project/local.properties`.
2. Enable USB debugging, connect the device and approve the authorization prompt. Logcat X checks for devices about every two seconds. Use the model and serial number to switch devices.
3. The first connection loads about 300 recent entries, then streams new ones. Tabs share a 5,000-entry memory buffer. A disconnect keeps the current logs while the app waits for the same device. **Switching devices clears the previous buffer and flags.**

### Follow a failed request

When an upload fails, try searching for `message:timeout`. Open a matching row to inspect its details. Then press **+** and filter the second tab by your HTTP client’s tag, such as `tag:OkHttp`. Compare the timestamps. Did the request leave the phone? Did a response come back?

Star a query to save it or flag an entry to find it again in **Favorites**. These shortcuts last for the current session. Export any logs you want to keep and check for sensitive data before sharing.

### Narrow down a log stream

| Filter | Example |
| --- | --- |
| Tag and minimum severity | `tag:SyncWorker level:WARN` |
| Process and message | `package:com.example.app message:timeout` |
| Exclude a tag | `level:ERROR -tag:Network` |

Spaces require every term to match. Use a leading `-` to exclude a term. Plain keywords work too. Parentheses, regular expressions and OR expressions are not supported yet.

- **Processes.** Select multiple categories or individual processes. Selected processes appear under the categories and take precedence. Clear the last one to resume category filtering, or choose **All processes** to reset both. Classification uses package names and UIDs where available. Service classification is approximate. On a real device, `package:` matches the resolved process name, which may be unavailable for short-lived or restricted processes.
- **Scrolling.** Under **Settings → Auto-scroll**, choose **Follow latest** or **Keep position**. The setting persists across restarts. Older entries still expire as the buffer fills. Pause a tab to freeze its current view.
- **Layout.** Drag the vertical divider to resize the device panel or the horizontal divider above the details to adjust the stack trace area.

### Inspect apps and files

Open **Apps** to search by name, package or UID. The blue shield marks system apps and the green person marks user-installed apps. Click a column heading twice to reverse the sort order. **User** is the Android user number. **UID** identifies the app under that user.

| Row shortcut | Action |
| --- | --- |
| Terminal | Show logs for the package and its `:child` processes. |
| Download | Export a single APK or a ZIP containing the base and split APKs. App data is excluded. |
| Folder | Open the app’s cache in **Files**. If the internal cache is inaccessible, Logcat X tries the external cache. |
| Key | Search declared permissions and see the reported grant state without changing it. |

**Files** starts at `/sdcard`. Click a folder or enter an absolute path. Upload from the toolbar or download from a file row. Replacing a file requires confirmation. Switching devices cancels a transfer. A disconnect may leave a temporary file behind.

<details>
<summary>Device permissions and the app metadata helper</summary>

Access depends on Android permissions. Internal cache access uses `run-as` and generally requires a debuggable app. Some apps never create an external cache. Other users and work profiles are outside the current app list.

Opening or refreshing **Apps** sends a temporary JAR built from [AppLabels.java](project/src/device/java/AppLabels.java) to `/data/local/tmp/`. It reads labels, versions and permissions without installing an APK. Logcat X removes the helper afterward, although a disconnect may interrupt cleanup. If the helper cannot run, package names and version codes remain available and some permission states may be unknown.

</details>

## Build from source

Logcat X uses Kotlin/JVM and Compose Desktop. Set `JAVA_HOME` to a JDK 21 installation, then run the Gradle wrapper from `project/`. The first build downloads dependencies. Windows has been tested with a physical Android device.

| Task | Windows PowerShell | macOS / Linux |
| --- | --- | --- |
| Run | `.\gradlew.bat run` | `sh gradlew run` |
| Build and test | `.\gradlew.bat clean build` | `sh gradlew clean build` |
| Stage a Windows x64 installer and checksum | `.\gradlew.bat windowsRelease` | Windows only |

## Where next?

Live screen mirroring and controls are the next step. Longer term, I’d like to bring the same log view to Linux over SSH and to embedded boards over serial connections.

[Share a debugging story or report a bug](https://github.com/pixel-proccess/LogcatX/issues) · [Contributing](CONTRIBUTING.md) · [Windows packaging](doc/windows-release.md) · [Design research](doc/logcat-research.md)

Source lives in `project/`, documentation in `doc/`, and local build artifacts in `tmp/`. The project license is still to be decided. Logcat X is independent of Google and the Android Studio team.
