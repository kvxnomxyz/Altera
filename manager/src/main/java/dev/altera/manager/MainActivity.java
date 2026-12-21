package dev.altera.manager;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ActivityNotFoundException;
import android.content.ComponentName;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.net.Uri;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import androidx.core.content.FileProvider;

import java.io.File;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

public final class MainActivity extends Activity {
    private static final String EXPERIMENTAL = "dev.altera.launcher.experimental";
    private static final String UNIVERSAL = "dev.altera.launcher.universal";
    private static final int BG = Color.rgb(16, 21, 28);
    private static final int PANEL = Color.rgb(28, 36, 46);
    private static final int MINT = Color.rgb(169, 245, 208);
    private static final int MUTED = Color.rgb(164, 177, 191);
    private final List<String> diagnostics = new ArrayList<>();
    private final List<File> installQueue = new ArrayList<>();
    private int installIndex = 0;
    private String currentAction = "Manager opened";

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        String previousCrash = getSharedPreferences("diagnostics", MODE_PRIVATE).getString("last", null);
        if (previousCrash != null && !previousCrash.isEmpty()) diagnostics.add(previousCrash);
        Thread.UncaughtExceptionHandler previousHandler = Thread.getDefaultUncaughtExceptionHandler();
        Thread.setDefaultUncaughtExceptionHandler((thread, error) -> {
            saveError("Uncaught " + error.getClass().getName() + ": " + error.getMessage(), error);
            if (previousHandler != null) previousHandler.uncaughtException(thread, error);
        });
        if (Build.VERSION.SDK_INT >= 21) {
            getWindow().setStatusBarColor(BG);
            getWindow().setNavigationBarColor(BG);
        }
        getWindow().getDecorView().setSystemUiVisibility(0);

        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        LinearLayout page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setPadding(dp(22), dp(28), dp(22), dp(24));
        page.setBackgroundColor(BG);
        scroll.addView(page);

        TextView eyebrow = text("AL T E R A   /   OPEN BETA", 12, MINT, true);
        page.addView(eyebrow);
        TextView title = text("Altera Manager", 31, Color.WHITE, true);
        title.setPadding(0, dp(7), 0, dp(4));
        page.addView(title);
        TextView intro = text("TouchWiz 1.0.0 through One UI 6.1—with full icon sets, wallpapers, widgets, and animations, across Android phones.", 15, MUTED, false);
        intro.setLineSpacing(dp(3), 1f);
        page.addView(intro);

        TextView device = text("THIS DEVICE", 11, MINT, true);
        device.setPadding(0, dp(24), 0, dp(9));
        page.addView(device);
        LinearLayout info = panel();
        info.addView(text(Build.MANUFACTURER + "  ·  " + Build.MODEL, 17, Color.WHITE, true));
        info.addView(text("Android API " + Build.VERSION.SDK_INT + "    •    Manager 0.1.0-beta.1", 13, MUTED, false));
        page.addView(info, marginParams(0, 0, 0, 12));

        TextView variants = text("LAUNCHER BUILDS", 11, MINT, true);
        variants.setPadding(0, dp(10), 0, dp(9));
        page.addView(variants);
        page.addView(variantCard("Samsung Experimental", "Stripped Samsung launcher build. No client bridge required.", EXPERIMENTAL));
        page.addView(variantCard("Universal", "Uses Altera’s versioned compatibility provider where a build has been wired to it.", UNIVERSAL), marginParams(0, dp(12), 0, 0));
        Button autoSetup = button("Auto setup for this phone", false);
        autoSetup.setOnClickListener(v -> autoSetup());
        page.addView(autoSetup, marginParams(0, dp(14), 0, 0));
        Button chooseBuilds = button("Choose beta builds · multi-select", false);
        chooseBuilds.setOnClickListener(v -> chooseBuilds());
        page.addView(chooseBuilds, marginParams(0, dp(9), 0, 0));

        Button overrides = button("Configure Universal feature values", false);
        overrides.setOnClickListener(v -> editFeatureOverride());
        page.addView(overrides, marginParams(0, dp(14), 0, 0));

