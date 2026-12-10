package org.mt32.android;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.view.View;
import android.view.accessibility.AccessibilityNodeInfo;

final class LcdView extends View {
    private static final int WIDTH = 741;
    private static final int HEIGHT = 268;
    private final Bitmap screen = Bitmap.createBitmap(WIDTH, HEIGHT, Bitmap.Config.ARGB_8888);
    private final int[] pixels = new int[WIDTH * HEIGHT];
    private final Paint ink = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final RectF panel = new RectF();
    private boolean live;
    private String idle = "";

    LcdView(Context context) {
        super(context);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_YES);
        ink.setTextAlign(Paint.Align.CENTER);
        ink.setTypeface(Typeface.MONOSPACE);
        ink.setTextSize(17 * getResources().getDisplayMetrics().scaledDensity);
    }

    String subtitle() { return "SOUND CANVAS"; }

    int heightDp() { return 144; }

    int heightForWidth(int widthDp) {
        return Math.max(0, widthDp - 10) * HEIGHT / WIDTH + 10;
    }

    boolean refresh(Synth synth, String status) {
        live = synth.frame(pixels);
        if (live) screen.setPixels(pixels, 0, WIDTH, 0, 0, WIDTH, HEIGHT);
        idle = status;
        invalidate();
        return synth.midiActive();
    }

    @Override protected void onSizeChanged(int width, int height, int oldWidth, int oldHeight) {
        float inset = 5 * getResources().getDisplayMetrics().density;
        float scale = Math.min((width - 2 * inset) / WIDTH, (height - 2 * inset) / HEIGHT);
        float halfWidth = WIDTH * scale / 2;
        float halfHeight = HEIGHT * scale / 2;
        panel.set(width / 2f - halfWidth, height / 2f - halfHeight,
                width / 2f + halfWidth, height / 2f + halfHeight);
    }

    @Override protected void onDraw(Canvas canvas) {
        ink.setColor(0xFF080809);
        canvas.drawRoundRect(0, 0, getWidth(), getHeight(), 8, 8, ink);
        if (live) {
            ink.setColor(0xFFFFFFFF);
            canvas.drawBitmap(screen, null, panel, ink);
        } else {
            ink.setColor(0xFFBD713B);
            canvas.drawRect(panel, ink);
            ink.setColor(0xFF21150D);
            canvas.drawText(idle, getWidth() / 2f,
                    (getHeight() - ink.ascent() - ink.descent()) / 2f, ink);
        }
    }

    @Override public void onInitializeAccessibilityNodeInfo(AccessibilityNodeInfo info) {
        super.onInitializeAccessibilityNodeInfo(info);
        info.setContentDescription(live ? "SC-55 hardware LCD" : idle);
    }
}
