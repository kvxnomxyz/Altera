package dev.altera.manager;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ActivityNotFoundException;
import android.content.ComponentName;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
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

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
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

        Button overrides = button("Configure Universal feature values", false);
        overrides.setOnClickListener(v -> editFeatureOverride());
        page.addView(overrides, marginParams(0, dp(14), 0, 0));

        Button homeSettings = button("Open Home app settings", false);
        homeSettings.setOnClickListener(v -> openHomeSettings());
        LinearLayout.LayoutParams bp = marginParams(0, dp(18), 0, 0);
        page.addView(homeSettings, bp);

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
            Toast.makeText(this, "That Altera launcher build is not installed.", Toast.LENGTH_SHORT).show();
        }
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
