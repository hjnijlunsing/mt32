package org.mt32.android;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.SystemClock;
import android.util.TypedValue;
import android.view.View;
import android.view.accessibility.AccessibilityNodeInfo;

final class LcdView extends View {
    private static final int COLUMNS = 20;
    private static final char ACTIVE_PART = '█';

    private final Paint ink = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.SUBPIXEL_TEXT_FLAG);
    private final float maxTextSize;
    private final GradientDrawable screen;
    private final float density;
    private boolean immersive;
    private String preview;
    private long previewUntil;
    private String text = "";
    private float cellWidth;
    private float left;
    private float baseline;
    private float glyphHeight;

    LcdView(Context context) {
        super(context);
        maxTextSize = TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_SP, 23, getResources().getDisplayMetrics());
        ink.setColor(0xFF293505);
        ink.setTypeface(Typeface.MONOSPACE);
        ink.setTextAlign(Paint.Align.CENTER);
        density = getResources().getDisplayMetrics().density;
        screen = new GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM, new int[] {0xFFADC653, 0xFFC7DB78});
        screen.setCornerRadius(5 * density);
        screen.setStroke(Math.round(5 * density), 0xFF080A06);
        int padding = Math.round(10 * density);
        setPadding(padding, 0, padding, 0);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_YES);
    }

    String subtitle() { return "MULTI TIMBRE SOUND MODULE"; }

    int heightDp() { return 78; }

    int heightForWidth(int widthDp) {
        return Math.max(heightDp(), widthDp / 5);
    }

    void setImmersive(boolean enabled) {
        immersive = enabled;
        if (!enabled) clearPreview();
        updateGeometry(getWidth(), getHeight());
        invalidate();
    }

    void preview(String message) {
        preview(message, 2600);
    }

    void preview(String message, long durationMs) {
        preview = message;
        previewUntil = SystemClock.uptimeMillis() + durationMs;
        showText(message);
    }

    void clearPreview() {
        preview = null;
    }

    boolean refresh(Synth synth, String idle) {
        String frame = synth.lcd();
        boolean showingPreview = preview != null && SystemClock.uptimeMillis() < previewUntil;
        showText(frame.isEmpty() ? idle : showingPreview ? preview : frame.substring(0, COLUMNS));
        return !frame.isEmpty() && frame.charAt(COLUMNS) == '1';
    }

    private void showText(String next) {
        if (next.equals(text)) return;
        text = next;
        invalidate();
    }

    @Override protected void onSizeChanged(int width, int height, int oldWidth, int oldHeight) {
        super.onSizeChanged(width, height, oldWidth, oldHeight);
        updateGeometry(width, height);
    }

    private void updateGeometry(int width, int height) {
        int screenHeight = immersive ? Math.min(height, Math.max(Math.round(78 * density), width / 5)) : height;
        int top = (height - screenHeight) / 2;
        screen.setBounds(0, top, width, top + screenHeight);
        float available = Math.max(0, width - getPaddingLeft() - getPaddingRight());
        ink.setTextSize(maxTextSize);
        float advance = ink.measureText("M");
        float maxScale = immersive ? screenHeight / (2 * maxTextSize) : 1f;
        float scale = Math.min(maxScale, available / (COLUMNS * advance));
        ink.setTextSize(maxTextSize * scale);
        cellWidth = advance * scale;
        left = getPaddingLeft() + (available - COLUMNS * cellWidth) / 2f;
        baseline = (height - ink.ascent() - ink.descent()) / 2f;
        glyphHeight = -ink.ascent();
    }

    @Override protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        screen.draw(canvas);
        int length = Math.min(COLUMNS, text.length());
        float firstCell = left + (COLUMNS - length) * cellWidth / 2f;
        for (int i = 0; i < length; i++) {
            char glyph = text.charAt(i);
            float x = firstCell + (i + 0.5f) * cellWidth;
            if (glyph == ACTIVE_PART) {
                float halfWidth = cellWidth * 0.42f;
                canvas.drawRect(x - halfWidth, baseline - glyphHeight * 0.8f,
                        x + halfWidth, baseline, ink);
            } else if (glyph != ' ') {
                canvas.drawText(text, i, i + 1, x, baseline, ink);
            }
        }
    }

    @Override public void onInitializeAccessibilityNodeInfo(AccessibilityNodeInfo info) {
        super.onInitializeAccessibilityNodeInfo(info);
        info.setClassName("android.widget.TextView");
        info.setText(text);
    }
}
