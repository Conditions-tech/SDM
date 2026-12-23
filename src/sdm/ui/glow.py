"""The moving colours behind the main window (the owner's request, 2026-12-23): big soft clouds
that drift slowly under see-through panels, like SDM for Android. Our own colours and drawing.

SDM draws everything on the processor, so this is built to cost little:

- The clouds are drawn at 1/8 size and stretched; soft shapes lose nothing.
- 12 pictures a second are enough for such a slow drift.
- They move only while the window is in use: not minimised, hidden or behind another window.
- The download list keeps a picture of its rows (DownloadTable), so its text isn't drawn anew.

Settings > General: "Same as Windows" holds the clouds still when Windows' own "Show
animations" is off; "On" always moves them; "Off" is the plain look.
"""

import ctypes
import math
import sys
import time
from collections.abc import Callable

from PySide6.QtCore import QCoreApplication, QEvent, QObject, QPointF, QTimer
from PySide6.QtGui import QColor, QImage, QPainter, QRadialGradient
from PySide6.QtWidgets import QWidget

GLOW_MODES = ("system", "on", "off")
GLOW_LABELS = {"system": "Same as Windows", "on": "On", "off": "Off"}

FRAME_MS = 83  # about 12 pictures a second
SPEED = 0.6
SHRINK = 8  # the clouds are drawn this many times smaller than the window
START = 4.0  # a moment at which all the colours are in view
STRENGTH = 0.85
CLOUDS = {
    True: ("#123bb8", "#7a2466", "#0b7388", "#4420a8"),
    False: ("#a9c2ff", "#ffc4dc", "#a8e4ee", "#d3c4ff"),
}
BACKGROUND = {True: "#0d0f16", False: "#f5f5fa"}
_FALL_OFF = ((0.0, 1.0), (0.35, 0.68), (0.7, 0.2), (1.0, 0.0))  # no visible edge
_REFRESH_ON = frozenset({
    QEvent.Type.Show, QEvent.Type.Hide, QEvent.Type.WindowStateChange,
    QEvent.Type.ActivationChange,
})  # fmt: skip


def windows_animations_on() -> bool:
    """Windows' own "Show animations" switch (True where it can't be read)."""
    if sys.platform != "win32":
        return True
    shown = ctypes.c_int(1)
    get_client_area_animation = 0x1042  # SPI_GETCLIENTAREAANIMATION
    if not ctypes.windll.user32.SystemParametersInfoW(
        get_client_area_animation, 0, ctypes.byref(shown), 0
    ):
        return True
    return bool(shown.value)


def draw_clouds(width: int, height: int, seconds: float, dark: bool) -> QImage:
    """The clouds at a moment in time, as a small picture for a window of this size."""
    w, h = max(2, width // SHRINK), max(2, height // SHRINK)
    image = QImage(w, h, QImage.Format.Format_RGB32)
    image.fill(QColor(BACKGROUND[dark]))
    painter = QPainter(image)
    for number, name in enumerate(CLOUDS[dark]):
        # Each cloud wanders over the whole window, and past its edges, on its own slow path.
        turn = number * 1.7
        x = 0.5 + 0.62 * math.sin(seconds * (0.31 + 0.07 * number) + turn)
        y = 0.5 + 0.58 * math.cos(seconds * (0.23 + 0.06 * number) + turn * 1.9)
        cloud = QRadialGradient(QPointF(w * x, h * y), 0.34 * (w + h))
        for place, share in _FALL_OFF:
            colour = QColor(name)
            colour.setAlphaF(STRENGTH * share)
            cloud.setColorAt(place, colour)
        painter.fillRect(image.rect(), cloud)
    painter.end()
    return image


class WindowGlow(QObject):
    """Moves and paints the clouds of one window. `prepare` runs before each new picture, so
    the window can get its own costly parts ready."""

    def __init__(self, window: QWidget, mode: str = "system", *,
                 prepare: Callable[[], None] = lambda: None,
                 system_moves: Callable[[], bool] = windows_animations_on,
                 clock: Callable[[], float] = time.monotonic) -> None:  # fmt: skip
        super().__init__(window)
        self._window = window
        self._prepare = prepare
        self._system_moves = system_moves
        self._clock = clock
        self._last = clock()
        self._picture: QImage | None = None
        self._drawn: tuple | None = None  # what the picture shows
        self.mode = mode
        self.seconds = START
        self.dark = False
        self.painting = False  # a new picture of the clouds; nothing else changed
        self._timer = QTimer(self)
        self._timer.setInterval(FRAME_MS)
        self._timer.timeout.connect(self.tick)
        window.installEventFilter(self)

    @property
    def shown(self) -> bool:
        return self.mode != "off"

    @property
    def running(self) -> bool:
        return self._timer.isActive()

    def set_mode(self, mode: str) -> None:
        self.mode = mode
        self.refresh()
        self._window.update()

    def should_move(self) -> bool:
        window = self._window
        if not (self.shown and window.isVisible() and window.isActiveWindow()):
            return False
        return not window.isMinimized() and (self.mode == "on" or self._system_moves())

    def refresh(self) -> None:
        """Start or pause, to match the window and the settings."""
        move = self.should_move()
        if move and not self.running:
            self._last = self._clock()
            self._timer.start()
        elif not move:
            self._timer.stop()

    def eventFilter(self, watched: QObject, event: QEvent) -> bool:
        if event.type() in _REFRESH_ON:
            # After the event: Qt updates isActiveWindow() and friends while handling it.
            QTimer.singleShot(0, self, self.refresh)
        return False

    def tick(self) -> None:
        now = self._clock()
        self.seconds += min(max(now - self._last, 0.0), 0.25) * SPEED
        self._last = now
        # Paint waiting changes first (a new row, a selection), so that during repaint() below
        # really nothing but the clouds is new and the list may use its kept picture.
        QCoreApplication.sendPostedEvents(self._window, QEvent.Type.UpdateRequest.value)
        self._prepare()
        self.painting = True
        try:
            self._window.repaint()
        finally:
            self.painting = False

    def paint(self, painter: QPainter) -> None:
        size = self._window.size()
        wanted = (size.width(), size.height(), self.seconds, self.dark)
        if self._picture is None or self._drawn != wanted:
            self._picture = draw_clouds(*wanted)
            self._drawn = wanted
        painter.setRenderHint(QPainter.RenderHint.SmoothPixmapTransform)
        painter.drawImage(self._window.rect(), self._picture)
