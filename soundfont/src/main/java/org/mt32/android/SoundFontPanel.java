package org.mt32.android;

import android.app.AlertDialog;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.TextWatcher;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.SeekBar;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Locale;

final class SoundFontPanel extends ImmersivePanelDialog {
    interface VolumeChange { void save(int percent); }

    private static final class Preset {
        final int bank;
        final int program;
        final String label;

        Preset(String bank, String program, String name) {
            this.bank = Integer.parseInt(bank);
            this.program = Integer.parseInt(program);
            label = String.format(Locale.ROOT, "%s  ·  %03d:%03d", name.trim(), this.bank, this.program);
        }

        @Override public String toString() { return label; }
    }

    private final Synth synth;
    private final Button channel;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private int auditionChannel = -1;
    private final Runnable noteOff = () -> stopAudition();

    SoundFontPanel(SoundFontActivity context, LcdView lcd, Synth synth, boolean visible,
                   int volume, VolumeChange volumeChange) {
        super(context, lcd, visible);
        this.synth = synth;

        LinearLayout channels = row();
        Button previous = button("−");
        previous.setContentDescription("Previous MIDI channel");
        previous.setOnClickListener(v -> moveChannel(-1));
        channel = button(channelLabel());
        channel.setOnClickListener(v -> chooseChannel());
        Button next = button("+");
        next.setContentDescription("Next MIDI channel");
        next.setOnClickListener(v -> moveChannel(1));
        channels.addView(previous, dp(52), -2);
        addEqual(channels, channel);
        channels.addView(next, dp(52), -2);
        controls.addView(channels, -1, -2);

        Button instruments = button("Choose instrument");
        instruments.setOnClickListener(v -> chooseInstrument());
        controls.addView(instruments, -1, -2);

        LinearLayout actions = row();
        Button audition = button("Audition");
        audition.setOnClickListener(v -> {
            stopAudition();
            auditionChannel = synth.channel();
            synth.audition(auditionChannel, true);
            handler.postDelayed(noteOff, 400);
        });
        Button panic = button("All sound off");
        panic.setOnClickListener(v -> {
            stopAudition();
            synth.panic();
        });
        addEqual(actions, audition);
        addEqual(actions, panic);
        controls.addView(actions, -1, -2);

        LinearLayout level = row();
        level.addView(label("MASTER VOLUME"), -2, -2);
        SeekBar slider = new SeekBar(getContext());
        slider.setContentDescription("Master volume");
        slider.setMax(100);
        slider.setProgress(volume);
        slider.setMinimumHeight(dp(48));
        slider.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onStartTrackingTouch(SeekBar bar) {}
            @Override public void onStopTrackingTouch(SeekBar bar) {}
            @Override public void onProgressChanged(SeekBar bar, int value, boolean fromUser) {
                if (fromUser) {
                    synth.setVolume(value / 100f);
                    volumeChange.save(value);
                }
            }
        });
        level.addView(slider, new LinearLayout.LayoutParams(0, -2, 1));
        controls.addView(level, -1, -2);

        boolean loaded = !synth.bankName().isEmpty();
        instruments.setEnabled(loaded);
        audition.setEnabled(loaded);
        panic.setEnabled(loaded);
    }

    private String channelLabel() { return "MIDI channel " + (synth.channel() + 1); }

    private void moveChannel(int delta) {
        synth.setChannel((synth.channel() + delta + 16) % 16);
        channel.setText(channelLabel());
    }

    private void chooseChannel() {
        String[] channels = new String[16];
        for (int i = 0; i < channels.length; i++) channels[i] = "Channel " + (i + 1);
        new AlertDialog.Builder(getContext()).setTitle("MIDI channel")
                .setSingleChoiceItems(channels, synth.channel(), (dialog, selected) -> {
                    dialog.dismiss();
                    synth.setChannel(selected);
                    channel.setText(channelLabel());
                }).setNegativeButton("Cancel", null).show();
    }

    private void chooseInstrument() {
        String[] table = synth.presetList();
        if (table == null || table.length == 0) return;
        int target = synth.channel();
        ArrayList<Preset> presets = new ArrayList<>();
        for (int i = 0; i + 2 < table.length; i += 3) {
            presets.add(new Preset(table[i], table[i + 1], table[i + 2]));
        }
        Collections.sort(presets, (first, second) -> first.bank != second.bank
                ? Integer.compare(first.bank, second.bank) : Integer.compare(first.program, second.program));

        LinearLayout picker = column();
        picker.setPadding(dp(16), 0, dp(16), 0);
        EditText search = new EditText(getContext());
        search.setSingleLine(true);
        search.setHint("Search instrument, bank or program");
        picker.addView(search, -1, -2);
        ListView list = new ListView(getContext());
        picker.addView(list, new LinearLayout.LayoutParams(-1, dp(250)));
        ArrayAdapter<Preset> adapter = new ArrayAdapter<>(getContext(), android.R.layout.simple_list_item_1, presets);
        list.setAdapter(adapter);
        search.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence value, int start, int count, int after) {}
            @Override public void afterTextChanged(Editable value) {}
            @Override public void onTextChanged(CharSequence value, int start, int before, int count) {
                adapter.getFilter().filter(value);
            }
        });
        AlertDialog dialog = new AlertDialog.Builder(getContext())
                .setTitle("Instrument · Channel " + (target + 1)).setView(picker)
                .setNegativeButton("Cancel", null).create();
        list.setOnItemClickListener((parent, view, position, id) -> {
            Preset preset = adapter.getItem(position);
            if (preset != null && synth.selectInstrument(target, preset.bank, preset.program)) dialog.dismiss();
        });
        picker.setFocusableInTouchMode(true);
        picker.requestFocus();
        dialog.show();
    }

    private void stopAudition() {
        handler.removeCallbacks(noteOff);
        if (auditionChannel >= 0) {
            synth.audition(auditionChannel, false);
            auditionChannel = -1;
        }
    }

    @Override void releaseKeys() { stopAudition(); }
}
