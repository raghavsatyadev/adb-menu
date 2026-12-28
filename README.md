<div align="center">

<img src="docs/brand/logo-512.png" width="96" alt="ADB Menu icon" />

# ADB Menu

**One-click ADB commands inside Android Studio and IntelliJ IDEA.**

Maintained fork of [pbreault/adb-idea](https://github.com/pbreault/adb-idea), updated for modern IntelliJ builds with a right-sidebar tool window, deep link sender, permission and network toggles, safety confirmations, and Flutter / React Native root-project support.

[![JetBrains Marketplace](https://img.shields.io/jetbrains/plugin/v/28868-adb-menu?style=flat-square&label=Marketplace&color=1b6b46)](https://plugins.jetbrains.com/plugin/28868-adb-menu)
[![Downloads](https://img.shields.io/jetbrains/plugin/d/28868-adb-menu?style=flat-square&color=3b4cca)](https://plugins.jetbrains.com/plugin/28868-adb-menu)
[![License: MIT](https://img.shields.io/badge/License-MIT-d97706?style=flat-square)](LICENSE.txt)

[Install from JetBrains Marketplace](https://plugins.jetbrains.com/plugin/28868-adb-menu)

</div>

<p align="center">
  <picture>
    <source media="(prefers-color-scheme: dark)" srcset="website/toolwindow-dark.jpg" />
    <source media="(prefers-color-scheme: light)" srcset="website/toolwindow-light.jpg" />
    <img src="website/toolwindow-dark.jpg" width="92%" alt="ADB Menu tool window in Android Studio with 19 buttons next to a Kotlin file" />
  </picture>
</p>

## Install

Requires Android Studio 2026.2.3 Stable or newer, or an IntelliJ IDEA build `262.10968.63` or newer with the Android plugin.

1. In Android Studio or IntelliJ IDEA, open **Settings > Plugins > Marketplace**, search for **ADB Menu**, and click **Install**.
2. Or download the zip from the [JetBrains Marketplace page](https://plugins.jetbrains.com/plugin/28868-adb-menu) (or [GitHub Releases](https://github.com/raghavsatyadev/adb-menu/releases)) and pick **Settings > Plugins > Gear icon > Install Plugin from Disk**.

## Included Commands

| Category | Commands |
| --- | --- |
| **App lifecycle** | Start App, Restart App, Kill App, Uninstall App |
| **Storage &amp; reset** | Clear App Data, Clear App Data and Restart |
| **Debugging** | Start App With Debugger, Restart App With Debugger, Clear App Data and Restart With Debugger |
| **Permissions** | Grant Permissions, Revoke Permissions, Revoke Permissions and Restart |
| **Deep links** | Open Deep Link (live URL validation including opaque URIs like `tel:` and `mailto:`; remembers last URL and flags per project) |
| **Device radios** | Enable / Disable Wi-Fi, Enable / Disable Mobile Data (works without an Android app module) |
| **Device &amp; feedback** | ADB Choose Device Again (clears remembered devices; enabled while devices are remembered), ADB Report Bug / Feedback |

- **Project types:** native Android and Compose Multiplatform projects, plus **Flutter** and **React Native** projects opened at their root folder (reads a literal `applicationId` from `android/app`; dynamic expressions and `applicationIdSuffix` are not evaluated).
- **Launcher fallback:** falls back from `LAUNCHER` to `LEANBACK_LAUNCHER` for Android TV apps and skips LeakCanary launcher activities.
- **Safety confirmations:** asks Yes/No (with a **Don't ask again** checkbox) before Uninstall and Clear App Data, and warns before disabling Wi-Fi on wireless ADB devices (`:` or `._adb-tls-connect` serials).
- **Error reporting:** reports real `adb` failures, notifies when a debugger cannot attach (such as non-debuggable builds), and prints one summary per device for Grant/Revoke Permissions.

## Three Ways to Run Any Command

1. **ADB Menu Tool Window:** Open the **ADB Menu** tab on the right sidebar for 19 single-click buttons.
2. **Quick Operations Popup:** Press `Ctrl+Alt+Shift+Q` on Windows/Linux or `Ctrl+Shift+A` on macOS. The popup lists 18 actions; keys `1`-`9`, `0`, and `A`-`H` are assigned to all 18 items.
3. **Find Action or Menu:** Search `"ADB"` in **Find Action** (`Ctrl+Shift+A` / `Cmd+Shift+A`), or open **Tools > Android > ADB Menu**.

<p align="center">
  <picture>
    <source media="(prefers-color-scheme: dark)" srcset="website/adb_operations_popup.png" />
    <source media="(prefers-color-scheme: light)" srcset="website/adb_operations_popup_light.png" />
    <img src="website/adb_operations_popup.png" width="36%" alt="ADB Operations quick popup listing 18 commands" />
  </picture>
  &nbsp;
  <picture>
    <source media="(prefers-color-scheme: dark)" srcset="website/find_actions.png" />
    <source media="(prefers-color-scheme: light)" srcset="website/find_actions_light.png" />
    <img src="website/find_actions.png" width="58%" alt="Searching ADB commands in Find Action under Tools | ADB Menu" />
  </picture>
</p>

<p align="center">
  <img src="website/demo.gif" width="84%" alt="Short walkthrough opening Deep Link validation, Confirm Clear Data, and the Quick Operations popup in Android Studio" />
</p>

<details>
<summary>Build from source</summary>

Requires JDK 21. To have a coding agent clone, audit, and build it, paste:

```text
Help me build ADB Menu from source: https://github.com/raghavsatyadev/adb-menu.git

1. Clone the repository locally (ask me where if unsure). Do not run any script or Gradle task yet.
2. Audit build.gradle.kts, gradle.properties, gradle/wrapper/gradle-wrapper.properties, the Gradle
   wrapper scripts, shell scripts, and .github/workflows. Report network downloads, scripts that
   run at build time, and anything that uploads or publishes.
3. Wait for my explicit approval. Then run ./gradlew buildPlugin --no-configuration-cache with
   JDK 21 and give me the path of the zip in build/distributions/. Do not run release.sh or
   publishPlugin.
```

Or build it yourself:

```bash
git clone https://github.com/raghavsatyadev/adb-menu.git
cd adb-menu
./gradlew buildPlugin --no-configuration-cache
```

Install the generated zip from `build/distributions/` via **Settings > Plugins > Gear icon > Install Plugin from Disk**.

</details>

## Reporting problems

Both options open a prefilled GitHub issue in your browser. Nothing is uploaded until you submit it there.

- **After a plugin error:** choose **Report to GitHub (ADB Menu)** in the IDE error dialog. The stack trace is redacted before it is added, with the IDE version and OS name. If the report is too long for a link, it is copied to your clipboard so you can paste it.
- **Any time:** click **ADB Report Bug / Feedback** in the **ADB Menu** tool window or run it from Find Action. You choose whether to include the IDE version and OS name.

Release notes are in [CHANGELOG.md](CHANGELOG.md).

## Related Projects

- [AndroidWorld](https://github.com/raghavsatyadev/AndroidWorld): standalone desktop Android device manager and local MCP server for AI agents, for workflows outside IntelliJ IDEA and Android Studio.
- [WardenPlus](https://github.com/raghavsatyadev/WardenPlus): Android app that temporarily turns off USB and wireless debugging when banking or UPI apps open.

## Credits

Original plugin created by [Philippe Breault](https://github.com/pbreault/adb-idea).

## Support

My apps and tools are free and open source. If one saves you time, you can support the work:

| India (UPI) | International (GitHub Sponsors) |
| :---: | :---: |
| <a href="https://raghavsatyadev.github.io/donate/"><img src="https://raghavsatyadev.github.io/donate/upi-qr.png" width="136" alt="UPI QR code for satyadev@goaxb" /></a><br />`satyadev@goaxb` · [Open donate page](https://raghavsatyadev.github.io/donate/) | [![Sponsor on GitHub](https://img.shields.io/badge/Sponsor_on_GitHub-raghavsatyadev-1b6b46?style=for-the-badge&logo=githubsponsors&logoColor=white)](https://github.com/sponsors/raghavsatyadev)<br />One-time or monthly via GitHub Sponsors |

## License

[MIT](LICENSE.txt). ADB Menu is a fork of ADB Idea by Philippe Breault and contributors, who keep their copyright.

One file, `MyDeviceChooser.kt`, comes from JetBrains and stays under the [Apache License 2.0](LICENSES/Apache-2.0.txt).
