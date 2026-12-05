package com.fatih.tvhome;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.text.TextPaint;
import android.view.View;

/** Icons drawn in code (no image files, no icon font needed). */
final class Icons {
    static final int INPUTS = 0, WIFI = 1, ETHERNET = 2, NONE = 3, GEAR = 4;

    /** Top-bar icon centred on (cx, cy); s is the half-size. */
    static void ui(Canvas c, Paint p, int type, float cx, float cy, float s) {
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeCap(Paint.Cap.ROUND);
        p.setStrokeJoin(Paint.Join.ROUND);
        p.setStrokeWidth(s * 0.18f);
        p.setColor(0xFFFF9F0A);
        switch (type) {
            case WIFI:
                wifi(c, p, cx, cy, s);
                break;
            case NONE:
                wifi(c, p, cx, cy, s);
                c.drawLine(cx - s, cy - 0.85f * s, cx + s, cy + 0.85f * s, p);
                break;
            case ETHERNET:
                ethernet(c, p, cx, cy, s);
                break;
            case GEAR:
                gear(c, p, cx, cy, s);
                break;
            default:
                inputs(c, p, cx, cy, s);
        }
    }

    private static void wifi(Canvas c, Paint p, float cx, float cy, float s) {
        float by = cy + 0.6f * s;
        float[] radii = {0.5f * s, 0.95f * s, 1.4f * s};
        for (float r : radii) c.drawArc(new RectF(cx - r, by - r, cx + r, by + r), 225f, 90f, false, p);
        p.setStyle(Paint.Style.FILL);
        c.drawCircle(cx, by, 0.13f * s, p);
        p.setStyle(Paint.Style.STROKE);
    }

    private static void ethernet(Canvas c, Paint p, float cx, float cy, float s) {
        p.setStrokeWidth(s * 0.16f);
        c.drawRoundRect(new RectF(cx - 0.4f * s, cy - 0.95f * s, cx + 0.4f * s, cy - 0.35f * s), 0.1f * s, 0.1f * s, p);
        c.drawLine(cx, cy - 0.35f * s, cx, cy + 0.05f * s, p);
        c.drawLine(cx - 0.85f * s, cy + 0.05f * s, cx + 0.85f * s, cy + 0.05f * s, p);
        float[] dx = {-0.85f, 0f, 0.85f};
        for (float d : dx) {
            c.drawLine(cx + d * s, cy + 0.05f * s, cx + d * s, cy + 0.35f * s, p);
            c.drawRoundRect(new RectF(cx + d * s - 0.28f * s, cy + 0.35f * s, cx + d * s + 0.28f * s, cy + 0.9f * s),
                    0.1f * s, 0.1f * s, p);
        }
    }

    private static void gear(Canvas c, Paint p, float cx, float cy, float s) {
        p.setStrokeWidth(s * 0.3f);
        c.drawCircle(cx, cy, 0.62f * s, p);
        p.setStrokeWidth(s * 0.26f);
        p.setStrokeCap(Paint.Cap.BUTT);
        for (int i = 0; i < 8; i++) {
            double a = i * Math.PI / 4;
            float ca = (float) Math.cos(a), sa = (float) Math.sin(a);
            c.drawLine(cx + ca * 0.75f * s, cy + sa * 0.75f * s, cx + ca * 1.12f * s, cy + sa * 1.12f * s, p);
        }
        p.setStrokeCap(Paint.Cap.ROUND);
    }

    private static void inputs(Canvas c, Paint p, float cx, float cy, float s) {
        Path path = new Path();
        path.moveTo(cx - 0.05f * s, cy - 0.8f * s);
        path.lineTo(cx + 0.85f * s, cy - 0.8f * s);
        path.lineTo(cx + 0.85f * s, cy + 0.8f * s);
        path.lineTo(cx - 0.05f * s, cy + 0.8f * s);
        c.drawPath(path, p);
        c.drawLine(cx - 1.0f * s, cy, cx + 0.4f * s, cy, p);
        c.drawLine(cx + 0.4f * s, cy, cx, cy - 0.4f * s, p);
        c.drawLine(cx + 0.4f * s, cy, cx, cy + 0.4f * s, p);
    }

    // ---------------------------------------------------------------- weather

    static void weather(Canvas c, Paint p, int code, boolean day, float cx, float cy, float s) {
        p.setStrokeCap(Paint.Cap.ROUND);
        if (code == 0 || code == 1) {
            if (day) sun(c, p, cx, cy, s); else moon(c, p, cx, cy, s);
        } else if (code == 2) {
            if (day) sun(c, p, cx - 0.45f * s, cy - 0.4f * s, 0.55f * s);
            else moon(c, p, cx - 0.45f * s, cy - 0.4f * s, 0.55f * s);
            cloud(c, p, cx + 0.15f * s, cy + 0.2f * s, 0.85f * s);
        } else if (code == 45 || code == 48) {
            cloud(c, p, cx, cy - 0.35f * s, 0.9f * s);
            p.setStyle(Paint.Style.STROKE);
            p.setColor(0xFFB8C2D3);
            p.setStrokeWidth(0.13f * s);
            c.drawLine(cx - 0.7f * s, cy + 0.35f * s, cx + 0.7f * s, cy + 0.35f * s, p);
            c.drawLine(cx - 0.5f * s, cy + 0.7f * s, cx + 0.8f * s, cy + 0.7f * s, p);
        } else if ((code >= 51 && code <= 67) || (code >= 80 && code <= 82)) {
            cloud(c, p, cx, cy - 0.3f * s, 0.9f * s);
            p.setStyle(Paint.Style.STROKE);
            p.setColor(0xFF6FB1FF);
            p.setStrokeWidth(0.12f * s);
            float[] xs = {-0.4f, 0f, 0.4f};
            for (float x : xs) c.drawLine(cx + x * s + 0.1f * s, cy + 0.4f * s, cx + x * s - 0.05f * s, cy + 0.8f * s, p);
        } else if ((code >= 71 && code <= 77) || code == 85 || code == 86) {
            cloud(c, p, cx, cy - 0.3f * s, 0.9f * s);
            p.setStyle(Paint.Style.FILL);
            p.setColor(0xFFFFFFFF);
            float[] xs = {-0.4f, 0f, 0.4f};
            for (int i = 0; i < xs.length; i++) c.drawCircle(cx + xs[i] * s, cy + (i % 2 == 0 ? 0.45f : 0.75f) * s, 0.09f * s, p);
        } else if (code >= 95) {
            cloud(c, p, cx, cy - 0.3f * s, 0.9f * s);
            p.setStyle(Paint.Style.FILL);
            p.setColor(0xFFFFC857);
            Path b = new Path();
            b.moveTo(cx + 0.1f * s, cy + 0.2f * s);
            b.lineTo(cx - 0.25f * s, cy + 0.65f * s);
            b.lineTo(cx, cy + 0.65f * s);
            b.lineTo(cx - 0.15f * s, cy + 1.0f * s);
            b.lineTo(cx + 0.3f * s, cy + 0.5f * s);
            b.lineTo(cx + 0.05f * s, cy + 0.5f * s);
            b.close();
            c.drawPath(b, p);
        } else {
            cloud(c, p, cx, cy, s);
        }
    }

