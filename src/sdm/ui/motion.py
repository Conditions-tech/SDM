"""Small animations for the download list (the owner's request, 2026-12-04: "cool animation
like the Android app"): progress bars that glide instead of jumping, and a soft glow over a
row that was just added (blue), finished (green) or failed (red).

Settings > General can turn them off. A timer runs only while something is moving.
"""

import math
import time
from collections.abc import Callable

from PySide6.QtCore import QEasingCurve, QObject, QPropertyAnimation, QTimer, Signal
from PySide6.QtGui import QColor

GLOW_SECONDS = 1.4
GLOW_COLOURS = {"new": "#3b82f6", "done": "#22c55e", "failed": "#ef4444"}
FRAME_MS = 33  # about 30 frames a second: half the work of 60, and still smooth
_EASE = 0.33  # the share of the remaining distance a bar covers each frame


def animations_wanted(preferences) -> bool:
    # Not tied to Windows' "Show animations" switch: it was off on the owner's PC (performance
    # settings), which would hide them for many users. Settings > General turns them off.
    return bool(getattr(preferences, "animations", True))


def fade_in(widget, ms: int = 220) -> None:
    """Fade a widget in from transparent (the details panel on a new selection)."""
    from PySide6.QtWidgets import QGraphicsOpacityEffect

    effect = QGraphicsOpacityEffect(widget)
    widget.setGraphicsEffect(effect)
    animation = QPropertyAnimation(effect, b"opacity", widget)
    animation.setDuration(ms)
    animation.setStartValue(0.0)
    animation.setEndValue(1.0)
    animation.setEasingCurve(QEasingCurve.Type.OutCubic)
    # Drop the effect at the end: it would keep re-rendering the panel off-screen.
    animation.finished.connect(lambda: widget.setGraphicsEffect(None))
    animation.start(QPropertyAnimation.DeletionPolicy.DeleteWhenStopped)


class RowMotion(QObject):
    """What the list should draw right now; `changed` asks it to repaint: the ids whose rows
    are moving, or None for the whole list."""

    changed = Signal(object)

    def __init__(self, parent=None, *, enabled: bool = True,
                 clock: Callable[[], float] = time.monotonic) -> None:  # fmt: skip
        super().__init__(parent)
        self.enabled = enabled
        self._clock = clock
        self._shown: dict[int, float] = {}  # the percent each bar shows
        self._target: dict[int, float] = {}
        self._glows: dict[int, tuple[float, str]] = {}  # start time, kind
        self.whole_rows: set[int] = set()  # moving because of a glow, not only the bar
        self._timer = QTimer(self)
        self._timer.setInterval(FRAME_MS)
        self._timer.timeout.connect(self.tick)

    def set_enabled(self, enabled: bool) -> None:
        self.enabled = enabled
        if not enabled:
            self._shown = dict(self._target)
            self._glows.clear()
            self._timer.stop()
            self.changed.emit(None)

    def progress(self, download_id: int, percent: float) -> float:
        """The percent to draw for a bar whose real value is `percent`."""
        self._target[download_id] = percent
        shown = self._shown.get(download_id)
        if not self.enabled or shown is None or percent < shown:  # new, or started over
            self._shown[download_id] = percent
            return percent
        if abs(percent - shown) > 0.05:
            self._run()
        return shown

    def glow(self, download_id: int, kind: str) -> None:
        if self.enabled and kind in GLOW_COLOURS:
            self._glows[download_id] = (self._clock(), kind)
            self._run()

    def glow_colour(self, download_id: int) -> QColor | None:
        """The row's glow now: a quick rise, then a slow fade; None when there is none."""
        glow = self._glows.get(download_id)
        if glow is None:
            return None
        age = (self._clock() - glow[0]) / GLOW_SECONDS
        if age >= 1:
            return None
        strength = math.sin(math.pi * min(age * 4, 1) / 2) * (1 - age) ** 2
        colour = QColor(GLOW_COLOURS[glow[1]])
        colour.setAlphaF(0.35 * strength)
        return colour

    def forget(self, download_id: int) -> None:
        for table in (self._shown, self._target, self._glows):
            table.pop(download_id, None)

    def tick(self) -> None:
        moving: set[int] = set()
        ended: set[int] = set()  # drawn once more, at rest
        for download_id, target in self._target.items():
            shown = self._shown.get(download_id, target)
            if abs(target - shown) <= 0.05:
                if shown != target:
                    self._shown[download_id] = target
                    ended.add(download_id)
                continue
            self._shown[download_id] = shown + (target - shown) * _EASE
            moving.add(download_id)
        now = self._clock()
        self.whole_rows = set(self._glows)
        for download_id, (start, _kind) in list(self._glows.items()):
            if now - start >= GLOW_SECONDS:
                del self._glows[download_id]
                ended.add(download_id)
            else:
                moving.add(download_id)
        self.changed.emit(moving | ended)
        if not moving:
            self._timer.stop()

    def _run(self) -> None:
        if not self._timer.isActive():
            self._timer.start()

    @property
    def running(self) -> bool:
        return self._timer.isActive()
