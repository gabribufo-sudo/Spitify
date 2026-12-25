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

#include "StemMixer.h"

#include <algorithm>

namespace lastwave::audio {
namespace {

constexpr double kPi = 3.1415926535897932384626433832795;

double safeFrequency(double sampleRate, double frequency) noexcept {
    return std::clamp(frequency, 1.0, sampleRate * 0.45);
}

}  // namespace

// Biquad implementations
StemMixer::CrossoverFilter::Biquad StemMixer::CrossoverFilter::Biquad::highPass(double sr, double fc, double q) noexcept {
    Biquad f;
    const double omega = 2.0 * kPi * safeFrequency(sr, fc) / sr;
    const double cosine = std::cos(omega);
    const double alpha = std::sin(omega) / (2.0 * std::max(q, 0.01));
    const double a0 = 1.0 + alpha;
    f.b0 = ((1.0 + cosine) * 0.5) / a0;
    f.b1 = -(1.0 + cosine) / a0;
    f.b2 = f.b0;
    f.a1 = (-2.0 * cosine) / a0;
    f.a2 = (1.0 - alpha) / a0;
    return f;
}

StemMixer::CrossoverFilter::Biquad StemMixer::CrossoverFilter::Biquad::lowPass(double sr, double fc, double q) noexcept {
    Biquad f;
    const double omega = 2.0 * kPi * safeFrequency(sr, fc) / sr;
    const double cosine = std::cos(omega);
    const double alpha = std::sin(omega) / (2.0 * std::max(q, 0.01));
    const double a0 = 1.0 + alpha;
    f.b0 = ((1.0 - cosine) * 0.5) / a0;
    f.b1 = (1.0 - cosine) / a0;
    f.b2 = f.b0;
    f.a1 = (-2.0 * cosine) / a0;
    f.a2 = (1.0 - alpha) / a0;
    return f;
}

void StemMixer::CrossoverFilter::configure(double sampleRate) noexcept {
    // Butterworth low-pass cascades used in subtractive complementary split
    // so (bass + vocal + drum + other) sums identically to the input at unity.
    const double q = 0.7071067811865476;
    bassLowPass_ = Biquad::lowPass(sampleRate, 200.0, q);
    bassHighPass_ = Biquad::highPass(sampleRate, 20.0, q);
    vocalLowPass_ = Biquad::lowPass(sampleRate, 2000.0, q);
    vocalHighPass_ = Biquad::highPass(sampleRate, 200.0, q);
    drumLowPass_ = Biquad::lowPass(sampleRate, 8000.0, q);
    drumHighPass_ = Biquad::highPass(sampleRate, 2000.0, q);
    otherHighPass_ = Biquad::highPass(sampleRate, 8000.0, q);
}

void StemMixer::CrossoverFilter::clear() noexcept {
    bassLowPass_.clear();
    bassHighPass_.clear();
    vocalLowPass_.clear();
    vocalHighPass_.clear();
    drumLowPass_.clear();
    drumHighPass_.clear();
    otherHighPass_.clear();
}

void StemMixer::CrossoverFilter::split(float input, float& bass, float& vocal, float& drum, float& other, std::size_t ch) noexcept {
    // Complementary subtractive split guarantees zero phase-cancellation notches
    // when all stems sit at 100%.
    bass = bassLowPass_.tick(input, ch);
    const float aboveBass = input - bass;

    vocal = vocalLowPass_.tick(aboveBass, ch);
    const float aboveVocal = aboveBass - vocal;

    drum = drumLowPass_.tick(aboveVocal, ch);
    other = aboveVocal - drum;
}

void StemMixer::configure(double sampleRate) noexcept {
    sampleRate_ = std::max(sampleRate, 8000.0);
    rampPerFrame_ = static_cast<float>(1.0 / (sampleRate_ * 0.050)); // 50ms ramp

    for (std::size_t i = 0; i < kStemCount; ++i) {
        targetLevels_[i].store(1.0F, std::memory_order_relaxed);
        currentLevels_[i] = 1.0F;
        targetMutes_[i].store(false, std::memory_order_relaxed);
        targetSolos_[i].store(false, std::memory_order_relaxed);
    }
    soloMode_.store(false, std::memory_order_relaxed);
    crossover_.configure(sampleRate_);
}

void StemMixer::reset() noexcept {
    crossover_.clear();
    for (std::size_t i = 0; i < kStemCount; ++i) {
        currentLevels_[i] = targetLevels_[i].load(std::memory_order_acquire);
    }
}

void StemMixer::setStemLevel(StemIndex stem, float level) noexcept {
    if (!std::isfinite(level)) level = 1.0F;
    targetLevels_[stem].store(std::clamp(level, 0.0F, 2.0F), std::memory_order_release);
}

void StemMixer::setStemMute(StemIndex stem, bool mute) noexcept {
    targetMutes_[stem].store(mute, std::memory_order_release);
}

void StemMixer::setStemSolo(StemIndex stem, bool solo) noexcept {
    targetSolos_[stem].store(solo, std::memory_order_release);
    if (solo) {
        soloMode_.store(true, std::memory_order_release);
    } else {
        // Check if any other stem is soloed
        bool anySolo = false;
        for (std::size_t i = 0; i < kStemCount; ++i) {
            if (i != static_cast<std::size_t>(stem) && targetSolos_[i].load(std::memory_order_acquire)) {
                anySolo = true;
                break;
            }
        }
        soloMode_.store(anySolo, std::memory_order_release);
    }
}

void StemMixer::resetAllStems() noexcept {
    for (std::size_t i = 0; i < kStemCount; ++i) {
        targetLevels_[i].store(1.0F, std::memory_order_release);
        targetMutes_[i].store(false, std::memory_order_release);
        targetSolos_[i].store(false, std::memory_order_release);
    }
    soloMode_.store(false, std::memory_order_release);
}

void StemMixer::process(float* interleaved, std::int32_t frameCount, std::int32_t channelCount) noexcept {
    if (interleaved == nullptr || frameCount <= 0 || (channelCount != 1 && channelCount != 2)) return;

    const bool soloActive = soloMode_.load(std::memory_order_acquire);

    for (std::int32_t frame = 0; frame < frameCount; ++frame) {
        // Smooth level changes
        for (std::size_t i = 0; i < kStemCount; ++i) {
            const float target = targetLevels_[i].load(std::memory_order_acquire);
            if (currentLevels_[i] < target) {
                currentLevels_[i] = std::min(target, currentLevels_[i] + rampPerFrame_);
            } else if (currentLevels_[i] > target) {
                currentLevels_[i] = std::max(target, currentLevels_[i] - rampPerFrame_);
            }
        }

        const std::size_t offset = static_cast<std::size_t>(frame) * static_cast<std::size_t>(channelCount);

        for (std::int32_t ch = 0; ch < channelCount; ++ch) {
            const float input = interleaved[offset + ch];

            // Split into frequency bands
            float bass = 0.0F, vocal = 0.0F, drum = 0.0F, other = 0.0F;
            crossover_.split(input, bass, vocal, drum, other, ch);

            // Apply mute/solo
            const float levels[4] = {
                soloActive ? (targetSolos_[kBass].load(std::memory_order_acquire) ? currentLevels_[kBass] : 0.0F)
                          : (targetMutes_[kBass].load(std::memory_order_acquire) ? 0.0F : currentLevels_[kBass]),
                soloActive ? (targetSolos_[kVocals].load(std::memory_order_acquire) ? currentLevels_[kVocals] : 0.0F)
                          : (targetMutes_[kVocals].load(std::memory_order_acquire) ? 0.0F : currentLevels_[kVocals]),
                soloActive ? (targetSolos_[kDrums].load(std::memory_order_acquire) ? currentLevels_[kDrums] : 0.0F)
                          : (targetMutes_[kDrums].load(std::memory_order_acquire) ? 0.0F : currentLevels_[kDrums]),
                soloActive ? (targetSolos_[kOther].load(std::memory_order_acquire) ? currentLevels_[kOther] : 0.0F)
                          : (targetMutes_[kOther].load(std::memory_order_acquire) ? 0.0F : currentLevels_[kOther]),
            };

            // Reconstruct output; guard against NaN/Inf so DSP never mutes playback.
            const float reconstructed = bass * levels[0] + vocal * levels[1] + drum * levels[2] + other * levels[3];
            interleaved[offset + ch] = std::isfinite(reconstructed)
                ? std::clamp(reconstructed, -1.0F, 1.0F)
                : input;
        }
    }
}

}  // namespace lastwave::audio