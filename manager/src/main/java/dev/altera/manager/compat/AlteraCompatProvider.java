package dev.altera.manager.compat;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.database.Cursor;
import android.net.Uri;
import android.os.Bundle;
import android.os.Build;

/** Read-only, versioned capability bridge for Universal launcher builds. */
public final class AlteraCompatProvider extends ContentProvider {
    public static final String AUTHORITY = "dev.altera.manager.compat";
    public static final String PROTOCOL = "1";

    @Override public boolean onCreate() { return true; }
    @Override public Cursor query(Uri uri, String[] projection, String selection,
            String[] selectionArgs, String sortOrder) { return null; }
    @Override public String getType(Uri uri) { return null; }
    @Override public Uri insert(Uri uri, ContentValues values) { return null; }
    @Override public int delete(Uri uri, String selection, String[] selectionArgs) { return 0; }
    @Override public int update(Uri uri, ContentValues values, String selection,
            String[] selectionArgs) { return 0; }

    @Override
    public Bundle call(String method, String arg, Bundle extras) {
        Bundle result = new Bundle();
        if ("protocol".equals(method)) {
            result.putString("version", PROTOCOL);
            return result;
        }
        if ("device-profile".equals(method)) {
            result.putString("manufacturer", Build.MANUFACTURER == null ? "" : Build.MANUFACTURER);
            result.putString("brand", Build.BRAND == null ? "" : Build.BRAND);
            result.putString("model", Build.MODEL == null ? "" : Build.MODEL);
            result.putInt("api", Build.VERSION.SDK_INT);
            result.putBoolean("samsung-platform", "samsung".equalsIgnoreCase(Build.MANUFACTURER));
            return result;
        }
        if ("feature-default".equals(method) && arg != null && extras != null) {
            String type = extras.getString("type", "boolean");
            android.content.SharedPreferences prefs = getContext().getSharedPreferences("feature-overrides", 0);
            String savedType = prefs.getString("type:" + arg, "");
            String savedValue = prefs.getString("value:" + arg, null);
            boolean resolved = savedValue != null && type.equals(savedType);
            if ("string".equals(type)) result.putString("value", resolved ? savedValue : extras.getString("fallback", ""));
            else if ("int".equals(type)) {
                int fallback = extras.getInt("fallback", 0);
                try { result.putInt("value", resolved ? Integer.parseInt(savedValue) : fallback); }
                catch (NumberFormatException e) { result.putInt("value", fallback); resolved = false; }
            } else {
                result.putBoolean("value", resolved ? Boolean.parseBoolean(savedValue) : extras.getBoolean("fallback", false));
            }
            result.putBoolean("resolved", resolved);
            return result;
        }
        result.putString("error", "unsupported-method");
        return result;
    }
}
