# Changelog

## [[Unreleased]]

## [1.7.11] - 2027-01-01

- Upgrade Gradle, Kotlin, IntelliJ Platform plugin, and AppKit `diagnostics-core` to 0.2.45

## [1.7.10] - 2026-12-31

- Move Quick Operations popup shortcut to `Ctrl+Alt+Shift+Q` to avoid Android Studio conflicts
- Enable alpha-numeric mnemonics for all Quick Operations popup items
- Bump AppKit `diagnostics-core` from 0.2.21 to 0.2.27
- Update plugin description, README screenshots, and remove unused `DeviceChooserDialog.form`

## [1.7.9] - 2026-12-24

- Confirm before Uninstall, Clear App Data (with "Don't ask again"), and disabling Wi-Fi on wireless ADB devices
- Add "ADB Choose Device Again" action to forget remembered devices, and add missing commands to the Quick Operations popup
- Report real adb failures for Clear Data, Uninstall, Deep Link, Wi-Fi/Mobile Data, and Grant/Revoke Permissions (with one summary per device)
- Fix exact package matching, notification HTML escaping, device chooser selection/state refresh, offline/unauthorized device handling, and debugger attach on non-debuggable builds
- Improve launcher activity resolution (multi-launcher and Android TV / Leanback apps) and allow Wi-Fi/Mobile Data toggles without an Android app module
- Support Android Studio 2026.2.3 Stable and 2026.3.2 Canary 1 (minimum build 262.10968.63); upgrade Gradle wrapper to 9.9.4 and AppKit `diagnostics-core` to 0.2.21
- Change the licence to MIT

## [1.7.8] - 2026-12-20

- Escape notification HTML, check sync/devices before deep link dialog, use daemon executor with error reporting
- Match remembered devices by serial set and mark displayed devices volatile
- Update pluginIcon.svg and README logo to Nano Banana 3 Round 1
- Run Gradle on JDK 21 to match the project toolchain

## [1.7.7] - 2026-12-17

- Fix app uninstall on Android Studio Canary (use `pm` shell command and broad exception handling)
- Align tool window and dialogs with JetBrains UI spacing and theme colours
- Add opt-in redacted GitHub error reporting via AppKit `diagnostics-core`
- Update plugin icon to adaptive keyline design and bump Kotlin JVM plugin to 2.5.0

## [1.7.6] - 2026-11-30

- Upgrade Gradle, Kotlin, IntelliJ Platform Gradle Plugin and dependencies to latest

## [1.7.5] - 2026-11-15

- Open Deep Link accepts links without `//`, such as `tel:123`, `mailto:user@example.com` and `geo:0,0`

## [1.7.4] - 2026-11-15

- Support Android Studio Rabbit 2 | 2026.2.2 and Rabbit 3 | 2026.2.3 Canary 3 (drops 2025.x)
- New "ADB Menu" tool window with one-click buttons for every command (#2)
- Open Deep Link: asks once for all devices, remembers the last link, and adds "current app only", new task and clear task options (#1)
- Flutter and React Native projects opened at their root now work: the app id is read from `android/app` (#8)
- Release workflow: build, tag, GitHub release and Marketplace publish from one manual run (#4)
- Upgrade Gradle 9.9.1, Kotlin 2.5.0-RC, IntelliJ Platform Gradle Plugin 2.20.1, reckon 2.0.0, changelog 2.5.0 and test libraries

## [1.7.3] - 2025-12-03

- Open Deep Link action with live URL validation

## [1.7.2] - 2025-11-19

- Support Android Studio Otter 3 Feature Drop | 2025.2.3 Canary 1

## [1.7.1] - 2025-11-13

- Support Android Studio Otter 2 Feature Drop | 2025.2.2 Canary 4

## [1.7.0] - 2025-11-02

- Initial Release