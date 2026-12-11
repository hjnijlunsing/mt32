package org.mt32.android;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Typeface;
import android.text.TextPaint;
import android.text.TextUtils;
import android.view.View;
import android.view.accessibility.AccessibilityNodeInfo;
import java.util.Locale;

final class LcdView extends View {
    private static final int INK = 0xFFD8F4F1;
    private static final int DIM = 0xFF88A5A9;
    private static final int ACTIVE = 0xFF79DCDA;
    private static final int INACTIVE = 0xFF244148;
    private static final String[] CHANNEL_LABELS = {
            "1","2","3","4","5","6","7","8","9","10","11","12","13","14","15","16"};

    private final TextPaint paint = new TextPaint(android.graphics.Paint.ANTI_ALIAS_FLAG);
    private final float[] meters = new float[18];
    private final float density;
    private String status = "Import a SoundFont";
    private String bank = "";
    private String instrument = "";
    private String channelLabel = "CH 01";
    private int selected;

    LcdView(Context context) {
        super(context);
        density = getResources().getDisplayMetrics().density;
        paint.setTypeface(Typeface.MONOSPACE);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_YES);
    }

    String subtitle() { return "FLUIDSYNTH · MIDI SOUND MODULE"; }
    int heightDp() { return 204; }
    int heightForWidth(int widthDp) { return Math.max(168, Math.min(256, widthDp / 2)); }

    boolean refresh(Synth synth, String idle) {
        boolean midi = synth.frame(meters);
        bank = synth.bankName();
        instrument = synth.instrument();
        int channel = synth.channel();
        if (selected != channel) {
            selected = channel;
            channelLabel = String.format(Locale.ROOT, "CH %02d", channel + 1);
        }
        status = idle;
        invalidate();
        return midi;
    }

    @Override protected void onDraw(Canvas canvas) {
        float width = getWidth(), height = getHeight();
        float inset = 12 * density;
        if (width <= inset * 4 || height <= inset * 4) return;
        float screenHeight = Math.min(height - 2 * density, Math.max(155 * density, width * 0.53f));
        float top = (height - screenHeight) / 2f, bottom = top + screenHeight;
        paint.setColor(0xFF091114);
        canvas.drawRoundRect(0, top, width, bottom, 9 * density, 9 * density, paint);
        paint.setColor(0xFF13282E);
        canvas.drawRoundRect(3 * density, top + 3 * density, width - 3 * density, bottom - 3 * density,
                7 * density, 7 * density, paint);

        float scale = Math.min(1.3f, screenHeight / (192 * density));
        float textWidth = width - 2 * inset;
        float chipWidth = 62 * density * scale;
        text(canvas, bank.isEmpty() ? "SOUNDFONT" : bank, inset, top + 25 * density * scale,
                textWidth - chipWidth, 12 * scale, DIM);
        text(canvas, channelLabel, width - inset - chipWidth, top + 25 * density * scale,
                chipWidth, 12 * scale, ACTIVE);
        text(canvas, bank.isEmpty() ? status : instrument.isEmpty() ? "No preset" : instrument,
                inset, top + 51 * density * scale, textWidth, 20 * scale, INK);

        float meterTop = top + 74 * density * scale;
        float meterBottom = bottom - 57 * density * scale;
        float column = textWidth / 16;
        float step = (meterBottom - meterTop) / 7f;
        for (int i = 0; i < 16; i++) {
            float x = inset + i * column;
            int lit = (int) Math.ceil(meters[i] * 7);
            for (int segment = 0; segment < 7; segment++) {
                float y = meterBottom - (segment + 1) * step;
                paint.setColor(segment < lit ? ACTIVE : INACTIVE);
                canvas.drawRect(x + 2 * density, y, x + column - 2 * density, y + step - density, paint);
            }
            text(canvas, CHANNEL_LABELS[i], x + density, meterBottom + 13 * density * scale,
                    column - density, 9 * scale, i == selected ? ACTIVE : DIM);
        }
        stereo(canvas, "L", meters[16], inset, bottom - 30 * density * scale, textWidth, scale);
        stereo(canvas, "R", meters[17], inset, bottom - 15 * density * scale, textWidth, scale);
    }

    private void stereo(Canvas canvas, String label, float value, float x, float y, float width, float scale) {
        float labelSize = 16 * density * scale;
        text(canvas, label, x, y + 6 * density * scale, labelSize, 10 * scale, DIM);
        x += labelSize;
        width -= labelSize;
        float barHeight = 5 * density * scale;
        paint.setColor(INACTIVE);
        canvas.drawRect(x, y, x + width, y + barHeight, paint);
        paint.setColor(ACTIVE);
        float level = (float) Math.sqrt(Math.min(1, value));
        canvas.drawRect(x, y, x + width * level, y + barHeight, paint);
    }

    private void text(Canvas canvas, String value, float x, float baseline, float width, float sp, int color) {
        paint.setTextSize(sp * density);
        paint.setColor(color);
        CharSequence fitted = TextUtils.ellipsize(value, paint, width, TextUtils.TruncateAt.END);
        canvas.drawText(fitted, 0, fitted.length(), x, baseline, paint);
    }

    @Override public void onInitializeAccessibilityNodeInfo(AccessibilityNodeInfo info) {
        super.onInitializeAccessibilityNodeInfo(info);
        info.setContentDescription(bank.isEmpty() ? status : bank + ", " + channelLabel + ", " + instrument);
    }
}
