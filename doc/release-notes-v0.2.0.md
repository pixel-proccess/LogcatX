## Logcat X v0.2.0

Watch Android logs while you interact with your device from the desktop.

- Mirror the screen over H.264, tap, drag, use navigation keys and save screenshots. The stream adapts to screen activity with a 60 fps cap.
- Browse from the device root, inspect access permissions, upload and download files, rename items and confirm deletions.
- Keep collecting logs in the system tray. Right-click the icon to reopen the window or exit.
- Use your existing ADB or automatically fall back to the included Platform-Tools 37.0.3 binaries.

## Downloads

| System | Installer |
| --- | --- |
| Windows x64 | `LogcatX-0.2.0-windows-x64.exe` |
| Debian or Ubuntu x64 | `LogcatX-0.2.0-linux-x64.deb` |
| macOS on Apple silicon | `LogcatX-0.2.0-macos-arm64.dmg` |
| macOS on Intel | `LogcatX-0.2.0-macos-x64.dmg` |

Each installer includes Java. Use `SHA256SUMS` to check your download. The builds have no publisher signature or Apple notarization. macOS package metadata uses 2.0 because the packaging tool requires a positive major version. The application version is 0.2.0.

Enable USB debugging and authorize the computer on your Android device. Some devices restrict remote input and access to private folders. On desktops without a system tray, the window minimizes normally.

Thanks to [scrcpy](https://github.com/Genymobile/scrcpy), [FFmpeg](https://ffmpeg.org/), [JavaCPP](https://github.com/bytedeco/javacpp-presets) and the [Android Open Source Project](https://source.android.com/).