        Button homeSettings = button("Open Home app settings", false);
        homeSettings.setOnClickListener(v -> openHomeSettings());
        LinearLayout.LayoutParams bp = marginParams(0, dp(18), 0, 0);
        page.addView(homeSettings, bp);

        Button report = button("Upload error diagnostics to BinDB", false);
        report.setOnClickListener(v -> confirmDiagnostics());
        page.addView(report, marginParams(0, dp(10), 0, 0));

        TextView note = text("Beta note: launcher builds are produced from APKs you supply. The manager cannot grant Samsung signature permissions or reproduce every private Samsung service.", 12, MUTED, false);
        note.setPadding(dp(2), dp(15), dp(2), 0);
        page.addView(note);
        addAppDrawer(page);
        setContentView(scroll);
    }

    private View variantCard(String name, String description, String packageName) {
        LinearLayout card = panel();
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        TextView heading = text(name, 19, Color.WHITE, true);
        row.addView(heading, new LinearLayout.LayoutParams(0, -2, 1));
        boolean installed = isInstalled(packageName);
        TextView status = text(installed ? "INSTALLED" : "NOT BUILT", 10, installed ? MINT : MUTED, true);
        row.addView(status);
        card.addView(row);
        TextView desc = text(description, 13, MUTED, false);
        desc.setPadding(0, dp(9), 0, dp(6));
        card.addView(desc);
        TextView id = text(packageName, 11, Color.rgb(119, 137, 154), false);
        card.addView(id);

        Button launch = button(installed ? "Launch " + name : "Build needed", !installed);
        launch.setOnClickListener(v -> launchHome(packageName));
        LinearLayout.LayoutParams p = marginParams(0, dp(14), 0, 0);
        card.addView(launch, p);
        return card;
    }

    private void launchHome(String packageName) {
        Intent launch = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME).setPackage(packageName);
        try { startActivity(launch); }
        catch (ActivityNotFoundException e) {
            recordError("Launch failed for " + packageName, e);
        }
    }

    private void autoSetup() {
        String variant = Build.MANUFACTURER != null && Build.MANUFACTURER.toLowerCase().contains("samsung") ? "experimental" : "universal";
        currentAction = "Auto setup selected " + variant;
        new AlertDialog.Builder(this).setTitle("Auto setup")
                .setMessage("Detected " + Build.MANUFACTURER + ". Download and install the " + ("experimental".equals(variant) ? "Samsung Experimental" : "Universal") + " build? Android will show its normal installer prompt.")
                .setNegativeButton("Cancel", null).setPositiveButton("Continue", (d, w) -> fetchAndSelect(variant)).show();
    }

    private void chooseBuilds() { currentAction = "Opened multi-select build picker"; fetchAndSelect(null); }

    private void fetchAndSelect(String autoVariant) {
        Toast.makeText(this, "Loading beta releases…", Toast.LENGTH_SHORT).show();
        new Thread(() -> {
            try {
                List<ReleaseClient.Release> releases = ReleaseClient.fetch();
                runOnUiThread(() -> {
                    int count = releases.size(); boolean[] checked = new boolean[count];
                    if (autoVariant != null) {
                        for (int i = 0; i < count; i++) checked[i] = autoVariant.equals(releases.get(i).variant);
                    }
                    String[] labels = new String[count]; for (int i = 0; i < count; i++) labels[i] = releases.get(i).label() + "  ·  " + releases.get(i).appId;
                    AlertDialog.Builder dialog = new AlertDialog.Builder(this).setTitle(autoVariant == null ? "Select builds to install" : "Confirm automatic build");
                    if (autoVariant == null) dialog.setMultiChoiceItems(labels, checked, (d, which, selected) -> checked[which] = selected);
                    else dialog.setMessage(labels[indexOfVariant(releases, autoVariant)]);
                    dialog.setNegativeButton("Cancel", null).setPositiveButton(autoVariant == null ? "Download selected" : "Download and install", (d, w) -> {
                        List<ReleaseClient.Release> selected = new ArrayList<>();
                        for (int i = 0; i < releases.size(); i++) if (autoVariant == null ? checked[i] : autoVariant.equals(releases.get(i).variant)) selected.add(releases.get(i));
                        if (selected.isEmpty()) { Toast.makeText(this, "Select at least one build", Toast.LENGTH_SHORT).show(); return; }
                        downloadSelected(selected);
                    }).show();
                });
            } catch (Exception e) { recordError("Could not load release index", e); }
        }).start();
    }

    private int indexOfVariant(List<ReleaseClient.Release> releases, String variant) {
        for (int i = 0; i < releases.size(); i++) if (variant.equals(releases.get(i).variant)) return i;
        return 0;
    }

    private void downloadSelected(List<ReleaseClient.Release> releases) {
        currentAction = "Downloading selected builds: " + releases.size();
        new Thread(() -> {
            try {
                File dir = new File(getExternalFilesDir(android.os.Environment.DIRECTORY_DOWNLOADS), "Altera");
                if (getExternalFilesDir(android.os.Environment.DIRECTORY_DOWNLOADS) == null) throw new IllegalStateException("Android did not provide app storage for the downloaded APKs");
                if (!dir.exists() && !dir.mkdirs()) throw new IllegalStateException("Could not create the APK download folder");
                List<File> files = new ArrayList<>();
                for (ReleaseClient.Release release : releases) {
                    currentAction = "Downloading " + release.variant + " " + release.version;
                    files.add(ReleaseClient.download(release, dir));
                    diagnostics.add("Verified download: " + release.variant + " " + release.version + " sha256=" + release.sha256);
                }
                runOnUiThread(() -> {
                    installQueue.clear(); installQueue.addAll(files); installIndex = 0;
                    Toast.makeText(this, files.size() + " APK(s) downloaded and verified", Toast.LENGTH_LONG).show();
                    installNext();
                });
            } catch (Exception e) { recordError("Launcher download failed", e); }
        }).start();
    }

    private void installNext() {
        if (installIndex >= installQueue.size()) { Toast.makeText(this, "Selected installer prompts finished", Toast.LENGTH_LONG).show(); return; }
        File apk = installQueue.get(installIndex++);
        try {
            currentAction = "Opened Android installer for " + apk.getName();
            Uri uri = FileProvider.getUriForFile(this, "dev.altera.manager.files", apk);
            Intent intent = new Intent(Intent.ACTION_INSTALL_PACKAGE).setDataAndType(uri, "application/vnd.android.package-archive");
            intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            intent.putExtra(Intent.EXTRA_RETURN_RESULT, true);
            startActivityForResult(intent, 61);
        } catch (Exception e) { recordError("Could not open Android installer for " + apk.getName(), e); }
    }

    @Override protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == 61 && installIndex < installQueue.size()) installNext();
    }

    private void recordError(String label, Throwable error) {
        saveError(label, error);
        runOnUiThread(() -> new AlertDialog.Builder(this).setTitle("Altera error")
                .setMessage(label + "\n\n" + error.getClass().getSimpleName() + ": " + String.valueOf(error.getMessage()))
                .setNegativeButton("Close", null).setPositiveButton("Review diagnostic upload", (d, w) -> confirmDiagnostics()).show());
    }

    private synchronized void saveError(String label, Throwable error) {
        StringWriter trace = new StringWriter(); error.printStackTrace(new PrintWriter(trace));
        String line = java.text.DateFormat.getDateTimeInstance().format(new java.util.Date()) + " | " + label + "\n" + trace;
        line = line.replaceAll("(?i)(authorization\\s*[:=]\\s*bearer\\s+)\\S+", "$1[redacted]")
                .replaceAll("(?i)bdk_[A-Za-z0-9_-]+", "[redacted-api-key]");
        diagnostics.add(line);
        while (diagnostics.size() > 200) diagnostics.remove(0);
        getSharedPreferences("diagnostics", MODE_PRIVATE).edit().putString("last", line).apply();
    }

    private void confirmDiagnostics() {
        String payload = diagnosticsText();
        new AlertDialog.Builder(this).setTitle("Review diagnostic upload")
                .setMessage("This creates a private BinDB text file containing the Manager version, Android manufacturer/model/API level, recent Manager actions, and captured exception stack traces. It does not collect accounts, contacts, location, or other apps’ logs. The report stays private in BinDB by default. You can review the report before uploading.")
                .setNegativeButton("Cancel", null).setNeutralButton("Preview", (d, w) -> new AlertDialog.Builder(this).setTitle("Diagnostic preview").setMessage(payload).setPositiveButton("Continue", (x, y) -> askForBinDbKey(payload)).setNegativeButton("Cancel", null).show())
                .setPositiveButton("Continue", (d, w) -> askForBinDbKey(payload)).show();
    }

    private String diagnosticsText() {
        StringBuilder out = new StringBuilder("Altera Manager diagnostic report\n");
        out.append("Manager: ").append(getPackageName()).append(" 0.1.0-beta.1\n")
                .append("Device: ").append(Build.MANUFACTURER).append(" / ").append(Build.BRAND).append(" / ").append(Build.MODEL).append("\n")
                .append("Hardware: device=").append(Build.DEVICE).append(" product=").append(Build.PRODUCT).append(" board=").append(Build.BOARD).append("\n")
                .append("Build: display=").append(Build.DISPLAY).append(" fingerprint=").append(Build.FINGERPRINT).append("\n")
                .append("Android API: ").append(Build.VERSION.SDK_INT).append(" (" ).append(Build.VERSION.RELEASE).append(")\n")
                .append("ABIs: ").append(java.util.Arrays.toString(Build.SUPPORTED_ABIS)).append("\n")
                .append("Current action: ").append(currentAction).append("\n\nRecent diagnostics and verified downloads:\n");
        synchronized (this) { for (String item : diagnostics) out.append(item).append('\n'); }
        return out.toString();
    }

    private void askForBinDbKey(String report) {
        EditText key = new EditText(this); key.setSingleLine(true); key.setHint("BinDB API key (files:upload scope)"); key.setInputType(android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD);
        new AlertDialog.Builder(this).setTitle("Upload private report").setMessage("Enter a BinDB key with files:upload scope. The key is used for this request only and is not saved.").setView(key)
                .setNegativeButton("Cancel", null).setPositiveButton("Upload", (d, w) -> {
                    String secret = key.getText().toString().trim();
                    if (!secret.startsWith("bdk_") || secret.length() < 12) { Toast.makeText(this, "Enter a valid BinDB API key", Toast.LENGTH_LONG).show(); return; }
                    new Thread(() -> {
                        try { String id = ReleaseClient.uploadDiagnostics(secret, report); runOnUiThread(() -> new AlertDialog.Builder(this).setTitle("Report uploaded privately").setMessage("BinDB item ID: " + id + "\nThe item remains private by default.").setPositiveButton("Done", null).show()); }
                        catch (Exception e) { recordError("Diagnostic upload failed", e); }
                    }).start();
                }).show();
    }

    private boolean isInstalled(String packageName) {
        Intent home = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME).setPackage(packageName);
        return getPackageManager().resolveActivity(home, PackageManager.MATCH_DEFAULT_ONLY) != null;
    }

    private void openHomeSettings() {
        try { startActivity(new Intent(Settings.ACTION_HOME_SETTINGS)); }
        catch (ActivityNotFoundException e) {
            startActivity(new Intent(Settings.ACTION_SETTINGS));
        }
    }

    private void editFeatureOverride() {
        LinearLayout form = new LinearLayout(this);
        form.setOrientation(LinearLayout.VERTICAL);
        int pad = dp(18);
        form.setPadding(pad, dp(8), pad, 0);
        EditText key = new EditText(this);
        key.setSingleLine(true);
        key.setHint("floating: or csc: feature key");
        EditText value = new EditText(this);
        value.setSingleLine(true);
        value.setHint("Value: true, 0, or text");
        form.addView(key);
        form.addView(value);
        new AlertDialog.Builder(this)
                .setTitle("Add a feature value")
                .setMessage("Use a key such as floating:feature.name or csc:feature.name. This is an opt-in compatibility override.")
                .setView(form)
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Save", (dialog, which) -> {
                    String featureKey = key.getText().toString().trim();
                    String featureValue = value.getText().toString().trim();
                    if (featureKey.isEmpty() || !(featureKey.startsWith("floating:") || featureKey.startsWith("csc:"))) {
                        Toast.makeText(this, "Enter a key beginning with floating: or csc:", Toast.LENGTH_LONG).show();
                        return;
                    }
                    String type = "string";
                    if ("true".equalsIgnoreCase(featureValue) || "false".equalsIgnoreCase(featureValue)) type = "boolean";
                    else {
                        try { Integer.parseInt(featureValue); type = "int"; }
                        catch (NumberFormatException ignored) { }
                    }
                    getSharedPreferences("feature-overrides", MODE_PRIVATE).edit()
                            .putString("type:" + featureKey, type)
                            .putString("value:" + featureKey, featureValue)
                            .apply();
                    Toast.makeText(this, "Saved compatibility override", Toast.LENGTH_SHORT).show();
                })
                .show();
    }

    private void addAppDrawer(LinearLayout page) {
        TextView heading = text("APPS", 11, MINT, true);
        heading.setPadding(0, dp(24), 0, dp(10));
        page.addView(heading);
        Intent query = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
        List<ResolveInfo> results = new ArrayList<>(getPackageManager().queryIntentActivities(query, 0));
        java.util.Collections.sort(results, new Comparator<ResolveInfo>() {
            @Override public int compare(ResolveInfo left, ResolveInfo right) {
                String a = String.valueOf(left.loadLabel(getPackageManager())).toLowerCase();
                String b = String.valueOf(right.loadLabel(getPackageManager())).toLowerCase();
                return a.compareTo(b);
            }
        });
        Set<String> seen = new HashSet<>();
        for (ResolveInfo item : results) {
            String packageName = item.activityInfo.packageName;
            if (packageName.equals(getPackageName()) || !seen.add(packageName)) continue;
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(dp(13), dp(10), dp(13), dp(10));
            GradientDrawable bg = new GradientDrawable();
            bg.setColor(PANEL);
            bg.setCornerRadius(dp(15));
            row.setBackground(bg);
            ImageView icon = new ImageView(this);
            icon.setImageDrawable(item.loadIcon(getPackageManager()));
            row.addView(icon, new LinearLayout.LayoutParams(dp(42), dp(42)));
            TextView label = text(String.valueOf(item.loadLabel(getPackageManager())), 15, Color.WHITE, false);
            label.setPadding(dp(13), 0, 0, 0);
            row.addView(label, new LinearLayout.LayoutParams(0, -2, 1));
            row.setContentDescription("Open " + label.getText());
            row.setClickable(true);
            row.setFocusable(true);
            row.setOnClickListener(v -> {
                Intent launch = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
                        .setComponent(new ComponentName(item.activityInfo.packageName, item.activityInfo.name));
                try { startActivity(launch); }
                catch (ActivityNotFoundException e) {
                    Toast.makeText(this, "App is no longer available", Toast.LENGTH_SHORT).show();
                }
            });
            page.addView(row, marginParams(0, 0, 0, dp(7)));
        }
    }

    private LinearLayout panel() {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(17), dp(16), dp(17), dp(16));
        GradientDrawable shape = new GradientDrawable();
        shape.setColor(PANEL);
        shape.setCornerRadius(dp(19));
        box.setBackground(shape);
        return box;
    }

    private Button button(String label, boolean disabled) {
        Button b = new Button(this);
        b.setAllCaps(false);
        b.setText(label);
        b.setTextSize(14);
        b.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        b.setTextColor(disabled ? MUTED : BG);
        GradientDrawable background = new GradientDrawable();
        background.setColor(disabled ? Color.rgb(53, 63, 74) : MINT);
        background.setCornerRadius(dp(13));
        b.setBackground(background);
        b.setEnabled(!disabled);
        return b;
    }

    private TextView text(String value, int size, int color, boolean bold) {
        TextView t = new TextView(this);
        t.setText(value);
        t.setTextSize(size);
        t.setTextColor(color);
        if (bold) t.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        return t;
    }

    private LinearLayout.LayoutParams marginParams(int left, int top, int right, int bottom) {
        return new LinearLayout.LayoutParams(-1, -2) {{ setMargins(left, top, right, bottom); }};
    }

    private int dp(int value) { return Math.round(value * getResources().getDisplayMetrics().density); }
}
