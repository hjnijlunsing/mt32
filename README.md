# MT-32 for Android

An Android MIDI synthesizer based on Munt's libmt32emu. The front panel uses Munt's 20-character display state and MIDI MESSAGE indicator, including patch names, part activity, and Roland SysEx display messages.

## Screenshots during MIDI playback

### MT-32

![MT-32 immersive front panel showing active parts and the part, sound, and volume controls](docs/screenshots/mt32.png)

### SC-55

![SC-55 immersive front panel showing the Sound Canvas LCD and hardware-style controls](docs/screenshots/sc55.png)

### SoundFont Module

![SoundFont Module immersive front panel showing GeneralUser GS, active MIDI channels, and stereo output meters](docs/screenshots/soundfont.png)

## Build

Use JDK 17, Android SDK Platform 35, SDK Build Tools 34.0.0, NDK 27.0.12077973, and CMake 3.22.1. The wrapper uses Gradle 8.9. Set `ANDROID_HOME` to the SDK path or open the project in Android Studio. CMake downloads the pinned libmt32emu 2.7.2 source during the first build.

```sh
./gradlew assembleDebug
```

The debug APK is written to `app/build/outputs/apk/debug/app-debug.apk` and runs on Android 6.0 or later.

## Use

Tap **Choose ROM folder** and select a folder containing your full control and PCM ROM dumps. Munt identifies each ROM by its contents. The revision menu lists the recognized firmware revisions with matching PCM ROMs in that folder, including compatible CM-32L variants. Tap the active revision to switch, or **Change ROM folder** to pick or rescan a folder.

The app keeps the recognized ROMs in private storage and remembers the active revision. Supply your own dumps. The project and APK contain no ROMs.

| MIDI input | Connection |
| --- | --- |
| Apple RTP-MIDI | Tap **Start network MIDI**, then connect the sender to the advertised **MT-32** Bonjour session or enter the phone's LAN address and UDP port 5004. The data port is 5005. |
| Raw MIDI over UDP | Send MIDI 1.0 bytes directly to the phone's LAN address and UDP port 5006. Keep the same source address and port for messages split across datagrams. |
| USB MIDI cable | Plug a class-compliant cable or instrument into the phone using a USB host or OTG adapter. Select its output under **USB / Android MIDI input**. |
| BLE MIDI | Tap **Scan for Bluetooth MIDI**, grant the requested permissions, and select the peripheral. |
| Android USB gadget | Connect the phone to the computer using a data cable and select **MIDI** in Android's USB notification. Select the peripheral MIDI port under **USB / Android MIDI input**. This depends on the phone's system USB configuration. |

Tap the LCD or **Full screen** to use the MT-32 front panel. The part selectors, Sound Group, Sound, and Volume buttons choose what the **Select / Volume** control edits. **Hide controls** leaves the LCD in immersive mode. MIDI stays connected when entering or leaving full screen.

The emulator runs in the activity. It accepts one Android MIDI port at a time alongside the network listeners. RTP-MIDI accepts one incoming Apple session and processes commands in arrival order. It drops duplicate or late sequence numbers and discards interrupted SysEx. Playback currently uses arrival timing and skips recovery journals.

[Munt project and license](https://github.com/munt/munt/tree/libmt32emu_2_7_2/mt32emu) · [Android MIDI documentation](https://source.android.com/docs/core/audio/midi) · [Apple network MIDI protocol](https://developer.apple.com/library/archive/documentation/Audio/Conceptual/MIDINetworkDriverProtocol/MIDI/MIDI.html)

## SC-55

The separate [SC-55 app](sc55/README.md) runs Nuked-SC55 with the same MIDI transports.

## SoundFont Module

The separate [SoundFont Module app](soundfont/README.md) uses FluidSynth with user-supplied SF2 banks and the same MIDI transports.

## Credits and licensing

The Android apps are possible thanks to the teams behind [Munt](https://github.com/munt/munt), [Nuked-SC55](https://github.com/nukeykt/Nuked-SC55), and [FluidSynth](https://github.com/FluidSynth/fluidsynth).

The original Android code is licensed under GPL-2.0-or-later. See [LICENSE](LICENSE) and [third-party notices](THIRD_PARTY_NOTICES.md) for individual credits, pinned dependency sources, and the licenses for upstream code, libraries, and assets.
