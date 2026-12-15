// From quest-app: c++ -std=c++17 tests/space_drag_test.cpp -o /tmp/space_drag_test && /tmp/space_drag_test
#include "../app/src/main/cpp/space_drag.h"
#include <cassert>

using Position = SpaceDrag::Position;

int main() {
    assert(SpaceDrag::hand(-1) == -1 && SpaceDrag::hand(0) == -1 && SpaceDrag::hand(5) == -1);
    for (int mode = 1; mode <= 4; ++mode) {
        SpaceDrag drag;
        const int h = SpaceDrag::hand(mode);
        assert(h == (mode == 1 || mode == 3 ? 0 : 1));
        const bool chord = mode >= 3;
        auto step = [&](double time, bool down, Position pos = {}, bool available = true) {
            if (chord) drag.capture[h].release(down, 1);
            return drag.update(mode, false, available, down, chord ? 1 : 0, pos, time);
        };
        step(0, false);
        step(10, true);
        assert(drag.capture[h].face == chord && drag.capture[h].grip == chord);
        assert(!drag.capture[1 - h].face && !drag.capture[1 - h].grip);
        assert(drag.usesX() == (mode == 3));
        step(20, true, {1, -2, 100});
        assert((drag.offset == Position{-1, 2, -50}));
        assert(!step(30, false));  // A quick drag is not a tap.
        assert(!drag.capture[h].face && drag.capture[h].grip == chord);
        step(50, true);
        assert(!step(60, false));
        step(100, true);
        assert(step(130, false));
        assert(drag.offset == Position{});

        // Losing focus or holding both sticks interrupts drag and clears pending taps.
        step(200, true);
        step(210, false);
        step(220, true);
        assert(!step(230, true, {}, false));
        step(240, true, {2, 0, 0});
        step(250, true, {4, 0, 0});
        assert(drag.offset == Position{});
        assert(!step(260, false));
        step(270, true);
        assert(!step(280, false));
        step(690, true);
        assert(!step(700, false));  // Too late for a double tap.
        step(710, true);
        assert(!step(1000, false)); // Long hold.
    }

    SpaceDrag drag;
    drag.update(3, false, true, false, 0, {}, 0);
    drag.update(3, false, true, true, 0, {}, 10);
    drag.update(3, false, true, true, 1, {}, 20);
    assert(!drag.capture[0].face && !drag.capture[0].grip); // X first belongs to the game.
    drag.update(3, false, true, false, 1, {}, 30);
    assert(drag.usesX() && !drag.capture[0].grip); // Grip alone passes through.
    drag.update(3, false, true, true, 1, {}, 40);
    drag.update(3, false, true, true, 0.5f, {1, 0, 0}, 50);
    assert(drag.offset[0] == -1);
    drag.capture[0].release(true, 0.2f);
    drag.update(3, false, true, true, 0.2f, {2, 0, 0}, 60);
    assert(drag.offset[0] == -1 && drag.usesX() && !drag.capture[0].grip);
    drag.update(4, false, true, true, 1, {}, 70);
    drag.update(4, false, true, true, 1, {1, 0, 0}, 80);
    assert(drag.offset[0] == -1 && !drag.capture[1].face); // No drag on mode switch.
    drag.capture[0].release(false, 0);
    assert(!drag.usesX());
    drag.update(4, true, true, true, 1, {}, 90);
    assert(drag.offset == Position{});
    drag.offset[1] = 3;
    drag.update(0, false, false, false, 0, {}, 100);
    assert(drag.offset == Position{});
}
