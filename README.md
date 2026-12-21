# Altera

**TouchWiz 1.0.0 through One UI 6.1, with the full icon sets, wallpapers, widgets, and animations—across Android phones.**

Altera is an open beta for bringing the Samsung launcher experience across device brands and Android generations. Each launcher generation should carry its matching assets and behavior instead of borrowing a newer generation's look. The repository contains original Altera source and build tooling; it does not redistribute Samsung APKs, frameworks, keys, or firmware. Supply launcher APKs and assets you are entitled to use.

The advertised product range is TouchWiz 1.0.0 through One UI 6.1, including full generation-matched icon sets, wallpapers, widget support, and animations. The current beta is only a first build against TouchWiz Home 6.1.90.9; the full version and feature range is still under development and has not been runtime-validated.

## Beta application IDs

| Component | Application ID | Current state |
|---|---|---|
| Altera Manager | `dev.altera.manager` | Android API 19+ app source; can act as a basic Home app with an app list |
| Samsung Experimental | `dev.altera.launcher.experimental` | Buildable from a supplied APK; strips Samsung-only startup hooks and works without Manager |
| Universal | `dev.altera.launcher.universal` | Buildable from a supplied APK; redirects Samsung FloatingFeature and CscFeature lookups through the Manager provider |

## What works in this beta

- Altera Manager identifies the Android device, checks for the two variant IDs, opens an installed variant, opens Android Home settings, and provides a basic app list when selected as Home.
- Manager reads the BinDB beta release index, offers multi-select downloads, verifies the APK size and SHA-256, and hands each APK to Android's installer. The auto setup choice selects Experimental on Samsung devices and Universal on other brands. The two variants have distinct app IDs and can be installed together.
- Manager uses Android's native Holo dark theme and framework tabs for Launchers, Apply, Settings, About, Credits, Download, Sources, and Error Reporting.
- Manager can collect its own recent actions and exception traces, plus basic device/build information, for an opt-in private BinDB diagnostic upload. It asks for a BinDB `files:upload` key when uploading and does not save that key.
- Manager exposes a read-only, versioned ContentProvider contract at `content://dev.altera.manager.compat` for device profile and feature values. Users can configure typed fallback values in Manager.
- Universal redirects the launcher's CSC and floating-feature wrapper methods to the Manager provider, then uses local fallback values if Manager is absent or does not define a value.
- The manager is designed to run as an ordinary user app on Android API 19 and later.

The provider is not a replacement for Samsung's private framework. It cannot grant signature permissions, implement privileged services, or make Samsung-only widgets work on another brand. Universal APKs must explicitly call the provider and keep a safe local fallback. Current launcher integration covers only the early feature-query bridge work; do not describe the Universal variant as fully compatible yet.

## Build Manager

Requirements: JDK 17 or 21, Android SDK Platform 34, Build Tools 34.0.0, and Gradle 8.7 or a compatible wrapper.

```sh
./scripts/build-manager.sh
```

The APK is written to `manager/build/outputs/apk/debug/manager-debug.apk` and uses a debug key. It is suitable for development installation only. The script uses the SDK's AAPT2 binary when it is available locally.

## Launcher inputs and variants

Put user-supplied APKs in an ignored local folder such as `user-apks/`. Never commit them. The current patcher accepts one APK per build and records its SHA-256. Experimental does not depend on Altera clients. Universal redirects CSC and FloatingFeature access through explicit, versioned provider calls and falls back when Manager is absent. Other private Samsung APIs are not bridged yet.

The build tools should keep app IDs distinct and remove Samsung's shared UID when producing ordinary installable packages. Re-signing changes the package signature; it cannot update Samsung's production system app or inherit Samsung signature privileges.

## Beta status

This is an early source beta toward the advertised TouchWiz 1.0.0–One UI 6.1 experience. Manager and two launcher variants can be built from the user-supplied 6.1.90.9 APK. The variants built locally have not been installed or launched on-device. The historical generations, full asset sets, wallpaper integration, widgets, animations, and Samsung-only operations beyond CSC/FloatingFeature queries remain unverified.

## Security and privacy

The compatibility provider exposes only basic device profile fields and default feature values. It does not expose accounts, contacts, files, precise location, or credentials. Keep it read-only until a real settings workflow and access policy are designed.

## License

Altera-authored code is Apache-2.0. Samsung launcher binaries and proprietary resources remain the property of their respective owners and are not included.
