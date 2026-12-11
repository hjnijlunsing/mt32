#include <jni.h>
#include <array>
#include <string>
#include "android_core.h"
#include "mcu.h"
#include "output_resampler.h"

static OutputResampler resampler;

extern "C" JNIEXPORT jint JNICALL
Java_org_mt32_android_Synth_open(JNIEnv *env, jclass, jint model, jobjectArray files, jbyteArray background,
                                 jint outputRate) {
    std::array<std::string, 5> filenames;
    std::array<const char *, 5> paths;
    for (size_t i = 0; i < paths.size(); ++i) {
        auto filename = static_cast<jstring>(env->GetObjectArrayElement(files, i));
        const char *path = env->GetStringUTFChars(filename, nullptr);
        if (!path) return 0;
        filenames[i] = path;
        env->ReleaseStringUTFChars(filename, path);
        paths[i] = filenames[i].c_str();
    }
    auto *pixels = env->GetByteArrayElements(background, nullptr);
    if (!pixels) return 0;
    int rate = SC55_Open(model == 1 || model == 3, model == 3, model == 2, paths.data(),
                         reinterpret_cast<const uint8_t *>(pixels));
    env->ReleaseByteArrayElements(background, pixels, JNI_ABORT);
    if (rate > 0) resampler.reset(rate, outputRate);
    return rate;
}

extern "C" JNIEXPORT void JNICALL
Java_org_mt32_android_Synth_closeCore(JNIEnv *, jclass) {
#if SC55_PARALLEL_PCM
    SC55_Close();
#endif
}

extern "C" JNIEXPORT void JNICALL
Java_org_mt32_android_Synth_render(JNIEnv *env, jclass, jshortArray output) {
    std::array<jshort, 256> samples;
    jsize count = env->GetArrayLength(output);
    if (count <= 0 || count > static_cast<jsize>(samples.size()) || count % 2 != 0) return;
    resampler.render(samples.data(), count);
    env->SetShortArrayRegion(output, 0, count, samples.data());
}

extern "C" JNIEXPORT jboolean JNICALL
Java_org_mt32_android_Synth_midi(JNIEnv *env, jclass, jbyteArray input, jint length) {
    auto *bytes = env->GetByteArrayElements(input, nullptr);
    if (!bytes) return JNI_FALSE;
    bool accepted = SC55_PostMidi(reinterpret_cast<const uint8_t *>(bytes), length);
    env->ReleaseByteArrayElements(input, bytes, JNI_ABORT);
    return accepted;
}

extern "C" JNIEXPORT void JNICALL
Java_org_mt32_android_Synth_display(JNIEnv *env, jclass, jintArray output) {
    auto *pixels = env->GetIntArrayElements(output, nullptr);
    if (!pixels) return;
    SC55_Display(reinterpret_cast<uint32_t *>(pixels));
    env->ReleaseIntArrayElements(output, pixels, 0);
}

extern "C" JNIEXPORT void JNICALL
Java_org_mt32_android_Synth_setPanelKey(JNIEnv *, jclass, jint key, jboolean pressed) {
    constexpr unsigned switches[] = {
        MCU_BUTTON_POWER, MCU_BUTTON_INST_ALL, MCU_BUTTON_INST_MUTE,
        MCU_BUTTON_PART_L, MCU_BUTTON_PART_R, MCU_BUTTON_INST_L, MCU_BUTTON_INST_R,
        MCU_BUTTON_LEVEL_L, MCU_BUTTON_LEVEL_R, MCU_BUTTON_PAN_L, MCU_BUTTON_PAN_R,
        MCU_BUTTON_REVERB_L, MCU_BUTTON_REVERB_R, MCU_BUTTON_CHORUS_L, MCU_BUTTON_CHORUS_R,
        MCU_BUTTON_KEY_SHIFT_L, MCU_BUTTON_KEY_SHIFT_R, MCU_BUTTON_MIDI_CH_L, MCU_BUTTON_MIDI_CH_R
    };
    if (key < 0 || static_cast<size_t>(key) >= sizeof(switches) / sizeof(switches[0])) return;
    uint32_t mask = uint32_t(1) << switches[key];
    if (pressed) mcu_button_pressed |= mask;
    else mcu_button_pressed &= ~mask;
}

extern "C" JNIEXPORT void JNICALL
Java_org_mt32_android_Synth_clearPanelKeys(JNIEnv *, jclass) {
    mcu_button_pressed = 0;
}
