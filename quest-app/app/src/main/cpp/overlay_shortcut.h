#pragma once

// Release-to-release double tap. Changing binding or losing focus must not
// complete a gesture that started in another context.
struct OverlayShortcut {
    enum Binding { Menu = 0, Y = 1, WatchOnly = 2, X = 3 };
    int binding = WatchOnly;
    double pressed = -1, first = -1;
    bool waitForRelease = false;
    static constexpr double tapMs = 340, pairMs = 450;

    // A single short tap on a desktop panel is a mouse click. Wait for
    // the second release before deciding, but allow sustained mouse drags.
    struct Click { int id = -1, action = 0; float u = 0, v = 0; };
    Click pending;
    bool tapped = false;

    bool held(double now) const { return pressed >= 0 && now - pressed >= tapMs; }

    Click takeClick(double now) {
        if (first < 0 || now - first < pairMs) return {};
        first = -1;
        Click result = pending;
        pending = {};
        return result;
    }

    bool update(int next, bool down, double now) {
        tapped = false;
        if (next != binding || next == WatchOnly) {
            binding = next;
            pending = {};
            pressed = first = -1;
            waitForRelease = down;
            return false;
        }
        if (waitForRelease) {
            waitForRelease = down;
            return false;
        }
        if (down) {
            if (pressed < 0) pressed = now;
            return false;
        }
        if (pressed < 0) return false;
        double duration = now - pressed;
        pressed = -1;
        if (duration >= (binding == Menu ? 360 : tapMs)) {
            pending = {};
            first = -1;
            return false;
        }
        if (first >= 0 && now - first < pairMs) {
            pending = {};
            first = -1;
            return true;
        }
        tapped = true;
        pending = {};
        first = now;
        return false;
    }
};
