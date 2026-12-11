# SoundFont Module for Android

SoundFont Module is a standalone FluidSynth MIDI synthesizer for Android 7.0 and above. It installs alongside the MT-32 and SC-55 apps. The APK contains the synthesizer and its libraries. SoundFont banks are imported by the user.

## Build and install

Use the Android toolchain described in the workspace README. From the workspace root, run:

```sh
./gradlew :soundfont:assembleDebug
```

The APK is at `soundfont/build/outputs/apk/debug/soundfont-debug.apk`. CMake downloads and verifies the pinned FluidSynth 2.6.3 Android SDK. The app builds for ARM64, ARMv7, x86, and x86-64.

## Use

- Tap **Import SF2 file** or **Import SF2 folder**, then choose the bank to load. The app keeps imported banks in private storage and remembers the selection.
- Tap the display or **Full screen** to open the front panel. Select any of the 16 MIDI channels and browse the bank’s presets by name or bank/program number. Use **Audition** to play a brief note and **All sound off** to clear held notes. The master volume is remembered.
- The numbered bars show recent note activity on each MIDI channel. The L and R meters show the actual stereo output peaks. **Hide controls** leaves the display full-screen.

The app accepts USB MIDI host, Android USB MIDI gadget, Bluetooth LE MIDI, Apple RTP-MIDI on UDP 5004–5005, and raw MIDI on UDP 5006. The RTP-MIDI Bonjour name is **SoundFont Module**. These network ports are shared with the other modules when installed on the same phone.

The test banks were [GeneralUser GS](https://www.schristiancollins.com/generaluser.php) and [Arachno SoundFont](https://www.arachnosoft.com/main/download.php?id=soundfont-sf2). Neither bank is included in the repository or APK.

The app dynamically links the [FluidSynth Android 2.6.3 SDK](https://github.com/FluidSynth/fluidsynth/releases/tag/v2.6.3). The APK carries upstream license texts for FluidSynth and the native dependencies packaged with it. To rebuild with a compatible modified library, replace the pinned Android SDK with a locally built SDK of the same layout by setting the CMake cache variable `FETCHCONTENT_SOURCE_DIR_FLUID_ANDROID`.

See the [third-party notices](../THIRD_PARTY_NOTICES.md) for FluidSynth's contributor credits and exact versions, sources, and licenses of its bundled libraries.
