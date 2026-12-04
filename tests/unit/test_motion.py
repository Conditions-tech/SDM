"""The list's animations (the owner's request, 2026-12-04): gliding bars and row glows."""

from sdm.ui.motion import GLOW_SECONDS, RowMotion


class Clock:
    def __init__(self):
        self.now = 100.0

    def __call__(self):
        return self.now


def test_a_bar_glides_to_its_value_and_stops(qapp):
    motion = RowMotion(clock=Clock())
    assert motion.progress(1, 10) == 10  # first sight: no animation
    assert motion.progress(1, 60) == 10 and motion.running  # then it glides
    previous = 10
    for _ in range(200):
        motion.tick()
        shown = motion.progress(1, 60)
        assert previous <= shown <= 60
        previous = shown
    assert shown == 60 and not motion.running
    assert motion.progress(1, 0) == 0  # started over: jumps back at once


def test_a_glow_rises_fades_and_ends(qapp):
    clock = Clock()
    motion = RowMotion(clock=clock)
    assert motion.glow_colour(5) is None
    motion.glow(5, "done")
    clock.now += 0.15
    strong = motion.glow_colour(5).alphaF()
    clock.now += 0.8
    assert 0 < motion.glow_colour(5).alphaF() < strong
    clock.now += GLOW_SECONDS
    assert motion.glow_colour(5) is None
    motion.tick()
    assert not motion.running


def test_animations_off_means_no_motion(qapp):
    motion = RowMotion(enabled=False, clock=Clock())
    motion.progress(1, 10)
    assert motion.progress(1, 90) == 90
    motion.glow(1, "new")
    assert motion.glow_colour(1) is None and not motion.running
