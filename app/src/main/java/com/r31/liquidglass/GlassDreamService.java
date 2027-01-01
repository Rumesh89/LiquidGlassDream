package com.r31.liquidglass;

import android.service.dreams.DreamService;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.graphics.*;
import java.text.SimpleDateFormat;
import java.util.*;

public class GlassDreamService extends DreamService {
    private Handler handler;
    private GlassView view;

    private final Runnable tick = new Runnable() {
        public void run() {
            if (view != null) view.invalidate();
            if (handler != null) handler.postDelayed(this, 1000);
        }
    };

    @Override
    public void onAttachedToWindow() {
        super.onAttachedToWindow();
        setInteractive(false);
        setFullscreen(true);
        setScreenBright(false);
        view = new GlassView();
        setContentView(view);
        handler = new Handler(Looper.getMainLooper());
        handler.post(tick);
    }

    @Override
    public void onDetachedFromWindow() {
        if (handler != null) handler.removeCallbacks(tick);
        view = null;
        handler = null;
        super.onDetachedFromWindow();
    }

    private class GlassView extends View {
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        Calendar now = Calendar.getInstance();

        GlassView() {
            super(GlassDreamService.this);
            setLayerType(View.LAYER_TYPE_SOFTWARE, null);
        }

        void glass(Canvas c, float l, float t, float r, float b, float rad) {
            RectF rect = new RectF(l, t, r, b);
            float w = r-l;
            float h = b-t;

            p.setStyle(Paint.Style.FILL);
            p.setShader(new LinearGradient(
                l, t, r, b,
                new int[]{
                    0x24FFFFFF, 0x09FFFFFF,
                    tint(0x15), 0x08FFFFFF
                }, null, Shader.TileMode.CLAMP
            ));
            c.drawRoundRect(rect, rad, rad, p);
            p.setShader(null);

            c.save();
            Path clip = new Path();
            clip.addRoundRect(rect, rad, rad, Path.Direction.CW);
            c.clipPath(clip);

            // Soft dimensional glass shading
            p.setShader(new LinearGradient(
                l, t, l, b,
                new int[]{
                    0x20FFFFFF, 0x03FFFFFF,
                    tint(0x06), 0x17FFFFFF
                }, null, Shader.TileMode.CLAMP
            ));
            c.drawRect(rect, p);
            p.setShader(null);

            // Broad internal optical reflection
            p.setShader(new RadialGradient(
                l+w*.48f, t+h*.22f, w*.78f,
                new int[]{
                    0x17FFFFFF, tint(0x08), 0x00FFFFFF
                }, null, Shader.TileMode.CLAMP
            ));
            c.drawRect(rect, p);
            p.setShader(null);

            // Edge refraction: soft light, not a hard border
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeJoin(Paint.Join.ROUND);

            // Outer cool crystal glow
            p.setStrokeWidth(7f);
            p.setColor(tint(0x12));
            c.drawRoundRect(rect, rad, rad, p);

            // Main refractive contour
            p.setStrokeWidth(3.2f);
            p.setShader(new LinearGradient(
                l, t, r, b,
                new int[]{
                    0x48FFFFFF,
                    tint(0x16),
                    0x38FFFFFF,
                    tint(0x20),
                    0x42FFFFFF
                }, null, Shader.TileMode.CLAMP
            ));
            c.drawRoundRect(
                l+1, t+1, r-1, b-1,
                rad, rad, p
            );
            p.setShader(null);

            // Inner curved bevel
            p.setStrokeWidth(1.5f);
            p.setColor(0x24FFFFFF);
            c.drawRoundRect(
                l+4, t+4, r-4, b-4,
                rad-3, rad-3, p
            );

            // Corner lensing: light bends around the glass corners
            p.setStyle(Paint.Style.FILL);

            p.setShader(new RadialGradient(
                l+rad*.65f, t+rad*.65f, rad*1.8f,
                new int[]{0x32FFFFFF, tint(0x13), 0x00FFFFFF},
                null, Shader.TileMode.CLAMP
            ));
            c.drawCircle(l+rad*.65f, t+rad*.65f, rad*1.8f, p);
            p.setShader(null);

            p.setShader(new RadialGradient(
                r-rad*.65f, t+rad*.65f, rad*1.8f,
                new int[]{0x2AFFFFFF, tint(0x10), 0x00FFFFFF},
                null, Shader.TileMode.CLAMP
            ));
            c.drawCircle(r-rad*.65f, t+rad*.65f, rad*1.8f, p);
            p.setShader(null);

            c.restore();
            p.setShader(null);
        }

        void text(Canvas c, String s, float x, float y,
                  float size, int color, boolean bold) {
            p.setStyle(Paint.Style.FILL);
            p.setShader(null);
            p.setColor(color);
            p.setTextSize(size);
            p.setTypeface(Typeface.create(
                bold ? "sans-serif" : "sans-serif-light",
                bold ? Typeface.BOLD : Typeface.NORMAL
            ));
            c.drawText(s, x, y, p);
        }


        private Bitmap wallpaper;
        private String loadedWallpaper = "";

