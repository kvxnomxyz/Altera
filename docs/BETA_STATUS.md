# Beta status

Advertised product target: TouchWiz 1.0.0 through One UI 6.1, including full generation-matched icon sets, wallpapers, widgets, and animations.

## Built locally

- Manager: `dev.altera.manager`, Android API 19+, debug build.
- Manager downloads beta variants from the BinDB `base.xml` index, validates the indexed sizes and SHA-256 hashes, supports multi-select installs, and auto-selects Experimental on Samsung devices or Universal on other devices.
- Manager's diagnostics upload is user initiated, uses a non-persisted BinDB upload key, and creates a private item by default.
- Experimental 6.1.90.9: `dev.altera.launcher.experimental`, Samsung startup hooks removed, fallback Samsung API classes included.
- Universal 6.1.90.9: `dev.altera.launcher.universal`, CSC and FloatingFeature calls routed to Manager's ContentProvider with fallback values.

All three builds completed locally. APK signatures were verified for the two launcher variants. No device is attached, so install, first launch, Home role behavior, app drawer, widgets, provider connection, and interaction are not verified.

## Known gaps

- Experimental and Universal currently consume the user's TouchWiz 6.1.90.9 input only; historical generations have not been patched.
- The complete historical icon and wallpaper collections have not been cataloged or included. Widget and animation coverage is not yet demonstrated.
- Universal's bridge covers only two feature-query wrappers. Bixby, DeX, Knox, Samsung widgets, Samsung backup, DVFS, badges, and other private framework calls need separate implementations or explicit fallbacks.
- Manager is a basic Home screen and app list, not a feature-complete launcher.
- Public GitHub source excludes Samsung APK inputs and all derived launcher APKs. Users build locally from APKs they are entitled to use.
