package com.fatih.tvhome;

import android.animation.ArgbEvaluator;
import android.animation.ValueAnimator;
import android.app.Activity;
import android.content.BroadcastReceiver;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Point;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.media.tv.TvContract;
import android.media.tv.TvInputInfo;
import android.media.tv.TvInputManager;
import android.net.ConnectivityManager;
import android.net.NetworkInfo;
import android.net.wifi.WifiInfo;
import android.net.wifi.WifiManager;
import android.os.Bundle;
import android.os.Handler;
import android.provider.Settings;
import android.text.format.DateFormat;
import android.util.TypedValue;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.DecelerateInterpolator;
import android.view.animation.OvershootInterpolator;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

public class MainActivity extends Activity {

    private static final int KIND_PILL = 0, KIND_DOCK = 1, KIND_GRID = 2, COLS = 7;
    private static final String MIRACAST_PKG = "com.mediatek.androidbox";
    private static final String LIVETV_PKG = "com.mediatek.wwtv.tvcenter";
    private static final String CITY = "Siegen";
    private static final double LAT = 50.8748, LON = 8.0243;

    /** One focusable thing on screen. */
    static final class Item {
        View view;
        final RectF base = new RectF();   // banner/pill rect. Content coords, or screen coords if fixed.
        boolean fixed;
        String key, label;
        Runnable action;
        int kind;
        int color = 0xFF4A6FA5;
        float scale = 1f, pad, radius;
    }

    private static final class Entry {
        String pkg, label;
        Bitmap banner;
        Intent intent;
        int color;
    }

    private float S;
    private Typeface fThin, fLight, fReg;
    private FrameLayout root, content;
    private GlassView glass;
    private GlowView glow;
    private View topShade;
    private DropdownView dropdown;
    private TextView clockView, dateView, greetView, dockLabel;
    private PillView pillInputs, pillWifi, pillSettings;
    private WeatherView weatherView;
    private float dockW;
    private volatile boolean fetching;
    private Set<String> solid = new HashSet<>();
    private Item itInputs, itWifi, itSettings;

    private final List<Item> pills = new ArrayList<>();
    private final List<Item> dock = new ArrayList<>();
    private final List<List<Item>> gridRows = new ArrayList<>();
    private int curRow = 1, curCol = 0;
    private Item focused, lastDock;
    private float gridTop, gridPitch;
    private ValueAnimator glassAnim, glowAnim;
    private boolean ddOpen;
    private int ddIndex;
    private final List<Runnable> ddActions = new ArrayList<>();
    private SharedPreferences prefs;
    private final Handler handler = new Handler();

    private final Runnable rebuild = this::buildUi;
    private final BroadcastReceiver timeRx = new BroadcastReceiver() {
        @Override public void onReceive(Context c, Intent i) { refreshClock(); }
    };
    private final BroadcastReceiver netRx = new BroadcastReceiver() {
        @Override public void onReceive(Context c, Intent i) { refreshWifi(); }
    };
    private final BroadcastReceiver pkgRx = new BroadcastReceiver() {
        @Override public void onReceive(Context c, Intent i) {
            handler.removeCallbacks(rebuild);
            handler.postDelayed(rebuild, 800);
        }
    };

