package com.r31.liquidglass;

import android.app.Activity;
import android.content.pm.PackageInfo;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.provider.Settings;
import androidx.core.content.FileProvider;
import org.json.JSONArray;
import org.json.JSONObject;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import android.app.AlertDialog;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.graphics.Typeface;
import android.provider.OpenableColumns;
import android.view.Gravity;
import android.view.View;
import android.widget.*;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.Locale;

public class MainActivity extends Activity {
    private static final int PICK_WALLPAPER = 102;
    private LinearLayout gallery;
    private TextView status;
    private File wallpaperDir;
    private final ExecutorService updateExecutor = Executors.newSingleThreadExecutor();
    private static final String RELEASES_API = "https://api.github.com/repos/Rumesh89/LiquidGlassDream/releases/latest";

    @Override
    public void onCreate(Bundle state) {
        super.onCreate(state);
        wallpaperDir = new File(getFilesDir(), "wallpapers");
        if (!wallpaperDir.exists()) wallpaperDir.mkdirs();

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(34, 24, 34, 24);
        root.setBackgroundColor(Color.rgb(5, 10, 23));

        TextView title = new TextView(this);
        title.setText("LIQUID GLASS");
        title.setTextSize(30);
        title.setTextColor(Color.WHITE);
        title.setTypeface(null, Typeface.BOLD);
        root.addView(title);

        TextView subtitle = new TextView(this);
        subtitle.setText("WALLPAPER MANAGER");
        subtitle.setTextColor(0xFF9BBDE0);
        subtitle.setTextSize(16);
        subtitle.setPadding(0, 8, 0, 14);
        root.addView(subtitle);

        status = new TextView(this);
        status.setTextColor(Color.WHITE);
        status.setTextSize(16);
        status.setPadding(0, 4, 0, 12);
        root.addView(status);

        Button update = new Button(this);
        update.setText("CHECK FOR UPDATES");
        update.setFocusable(true);
        update.setOnClickListener(v -> checkForUpdates(true));
        root.addView(update);

        Button add = new Button(this);
        add.setText("ADD WALLPAPER");
        add.setFocusable(true);
        add.setOnClickListener(v -> openImagePicker());
        root.addView(add);

        ScrollView scroll = new ScrollView(this);
        gallery = new LinearLayout(this);
        gallery.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(gallery);
        root.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));

        Button restore = new Button(this);
        restore.setText("RESTORE DEFAULT BACKGROUND");
        restore.setFocusable(true);
        restore.setOnClickListener(v -> new AlertDialog.Builder(this)
            .setTitle("Restore default background?")
            .setMessage("The screensaver will stop using your selected wallpaper.")
            .setNegativeButton("CANCEL", null)
            .setPositiveButton("RESTORE", (d, which) -> {
                getSharedPreferences("settings", MODE_PRIVATE).edit()
                    .remove("wallpaper_file")
                    .remove("wallpaper_uri")
                    .apply();
                status.setText("Default background restored.");
                loadGallery();
            }).show());
        root.addView(restore);

        setContentView(root);
        loadGallery();
        add.requestFocus();
        checkForUpdates(false);
    }


    private long installedVersionCode() {
        try {
            PackageInfo info = getPackageManager().getPackageInfo(getPackageName(), 0);
            if (Build.VERSION.SDK_INT >= 28) return info.getLongVersionCode();
            return info.versionCode;
        } catch (Exception e) { return 0; }
    }

    private void checkForUpdates(boolean showNoUpdate) {
        status.setText("Checking GitHub for updates...");
        updateExecutor.execute(() -> {
            HttpURLConnection connection = null;
            try {
                connection = (HttpURLConnection) new URL(RELEASES_API).openConnection();
                connection.setConnectTimeout(12000);
                connection.setReadTimeout(12000);
                connection.setRequestProperty("Accept", "application/vnd.github+json");
                connection.setRequestProperty("User-Agent", "LiquidGlassDream-TV");
                int responseCode = connection.getResponseCode();
                if (responseCode == 404) {
                    runOnUiThread(() -> status.setText("No published update yet."));
                    return;
                }
                if (responseCode != 200) throw new IllegalStateException("GitHub HTTP " + responseCode);
                StringBuilder jsonText = new StringBuilder();
                try (java.io.BufferedReader reader = new java.io.BufferedReader(
                        new java.io.InputStreamReader(connection.getInputStream(), "UTF-8"))) {
                    String line;
                    while ((line = reader.readLine()) != null) jsonText.append(line);
                }
                JSONObject release = new JSONObject(jsonText.toString());
                String releaseName = release.optString("name", release.optString("tag_name", "New version"));
                String body = release.optString("body", "");
                java.util.regex.Matcher matcher = java.util.regex.Pattern
                    .compile("(?im)^Version-Code:\\s*(\\d+)\\s*$").matcher(body);
                if (!matcher.find()) {
                    runOnUiThread(() -> status.setText("Release has no version information."));
                    return;
                }
                long remoteCode = Long.parseLong(matcher.group(1));
                if (remoteCode <= installedVersionCode()) {
                    runOnUiThread(() -> status.setText(showNoUpdate
                        ? "You're already using the latest version."
                        : "LiquidGlassDream is up to date."));
                    return;
                }
                JSONArray assets = release.optJSONArray("assets");
                String apkUrl = null;
                if (assets != null) for (int i=0; i<assets.length(); i++) {
                    JSONObject asset = assets.getJSONObject(i);
                    if ("LiquidGlassDream.apk".equals(asset.optString("name"))) {
                        apkUrl = asset.optString("browser_download_url", null);
                        break;
                    }
                }
                if (apkUrl == null || apkUrl.isEmpty()) {
                    runOnUiThread(() -> status.setText("Update found, but APK is missing."));
                    return;
                }
                final String downloadUrl = apkUrl;
                runOnUiThread(() -> {
                    status.setText("Update available: " + releaseName);
                    new AlertDialog.Builder(this)
                        .setTitle("Update available")
                        .setMessage(releaseName + "\nDownload and install this update?")
                        .setNegativeButton("LATER", null)
                        .setPositiveButton("UPDATE", (dialog, which) -> downloadAndInstall(downloadUrl))
                        .show();
                });
            } catch (Exception e) {
                runOnUiThread(() -> status.setText("Update check failed: " + e.getMessage()));
            } finally { if (connection != null) connection.disconnect(); }
        });
    }

    private void downloadAndInstall(String downloadUrl) {
        status.setText("Downloading update...");
        updateExecutor.execute(() -> {
            File apk = null;
            HttpURLConnection connection = null;
            try {
                File dir = getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS);
                if (dir == null) throw new IllegalStateException("TV storage unavailable");
                if (!dir.exists() && !dir.mkdirs()) throw new IllegalStateException("Cannot create download folder");
                apk = new File(dir, "LiquidGlassDream-update.apk");
                connection = (HttpURLConnection) new URL(downloadUrl).openConnection();
                connection.setConnectTimeout(15000);
                connection.setReadTimeout(30000);
                connection.setRequestProperty("User-Agent", "LiquidGlassDream-TV");
                if (connection.getResponseCode() != 200)
                    throw new IllegalStateException("APK download failed (HTTP " + connection.getResponseCode() + ")");
                try (java.io.InputStream in = connection.getInputStream();
                     java.io.FileOutputStream out = new java.io.FileOutputStream(apk)) {
                    byte[] buffer = new byte[16384];
                    int count;
                    while ((count = in.read(buffer)) != -1) out.write(buffer, 0, count);
                    out.flush();
                }
                if (apk.length() < 100000) throw new IllegalStateException("Downloaded APK is incomplete");
                File ready = apk;
                runOnUiThread(() -> launchInstaller(ready));
            } catch (Exception e) {
                if (apk != null) apk.delete();
                runOnUiThread(() -> status.setText("Download failed: " + e.getMessage()));
            } finally { if (connection != null) connection.disconnect(); }
        });
    }

    private void launchInstaller(File apk) {
        if (Build.VERSION.SDK_INT >= 26 && !getPackageManager().canRequestPackageInstalls()) {
            new AlertDialog.Builder(this)
                .setTitle("Allow app updates")
                .setMessage("Allow LiquidGlassDream to install updates. Android will ask you to confirm installation.")
                .setNegativeButton("CANCEL", null)
                .setPositiveButton("OPEN SETTINGS", (dialog, which) ->
                    startActivity(new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                        Uri.parse("package:" + getPackageName()))))
                .show();
            return;
        }
        try {
            Uri uri = FileProvider.getUriForFile(this, getPackageName() + ".fileprovider", apk);
            Intent install = new Intent(Intent.ACTION_INSTALL_PACKAGE);
            install.setData(uri);
            install.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            install.putExtra(Intent.EXTRA_RETURN_RESULT, true);
            startActivity(install);
            status.setText("Android installer opened. Confirm the update on your TV.");
        } catch (Exception e) {
            status.setText("Could not open installer: " + e.getMessage());
        }
    }

    @Override
    protected void onDestroy() {
        updateExecutor.shutdownNow();
        super.onDestroy();
    }

    private void openImagePicker() {
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("image/*");
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        try {
            startActivityForResult(intent, PICK_WALLPAPER);
        } catch (Exception e) {
            status.setText("No file picker is available on this TV.");
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode != PICK_WALLPAPER || resultCode != RESULT_OK ||
                data == null || data.getData() == null) return;

        Uri source = data.getData();
        String mime = getContentResolver().getType(source);
        if (mime == null || !mime.toLowerCase(Locale.US).startsWith("image/")) {
            status.setText("Please choose an image file.");
            return;
        }

        String extension = "jpg";
        if (mime.equals("image/png")) extension = "png";
        else if (mime.equals("image/webp")) extension = "webp";
        else if (mime.equals("image/gif")) extension = "gif";

        File destination = new File(wallpaperDir,
            "wallpaper_" + System.currentTimeMillis() + "." + extension);

        try (InputStream in = getContentResolver().openInputStream(source);
             FileOutputStream out = new FileOutputStream(destination)) {
            if (in == null) throw new IllegalStateException("Unable to open image");
            byte[] buffer = new byte[16 * 1024];
            int count;
            while ((count = in.read(buffer)) != -1) out.write(buffer, 0, count);
            out.flush();

            BitmapFactory.Options bounds = new BitmapFactory.Options();
            bounds.inJustDecodeBounds = true;
            BitmapFactory.decodeFile(destination.getAbsolutePath(), bounds);
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
                destination.delete();
                status.setText("That file could not be read as an image.");
                return;
            }

            status.setText("Wallpaper added. Choose SET to use it.");
            loadGallery();
        } catch (Exception e) {
            destination.delete();
            status.setText("Could not import wallpaper: " + e.getMessage());
        }
    }

    private void loadGallery() {
        gallery.removeAllViews();
        File[] files = wallpaperDir.listFiles((dir, name) -> {
            String n = name.toLowerCase(Locale.US);
            return n.endsWith(".jpg") || n.endsWith(".jpeg") ||
                   n.endsWith(".png") || n.endsWith(".webp") || n.endsWith(".gif");
        });

        if (files == null || files.length == 0) {
            status.setText("No saved wallpapers yet. Choose ADD WALLPAPER.");
            return;
        }

        Arrays.sort(files, Comparator.comparingLong(File::lastModified).reversed());
        String selected = getSharedPreferences("settings", MODE_PRIVATE)
            .getString("wallpaper_file", null);
        status.setText(files.length + " saved wallpaper(s).");

        for (File file : files) {
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(10, 10, 10, 10);
            row.setFocusable(true);
            row.setBackgroundResource(android.R.drawable.list_selector_background);

            ImageView preview = new ImageView(this);
            preview.setLayoutParams(new LinearLayout.LayoutParams(150, 90));
            preview.setScaleType(ImageView.ScaleType.CENTER_CROP);
            Bitmap thumbnail = createThumbnail(file);
            if (thumbnail != null) preview.setImageBitmap(thumbnail);
            row.addView(preview);

            TextView name = new TextView(this);
            name.setText(file.getName() + (file.getName().equals(selected) ? "\nCURRENT WALLPAPER" : ""));
            name.setTextColor(Color.WHITE);
            name.setTextSize(14);
            name.setPadding(14, 0, 8, 0);
            row.addView(name, new LinearLayout.LayoutParams(0, -2, 1));

            Button set = new Button(this);
            set.setText(file.getName().equals(selected) ? "ACTIVE" : "SET");
            set.setOnClickListener(v -> selectWallpaper(file));
            row.addView(set);

            Button delete = new Button(this);
            delete.setText("DELETE");
            delete.setOnClickListener(v -> confirmDelete(file));
            row.addView(delete);

            gallery.addView(row, new LinearLayout.LayoutParams(-1, 116));
        }
    }

    private Bitmap createThumbnail(File file) {
        BitmapFactory.Options options = new BitmapFactory.Options();
        options.inJustDecodeBounds = true;
        BitmapFactory.decodeFile(file.getAbsolutePath(), options);
        options.inSampleSize = 1;
        while (options.outWidth / options.inSampleSize > 300 ||
               options.outHeight / options.inSampleSize > 180) {
            options.inSampleSize *= 2;
        }
        options.inJustDecodeBounds = false;
        try {
            return BitmapFactory.decodeFile(file.getAbsolutePath(), options);
        } catch (Exception e) {
            return null;
        }
    }

    private void selectWallpaper(File file) {
        getSharedPreferences("settings", MODE_PRIVATE).edit()
            .putString("wallpaper_file", file.getName())
            .remove("wallpaper_uri")
            .apply();
        status.setText("Active wallpaper: " + file.getName());
        loadGallery();
    }

    private void confirmDelete(File file) {
        new AlertDialog.Builder(this)
            .setTitle("Delete saved wallpaper?")
            .setMessage("This removes only the copy stored by Liquid Glass. The original image on your TV will not be deleted.")
            .setNegativeButton("CANCEL", null)
            .setPositiveButton("DELETE", (dialog, which) -> {
                String selected = getSharedPreferences("settings", MODE_PRIVATE)
                    .getString("wallpaper_file", null);
                if (file.getName().equals(selected)) {
                    getSharedPreferences("settings", MODE_PRIVATE).edit()
                        .remove("wallpaper_file").apply();
                }
                if (file.delete()) {
                    status.setText("Wallpaper deleted from Liquid Glass storage.");
                } else {
                    status.setText("Could not delete this saved wallpaper.");
                }
                loadGallery();
            }).show();
    }
}
