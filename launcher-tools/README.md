# Launcher variant builder

`build_variant.py` accepts one local Samsung launcher APK, decodes it with Apktool, assigns the selected Altera app ID, removes the Samsung shared UID, strips optional Samsung startup hooks, adds conservative Samsung API stubs, rebuilds, and optionally debug-signs it. The Universal build also replaces the TouchWiz CSC and FloatingFeature wrappers with calls to `dev.altera.manager.compat`; provider failure returns the launcher's local fallback value.

Example:

```sh
python3 launcher-tools/build_variant.py \
  --input user-apks/touchwiz-home.apk \
  --variant universal \
  --apktool-jar /path/to/apktool.jar \
  --signer-jar /path/to/uber-apk-signer.jar \
  --work-dir work/universal \
  --output-dir outputs/universal
```

The build report records source and output SHA-256 values. The signer uses a development key and cannot update Samsung's production app. Runtime behavior must be checked on devices before claiming support.

Never fetch APKs automatically from a restricted origin. Never place source APKs, Samsung framework files, or Samsung signing material in this repository. The current bridge covers only CSC and FloatingFeature calls; other Samsung services remain unsupported or use generated fallback stubs.
