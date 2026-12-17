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
}
