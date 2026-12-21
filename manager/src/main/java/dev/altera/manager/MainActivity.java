package dev.altera.manager;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ActivityNotFoundException;
import android.content.ComponentName;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.PackageInstaller;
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
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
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
    private static final int BG = Color.rgb(18, 22, 27);
    private static final int PANEL = Color.rgb(31, 39, 46);
    private static final int MINT = Color.rgb(51, 181, 229);
    private static final int MUTED = Color.rgb(172, 184, 194);
    private static final String[] TABS = {"Launchers", "Apply", "Settings", "About", "Credits", "Download", "Sources", "Error Reporting"};
    private FrameLayout contentHost;
    private LinearLayout tabButtons;
    private int selectedTab = 0;
    private final List<String> diagnostics = new ArrayList<>();
    private final List<File> installQueue = new ArrayList<>();
    private int installIndex = 0;
    private String currentAction = "Manager opened";

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        if (state != null) selectedTab = state.getInt("selected-tab", 0);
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
        buildShell();
    }

    private void buildShell() {
        LinearLayout shell = new LinearLayout(this);
        shell.setOrientation(LinearLayout.VERTICAL);
        shell.setBackgroundColor(BG);

        LinearLayout top = new LinearLayout(this);
        top.setGravity(Gravity.CENTER_VERTICAL);
        top.setPadding(dp(16), dp(10), dp(16), dp(10));
        top.setBackgroundColor(Color.rgb(12, 16, 20));
        TextView brand = text("ALTERA", 19, Color.WHITE, true);
        top.addView(brand, new LinearLayout.LayoutParams(0, -2, 1));
        TextView beta = text("OPEN BETA  /  MANAGER", 11, MINT, true);
        top.addView(beta);
        shell.addView(top, new LinearLayout.LayoutParams(-1, dp(52)));

        tabButtons = new LinearLayout(this);
        tabButtons.setOrientation(LinearLayout.HORIZONTAL);
        HorizontalScrollView tabScroller = new HorizontalScrollView(this);
        tabScroller.setHorizontalScrollBarEnabled(false);
        tabScroller.setFillViewport(false);
        tabScroller.addView(tabButtons, new HorizontalScrollView.LayoutParams(-2, -1));
        shell.addView(tabScroller, new LinearLayout.LayoutParams(-1, dp(49)));
        contentHost = new FrameLayout(this);
        shell.addView(contentHost, new LinearLayout.LayoutParams(-1, 0, 1));
        for (int i = 0; i < TABS.length; i++) {
            final int tab = i;
            LinearLayout indicator = new LinearLayout(this);
            indicator.setOrientation(LinearLayout.VERTICAL);
            indicator.setGravity(Gravity.CENTER);
            indicator.setPadding(dp(13), 0, dp(13), 0);
            TextView label = text(TABS[i], 13, i == selectedTab ? MINT : Color.WHITE, true);
            label.setGravity(Gravity.CENTER);
            View underline = new View(this);
            underline.setBackgroundColor(i == selectedTab ? MINT : Color.TRANSPARENT);
            indicator.addView(label, new LinearLayout.LayoutParams(-2, 0, 1));
            indicator.addView(underline, new LinearLayout.LayoutParams(-1, dp(3)));
            indicator.setClickable(true);
            indicator.setFocusable(true);
            indicator.setBackgroundResource(android.R.drawable.list_selector_background);
            indicator.setOnClickListener(v -> showTab(tab));
            tabButtons.addView(indicator, new LinearLayout.LayoutParams(-2, -1));
        }
        showTab(selectedTab);
        setContentView(shell);
    }

    private void showTab(int index) {
        selectedTab = index;
        currentAction = "Opened " + TABS[index] + " tab";
        contentHost.removeAllViews();
        contentHost.addView(createTabPage(index), new FrameLayout.LayoutParams(-1, -1));
        for (int i = 0; i < tabButtons.getChildCount(); i++) {
            LinearLayout item = (LinearLayout) tabButtons.getChildAt(i);
            TextView label = (TextView) item.getChildAt(0);
            View underline = item.getChildAt(1);
            label.setTextColor(i == index ? MINT : Color.WHITE);
            underline.setBackgroundColor(i == index ? MINT : Color.TRANSPARENT);
        }
        View selected = tabButtons.getChildAt(index);
        selected.post(() -> {
            int left = selected.getLeft();
            int right = selected.getRight();
            int scrollX = Math.max(0, left - dp(24));
            if (right > getWindow().getDecorView().getWidth()) tabButtons.getParent().requestChildFocus(selected, selected);
            ((HorizontalScrollView) tabButtons.getParent()).smoothScrollTo(scrollX, 0);
        });
    }

    @Override protected void onSaveInstanceState(Bundle out) {
        out.putInt("selected-tab", selectedTab);
        super.onSaveInstanceState(out);
    }

    private View createTabPage(int tab) {
        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setBackgroundColor(BG);
        LinearLayout page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setPadding(dp(16), dp(17), dp(16), dp(24));
        scroll.addView(page);
        switch (tab) {
            case 0: buildLaunchersPage(page); break;
            case 1: buildApplyPage(page); break;
            case 2: buildSettingsPage(page); break;
            case 3: buildAboutPage(page); break;
            case 4: buildCreditsPage(page); break;
            case 5: buildDownloadPage(page); break;
            case 6: buildSourcesPage(page); break;
            case 7: buildErrorPage(page); break;
            default: break;
        }
        return scroll;
    }

    private void buildLaunchersPage(LinearLayout page) {
        page.addView(text("LAUNCHERS", 21, Color.WHITE, true));
        page.addView(text("Pick a build to open, or install one from the beta channel.", 14, MUTED, false), marginParams(0, dp(5), 0, dp(14)));
        devicePanel(page);
        page.addView(variantCard("Samsung Experimental", "Stripped launcher build. Works without the Altera client bridge.", EXPERIMENTAL), marginParams(0, 0, 0, dp(9)));
        page.addView(variantCard("Universal", "Uses Altera Manager's compatibility client for supported Samsung feature calls.", UNIVERSAL));
        Button auto = button("Auto setup for this phone", false);
        auto.setOnClickListener(v -> autoSetup());
        page.addView(auto, marginParams(0, dp(12), 0, dp(7)));
        Button choose = button("Select multiple builds", false);
        choose.setOnClickListener(v -> chooseBuilds());
        page.addView(choose);
        addAppDrawer(page);
    }

    private void devicePanel(LinearLayout page) {
        page.addView(section("THIS DEVICE"), marginParams(0, 0, 0, dp(6)));
        LinearLayout info = panel();
        info.addView(text(Build.MANUFACTURER + "  /  " + Build.MODEL, 17, Color.WHITE, true));
        info.addView(text("Android " + Build.VERSION.RELEASE + "  ·  API " + Build.VERSION.SDK_INT, 13, MUTED, false), marginParams(0, dp(4), 0, 0));
        page.addView(info, marginParams(0, 0, 0, dp(13)));
    }

    private void buildApplyPage(LinearLayout page) {
        page.addView(text("APPLY", 21, Color.WHITE, true));
        page.addView(text("Install a launcher build, then choose which Home app Android should use.", 14, MUTED, false), marginParams(0, dp(5), 0, dp(14)));
        actionCard(page, "1  ·  CHOOSE A BUILD", "Auto setup picks Experimental on Samsung and Universal on other phones. Select both builds if you want to keep both installed.", "Auto setup", this::autoSetup);
        actionCard(page, "2  ·  INSTALL", "Android opens its own installer for every selected APK. Accept each prompt to finish the install.", "Select builds", this::chooseBuilds);
        actionCard(page, "3  ·  SET DEFAULT HOME", "Choose Altera or another launcher as the default Home app in Android settings.", "Open Home settings", this::openHomeSettings);
        page.addView(text("Android controls APK installation and the default Home app. Manager does not silently install or change your default launcher.", 12, MUTED, false), marginParams(0, dp(12), 0, 0));
    }

    private void buildSettingsPage(LinearLayout page) {
        page.addView(text("SETTINGS", 21, Color.WHITE, true));
        page.addView(text("Device profile and Universal compatibility values.", 14, MUTED, false), marginParams(0, dp(5), 0, dp(14)));
        devicePanel(page);
        actionCard(page, "UNIVERSAL FEATURE VALUES", "Optional fallbacks for csc: and floating: feature lookups used by compatible Universal builds.", "Edit feature values", this::editFeatureOverride);
        actionCard(page, "ANDROID HOME", "Open Android's Home app chooser and default launcher settings.", "Open Home settings", this::openHomeSettings);
    }

    private void buildAboutPage(LinearLayout page) {
        page.addView(text("ABOUT AL T E R A", 21, Color.WHITE, true));
        page.addView(text("Altera aims to bring TouchWiz 1.0.0 through One UI 6.1 launchers to Android phones, with generation-matched icon sets, wallpapers, widgets, and animations.", 15, Color.WHITE, false), marginParams(0, dp(10), 0, dp(14)));
        noteCard(page, "OPEN BETA", "This beta currently contains a TouchWiz Home 6.1.90.9 slice. Historical launcher generations and full feature coverage are still under development.");
        noteCard(page, "COMPATIBILITY", "Manager cannot grant Samsung signature permissions or reproduce every private Samsung service. Some Samsung widgets and services need privileged system components.");
        page.addView(text("Manager version 0.1.0-beta.1  ·  Android API 19+", 13, MUTED, false), marginParams(0, dp(12), 0, 0));
    }

    private void buildCreditsPage(LinearLayout page) {
        page.addView(text("CREDITS", 21, Color.WHITE, true));
        noteCard(page, "AL T E R A", "Project direction, Manager app, compatibility bridge, and build tooling by the Altera project.");
        noteCard(page, "SAMSUNG SOFTWARE", "TouchWiz and One UI names, launcher software, and proprietary artwork belong to Samsung. Samsung APKs and resources are not included in the public source repository.");
        noteCard(page, "ANDROID", "Built on the Android SDK and AndroidX Core FileProvider. Android is a trademark of Google LLC.");
        page.addView(text("Launcher APKs must come from sources you are entitled to use.", 13, MUTED, false), marginParams(0, dp(8), 0, 0));
    }

    private void buildDownloadPage(LinearLayout page) {
        page.addView(text("DOWNLOAD", 21, Color.WHITE, true));
        page.addView(text("Beta builds are read from Altera's public BinDB release index.", 14, MUTED, false), marginParams(0, dp(5), 0, dp(14)));
        actionCard(page, "RECOMMENDED FOR THIS DEVICE", "Samsung phones use Experimental. Other brands use Universal. You'll review the choice before downloading.", "Auto setup", this::autoSetup);
        actionCard(page, "CHOOSE RELEASES", "Select Experimental, Universal, or both. Each APK is checked against the release index before Android's installer opens.", "Select builds", this::chooseBuilds);
        noteCard(page, "CURRENT BETA", "TouchWiz Home 6.1.90.9 · Experimental and Universal · debug-signed APKs");
        noteCard(page, "ANDROID COMPATIBILITY", "These launcher APKs target Android 7.0 (API 24). Newer Android versions or Google Play Protect may warn or block installation. Manager cannot override that system decision.");
        Button index = button("Open release index", false);
        index.setOnClickListener(v -> openWeb(ReleaseClient.INDEX));
        page.addView(index, marginParams(0, dp(10), 0, 0));
    }

    private void buildSourcesPage(LinearLayout page) {
        page.addView(text("SOURCES", 21, Color.WHITE, true));
        actionCard(page, "AL T E R A SOURCE", "Manager, provider contract, build scripts, and release documentation.", "Open GitHub repository", () -> openWeb("https://github.com/kvxnomxyz/Altera"));
        actionCard(page, "OPEN BETA RELEASE", "Download the current Manager APK and review beta release notes.", "Open GitHub release", () -> openWeb("https://github.com/kvxnomxyz/Altera/releases/tag/v0.1.0-beta.1"));
        actionCard(page, "RELEASE INDEX", "Machine-readable index for Experimental and Universal launcher APKs.", "Open BinDB index", () -> openWeb(ReleaseClient.INDEX));
        actionCard(page, "BINDB RELEASE INDEX", "Machine-readable release metadata with both public APK links, sizes, and hashes.", "Open BinDB index", () -> openWeb(ReleaseClient.INDEX));
    }

    private void buildErrorPage(LinearLayout page) {
        page.addView(text("ERROR REPORTING", 21, Color.WHITE, true));
        page.addView(text("Review the report before sending. Uploads create a private BinDB item by default.", 14, MUTED, false), marginParams(0, dp(5), 0, dp(12)));
        actionCard(page, "UPLOAD DIAGNOSTICS", "Includes recent Manager actions and exception traces, plus device and Android build details. It does not read other apps' logs.", "Review and upload", this::confirmDiagnostics);
        Button preview = button("Preview report", false);
        preview.setOnClickListener(v -> showDiagnosticPreview());
        page.addView(preview, marginParams(0, dp(8), 0, dp(8)));
        page.addView(text("A BinDB key with files:upload scope is requested only when you choose to upload. It is not saved by Manager.", 12, MUTED, false));
    }

    private TextView section(String label) { return text(label, 11, MINT, true); }

    private void actionCard(LinearLayout page, String title, String detail, String action, Runnable callback) {
        LinearLayout card = panel();
        card.addView(text(title, 13, MINT, true));
        card.addView(text(detail, 14, Color.WHITE, false), marginParams(0, dp(6), 0, dp(8)));
        Button button = button(action, false);
        button.setOnClickListener(v -> callback.run());
        card.addView(button);
        page.addView(card, marginParams(0, 0, 0, dp(9)));
    }

    private void noteCard(LinearLayout page, String title, String detail) {
        LinearLayout card = panel();
        card.addView(text(title, 12, MINT, true));
        card.addView(text(detail, 14, Color.WHITE, false), marginParams(0, dp(5), 0, 0));
        page.addView(card, marginParams(0, 0, 0, dp(9)));
    }

    private void openWeb(String url) {
        try { startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url))); }
        catch (ActivityNotFoundException e) { recordError("Could not open source URL", e); }
    }

    private void showDiagnosticPreview() {
        TextView body = text(diagnosticsText(), 12, Color.WHITE, false);
        body.setPadding(dp(16), dp(8), dp(16), dp(8));
        ScrollView scroll = new ScrollView(this); scroll.addView(body);
        new AlertDialog.Builder(this).setTitle("Diagnostic report preview").setView(scroll)
                .setNegativeButton("Close", null).setPositiveButton("Upload", (d, w) -> askForBinDbKey(diagnosticsText())).show();
    }

    private View variantCard(String name, String description, String packageName) {
        LinearLayout card = panel();
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        TextView heading = text(name, 19, Color.WHITE, true);
        row.addView(heading, new LinearLayout.LayoutParams(0, -2, 1));
        boolean installed = isInstalled(packageName);
        TextView status = text(installed ? "INSTALLED" : "AVAILABLE", 10, installed ? MINT : MUTED, true);
        row.addView(status);
        card.addView(row);
        TextView desc = text(description, 13, MUTED, false);
        desc.setPadding(0, dp(9), 0, dp(6));
        card.addView(desc);
        TextView id = text(packageName, 11, Color.rgb(119, 137, 154), false);
        card.addView(id);

        Button launch = button(installed ? "Launch" : "Download and install", false);
        launch.setOnClickListener(v -> {
            if (installed) launchHome(packageName);
            else fetchAndSelect(EXPERIMENTAL.equals(packageName) ? "experimental" : "universal");
        });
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
        if (Build.VERSION.SDK_INT >= 26 && !getPackageManager().canRequestPackageInstalls()) {
            try {
                Intent settings = new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:" + getPackageName()));
                startActivityForResult(settings, 62);
            } catch (Exception e) { recordError("Could not open Android install permission settings", e); }
            return;
        }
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
        if (requestCode == 62) {
            if (Build.VERSION.SDK_INT >= 26 && getPackageManager().canRequestPackageInstalls()) installNext();
            else showInstallMessage("Install permission is still off", "Allow Altera Manager to install apps in Android settings, then tap Auto setup or Download again.");
            return;
        }
        if (requestCode == 61) {
            File attempted = installQueue.get(Math.max(0, installIndex - 1));
            String packageName = attempted.getName().startsWith("experimental-") ? EXPERIMENTAL : UNIVERSAL;
            boolean installed = isPackageInstalled(packageName);
            int status = data == null ? Integer.MIN_VALUE : data.getIntExtra(PackageInstaller.EXTRA_STATUS, Integer.MIN_VALUE);
            String statusMessage = data == null ? null : data.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE);
            if (installed || status == PackageInstaller.STATUS_SUCCESS || resultCode == Activity.RESULT_OK) {
                diagnostics.add("Install succeeded: " + packageName);
                currentAction = "Installed " + packageName;
                Toast.makeText(this, "Installed " + (EXPERIMENTAL.equals(packageName) ? "Samsung Experimental" : "Universal"), Toast.LENGTH_LONG).show();
            } else {
                String detail = statusMessage == null || statusMessage.trim().isEmpty()
                        ? (status == PackageInstaller.STATUS_FAILURE_BLOCKED
                            ? "Android or Google Play Protect blocked this APK. Review the system warning; Manager cannot override it."
                            : "Android installer result " + resultCode + (status == Integer.MIN_VALUE ? "" : ", status " + status))
                        : statusMessage + " (status " + status + ", result " + resultCode + ")";
                diagnostics.add("Install did not complete: " + packageName + " — " + detail);
                currentAction = "Install failed for " + packageName;
                showInstallMessage("Installation didn’t complete", detail + "\n\nCheck free storage and Android’s install permission. You can review this result in Error Reporting.");
            }
            if (installIndex < installQueue.size()) installNext();
        }
    }

    private boolean isPackageInstalled(String packageName) {
        try { getPackageManager().getPackageInfo(packageName, 0); return true; }
        catch (PackageManager.NameNotFoundException e) { return false; }
    }

    private void showInstallMessage(String title, String detail) {
        runOnUiThread(() -> new AlertDialog.Builder(this).setTitle(title).setMessage(detail)
                .setPositiveButton("Error Reporting", (d, w) -> { showTab(7); showDiagnosticPreview(); })
                .setNegativeButton("Close", null).show());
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
                .setMessage("This creates a private BinDB text file containing Manager version, device and Android build details, recent Manager actions, and captured exception stack traces. It does not read other apps’ logs. The report stays private in BinDB by default.")
                .setNegativeButton("Cancel", null).setNeutralButton("Preview", (d, w) -> showDiagnosticPreview())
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
        shape.setCornerRadius(dp(2));
        shape.setStroke(dp(1), Color.rgb(56, 68, 77));
        box.setBackground(shape);
        return box;
    }

    private Button button(String label, boolean disabled) {
        Button b = new Button(this);
        b.setAllCaps(false);
        b.setText(label);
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
