#pragma once
#include <array>
#include <cmath>
#include <cstdint>
#include <algorithm>

namespace dsgame {

struct StickSample {
    float x = 0.0f;              // normalized raw X: -1.0 .. +1.0
    float y = 0.0f;              // normalized raw Y: -1.0 .. +1.0 (up is negative)
    float radius = 0.0f;         // raw magnitude, clamped to 1.0
    float displayedX = 0.0f;     // deadzone-adjusted display value
    float displayedY = 0.0f;
    bool drift = false;
    bool outsideDeadzone = false;
};

class StickTracker {
public:
    static constexpr float kDriftThreshold = 0.03f;
    static constexpr float kDisplayDeadzone = 0.12f;
    static constexpr unsigned kSectorCount = 36;

    StickSample update(uint8_t rawX, uint8_t rawY) {
        // DS4 byte axes are centered approximately at 128.
        const float x = std::max(-1.0f, std::min(1.0f, (static_cast<float>(rawX) - 128.0f) / 127.0f));
        const float y = std::max(-1.0f, std::min(1.0f, (static_cast<float>(rawY) - 128.0f) / 127.0f));
        const float radius = std::min(1.0f, std::sqrt(x * x + y * y));

        sample_.x = x;
        sample_.y = y;
        sample_.radius = radius;
        sample_.drift = radius >= kDriftThreshold;
        sample_.outsideDeadzone = radius > kDisplayDeadzone;

        // The UI can show both raw position (to reveal drift) and this
        // deadzone-adjusted position. This does not write calibration data.
        if (radius <= kDisplayDeadzone) {
            sample_.displayedX = 0.0f;
            sample_.displayedY = 0.0f;
        } else {
            const float scaled = (radius - kDisplayDeadzone) / (1.0f - kDisplayDeadzone);
            sample_.displayedX = (sample_.x / radius) * scaled;
            sample_.displayedY = (sample_.y / radius) * scaled;
        }

        maxRadius_ = std::max(maxRadius_, radius);

        if (radius > kDisplayDeadzone) {
            float angle = std::atan2(y, x);
            if (angle < 0.0f) angle += 6.28318530718f;
            unsigned sector = static_cast<unsigned>(angle * (kSectorCount / 6.28318530718f));
            if (sector >= kSectorCount) sector = kSectorCount - 1;
            sectors_[sector] = true;
        }
        return sample_;
    }

    const StickSample& sample() const { return sample_; }
    float maxRadius() const { return maxRadius_; }

    unsigned coveredSectors() const {
        unsigned count = 0;
        for (bool covered : sectors_) if (covered) ++count;
        return count;
    }

    void resetSweep() {
        sectors_.fill(false);
        maxRadius_ = 0.0f;
    }

private:
    StickSample sample_{};
    float maxRadius_ = 0.0f;
    std::array<bool, kSectorCount> sectors_{};
};

} // namespace dsgame
