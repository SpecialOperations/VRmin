package org.questvrbridge.client;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageInfo;
import android.net.Uri;
import android.os.Build;
import android.provider.Settings;
import android.util.Log;

import org.json.JSONObject;

import java.io.BufferedInputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Handles remote Wi-Fi self-updates triggered from Obelisk FX on Mac.
 * - Rooted headsets: silently installs via `su -c pm install -r -g` and relaunches Obelisk VR.
 * - Stock headsets: launches Horizon OS's native package installer prompt via ApkUpdateProvider.
 */
final class AppUpdater {
    private static final String TAG = "ObeliskVRUpdater";
    private static final String PREF_LAST_REV = "remoteUpdateRev";
    private static final AtomicBoolean busy = new AtomicBoolean(false);
    private static volatile int lastHandledRev = -1;

    static String appVersionName(Context ctx) {
        try {
            PackageInfo pi = ctx.getPackageManager().getPackageInfo(ctx.getPackageName(), 0);
            return pi.versionName != null ? pi.versionName : "";
        } catch (Exception e) {
            return "";
        }
    }

    static long appVersionCode(Context ctx) {
        try {
            PackageInfo pi = ctx.getPackageManager().getPackageInfo(ctx.getPackageName(), 0);
            return Build.VERSION.SDK_INT >= 28 ? pi.getLongVersionCode() : pi.versionCode;
        } catch (Exception e) {
            return 0;
        }
    }

    static String helloJson(Context ctx, String mode) {
        try {
            JSONObject o = new JSONObject();
            o.put("type", "hello");
            o.put("mode", mode);
            o.put("appVer", appVersionName(ctx));
            o.put("appCode", appVersionCode(ctx));
            o.put("model", Build.MODEL != null ? Build.MODEL : "Quest");
            return o.toString();
        } catch (Exception e) {
            return "{\"type\":\"hello\",\"mode\":\"" + mode + "\"}";
        }
    }

    static void handleState(Context ctx, JSONObject state) {
        if (ctx == null || state == null) return;
        int rev = state.optInt("remoteUpdateRev", 0);
        if (rev <= 0) return;
        SharedPreferences pr = ctx.getSharedPreferences("qvb", Context.MODE_PRIVATE);
        if (lastHandledRev < 0) lastHandledRev = pr.getInt(PREF_LAST_REV, 0);
        if (rev <= lastHandledRev) return;

        String url = state.optString("remoteUpdateUrl", "");
        String ver = state.optString("remoteUpdateVer", "");
        boolean allowRoot = state.optBoolean("remoteUpdateRoot", false);
        if (url.isEmpty() || (!url.startsWith("https://") && !url.startsWith("http://"))) return;

        lastHandledRev = rev;
        pr.edit().putInt(PREF_LAST_REV, rev).apply();

        if (!busy.compareAndSet(false, true)) return;
        final Context appCtx = ctx.getApplicationContext();
        new Thread(() -> runUpdate(appCtx, ver, url, allowRoot), "obelisk-vr-wifi-updater").start();
    }

    private static void sendStatus(String state, int pct, String ver, String msg) {
        try {
            JSONObject o = new JSONObject();
            o.put("type", "updstatus");
            o.put("state", state);
            o.put("pct", pct);
            o.put("ver", ver != null ? ver : "");
            if (msg != null && !msg.isEmpty()) o.put("msg", msg);
            Link.I.send(o.toString());
        } catch (Exception ignored) { }
    }

