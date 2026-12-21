# Architecture and support boundaries

## Components

- **Altera Manager** is the installable Android app and default-home fallback. It discovers installed Altera builds, starts them explicitly, and opens system Home settings so the user can choose the desired default.
- **Samsung Experimental** is a separately identified repack of a user-supplied launcher with optional Samsung startup integrations stripped or guarded. It must not depend on Manager.
- **Universal** is a separately identified repack with a compatibility client that calls Manager over the versioned ContentProvider API. Calls must be optional and have local defaults.

## Provider protocol 1

Authority: `dev.altera.manager.compat`

- `call("protocol", null, null)` returns `{version: "1"}`.
- `call("device-profile", null, null)` returns manufacturer, brand, model, Android API level, and a Samsung-manufacturer flag.
- `call("feature-default", "floating:key" or "csc:key", extras)` returns a typed fallback or a user-configured override. Responses include a `resolved` boolean.

The Universal beta routes the launcher's CSC and FloatingFeature wrapper lookups through this call. The provider cannot make a cross-process Java object behave like a Samsung framework class. For APIs that need callbacks, widget views, or privileged operations, either embed a compatible implementation in the launcher APK or mark that feature unsupported. Do not send secrets through this provider.

## Compatibility matrix policy

Track each source APK independently. Record Android min/target API, binary architecture, class/method references, install behavior, startup behavior, launcher behavior, and whether a physical device or emulator was used. Keep Experimental and Universal artifacts separate and include a source APK SHA-256 in every build record.
