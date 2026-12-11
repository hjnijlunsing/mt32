# SC-55 for Android

This app is installed separately from MT-32. It runs the Nuked-SC55 hardware emulation core and uses the LCD rendered by that core. It supports the same Android USB host, USB peripheral, Bluetooth LE, Apple RTP-MIDI, and raw UDP inputs as the MT-32 app.

Build from the workspace root with `./gradlew :sc55:assembleDebug`. This requires the Android toolchain described in the workspace README and the `patch` utility. The debug APK is written to `sc55/build/outputs/apk/debug/sc55-debug.apk`.

To test the experimental PCM worker, build with `./gradlew :sc55:assembleDebug -Psc55ParallelPcm=true`. The worker runs batches of PCM ticks while the MCU continues on the audio thread. The MCU synchronizes with the worker before accessing PCM registers or handling a pending PCM interrupt. Android schedules the threads across available cores. The regular build uses the single-threaded core. In the Galaxy S26 Doom E1M1 test, the worker did little of the sustained playback work and the audio buffer grew larger.

Extract your own ROM dumps using the [Nuked-SC55 file naming conventions](https://github.com/nukeykt/Nuked-SC55/tree/0410d61474da6c013761625e2e27e4cf7643d2e0#install). Use one subfolder per firmware revision when file names overlap. Tap **Choose ROM folder** and select either the ROM set folder or its parent, then select a revision. The app recognizes complete SC-55, SC-55mkII, SC-55ST, and SC-155 sets by file names and sizes. The SC-55ST hardware has no LCD. ROM files are supplied by the user and stored privately after import.

Tap the LCD or **Full screen** to open the front panel without interrupting MIDI or audio. The SC-55 buttons go directly to the emulated switch matrix, including held and simultaneous presses. Use **Hide controls** for an LCD-only view and **Exit full screen** to return to setup. The volume slider controls app output and remembers its position.

The network listeners use UDP 5004–5005 for RTP-MIDI and UDP 5006 for raw MIDI, with Bonjour session name **SC-55**. Stop the network listener in one emulator before enabling it in the other, since both use the same ports.

The SC-55 Android port and corresponding source are available under GPL-2.0-or-later. The Android port patch and JNI bridge are under `src/main/cpp`. The build fetches the pinned [Nuked-SC55 source](https://github.com/nukeykt/Nuked-SC55/tree/0410d61474da6c013761625e2e27e4cf7643d2e0). The APK includes the upstream license.

See the [third-party notices](../THIRD_PARTY_NOTICES.md) for the pinned Nuked-SC55 credits and LCD background provenance.
