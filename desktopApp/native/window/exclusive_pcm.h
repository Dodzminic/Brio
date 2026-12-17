#pragma once

#include <algorithm>
#include <cmath>
#include <cstdint>

namespace brio {
struct Pcm {
    int bytes;
    int bits;
    bool floating;
};

// The engine supplies interleaved float. A 24-bit integer fits in its significand exactly.
// Drivers advertise both packed 24 and MSB-aligned 24 in a 32-bit container.
template<class Accept>
bool choose_pcm(bool prefer_float, Accept accept) {
    const Pcm floating{4, 32, true};
    if (prefer_float && accept(floating)) return true;
    for (auto pcm : {Pcm{4, 32, false}, Pcm{4, 24, false}, Pcm{3, 24, false}}) {
        if (accept(pcm)) return true;
    }
    if (!prefer_float && accept(floating)) return true;
    return accept(Pcm{2, 16, false});
}

inline void write_pcm(uint8_t* dst, const float* samples, size_t count, float gain, Pcm pcm) {
    const int64_t scale = int64_t{1} << (pcm.bits - 1);
    const auto shift = pcm.bytes * 8 - pcm.bits;
    for (size_t i = 0; i < count; ++i, dst += pcm.bytes) {
        const float value = std::clamp(samples[i] * gain, -1.0f, 1.0f);
        // Using the positive maximum as a multiplier would change even unity-gain samples.
        const auto sample = std::min<int64_t>(scale - 1, std::llround(value * double(scale)));
        const auto word = static_cast<uint32_t>(sample) << shift;
        for (int b = 0; b < pcm.bytes; ++b) dst[b] = static_cast<uint8_t>(word >> (8 * b));
    }
}
}
