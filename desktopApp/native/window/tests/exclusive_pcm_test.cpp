#include "../exclusive_pcm.h"
#include <cassert>

int main() {
    int attempts = 0;
    assert(!brio::choose_pcm(false, [&](brio::Pcm) { ++attempts; return false; }));
    assert(attempts == 5);
    assert(brio::choose_pcm(true, [](brio::Pcm p) { assert(p.floating); return true; }));
    for (auto pcm : {brio::Pcm{2,16,false}, brio::Pcm{3,24,false}, brio::Pcm{4,24,false}, brio::Pcm{4,32,false}}) {
        const int precision = std::min(24, pcm.bits);
        const int scale = 1 << (precision - 1);
        auto check = [&](int value) {
            const float sample = float(value) / scale;
            uint8_t bytes[4]{};
            brio::write_pcm(bytes, &sample, 1, 1.0f, pcm);
            uint32_t actual = 0;
            for (int b = 0; b < pcm.bytes; ++b) actual |= uint32_t(bytes[b]) << (8 * b);
            const auto mask = UINT32_MAX >> (32 - pcm.bytes * 8);
            assert(actual == ((uint32_t(value) << (pcm.bytes * 8 - precision)) & mask));
        };
        for (int value = -scale; value < scale; ++value) check(value);
        const float clips[] = {-2.f, 2.f};
        uint8_t samples[8]{};
        brio::write_pcm(samples, clips, 2, 1.f, pcm);
        assert(samples[pcm.bytes - 1] == 0x80 && samples[2 * pcm.bytes - 1] == 0x7f);
        brio::write_pcm(samples, clips, 2, 0.f, pcm);
        for (auto byte : samples) assert(byte == 0);
    }

    // DoP: every pair of payload bytes arrives as it was, under markers that never repeat.
    for (auto pcm : {brio::Pcm{3,24,false}, brio::Pcm{4,24,false}, brio::Pcm{4,32,false}}) {
        bool odd = false;
        const auto word = [&](const uint8_t* at) {
            uint32_t value = 0;
            for (int b = 0; b < pcm.bytes; ++b) value |= uint32_t(at[b]) << (8 * b);
            return value >> (pcm.bytes * 8 - 24);
        };
        const auto dop = [](uint32_t marker, uint32_t payload) {
            return float(int32_t((marker << 16 | payload) << 8) >> 8) / 8388608.0f;
        };
        uint8_t out[8]{};
        for (uint32_t payload = 0; payload <= 0xFFFF; ++payload) {
            // The same marker each time, as at a seam between two blocks.
            const float frame[] = {dop(0xFA, payload), dop(0xFA, payload ^ 0xFFFF)};
            const uint32_t marker = odd ? 0xFA0000 : 0x050000;
            brio::write_dop(out, frame, 1, false, pcm, odd);
            assert(word(out) == (marker | payload) && word(out + pcm.bytes) == (marker | (payload ^ 0xFFFF)));
        }
        const auto silent = [&](float left, float right, bool quiet) {
            const float frame[] = {left, right};
            const uint32_t marker = odd ? 0xFA0000 : 0x050000;
            brio::write_dop(out, frame, 1, quiet, pcm, odd);
            assert(word(out) == (marker | 0x6969) && word(out + pcm.bytes) == (marker | 0x6969));
        };
        silent(0.f, 0.f, false);
        silent(0.5f, -0.5f, false);                              // ordinary music
        silent(dop(0x05, 1), dop(0xFA, 1), false);               // markers that disagree
        silent(dop(0x05, 0x1234) * 0.5f, dop(0x05, 0x1234) * 0.5f, false);  // scaled
        silent(2.f, -2.f, false);
        silent(std::nanf(""), 0.f, false);
        silent(dop(0x05, 0x1234), dop(0x05, 0x1234), true);      // turned down
    }
    int asked = 0;
    assert(!brio::choose_dop([&](brio::Pcm p) { ++asked; assert(!p.floating && p.bits >= 24); return false; }));
    assert(asked == 3);
}
