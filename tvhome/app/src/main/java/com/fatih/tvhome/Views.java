package com.fatih.tvhome;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.text.TextPaint;
import android.text.TextUtils;
import android.view.View;
import android.view.animation.DecelerateInterpolator;

import java.util.ArrayList;
import java.util.List;

/** An app banner with rounded corners. Scales up and shows its name when focused. */
final class TileView extends View {
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final Paint base = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint edge = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final TextPaint textPaint = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    private final float rw, rh, radius, labelSize, focusScale;
    private final String label;
    private final boolean showLabel;
    private float labelAlpha = 0f;

    TileView(Context c, Bitmap bmp, float rw, float rh, float radius, String label,
             boolean showLabel, Typeface tf, float labelSize, float focusScale) {
        super(c);
        this.rw = rw;
        this.rh = rh;
        this.radius = radius;
        this.label = label;
        this.showLabel = showLabel;
        this.labelSize = labelSize;
        this.focusScale = focusScale;
        BitmapShader sh = new BitmapShader(bmp, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
        Matrix m = new Matrix();
        m.setScale(rw / bmp.getWidth(), rh / bmp.getHeight());
        sh.setLocalMatrix(m);
        paint.setShader(sh);
        // colourless glass base: the wallpaper shows through, the logo keeps its own colours
        base.setShader(new LinearGradient(0, 0, 0, rh, 0x47FFFFFF, 0x1AFFFFFF, Shader.TileMode.CLAMP));
        edge.setStyle(Paint.Style.STROKE);
        edge.setColor(0x59FFFFFF);
        edge.setStrokeWidth(Math.max(1f, rw * 0.007f));
        textPaint.setTypeface(tf);
        textPaint.setTextSize(labelSize);
        textPaint.setColor(Color.WHITE);
        textPaint.setTextAlign(Paint.Align.CENTER);
        setPivotX(rw / 2f);
        setPivotY(rh / 2f);
    }

    @Override
    protected void onMeasure(int w, int h) {
        setMeasuredDimension(Math.round(rw), Math.round(rh + (showLabel ? labelSize * 2.4f : 0f)));
    }

    void setLabelAlpha(float a) {
        labelAlpha = a;
        invalidate();
    }

    void setFocused(boolean f) {
        float s = f ? focusScale : 1f;
        animate().scaleX(s).scaleY(s).setDuration(200).setInterpolator(new DecelerateInterpolator()).start();
        if (showLabel) {
            ValueAnimator va = ValueAnimator.ofFloat(labelAlpha, f ? 1f : 0f);
            va.setDuration(200);
            va.addUpdateListener(a -> setLabelAlpha((Float) a.getAnimatedValue()));
            va.start();
        }
    }

    @Override
    protected void onDraw(Canvas c) {
        c.drawRoundRect(0, 0, rw, rh, radius, radius, base);
        c.drawRoundRect(0, 0, rw, rh, radius, radius, paint);
        c.drawRoundRect(0.5f, 0.5f, rw - 0.5f, rh - 0.5f, radius, radius, edge);
        if (showLabel && labelAlpha > 0.01f) {
            textPaint.setAlpha((int) (255 * labelAlpha));
            CharSequence t = TextUtils.ellipsize(label, textPaint, rw * 1.05f, TextUtils.TruncateAt.END);
            c.drawText(t, 0, t.length(), rw / 2f, rh + labelSize * 1.5f, textPaint);
        }
    }
}

/** Frosted (translucent, no blur) round icon button for the top bar. */
final class PillView extends View {
    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint stroke = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint icon = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final float h;
    private int type = Icons.INPUTS;

    PillView(Context c, float h, float strokeW) {
        super(c);
        this.h = h;
        stroke.setColor(0x66FFFFFF);
        stroke.setStyle(Paint.Style.STROKE);
        stroke.setStrokeWidth(strokeW);
    }

    @Override
    protected void onSizeChanged(int w, int hh, int ow, int oh) {
        // no solid base colour: just a faint glass sheen so the wallpaper shows through
        fill.setShader(new LinearGradient(0, 0, 0, hh, 0x2EFFFFFF, 0x08FFFFFF, Shader.TileMode.CLAMP));
    }

    void setType(int t) {
        if (type == t) return;
        type = t;
        invalidate();
    }

