# Licenses and third-party notices

The original Android application code, shared Android code, and Android adaptations in this repository are available under the GNU General Public License, version 2 or (at your option) any later version (GPL-2.0-or-later). See [LICENSE](LICENSE). Upstream code, assets, build tools, and their notices retain their respective licenses.

## Synthesizer engines

| Component | Credits and pinned source | License |
| --- | --- | --- |
| Munt libmt32emu 2.7.2 | Dean Beeler, Jerome Fisher, Sergey V. Mikayev, and the Munt contributors. The MT-32 app builds and dynamically links [libmt32emu at `5ee078a`](https://github.com/munt/munt/tree/5ee078a761d35cdd3d27000b551c12d11df6a60b/mt32emu). See the [complete Munt credits](app/src/main/assets/licenses/munt/AUTHORS.txt). | LGPL-2.1-or-later ([LGPL text](app/src/main/assets/licenses/munt/COPYING.LESSER.txt), [accompanying GPL text](app/src/main/assets/licenses/munt/COPYING.txt)) |
| Nuked-SC55 | nukeykt and contributors, including John McMaster for the PCM chip decap. The SC-55 app builds [revision `0410d61`](https://github.com/nukeykt/Nuked-SC55/tree/0410d61474da6c013761625e2e27e4cf7643d2e0) with the [Android port](sc55/src/main/cpp/android-port.patch) and optional [PCM worker patch](sc55/src/main/cpp/pcm-worker.patch). The [LCD background](sc55/src/main/assets/sc55-lcd.data) is the upstream [`data/back.data`](https://github.com/nukeykt/Nuked-SC55/blob/0410d61474da6c013761625e2e27e4cf7643d2e0/data/back.data) from that revision. See the [upstream acknowledgments](https://github.com/nukeykt/Nuked-SC55/blob/0410d61474da6c013761625e2e27e4cf7643d2e0/README.md). | GPL-2.0-or-later ([pinned license text](sc55/src/main/assets/Nuked-SC55-LICENSE.txt)) |
| FluidSynth 2.6.3 | Peter Hanappe, Tom Moebert, and the FluidSynth contributors. SoundFont Module dynamically links the [upstream Android SDK](https://github.com/FluidSynth/fluidsynth/releases/tag/v2.6.3). See the [pinned source](https://github.com/FluidSynth/fluidsynth/tree/v2.6.3) and [complete FluidSynth credits](soundfont/src/main/assets/licenses/fluidsynth/AUTHORS). | LGPL-2.1-or-later ([license text](soundfont/src/main/assets/licenses/fluidsynth/LICENSE)) |

Thanks to Sterr1 for sharing the MCU/PCM threading approach in [Nuked-SC55 issue #8](https://github.com/nukeykt/Nuked-SC55/issues/8). Thanks to the [ScummVM team](https://www.scummvm.org/credits/) for their Android MT-32 implementation as a reference.

## Other native libraries and build tools

SoundFont Module ships shared libraries from FluidSynth's [pinned Android build configuration](https://github.com/FluidSynth/fluidsynth/blob/v2.6.3/.azure/azure-pipelines-android.yml). The app includes the following upstream notices.

| Library | Project and source | License |
| --- | --- | --- |
| libsndfile 1.2.2 | Erik de Castro Lopo and contributors ([source](https://github.com/libsndfile/libsndfile/tree/1.2.2)) | LGPL-2.1-or-later ([text](soundfont/src/main/assets/licenses/libsndfile/COPYING)) |
| Oboe 1.10.0 | Google and the Oboe contributors ([source](https://github.com/google/oboe/tree/1.10.0)) | Apache-2.0 ([text](soundfont/src/main/assets/licenses/oboe/LICENSE)) |
| libFLAC 1.4.3 | Josh Coalson and Xiph.Org ([source](https://github.com/xiph/flac/tree/1.4.3)) | BSD-3-Clause for the library ([text](soundfont/src/main/assets/licenses/flac/COPYING)) |
| libogg 1.3.6 | Xiph.Org ([source](https://github.com/xiph/ogg/tree/v1.3.6)) | BSD-3-Clause ([text](soundfont/src/main/assets/licenses/ogg/COPYING)) |
| libopus 1.5.2 | The Opus contributors ([source](https://github.com/xiph/opus/tree/v1.5.2)) | BSD-3-Clause ([text](soundfont/src/main/assets/licenses/opus/COPYING)) |
| libvorbis and libvorbisenc 1.3.7 | Xiph.Org ([source](https://github.com/xiph/vorbis/tree/v1.3.7)) | BSD-3-Clause ([text](soundfont/src/main/assets/licenses/vorbis/COPYING)) |
| Android NDK C++ runtime | LLVM contributors ([Android NDK source and releases](https://github.com/android/ndk), [libc++](https://github.com/llvm/llvm-project/tree/main/libcxx)) | Apache-2.0 with LLVM exceptions and legacy notices ([text](soundfont/src/main/assets/licenses/libcxx/LICENSE)) |

The Gradle wrapper scripts and JAR are from [Gradle](https://github.com/gradle/gradle/tree/v8.9.0) under Apache-2.0. The wrapper JAR includes its license in `META-INF/LICENSE`.

## Source and redistribution

The Gradle files, CMake files, patches, and pinned upstream links above identify the sources used to build the apps. For APK redistribution, include the applicable notices and make the corresponding source available for the exact build, including the sources and build scripts for the covered libraries. Allow recipients to rebuild and reinstall with modified LGPL libraries. The [GNU LGPL 2.1](https://www.gnu.org/licenses/old-licenses/lgpl-2.1.html) and the [FluidSynth licensing FAQ](https://www.fluidsynth.org/wiki/LicensingFAQ/) describe the library redistribution terms.

For a combined build governed by both the GPL and Apache 2.0, use the [GPL version 3](https://www.gnu.org/licenses/gpl-3.0.html) option for the GPL-covered code. Preserve the Apache and LGPL notices for the respective libraries. See the [Free Software Foundation’s compatibility guide](https://www.gnu.org/licenses/quick-guide-gplv3.html).

For development with a modified library, point CMake at a compatible local libmt32emu source tree or FluidSynth Android SDK using `FETCHCONTENT_SOURCE_DIR_MUNT` or `FETCHCONTENT_SOURCE_DIR_FLUID_ANDROID`, respectively. The [SoundFont Module build notes](soundfont/README.md) describe the SDK layout.

## Hardware names and test banks

The MT-32, SC-55, and Sound Canvas names identify the original Roland hardware. This project is independent of Roland and the upstream emulator teams.

Thanks to S. Christian Collins for [GeneralUser GS](https://www.schristiancollins.com/generaluser.php) and Maxime Abbey for [Arachno SoundFont](https://www.arachnosoft.com/main/soundfont.php). They were used for testing. The repository and APKs contain no firmware ROMs, SoundFont banks, or test MIDI files.
