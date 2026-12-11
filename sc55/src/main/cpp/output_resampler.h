#pragma once

#include <algorithm>
#include <array>
#include <cmath>
#include <cstdint>
#include "android_core.h"

class OutputResampler {
    static constexpr int TAPS = 32;
    static constexpr int HALF = TAPS / 2;
    static constexpr int PHASES = 128;

    std::array<std::array<float, TAPS>, PHASES> coefficients{};
    std::array<std::array<short, 2>, TAPS> history{};
    int newest = TAPS - 1;
    int64_t phase = 0;
    int sourceRate = 0;
    int outputRate = 0;
    int framesNeeded = HALF + 1;

public:
    void reset(int source, int output) {
        sourceRate = source;
        outputRate = output;
        history = {};
        newest = TAPS - 1;
        phase = 0;
        framesNeeded = HALF + 1;
        if (source == output) return;

        constexpr double PI = 3.14159265358979323846;
        // Leave a transition band below the lower of the two Nyquist frequencies.
        const double cutoff = 0.90 * std::min(1.0, double(output) / source);
        for (int p = 0; p < PHASES; ++p) {
            double sum = 0;
            for (int tap = 0; tap < TAPS; ++tap) {
                double offset = tap - (HALF - 1) - double(p) / PHASES;
                double x = PI * cutoff * offset;
                double sinc = x == 0 ? 1 : std::sin(x) / x;
                double window = 0.5 + 0.5 * std::cos(PI * offset / HALF);
                coefficients[p][tap] = static_cast<float>(sinc * window);
                sum += coefficients[p][tap];
            }
            for (float &weight : coefficients[p]) weight /= sum;
        }
    }

    void render(short *output, int count) {
        if (sourceRate == outputRate) {
            SC55_Render(output, count);
            return;
        }

        for (int i = 0; i < count; i += 2) {
            consumeSourceFrames();
            const auto &weights = coefficients[phase * PHASES / outputRate];
            float left = 0;
            float right = 0;
            for (int tap = 0; tap < TAPS; ++tap) {
                const auto &frame = history[(newest + 1 + tap) % TAPS];
                left += frame[0] * weights[tap];
                right += frame[1] * weights[tap];
            }
            output[i] = sample(left);
            output[i + 1] = sample(right);

            // Keep the fractional source position exact across render calls.
            phase += sourceRate;
            framesNeeded = static_cast<int>(phase / outputRate);
            phase %= outputRate;
        }
    }

private:
    void consumeSourceFrames() {
        std::array<short, 2 * TAPS> input;
        while (framesNeeded > 0) {
            int frames = std::min(framesNeeded, TAPS);
            SC55_Render(input.data(), 2 * frames);
            for (int frame = 0; frame < frames; ++frame) {
                newest = (newest + 1) % TAPS;
                history[newest] = {input[2 * frame], input[2 * frame + 1]};
            }
            framesNeeded -= frames;
        }
    }

    static short sample(float value) {
        return static_cast<short>(std::lround(std::clamp(value, -32768.0f, 32767.0f)));
    }
};