    private static void sun(Canvas c, Paint p, float cx, float cy, float s) {
        p.setColor(0xFFFFC857);
        p.setStyle(Paint.Style.FILL);
        c.drawCircle(cx, cy, 0.5f * s, p);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(0.14f * s);
        for (int i = 0; i < 8; i++) {
            double a = i * Math.PI / 4;
            float ca = (float) Math.cos(a), sa = (float) Math.sin(a);
            c.drawLine(cx + ca * 0.72f * s, cy + sa * 0.72f * s, cx + ca * 0.98f * s, cy + sa * 0.98f * s, p);
        }
    }

    private static void moon(Canvas c, Paint p, float cx, float cy, float s) {
        Path a = new Path();
        a.addCircle(cx, cy, 0.7f * s, Path.Direction.CW);
        Path b = new Path();
        b.addCircle(cx + 0.35f * s, cy - 0.2f * s, 0.6f * s, Path.Direction.CW);
        a.op(b, Path.Op.DIFFERENCE);
        p.setStyle(Paint.Style.FILL);
        p.setColor(0xFFE8ECF5);
        c.drawPath(a, p);
    }

    private static void cloud(Canvas c, Paint p, float cx, float cy, float s) {
        p.setStyle(Paint.Style.FILL);
        p.setColor(0xFFDDE3EE);
        c.drawCircle(cx - 0.45f * s, cy + 0.1f * s, 0.4f * s, p);
        c.drawCircle(cx + 0.05f * s, cy - 0.15f * s, 0.55f * s, p);
        c.drawCircle(cx + 0.55f * s, cy + 0.12f * s, 0.38f * s, p);
        c.drawRoundRect(new RectF(cx - 0.85f * s, cy + 0.1f * s, cx + 0.93f * s, cy + 0.5f * s), 0.2f * s, 0.2f * s, p);
    }

    static String weatherText(int code) {
        if (code == 0) return "Açık";
        if (code == 1) return "Çoğunlukla açık";
        if (code == 2) return "Parçalı bulutlu";
        if (code == 3) return "Bulutlu";
        if (code == 45 || code == 48) return "Sisli";
        if (code >= 51 && code <= 57) return "Çisenti";
        if (code >= 61 && code <= 67) return "Yağmurlu";
        if (code >= 71 && code <= 77) return "Karlı";
        if (code >= 80 && code <= 82) return "Sağanak";
        if (code == 85 || code == 86) return "Kar sağanağı";
        if (code >= 95) return "Gök gürültülü";
        return "Bulutlu";
    }
}

/** Weather line under the date: icon, temperature, city and condition. */
final class WeatherView extends View {
    private final Paint ip = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final TextPaint tTemp = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    private final TextPaint tInfo = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    private final float S;
    private final String city;
    private boolean has, day = true;
    private float temp;
    private int code;

    WeatherView(Context c, Typeface light, float S, String city) {
        super(c);
        this.S = S;
        this.city = city;
        tTemp.setTypeface(light);
        tTemp.setTextSize(48 * S);
        tTemp.setColor(0xFFFFFFFF);
        tInfo.setTypeface(light);
        tInfo.setTextSize(30 * S);
        tInfo.setColor(0xB3FFFFFF);
    }

    void set(boolean has, float temp, int code, boolean day) {
        this.has = has;
        this.temp = temp;
        this.code = code;
        this.day = day;
        invalidate();
    }

    @Override
    protected void onDraw(Canvas c) {
        float h = getHeight();
        float x = 0;
        Paint.FontMetrics fm = tTemp.getFontMetrics();
        float base = h / 2f - (fm.ascent + fm.descent) / 2f;
        if (has) {
            Icons.weather(c, ip, code, day, h / 2f, h / 2f, h * 0.38f);
            x = h + 8 * S;
            String t = Math.round(temp) + "°";
            c.drawText(t, x, base, tTemp);
            x += tTemp.measureText(t) + 22 * S;
        }
        Paint.FontMetrics fi = tInfo.getFontMetrics();
        float base2 = h / 2f - (fi.ascent + fi.descent) / 2f;
        String info = has ? city + "  ·  " + Icons.weatherText(code) : city;
        c.drawText(info, x, base2, tInfo);
    }
}