    private static void runUpdate(Context ctx, String ver, String apkUrl, boolean allowRoot) {
        try {
            sendStatus("downloading", 0, ver, "");
            File outFile = ApkUpdateProvider.apkFile(ctx);
            downloadFollowingRedirects(apkUrl, outFile, ver);
            if (!outFile.exists() || outFile.length() < 100_000) {
                sendStatus("error", 0, ver, "Downloaded APK appears incomplete");
                return;
            }

            sendStatus("installing", 100, ver, "");
            if (allowRoot && tryRootSilentInstall(outFile, ver)) {
                return;
            }

            // Stock (non-rooted) Quest fallback: open Horizon OS's native install confirmation dialog
            if (Build.VERSION.SDK_INT >= 26 && !ctx.getPackageManager().canRequestPackageInstalls()) {
                Intent perm = new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                        Uri.parse("package:" + ctx.getPackageName()));
                perm.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                ctx.startActivity(perm);
                sendStatus("prompted", 100, ver, "Allow installs from Obelisk VR in Quest settings, then retry");
                return;
            }

            Intent install = new Intent(Intent.ACTION_VIEW);
            install.setDataAndType(ApkUpdateProvider.contentUri(), "application/vnd.android.package-archive");
            install.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_ACTIVITY_NEW_TASK);
            ctx.startActivity(install);
            sendStatus("prompted", 100, ver, "");
        } catch (Exception e) {
            Log.e(TAG, "Wi-Fi update failed", e);
            sendStatus("error", 0, ver, e.getMessage() != null ? e.getMessage() : "Update failed");
        } finally {
            busy.set(false);
        }
    }

    private static void downloadFollowingRedirects(String startUrl, File dest, String ver) throws Exception {
        String current = startUrl;
        HttpURLConnection conn = null;
        for (int hops = 0; hops < 6; hops++) {
            conn = (HttpURLConnection) new URL(current).openConnection();
            conn.setInstanceFollowRedirects(false);
            conn.setConnectTimeout(15_000);
            conn.setReadTimeout(30_000);
            conn.setRequestProperty("User-Agent", "ObeliskVR");
            int code = conn.getResponseCode();
            if (code == 301 || code == 302 || code == 303 || code == 307 || code == 308) {
                String loc = conn.getHeaderField("Location");
                conn.disconnect();
                if (loc == null || loc.isEmpty()) throw new Exception("Invalid redirect");
                current = new URL(new URL(current), loc).toString();
                continue;
            }
            if (code < 200 || code >= 300) {
                conn.disconnect();
                throw new Exception("HTTP " + code);
            }
            break;
        }
        if (conn == null) throw new Exception("Connection failed");

        long total = conn.getContentLengthLong();
        File tmp = new File(dest.getParentFile(), dest.getName() + ".part");
        try (InputStream in = new BufferedInputStream(conn.getInputStream());
             FileOutputStream out = new FileOutputStream(tmp)) {
            byte[] buf = new byte[32768];
            long got = 0;
            int lastPct = 0;
            int n;
            while ((n = in.read(buf)) > 0) {
                out.write(buf, 0, n);
                got += n;
                if (total > 0) {
                    int pct = (int) Math.min(99, (got * 100L) / total);
                    if (pct >= lastPct + 3) {
                        lastPct = pct;
                        sendStatus("downloading", pct, ver, "");
                    }
                }
            }
            out.flush();
        } finally {
            conn.disconnect();
        }
        if (dest.exists()) dest.delete();
        if (!tmp.renameTo(dest)) throw new Exception("Failed to stage APK");
    }

    private static boolean tryRootSilentInstall(File apk, String ver) {
        try {
            Process probe = Runtime.getRuntime().exec(new String[]{"su", "-c", "id"});
            if (probe.waitFor() != 0) return false;
            sendStatus("installing", 100, ver, "root");
            // Stage to /data/local/tmp and install + relaunch via a detached shell so killing our own process finishes cleanly
            String path = apk.getAbsolutePath().replace("'", "'\\''");
            String cmd = "cp '" + path + "' /data/local/tmp/obelisk-vr-update.apk && "
                    + "(pm install -r -g /data/local/tmp/obelisk-vr-update.apk && rm -f /data/local/tmp/obelisk-vr-update.apk && "
                    + "am start -n com.specialoperations.obeliskvr/org.questvrbridge.client.MainActivity) >/dev/null 2>&1 &";
            Process p = Runtime.getRuntime().exec(new String[]{"su", "-c", cmd});
            return p.waitFor() == 0;
        } catch (Exception ignored) {
            return false;
        }
    }
}
