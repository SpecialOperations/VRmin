#pragma once

#include <algorithm>
#include <array>

// Render-thread state. Wire values 1/2 reserve L3/R3, 3/4 use Grip + X/A.
struct SpaceDrag {
    using Position = std::array<float, 3>;
    Position offset{};
    int mode = 0;

    static int hand(int binding) {
        return binding >= 1 && binding <= 4 ? (binding - 1) % 2 : -1;
    }

    // Consume each part of a chord until its own release, even after changing modes.
    struct Capture {
        bool face = false, grip = false;
        void release(bool down, float squeeze) {
            if (!down) face = false;
            if (squeeze < 0.3f) grip = false;
        }
    } capture[2];

    bool usesX() const { return capture[0].face || (mode == 3 && gripHeld); }

    // True only on a successful double-tap reset, for haptic feedback.
    bool update(int binding, bool reset, bool available, bool down, float squeeze,
                Position position, double now) {
        const int h = hand(binding);
        if (reset || h < 0) offset = {};
        if (mode != binding || reset || !available || h < 0) {
            mode = binding;
            dragging = gripHeld = false;
            lastTap = 0;
            // Never start from a control held across menu, tracking or binding changes.
            wasDown = !available || down;
            return false;
        }
        const bool pressed = down && !wasDown;
        wasDown = down;
        if (mode >= 3) {
            // Match panel-grab hysteresis. Grip must be held when X/A is pressed.
            gripHeld = gripHeld ? squeeze >= 0.3f : squeeze > 0.7f;
            if (!gripHeld) {
                dragging = false;
                lastTap = 0;
                return false;
            }
            if (pressed) capture[h] = {true, true};
        }

        if (pressed) {
            dragging = true;
            anchor = position;
            start = offset;
            pressAt = now;
            moved = false;
        } else if (dragging && down) {
            float dist2 = 0;
            for (int i = 0; i < 3; i++) {
                const float delta = position[i] - anchor[i];
                dist2 += delta * delta;
                offset[i] = std::clamp(start[i] - delta, -50.f, 50.f);
            }
            if (dist2 >= 0.04f * 0.04f) moved = true;
        } else if (dragging) {
            dragging = false;
            if (!moved && now - pressAt < 280) {
                if (lastTap > 0 && now - lastTap < 400) {
                    offset = {};
                    lastTap = 0;
                    return true;
                }
                lastTap = now;
            } else lastTap = 0;
        }
        return false;
    }

private:
    Position anchor{}, start{};
    bool dragging = false, gripHeld = false, wasDown = false, moved = false;
    double pressAt = 0, lastTap = 0;
};
