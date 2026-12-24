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

// DSD over PCM: sixteen DSD bits a sample under a marker byte, which every frame swaps. Only a
// whole-number format can carry it, and never a 16-bit one, which has no room for the marker.
template<class Accept>
bool choose_dop(Accept accept) {
    for (auto pcm : {Pcm{4, 24, false}, Pcm{3, 24, false}, Pcm{4, 32, false}}) {
        if (accept(pcm)) return true;
    }
    return false;
}

constexpr uint32_t kDopSilence = 0x6969;

/**
 * Writes stereo DoP frames bit for bit. The marker is counted here, so it never breaks where two
 * blocks or songs meet. A frame that is not DoP (a fade, ordinary PCM, silence), and every frame
 * while [quiet], goes out as DSD silence: a DAC must never be handed anything else as DSD.
 */
inline void write_dop(uint8_t* dst, const float* samples, size_t frames, bool quiet, Pcm pcm, bool& odd) {
    const int shift = pcm.bytes * 8 - 24;
    for (size_t f = 0; f < frames; ++f, odd = !odd) {
        uint32_t words[2];
        bool valid = !quiet;
        for (int c = 0; c < 2; ++c) {
            const float value = samples[f * 2 + c];
            words[c] = value >= -1.0f && value < 1.0f
                ? static_cast<uint32_t>(static_cast<int32_t>(std::lrint(value * 8388608.0))) & 0xFFFFFF : 0;
            const uint32_t marker = words[c] >> 16;
            if (marker != 0x05 && marker != 0xFA) valid = false;
        }
        if ((words[0] ^ words[1]) >> 16) valid = false;
        const uint32_t marker = odd ? 0xFA0000u : 0x050000u;
        for (int c = 0; c < 2; ++c, dst += pcm.bytes) {
            const uint32_t word = (marker | (valid ? words[c] & 0xFFFF : kDopSilence)) << shift;
            for (int b = 0; b < pcm.bytes; ++b) dst[b] = static_cast<uint8_t>(word >> (8 * b));
        }
    }
}
}
