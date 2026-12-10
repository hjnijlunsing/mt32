package org.mt32.android;

import android.os.SystemClock;
import android.view.MotionEvent;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import java.util.Locale;

final class Mt32FrontPanelDialog extends ImmersivePanelDialog {
    private static final int PATCH_TEMP = 0x03 << 14;
    private static final int PART_LEVEL_OFFSET = 8;
    private static final int PATCH_BYTES = 16;
    private static final int SYSTEM = 0x10 << 14;
    private static final int MASTER_TUNE = SYSTEM;
    private static final int REVERB_MODE = SYSTEM + 1;
    private static final int CHANNEL_ASSIGNMENTS = SYSTEM + 13;
    private static final int MASTER_VOLUME = SYSTEM + 22;
    private static final int RESET = 0x7f << 14;
    private static final int RHYTHM = 8;
    private static final long CONFIRM_MS = 8000;
    private static final String[] BANK_CODES = { "A", "B", "M", "R" };
    private static final String[] GROUP_NAMES = { "Preset A", "Preset B", "Memory", "Rhythm" };
    private static final String[] REVERB_NAMES = { "Room", "Hall", "Plate", "Tap delay" };

    private enum Mode { MASTER, PART_VOLUME, SOUND_GROUP, SOUND, TUNING, REVERB }
    private enum Confirm { NONE, CHANNELS, RESET }

    private final LcdView lcd;
    private final Synth synth;
    private final SeekBar dial;
    private final Button[] partKeys = new Button[6];
    private Mode mode = Mode.MASTER;
    private Confirm confirm = Confirm.NONE;
    private long confirmUntil;
    private int part;
    private boolean masterHeld;
    private boolean masterUsed;

    Mt32FrontPanelDialog(Mt32Activity activity, LcdView lcd, Synth synth, boolean controlsVisible) {
        super(activity, lcd, controlsVisible);
        this.lcd = lcd;
        this.synth = synth;

        LinearLayout first = row();
        addPart(first, 0, "1");
        addPart(first, 1, "2");
        addPart(first, 2, "3");
        addEqual(first, key("Sound Group", "Sound group", () -> selectMode(Mode.SOUND_GROUP),
                () -> selectMode(Mode.TUNING)));
        addEqual(first, key("Volume", "Part volume", () -> selectMode(Mode.PART_VOLUME),
                () -> selectMode(Mode.REVERB)));
        controls.addView(first, -1, -2);

        LinearLayout second = row();
        addPart(second, 3, "4");
        addPart(second, 4, "5");
        addPart(second, 5, "Rhythm");
        addEqual(second, key("Sound", "Sound", () -> selectMode(Mode.SOUND), null));
        Button master = key("Master Volume", "Master volume", () -> {
            if (!masterUsed) selectMode(Mode.MASTER);
            masterUsed = false;
        }, null);
        master.setOnTouchListener((view, event) -> {
            if (event.getActionMasked() == MotionEvent.ACTION_DOWN) {
                masterHeld = true;
                masterUsed = false;
            } else if (event.getActionMasked() == MotionEvent.ACTION_UP
                    || event.getActionMasked() == MotionEvent.ACTION_CANCEL) masterHeld = false;
            return false;
        });
        addEqual(second, master);
        controls.addView(second, -1, -2);

        controls.addView(label("SELECT / VOLUME"), -1, -2);
        LinearLayout select = row();
        Button down = key("−", "Decrease selected value", () -> changeValue(dialValue() - 1), null);
        Button up = key("+", "Increase selected value", () -> changeValue(dialValue() + 1), null);
        dial = new SeekBar(getContext());
        dial.setMinimumHeight(dp(48));
        dial.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar bar, int value, boolean fromUser) {
                if (fromUser) changeValue(value);
            }

