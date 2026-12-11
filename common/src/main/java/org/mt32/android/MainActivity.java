package org.mt32.android;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothManager;
import android.bluetooth.le.ScanCallback;
import android.bluetooth.le.ScanFilter;
import android.bluetooth.le.ScanResult;
import android.bluetooth.le.ScanSettings;
import android.bluetooth.le.BluetoothLeScanner;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.Typeface;
import android.media.midi.MidiDevice;
import android.media.midi.MidiDeviceInfo;
import android.media.midi.MidiManager;
import android.media.midi.MidiOutputPort;
import android.media.midi.MidiReceiver;
import android.net.Uri;
import android.net.nsd.NsdManager;
import android.net.nsd.NsdServiceInfo;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.ParcelUuid;
import android.provider.Settings;
import android.view.Gravity;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import java.io.Closeable;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class MainActivity extends Activity {
    private static final int ROM_FOLDER = 1;
    private static final int BLE_PERMISSION = 3;
    private static final ParcelUuid BLE_MIDI =
            ParcelUuid.fromString("03b80e5a-ede8-4b33-a751-6ce34ec4c700");

    private final Handler ui = new Handler(android.os.Looper.getMainLooper());
    private final Synth synth = new Synth();
    private LinearLayout panel;
    private LcdView lcd;
    private TextView midiStatus;
    private TextView midiLamp;
    private boolean midiLampActive;
    private TextView networkStatus;
    private Button folderButton;
    private Button revisionButton;
    private RomLibrary roms;
    private RomLibrary.Revision activeRevision;
    private List<RomLibrary.Revision> availableRevisions;
    private final ExecutorService romScanner = Executors.newSingleThreadExecutor();
    private MidiManager midi;
    private MidiDevice device;
    private MidiOutputPort output;
    private int connectionRequest;
    private NetworkMidi network;
    private NsdManager nsd;
    private NsdManager.RegistrationListener advertisement;
    private BluetoothLeScanner scanner;
    private ScanCallback scan;
    private String idle;
    private String modelName;

    private final Runnable refresh = new Runnable() {
        @Override public void run() {
            boolean midiActive = lcd.refresh(synth, idle);
            if (midiActive != midiLampActive) {
                midiLampActive = midiActive;
                midiLamp.setTextColor(midiActive ? 0xFFD8EC7E : 0xFF838574);
            }
            ui.postDelayed(this, 40);
        }
    };

    private final MidiManager.DeviceCallback devices = new MidiManager.DeviceCallback() {
        @Override public void onDeviceRemoved(MidiDeviceInfo info) {
            if (device != null && device.getInfo().getId() == info.getId()) disconnect();
        }
    };

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        idle = libraryPrompt();
        modelName = getApplicationInfo().loadLabel(getPackageManager()).toString();
        setVolumeControlStream(android.media.AudioManager.STREAM_MUSIC);
        midi = getSystemService(MidiManager.class);
        if (midi != null) midi.registerDeviceCallback(devices, ui);

        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        panel = new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setPadding(dp(20), dp(28), dp(20), dp(24));
        panel.setGravity(Gravity.TOP | Gravity.CENTER_HORIZONTAL);
        scroll.addView(panel);
        setContentView(scroll);

        TextView title = label(modelName, 37, 0xFFE7E5DF);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        lcd = new LcdView(this);
        label(lcd.subtitle(), 12, 0xFFAAA9A3).setLetterSpacing(0.13f);
        LinearLayout.LayoutParams screenSize =
                new LinearLayout.LayoutParams(-1, dp(lcd.heightDp()));
        screenSize.setMargins(0, dp(22), 0, dp(20));
        panel.addView(lcd, screenSize);

        midiLamp = label("●  MIDI MESSAGE", 11, 0xFF838574);
        midiLamp.setLetterSpacing(0.10f);

        folderButton = button(libraryButton(false), this::chooseRomFolder);
        addLibraryActions();
        revisionButton = button(selectionPrompt(), this::chooseRevision);
        button("Restart synthesizer", this::startSynth);
        button("USB / Android MIDI input", this::chooseAndroidMidi);
        button("Scan for Bluetooth MIDI", this::requestBle);
        midiStatus = label("No Android MIDI input connected", 14, 0xFFB8B8B4);
        networkStatus = label("Network MIDI is off", 14, 0xFFB8B8B4);
        Button networkButton = button("Start network MIDI", () -> toggleNetwork());
        networkButton.setTag("network");
        prepareSynth(synth);
        roms = new RomLibrary(this);
        availableRevisions = roms.revisions();
        activeRevision = roms.active();
        updateRomButtons();
        if (activeRevision != null) startSynth();
        else if (!availableRevisions.isEmpty()) idle = selectionPrompt();
        ui.post(refresh);
    }

    void prepareSynth(Synth synthesizer) {}

    final LcdView frontDisplay() { return lcd; }

    final Synth synthesizer() { return synth; }

    private int dp(int size) {
        return Math.round(size * getResources().getDisplayMetrics().density);
    }

    private TextView label(String text, int size, int color) {
        TextView view = new TextView(this);
        view.setText(text);
        view.setTextSize(size);
        view.setTextColor(color);
        view.setGravity(Gravity.CENTER);
        view.setPadding(0, dp(5), 0, dp(5));
        panel.addView(view, -1, -2);
        return view;
    }

    final Button button(String text, Runnable click) {
        Button view = new Button(this);
        view.setText(text);
        view.setAllCaps(false);
        view.setOnClickListener(v -> click.run());
        panel.addView(view, -1, -2);
        return view;
    }

    private void updateRomButtons() {
        folderButton.setText(libraryButton(!availableRevisions.isEmpty()));
        revisionButton.setText(activeRevision == null ? selectionPrompt() : activeRevision.label);
        revisionButton.setEnabled(!availableRevisions.isEmpty());
    }

    private void chooseRomFolder() {
        launchLibraryPicker(new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE));
    }

    void addLibraryActions() {}
    String libraryPrompt() { return "Select ROM folder"; }
    String libraryButton(boolean imported) { return imported ? "Change ROM folder" : "Choose ROM folder"; }
    String selectionPrompt() { return "Select revision"; }
    String selectionTitle() { return "Synthesizer revision"; }
    String importStatus() { return "Scanning ROM folder…"; }
    String importError() { return "Could not read the ROM folder"; }
    String missingLibrary() { return "Choose a ROM folder and select a revision first"; }
    String synthError() { return "ROM / audio error"; }

    final void launchLibraryPicker(Intent picker) {
        if (folderButton.isEnabled()) {
            startActivityForResult(picker.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION), ROM_FOLDER);
        }
    }

    @Override protected void onActivityResult(int request, int result, Intent data) {
        super.onActivityResult(request, result, data);
        if (request != ROM_FOLDER || result != RESULT_OK || data == null || data.getData() == null) return;
        Uri folder = data.getData();
        folderButton.setEnabled(false);
        folderButton.setText(importStatus());
        romScanner.execute(() -> {
            try {
                List<RomLibrary.Revision> revisions = roms.importFolder(folder);
                ui.post(() -> {
                    if (isDestroyed()) return;
                    availableRevisions = revisions;
                    roms.saveCatalog(revisions);
                    if (activeRevision == null) idle = selectionPrompt();
                    folderButton.setEnabled(true);
                    updateRomButtons();
                    chooseRevision();
                });
            } catch (IOException | IllegalArgumentException | SecurityException error) {
                ui.post(() -> {
                    if (isDestroyed()) return;
                    folderButton.setEnabled(true);
                    updateRomButtons();
                    notice(error instanceof IOException ? error.getMessage() : importError());
                });
            }
        });
    }

    private void chooseRevision() {
        String[] names = new String[availableRevisions.size()];
        int checked = -1;
        for (int i = 0; i < names.length; i++) {
            RomLibrary.Revision revision = availableRevisions.get(i);
            names[i] = revision.label;
            if (activeRevision != null && revision.id.equals(activeRevision.id)) checked = i;
        }
        List<RomLibrary.Revision> choices = availableRevisions;
        new AlertDialog.Builder(this).setTitle(selectionTitle())
                .setSingleChoiceItems(names, checked, (dialog, index) -> {
                    dialog.dismiss();
                    RomLibrary.Revision revision = choices.get(index);
                    if (startSynth(revision)) {
                        activeRevision = revision;
                        roms.select(revision);
                        updateRomButtons();
                    }
                })
                .setNegativeButton("Cancel", null).show();
    }

    private void startSynth() {
        if (activeRevision == null) {
            notice(missingLibrary());
            return;
        }
        startSynth(activeRevision);
    }

    private boolean startSynth(RomLibrary.Revision revision) {
        try {
            synth.start(revision);
            idle = "";
            return true;
        } catch (IOException error) {
            idle = synthError();
            notice(error.getMessage());
            return false;
        }
    }

    private void notice(String text) {
        new AlertDialog.Builder(this).setMessage(text).setPositiveButton("OK", null).show();
    }

    private void chooseAndroidMidi() {
        if (midi == null) {
            notice("This Android device does not expose a MIDI service");
            return;
        }
        ArrayList<String> labels = new ArrayList<>();
        ArrayList<Runnable> actions = new ArrayList<>();
        for (MidiDeviceInfo info : midi.getDevices()) {
            if (info.getType() == MidiDeviceInfo.TYPE_VIRTUAL) continue;
            String name = info.getProperties().getString(MidiDeviceInfo.PROPERTY_NAME, "MIDI device");
            for (MidiDeviceInfo.PortInfo port : info.getPorts()) {
                if (port.getType() != MidiDeviceInfo.PortInfo.TYPE_OUTPUT) continue;
                String label = name + " · " + (port.getPortNumber() + 1);
                labels.add(label);
                actions.add(() -> {
                    int request = ++connectionRequest;
                    midi.openDevice(info, opened -> connect(request, opened, port.getPortNumber(), label), ui);
                });
            }
        }
        labels.add("Android USB peripheral setup");
        actions.add(this::usbSetup);
        if (device != null) {
            labels.add("Disconnect");
            actions.add(this::disconnect);
        }
        new AlertDialog.Builder(this).setTitle("MIDI input")
                .setItems(labels.toArray(new String[0]), (dialog, index) -> actions.get(index).run()).show();
    }

    private void usbSetup() {
        new AlertDialog.Builder(this).setTitle("Android as USB MIDI")
                .setMessage("Connect Android to the computer with a data cable. In the Android USB notification, select MIDI under Use USB for. Then select the USB peripheral MIDI port here.")
                .setPositiveButton("OK", null)
                .setNeutralButton("Settings", (dialog, which) -> startActivity(new Intent(Settings.ACTION_SETTINGS)))
                .show();
    }

    private void connect(int request, MidiDevice opened, int port, String label) {
        if (request != connectionRequest || isDestroyed()) {
            closeQuietly(opened);
            return;
        }
        if (opened == null) {
            notice("Could not open the MIDI device");
            return;
        }
        MidiOutputPort next = opened.openOutputPort(port);
        if (next == null) {
            closeQuietly(opened);
            notice("Could not open the MIDI output port");
            return;
        }
        disconnect();
        MidiStream stream = new MidiStream(synth::accept);
        next.connect(new MidiReceiver() {
            @Override public void onSend(byte[] bytes, int offset, int count, long timestamp) {
                stream.receive(bytes, offset, count);
            }
        });
        device = opened;
        output = next;
        midiStatus.setText(label);
    }

    private void disconnect() {
        connectionRequest++;
        closeQuietly(output);
        closeQuietly(device);
        output = null;
        device = null;
        midiStatus.setText("No Android MIDI input connected");
    }

    private static void closeQuietly(Closeable closeable) {
        if (closeable == null) return;
        try { closeable.close(); }
        catch (IOException ignored) { }
    }

    private void requestBle() {
        if (midi == null) {
            notice("This Android device does not expose a MIDI service");
            return;
        }
        String[] permissions = Build.VERSION.SDK_INT >= 31
                ? new String[] { Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.BLUETOOTH_CONNECT }
                : new String[] { Manifest.permission.ACCESS_FINE_LOCATION };
        for (String permission : permissions) {
            if (checkSelfPermission(permission) != PackageManager.PERMISSION_GRANTED) {
                requestPermissions(permissions, BLE_PERMISSION);
                return;
            }
        }
        scanBle();
    }

    @Override public void onRequestPermissionsResult(int request, String[] permissions, int[] grants) {
        super.onRequestPermissionsResult(request, permissions, grants);
        if (request != BLE_PERMISSION || grants.length == 0) return;
        for (int grant : grants) if (grant != PackageManager.PERMISSION_GRANTED) return;
        scanBle();
    }

    private void scanBle() {
        BluetoothManager bluetooth = getSystemService(BluetoothManager.class);
        BluetoothAdapter adapter = bluetooth == null ? null : bluetooth.getAdapter();
        scanner = adapter == null ? null : adapter.getBluetoothLeScanner();
        if (scanner == null) {
            notice("Turn on Bluetooth to scan for BLE MIDI");
            return;
        }
        Map<String, BluetoothDevice> found = new LinkedHashMap<>();
        ArrayList<String> names = new ArrayList<>();
        ArrayList<BluetoothDevice> peripherals = new ArrayList<>();
        android.widget.ArrayAdapter<String> rows = new android.widget.ArrayAdapter<>(
                this, android.R.layout.simple_list_item_1, names);
        AlertDialog dialog = new AlertDialog.Builder(this).setTitle("Scanning for BLE MIDI")
                .setAdapter(rows, (window, index) -> {
                    int request = ++connectionRequest;
                    String name = names.get(index);
                    midi.openBluetoothDevice(peripherals.get(index), opened -> connect(request, opened, 0, name), ui);
                }).setNegativeButton("Cancel", null).create();
        dialog.setOnDismissListener(window -> stopScan());
        scan = new ScanCallback() {
            @Override public void onScanResult(int type, ScanResult result) {
                ui.post(() -> {
                    if (scan != this || !dialog.isShowing()) return;
                    BluetoothDevice peripheral = result.getDevice();
                    String address = peripheral.getAddress();
                    if (found.put(address, peripheral) != null) return;
                    String name = peripheral.getName();
                    peripherals.add(peripheral);
                    rows.add(name == null ? address : name + " · " + address);
                });
            }

            @Override public void onScanFailed(int code) {
                ui.post(() -> {
                    if (scan != this) return;
                    dialog.dismiss();
                    notice("Bluetooth scan failed (" + code + ")");
                });
            }
        };
        dialog.show();
        scanner.startScan(Collections.singletonList(new ScanFilter.Builder().setServiceUuid(BLE_MIDI).build()),
                new ScanSettings.Builder().setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY).build(), scan);
        ScanCallback current = scan;
        ui.postDelayed(() -> {
            if (scan != current) return;
            stopScan();
            dialog.setTitle(names.isEmpty() ? "No BLE MIDI devices found" : "Select BLE MIDI device");
        }, 12_000);
    }

    private void stopScan() {
        if (scanner != null && scan != null) scanner.stopScan(scan);
        scan = null;
    }

    private void toggleNetwork() {
        Button toggle = panel.findViewWithTag("network");
        if (network != null) {
            stopNetwork();
            networkStatus.setText("Network MIDI is off");
            toggle.setText("Start network MIDI");
            return;
        }
        try {
            network = new NetworkMidi(modelName, synth::accept);
        } catch (IOException error) {
            notice("Could not bind MIDI UDP ports 5004–5006");
            return;
        }
        networkStatus.setText("RTP-MIDI 5004–5005 · Raw UDP 5006");
        toggle.setText("Stop network MIDI");
        nsd = getSystemService(NsdManager.class);
        if (nsd == null) return;
        advertisement = new NsdManager.RegistrationListener() {
            @Override public void onServiceRegistered(NsdServiceInfo service) { }
            @Override public void onServiceUnregistered(NsdServiceInfo service) { }
            @Override public void onUnregistrationFailed(NsdServiceInfo service, int code) { }
            @Override public void onRegistrationFailed(NsdServiceInfo service, int code) {
                ui.post(() -> {
                    if (advertisement == this) {
                        advertisement = null;
                        networkStatus.setText("RTP-MIDI 5004–5005 (manual address) · Raw UDP 5006");
                    }
                });
            }
        };
        NsdServiceInfo service = new NsdServiceInfo();
        service.setServiceName(modelName);
        service.setServiceType("_apple-midi._udp.");
        service.setPort(NetworkMidi.RTP_PORT);
        nsd.registerService(service, NsdManager.PROTOCOL_DNS_SD, advertisement);
    }

    private void stopNetwork() {
        if (advertisement != null) {
            try { nsd.unregisterService(advertisement); }
            catch (IllegalArgumentException ignored) { }
            advertisement = null;
        }
        if (network != null) {
            network.close();
            network = null;
        }
    }

    @Override protected void onDestroy() {
        romScanner.shutdownNow();
        ui.removeCallbacksAndMessages(null);
        stopScan();
        stopNetwork();
        if (midi != null) midi.unregisterDeviceCallback(devices);
        disconnect();
        synth.close();
        super.onDestroy();
    }
}
