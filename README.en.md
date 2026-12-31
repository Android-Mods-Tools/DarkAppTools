# Dark App Tools v0.4.64

[日本語](README.md) · English · [한국어](docs/README.ko.md) · [简体中文](docs/README.zh-CN.md) · [繁體中文](docs/README.zh-TW.md) · [Русский](docs/README.ru.md) · [Português (Brasil)](docs/README.pt-BR.md) · [Bahasa Indonesia](docs/README.id.md) · [Türkçe](docs/README.tr.md) · [Español](docs/README.es.md)

Dark App Tools is an unofficial Xposed module that adds dark mode to povo and UgreenConnect. For each app, you can turn appearance changes on or off and choose **Follow device theme**, **Always dark**, or **Original light appearance**.

**Requirements:** Android 15 (API 35) or later, a 64-bit ARM (`arm64-v8a`) device, and a framework that supports Xposed API 102, such as Vector or NPatch. No other Android Mods Tools app is required.

## Installation and updates

Install or update using the signed release APK from [GitHub Releases](https://github.com/Android-Mods-Tools/DarkAppTools/releases) or through [Android Mods Manager](https://github.com/Android-Mods-Tools/AndroidModsManager). From 0.3.0 onward, normal updates install in place and preserve your settings. If you use 0.2.x or earlier, read the migration steps below before removing the old version.

### Using Vector

1. Enable Dark App Tools in Vector and select povo, UgreenConnect, or both in the module’s scope.
2. Open each target app’s tab in Dark App Tools, enable appearance changes, and choose a theme.
3. Tap **Target app info**, force-stop the target app, and reopen it. No device or SystemUI restart is required.

You do not need to re-enable the module after a normal update. Force-stop and reopen the target app whenever you change its appearance settings or the device theme. To restore the original colors, turn off appearance changes or select **Original light appearance**.

### Using NPatch without root

Tested with [NPatch 1.1.0](https://github.com/7723mod/NPatch/releases/tag/v1.1.0) (API 102). Neither root nor Shizuku is required.

**Android rejects in-place updates signed with a different certificate.** If you need to remove the original app, back up important settings and device information first. [NPatch installation guide](https://npatch.nkbe.top/en/guide/usage)

1. Install the signed version of Dark App Tools.
2. Patch the target app in NPatch Local mode and add Dark App Tools to its module scope. In Integrated mode, embed the same version of Dark App Tools.
3. Install the patched app, choose a theme in Dark App Tools, and reopen the target app.

The first-run screen of povo 1.72.0-JP was verified in Local mode. The Google Play build of UgreenConnect 1.6.0.6 loaded the module in Integrated mode, but the app stopped at its license check on the emulator.

## Supported apps and appearance changes

The module adjusts backgrounds, text, monochrome icons, and verified bundled UI icons for dark mode. It preserves meaningful colors such as povo’s yellow accents and the status indicators in UgreenConnect.

| App | Verified versions | Main adjustments |
| --- | --- | --- |
| povo | 1.71.0-JP, 1.72.0-JP | An opaque profile background makes individual items, white arrows, and address and payment edit icons easier to see. New notification rows are recolored before they appear as you scroll. |
| UgreenConnect | 1.6.0.6 (69), 1.7.0.9 (78) | Device list, charger port output, My Page, and the language, permissions, privacy, feedback, and app information screens opened from My Page. |

Testing on a physical Android 17 device covered the home screen, topping list, and profile in povo 1.71.0-JP, scrolling the notification list, and restoring original colors when disabled. Testing on the same device also covered the UgreenConnect 1.6.0.6 device list, My Page, and charger port output. The rendering code for povo 1.72.0-JP was checked against the stock APK.

Android draws **the UgreenConnect launch screen** before the app starts. Open the app once after changing its theme to see the new launch screen colors on the next launch. Before removing UgreenConnect from Vector’s scope, turn off appearance changes and open it once to restore the original launch screen colors.

## Settings and licenses

The Dark App Tools settings screen supports all 10 languages and uses a standard blue Material 3 (DayNight) theme with light and dark modes. The **Set up / About** tab contains the following options and information.

- **Material You** (on by default on supported devices) uses wallpaper colors via Dynamic Color for the settings screen and the color previews in each app’s tab. The standard blue theme applies when the switch is off or the device does not support Dynamic Color. The previews are samples.
- **Open-source licenses** opens a full-screen catalog with separate sections for the app and open-source libraries. Use the search bar to filter by name, ID, license type, or version. In the detail view, switch between **License text** and **Attributions** when notices are available. Tap **Copy** to copy the displayed text.
- **Start automatically after device boot** (on by default) prepares settings after the first unlock. A saved off setting is preserved. When off, settings are still available on demand as each target app opens. Automatic startup restores only configured features and leaves switches, permissions, and lock-state restrictions unchanged.

Initialization that uses settings or cached discovery results waits for the first unlock after boot. Locking the screen again does not repeat initialization. The module listens for the system unlock event without adding a persistent service or polling. Existing screen-off power-saving and security behavior is preserved.

## Supported languages

The app supports 10 languages:

- English / 日本語 / 한국어 / 简体中文 / 繁體中文 / Русский / Português (Brasil) / Bahasa Indonesia / Türkçe / Español

You can switch the display language from either the in-app language picker (system default plus all 10 languages) or Android 13+ per-app language settings (`locales_config.xml`).

## Compatibility after updates and crash protection

**After updating a target app**, open Dark App Tools once to complete setup, then reopen the target app. Check **Module status** in the corresponding app’s tab.

- **Compatibility checks** use DexKit to inspect rendering code in the base APK and split APKs. Dark App Tools caches results separately for each target app in its own storage and reuses them while the configuration is unchanged.
- **On newer target app versions**, adjustments to screens such as UgreenConnect’s My Page apply when their structure matches. UgreenConnect reconnects to the settings after an update and applies the selected colors to standard screens. There is no fixed upper Android version limit, but the module skips any feature whose target cannot be uniquely identified. Compatibility with every OS or app update is not guaranteed.

### Crash protection (CrashGuard)

After **three confirmed crashes within two minutes** in the same app, CrashGuard suspends appearance changes for that app alone. Normal exits and manual reloads do not count.

- To **clear protection manually**, tap **Clear protection** in the affected app’s tab and reopen the app.
- Protection **clears automatically** when the module or target app version changes, or when an OS update changes `Build.FINGERPRINT`.

## Migrating settings from 0.2.x

Version 0.3.0 and later use the package name `net.ryuya_dev.darkapps`. Android installs it separately from `dev.ryuya.sesameui` used through 0.2.x, so you need to migrate your settings.

1. Install the new signed release APK while keeping the old version installed.
2. Manually transfer your appearance settings for povo and your language preference for Dark App Tools. With root and ADB, you can also use the helper in the [migration guide (Japanese)](docs/migration.md) to back up, migrate, and verify settings.
3. Disable the old module in Vector and enable the new Dark App Tools module.
4. Force-stop and reopen povo, then check its appearance and **Module status**. If you use UgreenConnect, set its theme in the new module.
5. After confirming the new version works, uninstall only the old module.

## Limitations and privacy

The module does not cover every screen or custom drawing implementation. It does not indiscriminately invert photos, videos, ad banners, or QR codes. Photos and web content may retain light areas. Web colors also depend on Android System WebView and the page itself. External browsers and other apps are outside the module’s scope.

The settings app has no network permission, usage reporting, or ads. Settings, compatibility results, and crash protection state stay on the device. The module does not add or change device controls, purchases, or contract management. This is an unofficial project unaffiliated with KDDI or UGREEN.

## Release files and build specifications

Each release on GitHub includes the signed release APK, a source ZIP for the corresponding commit, SHA256SUMS, and signature verification results. Dark App Tools is distributed under the [MIT License](LICENSE).

- Build configuration: `minSdk 35`, `targetSdk 37`, `compileSdk 37.2`, and Android SDK Build Tools `37.0.0`.
- **To reduce APK size**, the build includes native libraries only for `arm64-v8a` and translations only for the 10 supported languages. R8 shrinks the code, and the build removes unused resources and unnecessary metadata.
- **JNI libraries** are stored uncompressed for direct loading from the APK. DexKit first tries the standard loader (`System.loadLibrary`), then the module’s `nativeLibraryDir`, and finally `lib/<abi>/libdexkit.so` inside the APK.

[Architecture and validation (Japanese)](docs/development.md) · [Build environment](docs/build-environment.md) · [Release procedures (Japanese)](docs/releasing.md)

## Support development

If this project helps you, consider supporting my work on [GitHub Sponsors](https://github.com/sponsors/ryuya0124).

[![Support development](https://img.shields.io/badge/Sponsor-EA4AAA?style=for-the-badge&logo=githubsponsors&logoColor=white)](https://github.com/sponsors/ryuya0124)
