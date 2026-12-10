package org.mt32.android;

import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.MotionEvent;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.TextView;

final class FrontPanelDialog extends ImmersivePanelDialog {
    interface VolumeChange { void save(int percent); }

    // Indices into the switch table in the JNI bridge.
    private static final int POWER = 0;
    private static final int ALL = 1;
    private static final int MUTE = 2;
    private static final int PART = 3;
    private static final int INSTRUMENT = 5;
    private static final int LEVEL = 7;
    private static final int PAN = 9;
    private static final int REVERB = 11;
    private static final int CHORUS = 13;
    private static final int KEY_SHIFT = 15;
    private static final int MIDI_CHANNEL = 17;
    private static final long TAP_DURATION_MS = 200;

    private final Synth synth;
    private final Handler keyHandler = new Handler(Looper.getMainLooper());

    FrontPanelDialog(SoundCanvasActivity context, LcdView lcd, Synth synth, boolean showControls,
                     int volume, VolumeChange volumeChange) {
        super(context, lcd, showControls);
        this.synth = synth;
        LinearLayout switches = row();
        addEqual(switches, key("POWER", "Power / standby", POWER));
        addEqual(switches, key("ALL", "All parts", ALL));
        addEqual(switches, key("MUTE", "Mute", MUTE));
        controls.addView(switches, -1, -2);

        addControlRow("PART", PART, "INSTRUMENT", INSTRUMENT);
        addControlRow("LEVEL", LEVEL, "PAN", PAN);
        addControlRow("REVERB", REVERB, "CHORUS", CHORUS);
        addControlRow("KEY SHIFT", KEY_SHIFT, "MIDI CH", MIDI_CHANNEL);

        LinearLayout volumeRow = row();
        TextView volumeLabel = label("VOLUME");
        volumeRow.addView(volumeLabel, -2, -2);
        SeekBar slider = new SeekBar(getContext());
        slider.setMax(100);
        slider.setProgress(volume);
        slider.setContentDescription("Master volume");
        slider.setMinimumHeight(dp(44));
        slider.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar bar, int progress, boolean fromUser) {
                if (fromUser) {
                    synth.setVolume(progress / 100f);
                    volumeChange.save(progress);
                }
            }

            @Override public void onStartTrackingTouch(SeekBar bar) {}
            @Override public void onStopTrackingTouch(SeekBar bar) {}
        });
        volumeRow.addView(slider, new LinearLayout.LayoutParams(0, -2, 1));
        controls.addView(volumeRow, -1, -2);

    }

    private void addControlRow(String left, int first, String right, int second) {
        LinearLayout parameters = row();
        addEqual(parameters, pair(left, first));
        addEqual(parameters, pair(right, second));
        controls.addView(parameters, -1, -2);
    }

    private LinearLayout pair(String name, int firstKey) {
        LinearLayout pair = row();
        Button decrement = key("◀", name + " left", firstKey);
        Button increment = key("▶", name + " right", firstKey + 1);
        pair.addView(decrement, dp(48), -2);
        pair.addView(label(name), new LinearLayout.LayoutParams(0, -2, 1));
        pair.addView(increment, dp(48), -2);
        return pair;
    }

    private Button key(String caption, String description, int index) {
        return new PanelKey(caption, description, index);
    }

    private final class PanelKey extends Button {
        private final int index;
        private final Runnable release;
        private long began;
        private boolean touchClick;

        PanelKey(String caption, String description, int index) {
            super(FrontPanelDialog.this.getContext());
            this.index = index;
            release = () -> synth.panelKey(this.index, false);
            setText(caption);
            setContentDescription(description);
            setTextSize(12);
            setPadding(0, 0, 0, 0);
            setMinimumWidth(0);
            setMinimumHeight(dp(48));
            setOnClickListener(view -> {
                if (!touchClick) {
                    press();
                    keyHandler.postDelayed(release, TAP_DURATION_MS);
                }
            });
        }

        private void press() {
            keyHandler.removeCallbacks(release);
            began = SystemClock.uptimeMillis();
            synth.panelKey(index, true);
        }

        @Override public boolean onTouchEvent(MotionEvent event) {
            switch (event.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    press();
                    setPressed(true);
                    return true;
                case MotionEvent.ACTION_UP:
                    setPressed(false);
                    keyHandler.postAtTime(release, Math.max(SystemClock.uptimeMillis(), began + TAP_DURATION_MS));
                    touchClick = true;
                    performClick();
                    touchClick = false;
                    return true;
                case MotionEvent.ACTION_CANCEL:
                    setPressed(false);
                    keyHandler.removeCallbacks(release);
                    release.run();
                    return true;
                default:
                    return true;
            }
        }
    }

    @Override void releaseKeys() {
        keyHandler.removeCallbacksAndMessages(null);
        synth.releasePanelKeys();
    }

}