    float desiredWidth() {
        return h;
    }

    @Override
    protected void onDraw(Canvas c) {
        float w = getWidth(), hh = getHeight();
        c.drawRoundRect(0, 0, w, hh, hh / 2f, hh / 2f, fill);
        c.drawRoundRect(0, 0, w, hh, hh / 2f, hh / 2f, stroke);
        Icons.ui(c, icon, type, w / 2f, hh / 2f, hh * 0.3f);
    }
}

/** The single translucent glass highlight that springs between items. */
final class GlassView extends View {
    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint stroke = new Paint(Paint.ANTI_ALIAS_FLAG);
    final RectF r = new RectF();
    float radius;

    GlassView(Context c, float strokeW) {
        super(c);
        stroke.setStyle(Paint.Style.STROKE);
        stroke.setStrokeWidth(strokeW);
        stroke.setColor(0x99FFFFFF);
    }

    void set(RectF rect, float rad) {
        r.set(rect);
        radius = rad;
        fill.setShader(new LinearGradient(0, r.top, 0, r.bottom, 0x3DFFFFFF, 0x12FFFFFF, Shader.TileMode.CLAMP));
        invalidate();
    }

    @Override
    protected void onDraw(Canvas c) {
        if (r.isEmpty()) return;
        c.drawRoundRect(r, radius, radius, fill);
        c.drawRoundRect(r, radius, radius, stroke);
    }
}

/** Soft ambient glow behind the dock app name. */
final class GlowView extends View {
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private int color = 0xFF4A6FA5;

    GlowView(Context c) {
        super(c);
    }

    int getColor() {
        return color;
    }

    void setColor(int c) {
        color = c;
        rebuild();
        invalidate();
    }

    private void rebuild() {
        float cx = getWidth() / 2f, cy = getHeight() / 2f, rad = Math.min(cx, cy);
        if (rad <= 0) return;
        int c0 = (color & 0x00FFFFFF) | 0x59000000;
        int c1 = color & 0x00FFFFFF;
        paint.setShader(new RadialGradient(cx, cy, rad, c0, c1, Shader.TileMode.CLAMP));
    }

    @Override
    protected void onSizeChanged(int w, int h, int ow, int oh) {
        rebuild();
    }

    @Override
    protected void onDraw(Canvas c) {
        c.drawCircle(getWidth() / 2f, getHeight() / 2f, Math.min(getWidth(), getHeight()) / 2f, paint);
    }
}

/** Compact dropdown list shown under the Inputs pill. */
final class DropdownView extends View {
    private final List<String> labels = new ArrayList<>();
    private final Paint bg = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint stroke = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final TextPaint tp = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    final float rowH, pad, padX, radius, minW;

    DropdownView(Context c, Typeface tf, float S) {
        super(c);
        rowH = 64 * S;
        pad = 10 * S;
        padX = 28 * S;
        radius = 26 * S;
        minW = 300 * S;
        bg.setColor(0xEB202024);
        stroke.setColor(0x33FFFFFF);
        stroke.setStyle(Paint.Style.STROKE);
        stroke.setStrokeWidth(1.5f * S);
        tp.setTypeface(tf);
        tp.setTextSize(28 * S);
        tp.setColor(0xF2FFFFFF);
    }

    void setLabels(List<String> l) {
        labels.clear();
        labels.addAll(l);
        invalidate();
    }

    float contentWidth() {
        float m = 0;
        for (String s : labels) m = Math.max(m, tp.measureText(s));
        return Math.max(minW, m + 2 * padX);
    }

    float contentHeight() {
        return 2 * pad + labels.size() * rowH;
    }

    float rowTop(int i) {
        return pad + i * rowH;
    }

    @Override
    protected void onDraw(Canvas c) {
        float w = getWidth(), h = getHeight();
        c.drawRoundRect(0, 0, w, h, radius, radius, bg);
        c.drawRoundRect(0, 0, w, h, radius, radius, stroke);
        Paint.FontMetrics fm = tp.getFontMetrics();
        tp.setTextAlign(Paint.Align.LEFT);
        for (int i = 0; i < labels.size(); i++) {
            float y = rowTop(i) + rowH / 2f - (fm.ascent + fm.descent) / 2f;
            c.drawText(labels.get(i), padX, y, tp);
        }
    }
}
