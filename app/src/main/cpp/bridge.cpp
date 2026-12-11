#include <jni.h>
#include <array>
#include <cstdint>
#include <mt32emu/mt32emu.h>

extern "C" JNIEXPORT jlong JNICALL
Java_org_mt32_android_Synth_open(JNIEnv *env, jclass, jstring control, jstring pcm, jint rate) {
    mt32emu_report_handler_i handler = {};
    auto synth = mt32emu_create_context(handler, nullptr);
    const char *controlFile = env->GetStringUTFChars(control, nullptr);
    const char *pcmFile = env->GetStringUTFChars(pcm, nullptr);
    bool loaded = controlFile && pcmFile &&
                  mt32emu_add_rom_file(synth, controlFile) == MT32EMU_RC_ADDED_CONTROL_ROM &&
                  mt32emu_add_rom_file(synth, pcmFile) == MT32EMU_RC_ADDED_PCM_ROM;
    if (controlFile) env->ReleaseStringUTFChars(control, controlFile);
    if (pcmFile) env->ReleaseStringUTFChars(pcm, pcmFile);
    if (loaded) {
        mt32emu_set_analog_output_mode(synth, mt32emu_get_best_analog_output_mode(rate));
        mt32emu_set_stereo_output_samplerate(synth, rate);
        if (mt32emu_open_synth(synth) == MT32EMU_RC_OK) return reinterpret_cast<jlong>(synth);
    }
    mt32emu_free_context(synth);
    return 0;
}

extern "C" JNIEXPORT void JNICALL
Java_org_mt32_android_Synth_close(JNIEnv *, jclass, jlong handle) {
    mt32emu_free_context(reinterpret_cast<mt32emu_context>(handle));
}

extern "C" JNIEXPORT void JNICALL
Java_org_mt32_android_Synth_render(JNIEnv *env, jclass, jlong handle, jshortArray output) {
    std::array<mt32emu_bit16s, 256> samples;
    jsize count = env->GetArrayLength(output);
    if (count > static_cast<jsize>(samples.size()) || count % 2 != 0) return;
    mt32emu_render_bit16s(reinterpret_cast<mt32emu_context>(handle), samples.data(), count / 2);
    env->SetShortArrayRegion(output, 0, count, samples.data());
}

extern "C" JNIEXPORT void JNICALL
Java_org_mt32_android_Synth_midi(JNIEnv *env, jclass, jlong handle, jbyteArray message, jint length) {
    jbyte *data = env->GetByteArrayElements(message, nullptr);
    if (!data) return;
    mt32emu_parse_stream(reinterpret_cast<mt32emu_context>(handle),
                         reinterpret_cast<const mt32emu_bit8u *>(data), length);
    env->ReleaseByteArrayElements(message, data, JNI_ABORT);
}

extern "C" JNIEXPORT jstring JNICALL
Java_org_mt32_android_Synth_display(JNIEnv *env, jclass, jlong handle) {
    char text[21] = {};
    const auto midiActive = mt32emu_get_display_state(
        reinterpret_cast<mt32emu_context>(handle), text, MT32EMU_BOOL_FALSE);
    jchar characters[21];
    for (int i = 0; i < 20; ++i) {
        auto value = static_cast<unsigned char>(text[i]);
        characters[i] = value == 0 ? ' ' : (value == 1 ? 0x2588 : value);
    }
    characters[20] = midiActive ? '1' : '0';
    return env->NewString(characters, 21);
}

extern "C" JNIEXPORT jobjectArray JNICALL
Java_org_mt32_android_Synth_identifyRom(JNIEnv *env, jclass, jstring filename) {
    const char *path = env->GetStringUTFChars(filename, nullptr);
    if (!path) return nullptr;

    mt32emu_rom_info info = {};
    auto synth = mt32emu_create_context({}, nullptr);
    const auto result = mt32emu_add_rom_file(synth, path);
    env->ReleaseStringUTFChars(filename, path);
    mt32emu_get_rom_info(synth, &info);

    jobjectArray identified = nullptr;
    if (result == MT32EMU_RC_ADDED_CONTROL_ROM || result == MT32EMU_RC_ADDED_PCM_ROM) {
        const bool control = result == MT32EMU_RC_ADDED_CONTROL_ROM;
        jclass stringClass = env->FindClass("java/lang/String");
        identified = env->NewObjectArray(2, stringClass, nullptr);
        if (identified) {
            env->SetObjectArrayElement(identified, 0,
                env->NewStringUTF(control ? info.control_rom_id : info.pcm_rom_id));
            env->SetObjectArrayElement(identified, 1,
                env->NewStringUTF(control ? info.control_rom_description : info.pcm_rom_description));
        }
    }
    mt32emu_free_context(synth);
    return identified;
}

extern "C" JNIEXPORT jint JNICALL
Java_org_mt32_android_Synth_readParameter(JNIEnv *, jclass, jlong handle, jint address) {
    mt32emu_bit8u value = 0;
    mt32emu_read_memory(reinterpret_cast<mt32emu_context>(handle), address, 1, &value);
    return value;
}

extern "C" JNIEXPORT void JNICALL
Java_org_mt32_android_Synth_writeParameters(JNIEnv *env, jclass, jlong handle, jint address,
                                            jbyteArray values) {
    // Munt reads linear memory offsets and accepts three 7-bit address bytes for writes.
    std::array<mt32emu_bit8u, 11> message = {};
    jsize count = env->GetArrayLength(values);
    if (count < 1 || count > 8) return;
    message[0] = (address >> 14) & 127;
    message[1] = (address >> 7) & 127;
    message[2] = address & 127;
    env->GetByteArrayRegion(values, 0, count, reinterpret_cast<jbyte *>(message.data() + 3));
    if (env->ExceptionCheck()) return;
    mt32emu_write_sysex(reinterpret_cast<mt32emu_context>(handle), 0x10, message.data(), count + 3);
}

extern "C" JNIEXPORT jstring JNICALL
Java_org_mt32_android_Synth_soundName(JNIEnv *env, jclass, jlong handle, jint group, jint number) {
    char name[11] = {};
    if (!mt32emu_get_sound_name(reinterpret_cast<mt32emu_context>(handle), name, group, number)) {
        return env->NewStringUTF("");
    }
    jchar characters[10];
    int length = 0;
    while (length < 10 && name[length]) {
        auto value = static_cast<unsigned char>(name[length]);
        characters[length++] = value < 32 ? ' ' : value;
    }
    return env->NewString(characters, length);
}

extern "C" JNIEXPORT void JNICALL
Java_org_mt32_android_Synth_mainDisplay(JNIEnv *, jclass, jlong handle) {
    mt32emu_set_main_display_mode(reinterpret_cast<mt32emu_context>(handle));
}
