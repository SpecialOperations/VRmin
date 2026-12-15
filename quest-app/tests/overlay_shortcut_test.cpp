// From quest-app: c++ -std=c++17 tests/overlay_shortcut_test.cpp -o /tmp/shortcut && /tmp/shortcut
#include "../app/src/main/cpp/overlay_shortcut.h"
#include <cassert>
#include <initializer_list>

int main() {
    using S = OverlayShortcut;
    for (int key : {S::Menu, S::X, S::Y}) {
        S s;
        assert(!s.update(key, false, 0));
        assert(!s.update(key, true, 20));
        assert(!s.update(key, false, 100));
        assert(s.tapped);
        s.pending = {42, 11, .3f, .1f};
        assert(!s.update(key, true, 210));
        assert(s.takeClick(270).id == -1);
        assert(s.update(key, false, 270));
        assert(!s.tapped && s.takeClick(900).id == -1);
        // Third tap starts a new sequence. One delayed mouse click at most.
        assert(!s.update(key, true, 960));
        assert(!s.update(key, false, 980));
        s.pending = {66, 21, .5f, .2f};
        assert(s.takeClick(1429).id == -1);
        auto click = s.takeClick(1430);
        assert(click.id == 66 && click.action == 21 && click.u == .5f);
        assert(s.takeClick(1431).id == -1);
        assert(!s.update(key, true, 1500));
        assert(s.held(1850));
        assert(!s.update(key, false, 2200)); // long Menu or mouse drag
        assert(!s.tapped);
        assert(!s.update(key, true, 2300));
        assert(!s.update(key, false, 2330));
        s.pending = {11, 21, .5f, .5f};
        // Switching to WatchOnly also models focus loss, Grip + X and Quick Settings.
        assert(!s.update(S::WatchOnly, true, 2350));
        assert(!s.update(S::WatchOnly, false, 2380));
        assert(!s.update(key, true, 2400));
        assert(!s.update(key, false, 2450));
        assert(!s.tapped && s.takeClick(3000).id == -1);
    }
    S s;
    for (int t = 0; t < 500; t += 50) assert(!s.update(S::WatchOnly, t % 100 == 0, t));
    assert(!s.update(S::X, false, 500));
    assert(!s.update(S::X, true, 510));
    assert(!s.update(S::X, false, 530));
    assert(!s.update(S::Y, false, 570));
    assert(!s.update(S::Y, true, 600));
    assert(!s.update(S::Y, false, 650));
    assert(!s.update(S::Y, true, 1050));
    assert(!s.update(S::Y, false, 1100)); // release-to-release interval must be under 450 ms
}
