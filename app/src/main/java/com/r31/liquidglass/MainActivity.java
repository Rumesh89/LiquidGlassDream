package com.r31.liquidglass;

import android.app.Activity;
import android.os.Bundle;
import android.Manifest;
import android.content.pm.PackageManager;
import android.content.ContentUris;
import android.database.Cursor;
import android.net.Uri;
import android.provider.MediaStore;
import android.media.MediaScannerConnection;
import android.graphics.Color;
import android.graphics.Typeface;
import android.view.Gravity;
import android.view.View;
import android.widget.*;
import java.util.ArrayList;

public class MainActivity extends Activity {

    private static final int PERMISSION_REQUEST = 101;
    private LinearLayout gallery;
    private TextView status;

    private static class ImageItem {
        Uri uri;
        String name;

        ImageItem(Uri uri, String name) {
            this.uri = uri;
            this.name = name;
        }
    }

    @Override
    public void onCreate(Bundle b) {
        super.onCreate(b);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(35, 25, 35, 25);
        root.setBackgroundColor(Color.rgb(5, 10, 23));

        TextView title = new TextView(this);
        title.setText("LIQUID GLASS");
        title.setTextSize(30);
        title.setTextColor(Color.WHITE);
        title.setTypeface(null, Typeface.BOLD);
        root.addView(title);

        TextView subtitle = new TextView(this);
        subtitle.setText("SELECT YOUR SCREENSAVER WALLPAPER");
        subtitle.setTextColor(0xFF9BBDE0);
        subtitle.setTextSize(16);
        subtitle.setPadding(0, 8, 0, 18);
        root.addView(subtitle);

        status = new TextView(this);
        status.setTextColor(Color.WHITE);
        status.setTextSize(17);
        status.setPadding(0, 8, 0, 15);
        root.addView(status);

        ScrollView scroll = new ScrollView(this);
        gallery = new LinearLayout(this);
        gallery.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(gallery);

        root.addView(scroll, new LinearLayout.LayoutParams(
            -1, 0, 1
        ));

        Button refresh = new Button(this);
        refresh.setText("REFRESH GALLERY");
        refresh.setFocusable(true);
        refresh.setOnClickListener(v -> loadGallery());
        root.addView(refresh);

        Button restore = new Button(this);
        restore.setText("RESTORE DEFAULT BACKGROUND");
        restore.setFocusable(true);
        restore.setOnClickListener(v -> {
            getSharedPreferences("settings", MODE_PRIVATE)
                .edit().remove("wallpaper_uri").apply();
            status.setText("Default background restored.");
        });
        root.addView(restore);

        setContentView(root);

        if (checkSelfPermission(Manifest.permission.READ_EXTERNAL_STORAGE)
                == PackageManager.PERMISSION_GRANTED) {
            loadGallery();
        } else {
            requestPermissions(
                new String[]{Manifest.permission.READ_EXTERNAL_STORAGE},
                PERMISSION_REQUEST
            );
        }

        refresh.requestFocus();
    }

    private void loadGallery() {
        String path = "/sdcard/Download/spiderman-friendly-neighborhood-glow-7k-1280x721.jpg";

        MediaScannerConnection.scanFile(
            this,
            new String[]{path},
            new String[]{"image/jpeg"},
            (scannedPath, uri) -> runOnUiThread(
                () -> loadGalleryFromMediaStore()
            )
        );
    }

    private void loadGalleryFromMediaStore() {
        gallery.removeAllViews();

        ArrayList<ImageItem> images = new ArrayList<>();

        String[] projection = {
            MediaStore.Images.Media._ID,
            MediaStore.Images.Media.DISPLAY_NAME
        };

        try (Cursor cursor = getContentResolver().query(
            MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
            projection,
            null,
            null,
            MediaStore.Images.Media.DATE_ADDED + " DESC"
        )) {
            if (cursor != null) {
                int idColumn = cursor.getColumnIndexOrThrow(
                    MediaStore.Images.Media._ID
                );
                int nameColumn = cursor.getColumnIndexOrThrow(
                    MediaStore.Images.Media.DISPLAY_NAME
                );

                while (cursor.moveToNext()) {
                    long id = cursor.getLong(idColumn);
                    String name = cursor.getString(nameColumn);

                    Uri uri = ContentUris.withAppendedId(
                        MediaStore.Images.Media.EXTERNAL_CONTENT_URI, id
                    );

                    images.add(new ImageItem(uri, name));
                }
            }
        } catch (Exception e) {
            status.setText("Could not read TV image gallery.");
            return;
        }

        if (images.isEmpty()) {
            status.setText(
                "No indexed images found. Try Refresh Gallery."
            );
            return;
        }

        status.setText(images.size() + " images found on your TV.");

        for (ImageItem item : images) {
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(12, 12, 12, 12);
            row.setFocusable(true);
            row.setFocusableInTouchMode(true);
            row.setBackgroundResource(
                android.R.drawable.list_selector_background
            );

            ImageView thumbnail = new ImageView(this);
            thumbnail.setLayoutParams(new LinearLayout.LayoutParams(
                150, 90
            ));
            thumbnail.setScaleType(ImageView.ScaleType.CENTER_CROP);
            thumbnail.setImageURI(item.uri);
            row.addView(thumbnail);

            TextView name = new TextView(this);
            name.setText(item.name + "\nSELECT WALLPAPER");
            name.setTextColor(Color.WHITE);
            name.setTextSize(16);
            name.setPadding(20, 0, 0, 0);
            row.addView(name, new LinearLayout.LayoutParams(
                0, -2, 1
            ));

            row.setOnClickListener(v -> saveWallpaper(item.uri));

            gallery.addView(row, new LinearLayout.LayoutParams(
                -1, 115
            ));
        }

        gallery.getChildAt(0).requestFocus();
    }

    private void saveWallpaper(Uri uri) {
        getSharedPreferences("settings", MODE_PRIVATE)
            .edit()
            .putString("wallpaper_uri", uri.toString())
            .apply();

        status.setText(
            "Wallpaper selected successfully! It will appear on your screensaver."
        );
    }

    @Override
    public void onRequestPermissionsResult(
        int requestCode, String[] permissions, int[] results
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, results);

        if (requestCode == PERMISSION_REQUEST &&
            results.length > 0 &&
            results[0] == PackageManager.PERMISSION_GRANTED) {
            loadGallery();
        } else {
            status.setText(
                "Image permission is needed to display your TV wallpapers."
            );
        }
    }
}