        // Colours sampled automatically from the selected wallpaper.
        private int adaptiveTint = Color.rgb(110, 190, 225);

        private int tint(int alpha) {
            return Color.argb(alpha,
                Color.red(adaptiveTint),
                Color.green(adaptiveTint),
                Color.blue(adaptiveTint));
        }

        private void updateWallpaperPalette() {
            if (wallpaper == null || wallpaper.isRecycled()) {
                adaptiveTint = Color.rgb(110, 190, 225);
                return;
            }

            long red = 0, green = 0, blue = 0;
            int samples = 0;
            float strongestSaturation = -1f;
            int accent = Color.rgb(110, 190, 225);
            float[] hsv = new float[3];

            int stepX = Math.max(1, wallpaper.getWidth() / 24);
            int stepY = Math.max(1, wallpaper.getHeight() / 24);

            for (int y = 0; y < wallpaper.getHeight(); y += stepY) {
                for (int x = 0; x < wallpaper.getWidth(); x += stepX) {
                    int pixel = wallpaper.getPixel(x, y);

                    red += Color.red(pixel);
                    green += Color.green(pixel);
                    blue += Color.blue(pixel);
                    samples++;

                    Color.colorToHSV(pixel, hsv);
                    float score = hsv[1] * (0.5f + hsv[2] * 0.5f);

                    if (score > strongestSaturation) {
                        strongestSaturation = score;
                        accent = pixel;
                    }
                }
            }

            if (samples == 0) return;

            int average = Color.rgb(
                (int)(red / samples),
                (int)(green / samples),
                (int)(blue / samples)
            );

            // Combine the wallpaper's overall tone with its strongest colour.
            adaptiveTint = Color.rgb(
                (int)(Color.red(average) * 0.35f + Color.red(accent) * 0.65f),
                (int)(Color.green(average) * 0.35f + Color.green(accent) * 0.65f),
                (int)(Color.blue(average) * 0.35f + Color.blue(accent) * 0.65f)
            );
        }

        private void drawWallpaper(Canvas c, float w, float h) {
            android.content.SharedPreferences prefs =
                GlassDreamService.this.getSharedPreferences("settings", MODE_PRIVATE);
            String fileName = prefs.getString("wallpaper_file", null);
            String uri = prefs.getString("wallpaper_uri", null);
            String selectionKey = fileName != null ? "file:" + fileName :
                (uri == null ? "" : "uri:" + uri);

            if (!java.util.Objects.equals(selectionKey, loadedWallpaper)) {
                if (wallpaper != null) {
                    wallpaper.recycle();
                    wallpaper = null;
                }
                loadedWallpaper = selectionKey;

                try {
                    BitmapFactory.Options bounds = new BitmapFactory.Options();
                    bounds.inJustDecodeBounds = true;

                    if (fileName != null) {
                        // Wallpaper imports are copied into app-private storage.
                        java.io.File saved = new java.io.File(
                            getFilesDir(), "wallpapers/" + fileName);
                        BitmapFactory.decodeFile(saved.getAbsolutePath(), bounds);
                    } else if (uri != null) {
                        android.net.Uri imageUri = android.net.Uri.parse(uri);
                        try (java.io.InputStream first =
                            getContentResolver().openInputStream(imageUri)) {
                            BitmapFactory.decodeStream(first, null, bounds);
                        }
                    }

                    BitmapFactory.Options options = new BitmapFactory.Options();
                    options.inSampleSize = 1;
                    while (bounds.outWidth / options.inSampleSize > w * 2 ||
                           bounds.outHeight / options.inSampleSize > h * 2) {
                        options.inSampleSize *= 2;
                    }

                    if (fileName != null) {
                        java.io.File saved = new java.io.File(
                            getFilesDir(), "wallpapers/" + fileName);
                        wallpaper = BitmapFactory.decodeFile(saved.getAbsolutePath(), options);
                    } else if (uri != null) {
                        android.net.Uri imageUri = android.net.Uri.parse(uri);
                        try (java.io.InputStream second =
                            getContentResolver().openInputStream(imageUri)) {
                            wallpaper = BitmapFactory.decodeStream(second, null, options);
                        }
                    }
                } catch (Exception e) {
                    wallpaper = null;
                }
                updateWallpaperPalette();
            }

            if (wallpaper != null && !wallpaper.isRecycled()) {
                float scale = Math.max(
                    w / wallpaper.getWidth(),
                    h / wallpaper.getHeight()
                );

                float dw = wallpaper.getWidth() * scale;
                float dh = wallpaper.getHeight() * scale;
                float left = (w - dw) / 2f;
                float top = (h - dh) / 2f;

                p.setStyle(Paint.Style.FILL);
                p.setShader(null);
                p.setColor(Color.WHITE);

                c.save();
                c.clipRect(0, 0, w, h);
                c.drawBitmap(wallpaper, null,
                    new RectF(left, top, left + dw, top + dh), p);
                c.restore();

                // Dark overlay keeps the clock readable.
                p.setColor(0x44000000);
                c.drawRect(0, 0, w, h, p);
            } else {
                p.setStyle(Paint.Style.FILL);
                p.setShader(new LinearGradient(
                    0, 0, w, h,
                    new int[]{0xFF101C30, 0xFF070D19, 0xFF02050C},
                    null, Shader.TileMode.CLAMP
                ));
                c.drawRect(0, 0, w, h, p);
                p.setShader(null);
            }
        }

