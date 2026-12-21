package dev.altera.manager;

import android.os.Build;

import org.xmlpull.v1.XmlPullParser;
import org.xmlpull.v1.XmlPullParserFactory;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.List;

final class ReleaseClient {
    static final String INDEX = "https://bindb.online/alteraproject/cdn/altera/base.xml";
    static final String BINDB_API = "https://bindb.online/api/upload";
    static final class Release {
        String variant, appId, version, url, sha256;
        long size;
        String label() { return ("experimental".equals(variant) ? "Samsung Experimental" : "Universal") + " · " + version; }
    }

    static List<Release> fetch() throws Exception {
        HttpURLConnection c = open(INDEX);
        try {
            InputStream in = c.getInputStream();
            XmlPullParser x = XmlPullParserFactory.newInstance().newPullParser();
            x.setInput(in, "UTF-8");
            List<Release> out = new ArrayList<>();
            Release current = null;
            int event;
            while ((event = x.next()) != XmlPullParser.END_DOCUMENT) {
                if (event != XmlPullParser.START_TAG) continue;
                if ("release".equals(x.getName())) {
                    current = new Release();
                    current.variant = x.getAttributeValue(null, "variant");
                    current.appId = x.getAttributeValue(null, "applicationId");
                    current.version = x.getAttributeValue(null, "version");
                } else if ("artifact".equals(x.getName()) && current != null) {
                    current.url = x.getAttributeValue(null, "downloadUrl");
                    if (current.url == null) current.url = x.getAttributeValue(null, "path");
                    current.sha256 = x.getAttributeValue(null, "sha256");
                    current.size = Long.parseLong(x.getAttributeValue(null, "sizeBytes"));
                    if (!validCdnUrl(current.url) || current.sha256 == null || current.appId == null)
                        throw new IllegalStateException("Release index contains an invalid artifact entry");
                    out.add(current);
                }
            }
            if (out.isEmpty()) throw new IllegalStateException("No launcher releases were found in the index");
            return out;
        } finally { c.disconnect(); }
    }

    static File download(Release release, File directory) throws Exception {
        if (!validCdnUrl(release.url)) throw new IllegalArgumentException("Download URL is not on the Altera BinDB CDN");
        HttpURLConnection c = open(release.url);
        File part = new File(directory, release.variant + ".apk.part");
        File target = new File(directory, release.variant + "-" + release.version + ".apk");
        try {
            if (c.getResponseCode() != 200) throw new IllegalStateException("Download failed with HTTP " + c.getResponseCode());
            try (InputStream in = c.getInputStream(); FileOutputStream out = new FileOutputStream(part)) {
                byte[] buffer = new byte[32768]; int n; long total = 0;
                while ((n = in.read(buffer)) != -1) { out.write(buffer, 0, n); total += n; }
                out.getFD().sync();
                if (release.size > 0 && total != release.size) throw new IllegalStateException("Downloaded size does not match the release index");
            }
            String actual = sha256(part);
            if (!actual.equalsIgnoreCase(release.sha256)) throw new IllegalStateException("APK checksum does not match the release index");
            if (target.exists() && !target.delete()) throw new IllegalStateException("Could not replace the previous downloaded APK");
            if (!part.renameTo(target)) throw new IllegalStateException("Could not save the downloaded APK");
            return target;
        } finally { c.disconnect(); if (part.exists()) part.delete(); }
    }

    static String uploadDiagnostics(String key, String body) throws Exception {
        URL url = new URL(BINDB_API + "?name=altera-diagnostics-" + System.currentTimeMillis() + ".txt");
        HttpURLConnection c = (HttpURLConnection) url.openConnection();
        c.setConnectTimeout(15000); c.setReadTimeout(20000); c.setRequestMethod("POST");
        c.setDoOutput(true); c.setRequestProperty("Authorization", "Bearer " + key.trim());
        c.setRequestProperty("Content-Type", "text/plain; charset=utf-8");
        try {
            c.getOutputStream().write(body.getBytes("UTF-8"));
            int code = c.getResponseCode();
            InputStream in = code >= 200 && code < 300 ? c.getInputStream() : c.getErrorStream();
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            if (in != null) { byte[] b = new byte[1024]; int n; while ((n = in.read(b)) != -1) bytes.write(b, 0, n); }
            String response = new String(bytes.toByteArray(), "UTF-8");
            if (code < 200 || code >= 300) throw new IllegalStateException("BinDB upload returned HTTP " + code + ": " + response);
            java.util.regex.Matcher m = java.util.regex.Pattern.compile("\\\"id\\\"\\s*:\\s*\\\"([^\\\"]+)\\\"").matcher(response);
            return m.find() ? m.group(1) : "uploaded";
        } finally { c.disconnect(); }
    }

    static String sha256(File file) throws Exception {
        MessageDigest d = MessageDigest.getInstance("SHA-256");
        try (InputStream in = new FileInputStream(file)) { byte[] b = new byte[32768]; int n; while ((n = in.read(b)) != -1) d.update(b, 0, n); }
        StringBuilder s = new StringBuilder(); for (byte b : d.digest()) s.append(String.format(java.util.Locale.US, "%02x", b & 255)); return s.toString();
    }
    private static boolean validCdnUrl(String value) {
        if (value == null) return false;
        try { URL u = new URL(value); return "https".equals(u.getProtocol()) && "bindb.online".equalsIgnoreCase(u.getHost()) && u.getPath().startsWith("/alteraproject/cdn/altera/"); }
        catch (Exception e) { return false; }
    }
    private static HttpURLConnection open(String value) throws Exception {
        HttpURLConnection c = (HttpURLConnection) new URL(value).openConnection();
        c.setConnectTimeout(12000); c.setReadTimeout(20000); c.setInstanceFollowRedirects(false); return c;
    }
    private ReleaseClient() { }
}