            @Override public void onStartTrackingTouch(SeekBar bar) {}
            @Override public void onStopTrackingTouch(SeekBar bar) {}
        });
        select.addView(down, dp(52), -2);
        select.addView(dial, new LinearLayout.LayoutParams(0, -2, 1));
        select.addView(up, dp(52), -2);
        controls.addView(select, -1, -2);
        syncDial();
    }

    private Button key(String title, String description, Runnable action, Runnable chord) {
        Button button = button(title);
        button.setContentDescription(description);
        button.setTextSize(11);
        button.setMinimumHeight(dp(48));
        button.setMinimumWidth(0);
        button.setPadding(dp(2), 0, dp(2), 0);
        button.setEnabled(synth.isRunning());
        if (chord != null) {
            button.setOnTouchListener((view, event) -> {
                if (event.getActionMasked() == MotionEvent.ACTION_DOWN) {
                    view.setTag(masterHeld);
                    if (masterHeld) masterUsed = true;
                } else if (event.getActionMasked() == MotionEvent.ACTION_CANCEL) view.setTag(null);
                return false;
            });
        }
        button.setOnClickListener(view -> {
            if (chord != null && Boolean.TRUE.equals(view.getTag())) chord.run();
            else action.run();
            view.setTag(null);
        });
        return button;
    }

    private void addPart(LinearLayout row, int key, String title) {
        int selected = key == 5 ? RHYTHM : key;
        Runnable chord;
        if (key < 3) chord = () -> selectPart(key + 5);
        else if (key == 4) chord = () -> requestConfirmation(Confirm.CHANNELS);
        else if (key == 5) chord = () -> requestConfirmation(Confirm.RESET);
        else chord = null;
        Button button = key(title, key == 5 ? "Rhythm part" : "Part " + title,
                () -> selectPart(selected), chord);
        partKeys[key] = button;
        addEqual(row, button);
    }

    @Override void releaseKeys() {
        masterHeld = false;
        masterUsed = false;
        if (confirm != Confirm.NONE) lcd.clearPreview();
        confirm = Confirm.NONE;
        for (Button button : partKeys) {
            if (button != null) button.setTag(null);
        }
    }

    private void selectPart(int selected) {
        if (confirm != Confirm.NONE && selected == 0 && SystemClock.uptimeMillis() < confirmUntil) {
            applyConfirmation();
            return;
        }
        confirm = Confirm.NONE;
        part = selected;
        selectMode(part == RHYTHM || mode == Mode.PART_VOLUME ? Mode.PART_VOLUME : Mode.SOUND);
    }

    private void selectMode(Mode target) {
        confirm = Confirm.NONE;
        if (part == RHYTHM && (target == Mode.SOUND || target == Mode.SOUND_GROUP)) {
            lcd.preview("Rhythm: volume only");
            return;
        }
        mode = target;
        syncDial();
        showValue();
    }

    private void requestConfirmation(Confirm action) {
        confirm = action;
        confirmUntil = SystemClock.uptimeMillis() + CONFIRM_MS;
        lcd.preview(action == Confirm.RESET ? "Reset? Press PART 1" : "MIDI ch? Press 1", CONFIRM_MS);
    }

    private void applyConfirmation() {
        if (confirm == Confirm.RESET) {
            synth.writePanelParameters(RESET, (byte) 0);
        } else {
            int first = synth.readPanelParameter(CHANNEL_ASSIGNMENTS) == 0 ? 1 : 0;
            byte[] channels = new byte[8];
            for (int i = 0; i < channels.length; i++) channels[i] = (byte) (first + i);
            synth.writePanelParameters(CHANNEL_ASSIGNMENTS, channels);
        }
        part = 0;
        selectMode(Mode.MASTER);
    }

    private int patchAddress() { return PATCH_TEMP + PATCH_BYTES * part; }

    private int group() { return Math.min(3, synth.readPanelParameter(patchAddress())); }

    private int soundLimit(int bank) { return bank == 3 ? 29 : 63; }

    private int dialValue() { return dial.getProgress(); }

    private void syncDial() {
        int maximum;
        int value;
        String description;
        switch (mode) {
            case MASTER:
                maximum = 100;
                value = synth.readPanelParameter(MASTER_VOLUME);
                description = "Master volume value";
                break;
            case PART_VOLUME:
                maximum = 100;
                value = synth.readPanelParameter(patchAddress() + PART_LEVEL_OFFSET);
                description = "Part volume value";
                break;
            case SOUND_GROUP:
                maximum = 3;
                value = group();
                description = "Sound group value";
                break;
            case SOUND:
                maximum = soundLimit(group());
                value = synth.readPanelParameter(patchAddress() + 1);
                description = "Sound number";
                break;
            case TUNING:
                maximum = 127;
                value = synth.readPanelParameter(MASTER_TUNE);
                description = "Master tuning value";
                break;
            default:
                maximum = 3;
                value = synth.readPanelParameter(REVERB_MODE);
                description = "Reverb mode value";
        }
        dial.setContentDescription(description);
        dial.setMax(maximum);
        dial.setProgress(value);
        dial.setEnabled(synth.isRunning());
    }

    private void changeValue(int requested) {
        if (!synth.isRunning()) return;
        confirm = Confirm.NONE;
        int value = Math.max(0, Math.min(dial.getMax(), requested));
        switch (mode) {
            case MASTER:
                synth.writePanelParameters(MASTER_VOLUME, (byte) value);
                break;
            case PART_VOLUME:
                synth.writePanelParameters(patchAddress() + PART_LEVEL_OFFSET, (byte) value);
                break;
            case SOUND_GROUP:
                int sound = Math.min(synth.readPanelParameter(patchAddress() + 1), soundLimit(value));
                synth.writePanelParameters(patchAddress(), (byte) value, (byte) sound);
                break;
            case SOUND:
                synth.writePanelParameters(patchAddress(), (byte) group(), (byte) value);
                break;
            case TUNING:
                synth.writePanelParameters(MASTER_TUNE, (byte) value);
                break;
            case REVERB:
                synth.writePanelParameters(REVERB_MODE, (byte) value);
                break;
        }
        syncDial();
        showValue();
    }

    private void showValue() {
        int value = dialValue();
        String selected = part == RHYTHM ? "Rhythm" : "Part " + (part + 1);
        switch (mode) {
            case MASTER:
                lcd.clearPreview();
                synth.showMainDisplay();
                break;
            case PART_VOLUME:
                lcd.preview(selected + " vol: " + value);
                break;
            case SOUND_GROUP:
                lcd.preview(selected + " " + GROUP_NAMES[value]);
                break;
            case SOUND:
                String bank = BANK_CODES[group()];
                String name = synth.panelSoundName(group(), value).trim();
                lcd.preview(String.format(Locale.ROOT, "%d|%s%02d %-10s",
                        part + 1, bank, value + 1, name));
                break;
            case TUNING:
                lcd.preview(String.format(Locale.ROOT, "Master tune: %.1f", 440.0 * Math.pow(2, (value - 64) / 1536.0)));
                break;
            case REVERB:
                lcd.preview("Reverb: " + REVERB_NAMES[value]);
                break;
        }
    }
}
