/*
 * Copyright (C) 2026 Spitify Authors (https://github.com/Gabribu/Spitify)
 *
 * SPDX-License-Identifier: GPL-3.0-only
 *
 * This file is part of Spitify.
 *
 * Spitify is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, version 3 of the License.
 *
 * Spitify is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE. See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with Spitify. If not, see <https://www.gnu.org/licenses/>.
 */

#pragma once

#include <array>
#include <atomic>
#include <cmath>
#include <cstddef>
#include <cstdint>

namespace lastwave::audio {

/**
 * 4-Stem Instrument Mixer for real-time level control of Drums, Vocals, Bass, Other.
 * This is a frequency-domain approximation using band-split filters.
 * For true stem separation, a neural network would be needed (too heavy for mobile).
 * This implementation uses crossover filters to approximate stem levels.
 */
class StemMixer final {
public:
    static constexpr std::size_t kStemCount = 4;
    enum StemIndex : std::size_t {
        kDrums = 0,
        kVocals = 1,
        kBass = 2,
        kOther = 3,
    };

    StemMixer() noexcept = default;
    ~StemMixer() = default;

    StemMixer(const StemMixer&) = delete;
    StemMixer& operator=(const StemMixer&) = delete;

    void configure(double sampleRate) noexcept;
    void reset() noexcept;

    // Level control: 0.0 = mute, 1.0 = unity, >1.0 = boost
    void setStemLevel(StemIndex stem, float level) noexcept;
    void setStemMute(StemIndex stem, bool mute) noexcept;
    void setStemSolo(StemIndex stem, bool solo) noexcept;
    void setSoloMode(bool enabled) noexcept { soloMode_.store(enabled, std::memory_order_release); }
    void resetAllStems() noexcept;

    [[nodiscard]] float getStemLevel(StemIndex stem) const noexcept {
        return targetLevels_[stem].load(std::memory_order_acquire);
    }
    [[nodiscard]] bool isStemMuted(StemIndex stem) const noexcept {
        return targetMutes_[stem].load(std::memory_order_acquire);
    }
    [[nodiscard]] bool isStemSoloed(StemIndex stem) const noexcept {
        return targetSolos_[stem].load(std::memory_order_acquire);
    }
    [[nodiscard]] bool isSoloModeActive() const noexcept {
        return soloMode_.load(std::memory_order_acquire);
    }

    // Main processing: applies stem level adjustments to interleaved stereo PCM
    void process(float* interleaved, std::int32_t frameCount, std::int32_t channelCount = 2) noexcept;

private:
    // 4-band crossover filter for approximate stem separation
    struct CrossoverFilter final {
        // Bass band: 20-200 Hz
        struct Biquad {
            double b0{1.0}, b1{0.0}, b2{0.0}, a1{0.0}, a2{0.0};
            std::array<double, 2> z1{}, z2{};
            static Biquad highPass(double sr, double fc, double q) noexcept;
            static Biquad lowPass(double sr, double fc, double q) noexcept;
            inline float tick(float input, std::size_t ch) noexcept {
                const double v = input;
                const double out = b0 * v + z1[ch];
                z1[ch] = b1 * v - a1 * out + z2[ch];
                z2[ch] = b2 * v - a2 * out;
                return static_cast<float>(out);
            }
            inline void clear() noexcept { z1.fill(0.0); z2.fill(0.0); }
        };
        Biquad bassLowPass_;    // Bass: lowpass @ 200 Hz
        Biquad bassHighPass_;   // Bass: highpass @ 20 Hz
        Biquad vocalLowPass_;   // Vocals: lowpass @ 2000 Hz
        Biquad vocalHighPass_;  // Vocals: highpass @ 200 Hz
        Biquad drumLowPass_;    // Drums: lowpass @ 8000 Hz
        Biquad drumHighPass_;   // Drums: highpass @ 2000 Hz
        Biquad otherHighPass_;  // Other: highpass @ 8000 Hz

        void configure(double sampleRate) noexcept;
        void clear() noexcept;
        // Split input into 4 bands
        void split(float input, float& bass, float& vocal, float& drum, float& other, std::size_t ch) noexcept;
    };

    double sampleRate_{48000.0};
    float rampPerFrame_{1.0F / 2400.0F}; // 50ms ramp at 48kHz

    std::array<std::atomic<float>, kStemCount> targetLevels_;
    std::array<float, kStemCount> currentLevels_;
    std::array<std::atomic<bool>, kStemCount> targetMutes_;
    std::array<std::atomic<bool>, kStemCount> targetSolos_;
    std::atomic<bool> soloMode_{false};

    CrossoverFilter crossover_;
    std::array<float, 4> scratch_{}; // bass, vocal, drum, other per channel
};

}  // namespace lastwave::audio