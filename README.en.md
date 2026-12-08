# Dark App Tools

Installation requires Android 15 (API 35) or later.

[日本語](README.md) · English

An API 102 Xposed module that adds dark appearance to Sesame, povo, and UgreenConnect, with separate theme choices for each app.

## Automatic startup after boot

Automatic startup after device boot can be switched on or off in settings. The default is on when no choice has been saved; an existing off choice is preserved. Startup only restores configured behavior and does not override feature switches, permissions, or lock-state restrictions. The switch is in the About tab. Turning it off keeps on-demand setup available when a supported app opens. Settings preparation waits for the first unlock and adds no resident service or polling.

## First unlock after boot

Hook initialization that needs settings or cached discovery results waits for the first user unlock after boot. A later ordinary screen lock does not repeat initialization. Existing screen-off power-saving and security behavior is preserved. Unlock delivery is event-driven, with no polling or new resident service.

## Features

- Enable or disable changes independently for each app.
- Choose **Follow system**, **Always dark**, or **Original light appearance**.
- Adjust backgrounds, text, monochrome icons, and verified bundled UI icons for dark backgrounds.
- Preserve meaningful colors, including Sesame's red/teal device states and povo's yellow accents.
- Apply dark colors to Sesame's search field, top/bottom system bars, and launch screen, and match the status bar and edge-to-edge window background with the WebView page background.
- Give povo's profile an opaque dark background, distinguishable item surfaces, white arrows, and readable address/payment edit-pencil icons.
- Recolor newly visible povo notification rows before they are displayed while scrolling.
- Apply dark colors to the UgreenConnect device list, charger port output, and the language, permissions, privacy, feedback, and account screens under My Page.
- Dark web content, Japanese/English UI, light/dark settings, and a license list.
- Per-target crash protection.

The module does not indiscriminately invert photos, videos, ad banners, or QR codes. It does not add or change device controls, purchases, or contract-management functions.

## Requirements

Android 15 (API 35) or later and an API 102 framework such as Vector or NPatch are required. There is no fixed SDK upper bound; newer Android versions remain eligible when target structures match.

| App | Verified versions |
| --- | --- |
| Sesame | 3.0.266 (versionCode 906, 951, 956, plus newer builds when structures match) |
| povo | 1.71.0-JP, 1.72.0-JP |
| UgreenConnect | 1.6.0.6 (69), 1.7.0.9 (78) |

Sesame support is no longer locked to build 956; newer builds also receive status bar and edge-to-edge background matching when their structure matches. Dark App Tools reconnects to its settings after UgreenConnect updates and applies dark colors to standard screens. Screen-specific adjustments, including My Page, apply when their rendering contracts match. The povo 1.72.0-JP rendering contracts were checked against the stock APK. Physical-device validation on Android 17 covered the Sesame and povo 1.71.0-JP home screens, povo's topping list and profile, scrolling its notification list, and restoring original colors when disabled. The same device test covered the UgreenConnect 1.6.0.6 device list, account page, and charger port output. Web appearance also depends on Android System WebView and the page itself.

## Installation and updates

1. Install the signed release APK from [Releases](https://github.com/Android-Mods-Tools/DarkAppTools/releases).
2. Enable Dark App Tools in Vector and add the apps that you want to theme to its scope.
3. Select a theme from each target's tab in Dark App Tools.
4. Force-stop the target through App info and reopen it. A device or SystemUI restart is not required.

Ordinary updates do not require toggling the module off and on. Force-stop and reopen the target after changing its settings or the device theme as well.

Select OFF or **Original light appearance** and reopen the target to restore its original colors. If crash protection stops a target, reset protection from that app's tab. Crash protection also resets automatically when either the module or the target app is updated.

To update the UgreenConnect starting screen after changing its theme, open the app once. The new starting screen takes effect on the next launch. Before removing UgreenConnect from Vector’s scope, turn off its appearance change in Dark App Tools and open the app once to restore its original starting screen.

Sesame's starting screen also aligns with the new theme on the launch after opening the app once. Because Android draws the starting window before the app initializes, the first launch immediately after a theme change may still show the previous color.

## Using NPatch without root

Verified with [NPatch 1.1.0](https://github.com/7723mod/NPatch/releases/tag/v1.1.0). Root and Shizuku are optional for the appearance module.

1. Install the signed Dark App Tools APK.
2. Patch the target with NPatch Local mode and select Dark App Tools in the target's module scope. In Integrated mode, embed the same version of the module.
3. Open Dark App Tools after installing the patched target. Choose the appearance and then reopen the target.

The first-run screens of Sesame 3.0.266 and povo 1.72.0-JP were verified in Local mode. The Google Play build of UgreenConnect 1.6.0.6 loaded the module in Integrated mode, then stopped at the app’s license check on the emulator.

Android rejects updates signed by a different certificate. Back up important app data before removing an original app to install a patched copy. [NPatch installation guide](https://npatch.nkbe.top/en/guide/usage)

## Migration from 0.2.x / Sesame UI Tools

Version 0.3.0 and later use package `net.ryuya_dev.darkapps`. It is a separate app from `dev.ryuya.sesameui` used through 0.2.x, so settings must be migrated rather than installing directly over the old package.

1. Install the new signed release APK. Keep the old version installed for now.
2. Transfer each app's enabled state, theme, and the module's language. With root and ADB, the helper in the [migration guide (Japanese)](docs/migration.md) can back up, migrate, and verify settings. You can also reproduce the settings manually.
3. Disable the old package's module in Vector and enable the new Dark App Tools package.
4. Force-stop and reopen Sesame and povo; confirm their appearance and module status.
5. Uninstall only the old module package after confirming the new one works. The original Sesame and povo apps are still required.

Normal updates within 0.3.x and later install in place and preserve settings. Current downloads are in this repository's [Releases](https://github.com/Android-Mods-Tools/DarkAppTools/releases).

## Limitations and privacy

Not every screen or custom drawing implementation is covered. Photos and web content may retain light regions. External browsers and other apps are outside the module's scope.

The settings app has no network permission and saves only appearance preferences. It has no usage reporting or ads. This is an unofficial project, unaffiliated with CANDY HOUSE or KDDI.

Usage is documented here; [architecture and validation (Japanese)](docs/development.md) and [release procedures (Japanese)](docs/releasing.md) are separate. The app uses the MIT License. Dependency notices are available under **Licenses** in the app.

## String compatibility

The previous handling of certain whitespace in license search and version display has been restored.

## Compatibility after updates

After a target-app update, open this module once to complete preparation, then reopen the target. Discovery results remain in this module's own internal app data and are not rescanned when unchanged. No other OneUI Mods app is required. Features stop applying if a unique compatible target cannot be confirmed. Compatibility with every OS or app update is not guaranteed.

[Build environment / ビルド環境](docs/build-environment.md)
