"""The moving colours behind the main window (the owner's request, 2026-12-23)."""

import pytest
from PySide6.QtCore import QEvent
from PySide6.QtGui import QColor, QImage, QPainter
from PySide6.QtWidgets import QApplication, QWidget

from sdm.ui.download_model import STATUS_COLOURS
from sdm.ui.glow import SPEED, WindowGlow, draw_clouds, windows_animations_on
from sdm.ui.theme import GLASS, GLASS_MUTED, alternate_glass, colors_for, glass


class Clock:
    now = 100.0

    def __call__(self):
        return self.now


class FakeWindow(QWidget):
    """A window whose state the test decides (off-screen Qt has no real focus)."""

    active, minimized = True, False

    def isActiveWindow(self):
        return self.active

    def isMinimized(self):
        return self.minimized


@pytest.fixture
def window(qtbot):
    window = FakeWindow()
    qtbot.addWidget(window)
    window.show()
    return window


def make(window, mode="on", **kwargs):
    glow = WindowGlow(window, mode, **kwargs)
    glow.refresh()
    return glow


def test_it_pauses_while_the_window_is_not_in_use(window, qtbot):
    glow = make(window)
    assert glow.running
    for attribute, value in (("active", False), ("minimized", True)):
        before = getattr(window, attribute)
        setattr(window, attribute, value)
        QApplication.sendEvent(window, QEvent(QEvent.Type.ActivationChange))
        qtbot.waitUntil(lambda: not glow.running)
        setattr(window, attribute, before)
        QApplication.sendEvent(window, QEvent(QEvent.Type.WindowStateChange))
        qtbot.waitUntil(lambda: glow.running)
    window.hide()
    qtbot.waitUntil(lambda: not glow.running)
    window.show()
    qtbot.waitUntil(lambda: glow.running)


def test_same_as_windows_follows_windows_and_on_does_not(window):
    windows = [False]
    glow = make(window, "system", system_moves=lambda: windows[0])
    assert glow.shown and not glow.running  # the colours are there, but stand still
    windows[0] = True
    glow.refresh()
    assert glow.running
    windows[0] = False
    glow.refresh()
    assert not glow.running
    glow.set_mode("on")
    assert glow.running
    glow.set_mode("off")
    assert not glow.shown and not glow.running
    assert isinstance(windows_animations_on(), bool)


def test_a_long_pause_does_not_make_the_clouds_jump(window):
    clock = Clock()
    glow = make(window, clock=clock)
    start = glow.seconds
    clock.now += 0.1
    glow.tick()
    assert glow.seconds == pytest.approx(start + 0.1 * SPEED)
    clock.now += 3600
    glow.tick()
    assert glow.seconds < start + 1


def test_the_clouds_move(qapp):
    assert draw_clouds(900, 500, 4, True) == draw_clouds(900, 500, 4, True)
    assert draw_clouds(900, 500, 4, True) != draw_clouds(900, 500, 6, True)


def _luminance(colour):
    parts = [
        c / 12.92 if c <= 0.04045 else ((c + 0.055) / 1.055) ** 2.4
        for c in (colour.redF(), colour.greenF(), colour.blueF())
    ]
    return 0.2126 * parts[0] + 0.7152 * parts[1] + 0.0722 * parts[2]


def _contrast(a, b):
    low, high = sorted((_luminance(a), _luminance(b)))
    return (high + 0.05) / (low + 0.05)


@pytest.mark.parametrize("dark", [False, True], ids=["light", "dark"])
def test_text_stays_readable_wherever_the_clouds_are(qapp, dark):
    """WCAG AA (4.5:1) for every text colour on every see-through part."""
    colours = colors_for(dark)
    quiet = {"sidebar", "panel", "rows"}  # where the grey text is
    sheets = {part: [glass(dark, part)] for part in GLASS}
    sheets["rows"] = [glass(dark, "panel"), alternate_glass(dark)]
    worst = {}
    for moment in range(0, 400, 9):
        clouds = draw_clouds(320, 200, moment, dark)
        for part, layers in sheets.items():
            image = QImage(clouds)
            painter = QPainter(image)
            for layer in layers:
                painter.fillRect(image.rect(), layer)
            painter.end()
            texts = [colours["text"]] + ([GLASS_MUTED[dark]] if part in quiet else [])
            texts += STATUS_COLOURS[dark].values() if part == "rows" else []
            for x in range(0, image.width(), 4):
                for y in range(0, image.height(), 4):
                    behind = image.pixelColor(x, y)
                    for text in texts:
                        ratio = _contrast(QColor(text), behind)
                        worst[part, text] = min(ratio, worst.get((part, text), 99))
    too_low = {key: round(ratio, 2) for key, ratio in worst.items() if ratio < 4.5}
    assert not too_low