        @Override
        protected void onDraw(Canvas c) {
            super.onDraw(c);

            float w = getWidth(), h = getHeight();

            // Selected TV wallpaper, or default background.
            drawWallpaper(c, w, h);

            // Ambient light behind the transparent glass
            p.setColor(tint(0x18));
            c.drawCircle(w*.18f, h*.18f, w*.25f, p);

            p.setColor(tint(0x12));
            c.drawCircle(w*.83f, h*.78f, w*.24f, p);

            float margin = w*.055f;
            float gap = w*.035f;
            float leftW = w*.53f;
            float rightL = margin + leftW + gap;
            float top = h*.17f;
            float bottom = h*.83f;

            // Crystal glass panels
            glass(c, margin, top, margin+leftW, bottom, 34);
            glass(c, rightL, top, w-margin, bottom, 34);

            now = Calendar.getInstance();

            String time = new SimpleDateFormat(
                "hh:mm:ss", Locale.US
            ).format(now.getTime());

            String ampm = new SimpleDateFormat(
                "a", Locale.US
            ).format(now.getTime());

            // Clock and compact AM/PM, measured together
            float timeX = margin + 34;
            float timeY = top + (bottom-top)*.48f;
            float timeSize = Math.min(w*.105f, 112);

            p.setStyle(Paint.Style.FILL);
            p.setShader(null);
            p.setColor(Color.WHITE);
            p.setTypeface(Typeface.create(
                "sans-serif-light", Typeface.NORMAL
            ));
            p.setTextSize(timeSize);
            c.drawText(time, timeX, timeY, p);

            float pmX = timeX + p.measureText(time) + 12;
            p.setTextSize(Math.min(21, timeSize*.23f));
            p.setTypeface(Typeface.create(
                "sans-serif-light", Typeface.NORMAL
            ));
            p.setColor(0xFFE1EAF5);
            c.drawText(ampm, pmX, timeY-7, p);

            String date = new SimpleDateFormat(
                "EEEE, d MMMM yyyy", Locale.US
            ).format(now.getTime());

            text(c, date,
                margin+38,
                top+(bottom-top)*.64f,
                Math.min(w*.025f, 27),
                0xFFE1EAF5, false);

            text(c, "LOCAL TIME",
                margin+40, top+82,
                18, 0xFFB7D5F2, true);

            drawCalendar(c, rightL, top, w-margin, bottom);
        }

        void drawCalendar(Canvas c, float l, float t, float r, float b) {
            float pad = 30;
            float innerW = r-l-2*pad;
            float y = t+82;

            text(c,
                new SimpleDateFormat("MMMM yyyy", Locale.US)
                    .format(now.getTime()),
                l+pad, y, 30, Color.WHITE, true);

            y += 48;

            String[] days = {
                "SUN", "MON", "TUE", "WED", "THU", "FRI", "SAT"
            };

            float cell = innerW/7f;

            for (int i=0; i<7; i++) {
                text(c, days[i],
                    l+pad+i*cell+cell*.12f,
                    y, Math.min(15,cell*.25f),
                    0xFFB5C9DE, true);
            }

            Calendar cal = (Calendar)now.clone();
            cal.set(Calendar.DAY_OF_MONTH, 1);

            int offset = cal.get(Calendar.DAY_OF_WEEK)-1;
            int count = cal.getActualMaximum(Calendar.DAY_OF_MONTH);

            float rowH = Math.min(48,(b-y-45)/6f);
            y += rowH*.78f;

            for (int d=1; d<=count; d++) {
                int idx = offset+d-1;
                int row = idx/7;
                int col = idx%7;

                float cx = l+pad+col*cell+cell*.5f;
                float cy = y+row*rowH;

                if (d == now.get(Calendar.DAY_OF_MONTH)) {
                    p.setStyle(Paint.Style.FILL);
                    p.setColor(0x665DAFFF);
                    c.drawCircle(cx,cy-7,cell*.34f,p);

                    p.setStyle(Paint.Style.STROKE);
                    p.setStrokeWidth(1.5f);
                    p.setColor(0xCCFFFFFF);
                    c.drawCircle(cx,cy-7,cell*.34f,p);
                }

                String s = String.valueOf(d);
                p.setStyle(Paint.Style.FILL);
                p.setTextSize(Math.min(23,cell*.38f));
                p.setTypeface(Typeface.create(
                    "sans-serif", Typeface.NORMAL
                ));

                p.setColor(
                    d == now.get(Calendar.DAY_OF_MONTH)
                    ? Color.WHITE : 0xFFE1EAF5
                );

                c.drawText(s,cx-p.measureText(s)/2,cy,p);
            }
        }
    }
}