    // ------------------------------------------------------------------ lifecycle

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        Point p = new Point();
        getWindowManager().getDefaultDisplay().getRealSize(p);
        S = p.x / 1920f;
        fThin = font("Outfit-Thin.ttf");
        fLight = font("Outfit-Light.ttf");
        fReg = font("Outfit-Regular.ttf");
        prefs = getSharedPreferences("state", MODE_PRIVATE);
        root = new FrameLayout(this);
        root.setBackgroundColor(Color.BLACK);
        root.setClipChildren(false);
        setContentView(root);
        IntentFilter pf = new IntentFilter();
        pf.addAction(Intent.ACTION_PACKAGE_ADDED);
        pf.addAction(Intent.ACTION_PACKAGE_REMOVED);
        pf.addAction(Intent.ACTION_PACKAGE_CHANGED);
        pf.addDataScheme("package");
        registerReceiver(pkgRx, pf);
        buildUi();
    }

    @Override
    protected void onStart() {
        super.onStart();
        IntentFilter tf = new IntentFilter();
        tf.addAction(Intent.ACTION_TIME_TICK);
        tf.addAction(Intent.ACTION_TIME_CHANGED);
        tf.addAction(Intent.ACTION_TIMEZONE_CHANGED);
        registerReceiver(timeRx, tf);
        IntentFilter nf = new IntentFilter();
        nf.addAction(ConnectivityManager.CONNECTIVITY_ACTION);
        nf.addAction(WifiManager.NETWORK_STATE_CHANGED_ACTION);
        registerReceiver(netRx, nf);
        refreshClock();
        refreshWifi();
        fetchWeather(false);
    }

    @Override
    protected void onStop() {
        super.onStop();
        unregisterReceiver(timeRx);
        unregisterReceiver(netRx);
        if (focused != null) prefs.edit().putString("last", focused.key).apply();
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        unregisterReceiver(pkgRx);
        handler.removeCallbacks(rebuild);
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        // Home pressed while already on the launcher: back to the dock.
        if (ddOpen) closeDropdown(false);
        if (lastDock != null) {
            curRow = 1;
            curCol = Math.max(0, dock.indexOf(lastDock));
            applyFocus(true);
        }
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus) {
            getWindow().getDecorView().setSystemUiVisibility(
                    View.SYSTEM_UI_FLAG_LAYOUT_STABLE | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                            | View.SYSTEM_UI_FLAG_FULLSCREEN | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                            | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN);
        }
    }

    // ------------------------------------------------------------------ config & data

    private Typeface font(String name) {
        try {
            return Typeface.createFromAsset(getAssets(), "fonts/" + name);
        } catch (Exception e) {
            return Typeface.DEFAULT;
        }
    }

    /** Reads a config file: first from the app's external files dir (adb push), else from assets. */
    private List<String> readLines(String name) {
        List<String> out = new ArrayList<>();
        InputStream in = null;
        try {
            File dir = getExternalFilesDir(null);
            File f = dir == null ? null : new File(dir, name);
            in = (f != null && f.exists()) ? new FileInputStream(f) : getAssets().open(name);
            BufferedReader br = new BufferedReader(new InputStreamReader(in, "UTF-8"));
            String l;
            while ((l = br.readLine()) != null) {
                l = l.trim();
                if (!l.isEmpty() && !l.startsWith("#")) out.add(l);
            }
        } catch (Exception ignored) {
        } finally {
            try { if (in != null) in.close(); } catch (Exception ignored) { }
        }
        return out;
    }

    /** Wallpaper: a pushed wallpaper.jpg wins, otherwise the one bundled in assets, otherwise black. */
    private Bitmap loadWallpaper() {
        try {
            File dir = getExternalFilesDir(null);
            File f = dir == null ? null : new File(dir, "wallpaper.jpg");
            BitmapFactory.Options o = new BitmapFactory.Options();
            o.inPreferredConfig = Bitmap.Config.RGB_565;
            if (f != null && f.exists()) {
                o.inJustDecodeBounds = true;
                BitmapFactory.decodeFile(f.getPath(), o);
                int sample = 1;
                while (o.outWidth / (sample * 2) >= 1920) sample *= 2;
                o.inJustDecodeBounds = false;
                o.inSampleSize = sample;
                return BitmapFactory.decodeFile(f.getPath(), o);
            }
            InputStream in = getAssets().open("wallpaper.jpg");
            try {
                return BitmapFactory.decodeStream(in, null, o);
            } finally {
                in.close();
            }
        } catch (Throwable t) {
            return null;
        }
    }

    private Entry makeEntry(PackageManager pm, ResolveInfo ri, boolean leanback) {
        Entry e = new Entry();
        e.pkg = ri.activityInfo.packageName;
        e.label = String.valueOf(ri.loadLabel(pm));
        int w = Math.round(400 * S), h = Math.round(225 * S);
        Bitmap b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(b);
        Drawable d = null;
        try { d = ri.activityInfo.loadBanner(pm); } catch (Throwable ignored) { }
        if (d != null) {
            d.setBounds(0, 0, w, h);
            d.draw(c);
        } else {
            Drawable ic = ri.loadIcon(pm);
            int is = Math.round(80 * S), l = (w - is) / 2, t = Math.round(24 * S);
            ic.setBounds(l, t, l + is, t + is);
            ic.draw(c);
            Paint tp = new Paint(Paint.ANTI_ALIAS_FLAG);
            tp.setTypeface(fReg);
            tp.setTextSize(22 * S);
            tp.setColor(0xFFFFFFFF);
            tp.setTextAlign(Paint.Align.CENTER);
            c.drawText(e.label, w / 2f, h - 22 * S, tp);
        }
        e.color = sampleColor(b);
        if (d != null && !solid.contains(e.pkg)) {
            Bitmap glassy = stripBackground(b);
            if (glassy != b) {
                b.recycle();
                b = glassy;
            }
        }
        e.banner = b;
        Intent in = new Intent(Intent.ACTION_MAIN)
                .addCategory(leanback ? "android.intent.category.LEANBACK_LAUNCHER" : Intent.CATEGORY_LAUNCHER)
                .setComponent(new ComponentName(e.pkg, ri.activityInfo.name))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED);
        e.intent = in;
        return e;
    }

    private Entry makeMiracastEntry() {
        Entry e = new Entry();
        e.pkg = MIRACAST_PKG;
        e.label = "Miracast";
        int w = Math.round(400 * S), h = Math.round(225 * S);
        Bitmap b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(b);
        Paint tp = new Paint(Paint.ANTI_ALIAS_FLAG);
        tp.setTypeface(fReg);
        tp.setTextSize(40 * S);
        tp.setColor(0xFFFFFFFF);
        tp.setTextAlign(Paint.Align.CENTER);
        c.drawText("Miracast", w / 2f, h / 2f + 14 * S, tp);
        e.banner = b;
        e.color = 0xFF4F7BD8;
        e.intent = new Intent(Intent.ACTION_MAIN)
                .addCategory(Intent.CATEGORY_LAUNCHER)
                .setComponent(new ComponentName(MIRACAST_PKG, MIRACAST_PKG + ".BoxActivity"))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        return e;
    }

    private static void addC(float[] acc, int c, float w) {
        acc[0] += Color.red(c) * w;
        acc[1] += Color.green(c) * w;
        acc[2] += Color.blue(c) * w;
    }

    private static float edist(float[] a, float[] p, float[] q, float t) {
        float s = 0;
        for (int i = 0; i < 3; i++) {
            float d = a[i] - (p[i] + (q[i] - p[i]) * t);
            s += d * d;
        }
        return (float) Math.sqrt(s);
    }

    private static int clamp255(float v) {
        return v < 0 ? 0 : (v > 255 ? 255 : Math.round(v));
    }

    /**
     * Makes the banner's background colour transparent so the glass tile and wallpaper show through,
     * while the logo/lettering keeps its own colours. The background is estimated from the banner's
     * edges (flat colour or a gradient). If the edges do not look like a plain background
     * (photo banners), the banner is returned unchanged.
     */
    private Bitmap stripBackground(Bitmap src) {
        final int w = src.getWidth(), h = src.getHeight(), m = 3;
        int[] px = new int[w * h];
        src.getPixels(px, 0, w, 0, 0, w, h);
        float[][] L = new float[h][3], R = new float[h][3], T = new float[w][3], B = new float[w][3];
        float alphaSum = 0;
        for (int y = 0; y < h; y++) {
            for (int k = 0; k < m; k++) {
                int a = px[y * w + k], b = px[y * w + (w - 1 - k)];
                addC(L[y], a, 1f / m);
                addC(R[y], b, 1f / m);
                alphaSum += Color.alpha(a) + Color.alpha(b);
            }
        }
        for (int x = 0; x < w; x++) {
            for (int k = 0; k < m; k++) {
                int a = px[k * w + x], b = px[(h - 1 - k) * w + x];
                addC(T[x], a, 1f / m);
                addC(B[x], b, 1f / m);
                alphaSum += Color.alpha(a) + Color.alpha(b);
            }
        }
        if (alphaSum / (2f * m * (h + w)) < 235f) return src;   // edge already transparent

        float err = 0;
        int cnt = 0;
        for (int y = 0; y < h; y++) {
            float fy = y / (float) (h - 1);
            err += edist(L[y], T[0], B[0], fy) + edist(R[y], T[w - 1], B[w - 1], fy);
            cnt += 2;
        }
        for (int x = 0; x < w; x++) {
            float fx = x / (float) (w - 1);
            err += edist(T[x], L[0], R[0], fx) + edist(B[x], L[h - 1], R[h - 1], fx);
            cnt += 2;
        }
        if (err / cnt > 45f) return src;   // edges are not a plain background

        int[] out = new int[w * h];
        for (int y = 0; y < h; y++) {
            float fy = y / (float) (h - 1);
            for (int x = 0; x < w; x++) {
                float fx = x / (float) (w - 1);
                int c = px[y * w + x];
                float r = Color.red(c), g = Color.green(c), b = Color.blue(c);
                float br = 0.5f * (L[y][0] + (R[y][0] - L[y][0]) * fx) + 0.5f * (T[x][0] + (B[x][0] - T[x][0]) * fy);
                float bg = 0.5f * (L[y][1] + (R[y][1] - L[y][1]) * fx) + 0.5f * (T[x][1] + (B[x][1] - T[x][1]) * fy);
                float bb = 0.5f * (L[y][2] + (R[y][2] - L[y][2]) * fx) + 0.5f * (T[x][2] + (B[x][2] - T[x][2]) * fy);
                float dr = r - br, dg = g - bg, db = b - bb;
                float d = (float) Math.sqrt(dr * dr + dg * dg + db * db);
                float a = (d - 34f) / (100f - 34f);
                if (a <= 0.03f) continue;          // out[] stays 0 = transparent
                if (a > 1f) a = 1f;
                // un-mix the background so edges do not keep a coloured halo
                out[y * w + x] = Color.argb(Math.round(a * 255), clamp255(br + dr / a), clamp255(bg + dg / a), clamp255(bb + db / a));
            }
        }
        return Bitmap.createBitmap(out, w, h, Bitmap.Config.ARGB_8888);
    }

    /** Most vivid colour of the banner, used for the ambient glow. */
    private int sampleColor(Bitmap bmp) {
        Bitmap sm = Bitmap.createScaledBitmap(bmp, 32, 18, true);
        float[] hsv = new float[3];
        float best = -1f;
        int bestC = 0xFF4A6FA5;
        for (int y = 0; y < sm.getHeight(); y++) {
            for (int x = 0; x < sm.getWidth(); x++) {
                int c = sm.getPixel(x, y);
                if (Color.alpha(c) < 200) continue;
                Color.colorToHSV(c, hsv);
                float score = hsv[1] * hsv[2];
                if (hsv[2] > 0.35f && score > best) {
                    best = score;
                    bestC = c;
                }
            }
        }
        Color.colorToHSV(bestC, hsv);
        hsv[1] = Math.max(hsv[1], 0.45f);
        hsv[2] = Math.max(hsv[2], 0.85f);
        return Color.HSVToColor(hsv);
    }

    // ------------------------------------------------------------------ UI build

    private FrameLayout.LayoutParams lp(float w, float h, float x, float y) {
        FrameLayout.LayoutParams p = new FrameLayout.LayoutParams(Math.round(w), Math.round(h));
        p.leftMargin = Math.round(x);
        p.topMargin = Math.round(y);
        return p;
    }

    private TextView text(String s, Typeface f, float size, int color) {
        TextView t = new TextView(this);
        t.setTypeface(f);
        t.setTextSize(TypedValue.COMPLEX_UNIT_PX, size);
        t.setTextColor(color);
        t.setIncludeFontPadding(false);
        t.setSingleLine(true);
        t.setText(s);
        return t;
    }

    private void buildUi() {
        String want = focused != null ? focused.key : prefs.getString("last", null);
        ddOpen = false;
        root.removeAllViews();
        pills.clear();
        dock.clear();
        gridRows.clear();
        focused = null;
        lastDock = null;
        if (glassAnim != null) glassAnim.cancel();
        if (glowAnim != null) glowAnim.cancel();

        PackageManager pm = getPackageManager();
        solid = new HashSet<>(readLines("solid.txt"));

        // --- installed apps
        Map<String, ResolveInfo> leanback = new LinkedHashMap<>();
        Intent q = new Intent(Intent.ACTION_MAIN).addCategory("android.intent.category.LEANBACK_LAUNCHER");
        for (ResolveInfo ri : pm.queryIntentActivities(q, 0)) {
            if (!leanback.containsKey(ri.activityInfo.packageName)) leanback.put(ri.activityInfo.packageName, ri);
        }
        List<Entry> dockEntries = new ArrayList<>();
        Set<String> inDock = new HashSet<>();
        for (String pkg : readLines("dock.txt")) {
            if (inDock.contains(pkg)) continue;
            ResolveInfo ri = leanback.get(pkg);
            boolean lb = ri != null;
            if (ri == null) {
                List<ResolveInfo> l = pm.queryIntentActivities(
                        new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER).setPackage(pkg), 0);
                if (!l.isEmpty()) ri = l.get(0);
            }
            if (ri == null) continue;
            dockEntries.add(makeEntry(pm, ri, lb));
            inDock.add(pkg);
        }
        Set<String> hidden = new HashSet<>(readLines("hidden.txt"));
        hidden.add(getPackageName());
        hidden.add("com.overdevs.at4k");
        hidden.add("me.efesser.flauncher");
        List<ResolveInfo> rest = new ArrayList<>();
        for (ResolveInfo ri : leanback.values()) {
            String pkg = ri.activityInfo.packageName;
            if (!inDock.contains(pkg) && !hidden.contains(pkg) && !pkg.equals(MIRACAST_PKG)) rest.add(ri);
        }
        final PackageManager fpm = pm;
        Collections.sort(rest, (a, b) -> String.valueOf(a.loadLabel(fpm)).compareToIgnoreCase(String.valueOf(b.loadLabel(fpm))));
        List<Entry> gridEntries = new ArrayList<>();
        boolean miracast = false;
        try {
            ApplicationInfo ai = pm.getApplicationInfo(MIRACAST_PKG, 0);
            miracast = ai.enabled && !hidden.contains(MIRACAST_PKG);
        } catch (Exception ignored) { }
        if (miracast) gridEntries.add(makeMiracastEntry());
        for (ResolveInfo ri : rest) gridEntries.add(makeEntry(pm, ri, true));

        // --- geometry
        dockW = 208 * S;
        int rows = (gridEntries.size() + COLS - 1) / COLS;
        float tileW = dockW, tileH = dockW * 9f / 16f, gapX = 48 * S;
        gridPitch = tileH + 100 * S;
        gridTop = 1110 * S;
        float contentH = gridTop + rows * gridPitch + 400 * S;
        float bandX = 64 * S, bandY = 812 * S, bandW = 1792 * S, bandH = 232 * S;

        // --- wallpaper (optional)
        Bitmap wp = loadWallpaper();
        if (wp != null) {
            ImageView iv = new ImageView(this);
            iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
            iv.setImageBitmap(wp);
            root.addView(iv, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
            // light scrim so white text stays readable over bright parts of the picture
            View scrim = new View(this);
            scrim.setBackground(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                    new int[]{0x66000000, 0x33000000, 0x99000000}));
            root.addView(scrim, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        }

        // --- scrolling content
        content = new FrameLayout(this);
        content.setClipChildren(false);
        root.addView(content, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Math.round(contentH)));

        glow = new GlowView(this);
        content.addView(glow, lp(1100 * S, 760 * S, -80 * S, 420 * S));

        greetView = text(greeting(), fLight, 38 * S, 0xCCFFFFFF);
        content.addView(greetView, lp(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, 98 * S, 62 * S));
        clockView = text("", fThin, 170 * S, 0xFFFFFFFF);
        content.addView(clockView, lp(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, 90 * S, 110 * S));
        dateView = text("", fLight, 34 * S, 0xA6FFFFFF);
        content.addView(dateView, lp(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, 98 * S, 300 * S));
        weatherView = new WeatherView(this, fLight, S, CITY);
        content.addView(weatherView, lp(760 * S, 64 * S, 94 * S, 358 * S));

        dockLabel = text("", fLight, 76 * S, 0xFFFFFFFF);
        content.addView(dockLabel, lp(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, 98 * S, bandY - 150 * S));

        View band = new View(this);
        GradientDrawable gd = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, new int[]{0x3DFFFFFF, 0x14FFFFFF});
        gd.setCornerRadius(44 * S);
        gd.setStroke(Math.round(1.5f * S), 0x4DFFFFFF);
        band.setBackground(gd);
        content.addView(band, lp(bandW, bandH, bandX, bandY));

        // dock tiles
        int n = dockEntries.size();
        if (n > 0) {
            float inner = bandW - 72 * S;
            float tw = Math.min(dockW, (inner - (n - 1) * 30 * S) / n);
            float th = tw * 9f / 16f;
            float gap = n > 1 ? Math.min(60 * S, (inner - n * tw) / (n - 1)) : 0;
            float total = n * tw + (n - 1) * gap;
            float x0 = bandX + (bandW - total) / 2f, y0 = bandY + (bandH - th) / 2f;
            for (int i = 0; i < n; i++) {
                Entry e = dockEntries.get(i);
                Item it = new Item();
                it.kind = KIND_DOCK;
                it.key = "dock:" + e.pkg;
                it.label = e.label;
                it.color = e.color;
                it.scale = 1.60f;
                it.pad = 9 * S;
                it.radius = 14 * S;
                float x = x0 + i * (tw + gap);
                it.base.set(x, y0, x + tw, y0 + th);
                TileView tv = new TileView(this, e.banner, tw, th, 14 * S, e.label, false, fLight, 0, 1.60f);
                content.addView(tv, lp(tw, th, x, y0));
                it.view = tv;
                final Intent intent = e.intent;
                it.action = () -> startSafe(intent);
                dock.add(it);
            }
        }

        // grid tiles: same columns as the dock, so Up/Down stay in a straight line
        float gridGap = Math.min(60 * S, (bandW - 72 * S - COLS * tileW) / (COLS - 1));
        float gridX0 = bandX + (bandW - (COLS * tileW + (COLS - 1) * gridGap)) / 2f;
        for (int r = 0; r < rows; r++) {
            List<Item> row = new ArrayList<>();
            for (int c = 0; c < COLS; c++) {
                int idx = r * COLS + c;
                if (idx >= gridEntries.size()) break;
                Entry e = gridEntries.get(idx);
                Item it = new Item();
                it.kind = KIND_GRID;
                it.key = "grid:" + e.pkg;
                it.label = e.label;
                it.scale = 1.12f;
                it.pad = 8 * S;
                it.radius = 14 * S;
                float x = gridX0 + c * (tileW + gridGap);
                float y = gridTop + r * gridPitch;
                it.base.set(x, y, x + tileW, y + tileH);
                TileView tv = new TileView(this, e.banner, tileW, tileH, 14 * S, e.label, true, fLight, 26 * S, 1.12f);
                content.addView(tv, lp(tileW, tileH + 72 * S, x, y));
                it.view = tv;
                final Intent intent = e.intent;
                it.action = () -> startSafe(intent);
                row.add(it);
            }
            gridRows.add(row);
        }

        // --- top shade (fades scrolled content under the top bar)
        topShade = new View(this);
        GradientDrawable sg = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, new int[]{0xFF000000, 0xFF000000, 0x00000000});
        topShade.setBackground(sg);
        topShade.setAlpha(0f);
        root.addView(topShade, lp(1920 * S, 250 * S, 0, 0));

        // --- top bar pills
        float ph = 72 * S;
        pillInputs = new PillView(this, ph, 1.5f * S);
        pillInputs.setType(Icons.INPUTS);
        pillWifi = new PillView(this, ph, 1.5f * S);
        pillWifi.setType(Icons.WIFI);
        pillSettings = new PillView(this, ph, 1.5f * S);
        pillSettings.setType(Icons.GEAR);
        root.addView(pillInputs, lp(100, ph, 0, 60 * S));
        root.addView(pillWifi, lp(100, ph, 0, 60 * S));
        root.addView(pillSettings, lp(100, ph, 0, 60 * S));
        itInputs = pillItem("pill:inputs", pillInputs, this::toggleDropdown);
        itWifi = pillItem("pill:wifi", pillWifi, () -> startSafe(new Intent(Settings.ACTION_WIFI_SETTINGS)));
        itSettings = pillItem("pill:settings", pillSettings, () -> startSafe(new Intent(Settings.ACTION_SETTINGS)));
        pills.add(itInputs);
        pills.add(itWifi);
        pills.add(itSettings);
        layoutPills();

        dropdown = new DropdownView(this, fLight, S);
        dropdown.setVisibility(View.GONE);
        root.addView(dropdown, lp(100, 100, 0, 0));

        glass = new GlassView(this, 3 * S);
        root.addView(glass, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        refreshClock();
        refreshWifi();
        applyWeather();

        // --- initial focus
        curRow = 1;
        curCol = 0;
        if (want != null) locate(want);
        if (rowItems(curRow).isEmpty()) {
            curRow = dock.isEmpty() ? 0 : 1;
            curCol = 0;
        }
        if (dock.isEmpty() && !pills.isEmpty() && curRow == 1) curRow = 0;
        applyFocus(false);
        if (lastDock == null && !dock.isEmpty()) showDock(dock.get(0), false);
    }

    private Item pillItem(String key, PillView v, Runnable action) {
        Item it = new Item();
        it.kind = KIND_PILL;
        it.key = key;
        it.view = v;
        it.fixed = true;
        it.pad = 6 * S;
        it.radius = 36 * S;
        it.action = action;
        return it;
    }

    private void layoutPills() {
        float right = 1920 * S - 96 * S, gap = 20 * S, y = 60 * S, h = 72 * S;
        PillView[] views = {pillSettings, pillWifi, pillInputs};
        Item[] items = {itSettings, itWifi, itInputs};
        for (int i = 0; i < 3; i++) {
            float w = views[i].desiredWidth();
            float left = right - w;
            FrameLayout.LayoutParams p = (FrameLayout.LayoutParams) views[i].getLayoutParams();
            p.width = Math.round(w);
            p.height = Math.round(h);
            p.leftMargin = Math.round(left);
            p.topMargin = Math.round(y);
            views[i].setLayoutParams(p);
            items[i].base.set(left, y, right, y + h);
            right = left - gap;
        }
    }

    private void locate(String key) {
        for (int r = 0; r < rowCount(); r++) {
            List<Item> row = rowItems(r);
            for (int c = 0; c < row.size(); c++) {
                if (row.get(c).key.equals(key)) {
                    curRow = r;
                    curCol = c;
                    return;
                }
            }
        }
    }

    // ------------------------------------------------------------------ clock, greeting, wifi

    private String greeting() {
        int h = Integer.parseInt(new SimpleDateFormat("H", Locale.getDefault()).format(new Date()));
        if (h >= 5 && h < 12) return "Günaydın";
        if (h >= 12 && h < 18) return "İyi günler";
        if (h >= 18 && h < 23) return "İyi akşamlar";
        return "İyi geceler";
    }

    private void refreshClock() {
        if (clockView == null) return;
        Date now = new Date();
        boolean is24 = DateFormat.is24HourFormat(this);
        clockView.setText(new SimpleDateFormat(is24 ? "HH:mm" : "h:mm", Locale.getDefault()).format(now));
        dateView.setText(new SimpleDateFormat("EEEE, d MMMM", Locale.getDefault()).format(now));
        greetView.setText(greeting());
    }

    @SuppressWarnings("deprecation")
    private int netIcon() {
        try {
            ConnectivityManager cm = (ConnectivityManager) getApplicationContext().getSystemService(Context.CONNECTIVITY_SERVICE);
            NetworkInfo ni = cm.getActiveNetworkInfo();
            if (ni == null || !ni.isConnected()) return Icons.NONE;
            if (ni.getType() == ConnectivityManager.TYPE_ETHERNET) return Icons.ETHERNET;
            return Icons.WIFI;
        } catch (Exception e) {
            return Icons.WIFI;
        }
    }

    private void refreshWifi() {
        if (pillWifi == null) return;
        pillWifi.setType(netIcon());
        layoutPills();
        if (focused != null && focused.kind == KIND_PILL && !ddOpen) applyFocus(false);
    }

    // ------------------------------------------------------------------ focus model

    private int rowCount() { return 2 + gridRows.size(); }

    private List<Item> rowItems(int row) {
        if (row == 0) return pills;
        if (row == 1) return dock;
        if (row - 2 < gridRows.size()) return gridRows.get(row - 2);
        return Collections.emptyList();
    }

    private Item current() {
        List<Item> r = rowItems(curRow);
        if (r.isEmpty()) return null;
        curCol = Math.max(0, Math.min(curCol, r.size() - 1));
        return r.get(curCol);
    }

    private float rootCenterX(Item it) { return it.base.centerX(); }

    private int nearest(List<Item> row, float cx) {
        int best = 0;
        float bd = Float.MAX_VALUE;
        for (int i = 0; i < row.size(); i++) {
            float d = Math.abs(row.get(i).base.centerX() - cx);
            if (d < bd) { bd = d; best = i; }
        }
        return best;
    }

    private void moveRow(int dir) {
        int nr = curRow + dir;
        if (nr < 0 || nr >= rowCount()) return;
        List<Item> tgt = rowItems(nr);
        if (tgt.isEmpty()) return;
        Item cur = current();
        float cx = cur == null ? 0 : rootCenterX(cur);
        curRow = nr;
        curCol = nearest(tgt, cx);
        applyFocus(true);
    }

    private void moveCol(int dir) {
        List<Item> row = rowItems(curRow);
        int nc = curCol + dir;
        if (nc < 0 || nc >= row.size()) return;   // ends never fall through
        curCol = nc;
        applyFocus(true);
    }

    private float scrollFor(int row) {
        return row >= 2 ? (gridTop + (row - 2) * gridPitch) - 230 * S : 0f;
    }

    private void applyFocus(boolean animate) {
        Item it = current();
        if (it == null) return;
        if (focused != null && focused != it && focused.view instanceof TileView) ((TileView) focused.view).setFocused(false);
        focused = it;
        if (it.view instanceof TileView) {
            it.view.bringToFront();
            ((TileView) it.view).setFocused(true);
        }
        if (it.kind == KIND_DOCK && it != lastDock) showDock(it, animate);
        float target = scrollFor(curRow);
        setScroll(target, animate);
        moveGlass(glassRect(it, target), it.radius * it.scale + it.pad, animate);
    }

    private void setScroll(float target, boolean animate) {
        if (content == null) return;
        if (animate) {
            content.animate().translationY(-target).setDuration(340).setInterpolator(new DecelerateInterpolator(1.6f)).start();
            topShade.animate().alpha(target > 0 ? 1f : 0f).setDuration(260).start();
        } else {
            content.animate().cancel();
            content.setTranslationY(-target);
            topShade.setAlpha(target > 0 ? 1f : 0f);
        }
    }

    private RectF glassRect(Item it, float scroll) {
        RectF r = new RectF(it.base);
        if (!it.fixed) r.offset(0, -scroll);
        float cx = r.centerX(), cy = r.centerY();
        float w = r.width() * it.scale, h = r.height() * it.scale;
        return new RectF(cx - w / 2 - it.pad, cy - h / 2 - it.pad, cx + w / 2 + it.pad, cy + h / 2 + it.pad);
    }

    /** The one glass highlight: springs (slight overshoot) from its current spot to the target. */
    private void moveGlass(RectF target, float radius, boolean animate) {
        if (glass == null) return;
        if (!animate || glass.r.isEmpty()) {
            if (glassAnim != null) glassAnim.cancel();
            glass.set(target, radius);
            return;
        }
        if (glassAnim != null) glassAnim.cancel();
        final RectF from = new RectF(glass.r);
        final float fr = glass.radius;
        final RectF to = new RectF(target);
        final float tr = radius;
        glassAnim = ValueAnimator.ofFloat(0f, 1f);
        glassAnim.setDuration(340);
        glassAnim.setInterpolator(new OvershootInterpolator(1.05f));
        glassAnim.addUpdateListener(a -> {
            float t = (Float) a.getAnimatedValue();
            RectF cur = new RectF(
                    from.left + (to.left - from.left) * t, from.top + (to.top - from.top) * t,
                    from.right + (to.right - from.right) * t, from.bottom + (to.bottom - from.bottom) * t);
            glass.set(cur, fr + (tr - fr) * t);
        });
        glassAnim.start();
    }

    private void showDock(Item it, boolean animate) {
        lastDock = it;
        dockLabel.setText(it.label);
        if (animate) {
            dockLabel.setAlpha(0.4f);
            dockLabel.animate().alpha(1f).setDuration(180).start();
        }
        if (glowAnim != null) glowAnim.cancel();
        if (!animate) {
            glow.setColor(it.color);
            return;
        }
        glowAnim = ValueAnimator.ofObject(new ArgbEvaluator(), glow.getColor(), it.color);
        glowAnim.setDuration(350);
        glowAnim.addUpdateListener(a -> glow.setColor((Integer) a.getAnimatedValue()));
        glowAnim.start();
    }

    // ------------------------------------------------------------------ input dropdown

    private String inputLabel(TvInputInfo i) {
        CharSequence c = null;
        try { c = i.loadCustomLabel(this); } catch (Exception ignored) { }
        if (c == null || c.length() == 0) {
            try { c = i.loadLabel(this); } catch (Exception ignored) { }
        }
        return c == null ? i.getId() : c.toString();
    }

    private void collectInputs(List<String> labels, List<Runnable> acts) {
        boolean live = false;
        try {
            TvInputManager tm = (TvInputManager) getSystemService(Context.TV_INPUT_SERVICE);
            List<TvInputInfo> list = new ArrayList<>(tm.getTvInputList());
            Collections.sort(list, (a, b) -> {
                if (a.getType() != b.getType()) return b.getType() - a.getType();
                return inputLabel(a).compareToIgnoreCase(inputLabel(b));
            });
            for (TvInputInfo i : list) {
                if (i.isPassthroughInput()) {
                    final String id = i.getId();
                    labels.add(inputLabel(i));
                    acts.add(() -> startSafe(new Intent(Intent.ACTION_VIEW, TvContract.buildChannelUriForPassthroughInput(id))));
                } else {
                    live = true;
                }
            }
        } catch (Exception ignored) { }
        if (live) {
            labels.add("Canlı TV");
            acts.add(this::openLiveTv);
        }
    }

    private void openLiveTv() {
        Intent i = getPackageManager().getLeanbackLaunchIntentForPackage(LIVETV_PKG);
        if (i == null) i = new Intent(Intent.ACTION_VIEW, TvContract.Channels.CONTENT_URI);
        startSafe(i);
    }

    private void toggleDropdown() {
        if (ddOpen) closeDropdown(true);
        else openDropdown();
    }

    private void openDropdown() {
        List<String> labels = new ArrayList<>();
        ddActions.clear();
        collectInputs(labels, ddActions);
        if (labels.isEmpty()) {
            Toast.makeText(this, "Giriş bulunamadı", Toast.LENGTH_SHORT).show();
            return;
        }
        dropdown.setLabels(labels);
        float w = dropdown.contentWidth(), h = dropdown.contentHeight();
        FrameLayout.LayoutParams p = (FrameLayout.LayoutParams) dropdown.getLayoutParams();
        p.width = Math.round(w);
        p.height = Math.round(h);
        p.leftMargin = Math.round(Math.min(itInputs.base.left, 1920 * S - 96 * S - w));
        p.topMargin = Math.round(itInputs.base.bottom + 14 * S);
        dropdown.setLayoutParams(p);
        dropdown.setVisibility(View.VISIBLE);
        ddOpen = true;
        ddIndex = 0;
        focusDropdownItem(true);
    }

    private void closeDropdown(boolean refocus) {
        ddOpen = false;
        dropdown.setVisibility(View.GONE);
        if (refocus) applyFocus(true);
    }

    private void focusDropdownItem(boolean animate) {
        FrameLayout.LayoutParams p = (FrameLayout.LayoutParams) dropdown.getLayoutParams();
        float top = p.topMargin + dropdown.rowTop(ddIndex);
        RectF r = new RectF(p.leftMargin + 8 * S, top, p.leftMargin + p.width - 8 * S, top + dropdown.rowH);
        moveGlass(r, 20 * S, animate);
    }

    // ------------------------------------------------------------------ weather

    private void applyWeather() {
        if (weatherView == null) return;
        boolean has = prefs.contains("w_time");
        weatherView.set(has, prefs.getFloat("w_temp", 0f), prefs.getInt("w_code", 3), prefs.getBoolean("w_day", true));
    }

    /** One request on start / when returning home, at most every 30 minutes. No timer, no polling. */
    private void fetchWeather(boolean force) {
        long last = prefs.getLong("w_time", 0);
        if (!force && System.currentTimeMillis() - last < 30 * 60 * 1000L) return;
        if (fetching) return;
        fetching = true;
        new Thread(() -> {
            HttpURLConnection con = null;
            try {
                URL u = new URL("https://api.open-meteo.com/v1/forecast?latitude=" + LAT + "&longitude=" + LON
                        + "&current=temperature_2m,weather_code,is_day&timezone=auto");
                con = (HttpURLConnection) u.openConnection();
                con.setConnectTimeout(8000);
                con.setReadTimeout(8000);
                InputStream in = con.getInputStream();
                ByteArrayOutputStream bo = new ByteArrayOutputStream();
                byte[] buf = new byte[2048];
                int n;
                while ((n = in.read(buf)) > 0) bo.write(buf, 0, n);
                in.close();
                JSONObject cur = new JSONObject(bo.toString("UTF-8")).getJSONObject("current");
                prefs.edit()
                        .putFloat("w_temp", (float) cur.getDouble("temperature_2m"))
                        .putInt("w_code", cur.getInt("weather_code"))
                        .putBoolean("w_day", cur.getInt("is_day") == 1)
                        .putLong("w_time", System.currentTimeMillis())
                        .apply();
                runOnUiThread(this::applyWeather);
            } catch (Exception ignored) {
            } finally {
                fetching = false;
                if (con != null) con.disconnect();
            }
        }).start();
    }

    // ------------------------------------------------------------------ keys & launching

    private void startSafe(Intent i) {
        try {
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(i);
        } catch (Exception e) {
            Toast.makeText(this, "Açılamadı", Toast.LENGTH_SHORT).show();
        }
    }

    @Override
    public boolean onKeyDown(int keyCode, KeyEvent event) {
        if (ddOpen) {
            switch (keyCode) {
                case KeyEvent.KEYCODE_DPAD_DOWN:
                    if (ddIndex < ddActions.size() - 1) { ddIndex++; focusDropdownItem(true); }
                    return true;
                case KeyEvent.KEYCODE_DPAD_UP:
                    if (ddIndex > 0) { ddIndex--; focusDropdownItem(true); }
                    else closeDropdown(true);
                    return true;
                case KeyEvent.KEYCODE_DPAD_LEFT:
                case KeyEvent.KEYCODE_DPAD_RIGHT:
                    return true;
                case KeyEvent.KEYCODE_DPAD_CENTER:
                case KeyEvent.KEYCODE_ENTER:
                case KeyEvent.KEYCODE_NUMPAD_ENTER: {
                    Runnable a = ddActions.get(ddIndex);
                    closeDropdown(true);
                    a.run();
                    return true;
                }
                case KeyEvent.KEYCODE_BACK:
                    closeDropdown(true);
                    return true;
                default:
                    return super.onKeyDown(keyCode, event);
            }
        }
        switch (keyCode) {
            case KeyEvent.KEYCODE_DPAD_UP: moveRow(-1); return true;
            case KeyEvent.KEYCODE_DPAD_DOWN: moveRow(1); return true;
            case KeyEvent.KEYCODE_DPAD_LEFT: moveCol(-1); return true;
            case KeyEvent.KEYCODE_DPAD_RIGHT: moveCol(1); return true;
            case KeyEvent.KEYCODE_DPAD_CENTER:
            case KeyEvent.KEYCODE_ENTER:
            case KeyEvent.KEYCODE_NUMPAD_ENTER: {
                Item it = current();
                if (it != null && it.action != null && event.getRepeatCount() == 0) it.action.run();
                return true;
            }
            case KeyEvent.KEYCODE_BACK:
                if (curRow > 1 && !dock.isEmpty()) {
                    curRow = 1;
                    curCol = Math.max(0, dock.indexOf(lastDock));
                    applyFocus(true);
                }
                return true;
            default:
                return super.onKeyDown(keyCode, event);
        }
    }
}
