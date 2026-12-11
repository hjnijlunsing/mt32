#include <jni.h>
#include <array>
#include <cstdint>
#include <cstdio>
#include <string>
#include <vector>
#include <fluidsynth.h>

namespace {
struct Engine {
    fluid_settings_t *settings = new_fluid_settings();
    fluid_synth_t *synth = nullptr;
    int font = FLUID_FAILED;

    ~Engine() {
        if (synth) delete_fluid_synth(synth);
        if (settings) delete_fluid_settings(settings);
    }
};

Engine &engine(jlong handle) { return *reinterpret_cast<Engine *>(handle); }

jstring presetName(JNIEnv *env, fluid_preset_t *preset) {
    // SF2 preset names are fixed-width, single-byte fields.
    const char *name = preset ? fluid_preset_get_name(preset) : nullptr;
    jchar characters[20];
    int length = 0;
    while (name && length < 20 && name[length]) {
        unsigned char value = name[length];
        characters[length++] = value < 32 ? ' ' : value;
    }
    return env->NewString(characters, length);
}
}

extern "C" JNIEXPORT jlong JNICALL
Java_org_mt32_android_Synth_open(JNIEnv *env, jclass, jstring filename, jint rate) {
    auto *next = new Engine;
    if (next->settings) {
        fluid_settings_setnum(next->settings, "synth.sample-rate", rate);
        fluid_settings_setnum(next->settings, "synth.gain", 0.6);
        fluid_settings_setint(next->settings, "synth.polyphony", 128);
        fluid_settings_setstr(next->settings, "synth.midi-bank-select", "gs");
        next->synth = new_fluid_synth(next->settings);
        const char *path = env->GetStringUTFChars(filename, nullptr);
        if (next->synth && path) next->font = fluid_synth_sfload(next->synth, path, 1);
        if (path) env->ReleaseStringUTFChars(filename, path);
        if (next->font != FLUID_FAILED) return reinterpret_cast<jlong>(next);
    }
    delete next;
    return 0;
}

extern "C" JNIEXPORT void JNICALL
Java_org_mt32_android_Synth_close(JNIEnv *, jclass, jlong handle) {
    delete &engine(handle);
}

extern "C" JNIEXPORT void JNICALL
Java_org_mt32_android_Synth_render(JNIEnv *env, jclass, jlong handle, jshortArray output) {
    std::array<jshort, 256> samples = {};
    jsize count = env->GetArrayLength(output);
    if (count < 2 || count % 2 != 0 || count > static_cast<jsize>(samples.size())) return;
    fluid_synth_write_s16(engine(handle).synth, count / 2,
                         samples.data(), 0, 2, samples.data(), 1, 2);
    env->SetShortArrayRegion(output, 0, count, samples.data());
}

extern "C" JNIEXPORT void JNICALL
Java_org_mt32_android_Synth_message(JNIEnv *, jclass, jlong handle, jint status, jint a, jint b) {
    auto *synth = engine(handle).synth;
    int channel = status & 15;
    switch (status & 0xf0) {
        case 0x80: fluid_synth_noteoff(synth, channel, a); break;
        case 0x90:
            if (b) fluid_synth_noteon(synth, channel, a, b);
            else fluid_synth_noteoff(synth, channel, a);
            break;
        case 0xa0: fluid_synth_key_pressure(synth, channel, a, b); break;
        case 0xb0: fluid_synth_cc(synth, channel, a, b); break;
        case 0xc0: fluid_synth_program_change(synth, channel, a); break;
        case 0xd0: fluid_synth_channel_pressure(synth, channel, a); break;
        case 0xe0: fluid_synth_pitch_bend(synth, channel, a | (b << 7)); break;
    }
}

extern "C" JNIEXPORT void JNICALL
Java_org_mt32_android_Synth_sysex(JNIEnv *env, jclass, jlong handle, jbyteArray message, jint length) {
    if (length < 3) return;
    auto *bytes = env->GetByteArrayElements(message, nullptr);
    if (!bytes) return;
    // FluidSynth takes the body without the F0 and F7 framing bytes.
    fluid_synth_sysex(engine(handle).synth, reinterpret_cast<const char *>(bytes + 1), length - 2,
                     nullptr, nullptr, nullptr, 0);
    env->ReleaseByteArrayElements(message, bytes, JNI_ABORT);
}

extern "C" JNIEXPORT jboolean JNICALL
Java_org_mt32_android_Synth_select(JNIEnv *, jclass, jlong handle, jint channel, jint bank, jint program) {
    auto &state = engine(handle);
    return fluid_synth_program_select(state.synth, channel, state.font, bank, program) == FLUID_OK;
}

extern "C" JNIEXPORT void JNICALL
Java_org_mt32_android_Synth_panic(JNIEnv *, jclass, jlong handle) {
    for (int channel = 0; channel < 16; ++channel) {
        fluid_synth_cc(engine(handle).synth, channel, 64, 0);
        fluid_synth_all_sounds_off(engine(handle).synth, channel);
    }
}

extern "C" JNIEXPORT jstring JNICALL
Java_org_mt32_android_Synth_instrument(JNIEnv *env, jclass, jlong handle, jint channel) {
    return presetName(env, fluid_synth_get_channel_preset(engine(handle).synth, channel));
}

extern "C" JNIEXPORT jobjectArray JNICALL
Java_org_mt32_android_Synth_presets(JNIEnv *env, jclass, jlong handle) {
    auto &state = engine(handle);
    auto *font = fluid_synth_get_sfont_by_id(state.synth, state.font);
    auto string = env->FindClass("java/lang/String");
    if (!string || !font) return nullptr;

    fluid_sfont_iteration_start(font);
    int count = 0;
    while (fluid_sfont_iteration_next(font)) ++count;
    auto result = env->NewObjectArray(count * 3, string, nullptr);
    if (!result) return nullptr;

    fluid_sfont_iteration_start(font);
    for (int i = 0; i < count; ++i) {
        auto *preset = fluid_sfont_iteration_next(font);
        if (!preset) break;
        char value[24];
        std::snprintf(value, sizeof(value), "%d", fluid_preset_get_banknum(preset));
        auto bank = env->NewStringUTF(value);
        std::snprintf(value, sizeof(value), "%d", fluid_preset_get_num(preset));
        auto program = env->NewStringUTF(value);
        auto name = presetName(env, preset);
        env->SetObjectArrayElement(result, i * 3, bank);
        env->SetObjectArrayElement(result, i * 3 + 1, program);
        env->SetObjectArrayElement(result, i * 3 + 2, name);
        env->DeleteLocalRef(bank);
        env->DeleteLocalRef(program);
        env->DeleteLocalRef(name);
        if (env->ExceptionCheck()) return nullptr;
    }
    return result;
}
