"""How much processor time does SDM's window use, idle and during a download?

    uv run python scripts/perf/measure_glow.py --glow on [--size 1100x640] [--seconds 6]
    uv run python scripts/perf/measure_glow.py --glow off

Opens a real SDM window on a temporary, made-up history (nothing is downloaded from the
internet; your own SDM isn't touched) and prints the share of one processor core. The
"download" is a made-up one whose progress changes 4 times a second, like the engine's.
It works on older versions of SDM too, which ignore --glow. `--shot FILE` saves a picture.
"""

import argparse
import ctypes
import shutil
import tempfile
import time
from ctypes import wintypes
from dataclasses import replace
from pathlib import Path

from PySide6.QtCore import QEventLoop, QTimer
from PySide6.QtWidgets import QApplication

from sdm.storage.database import DownloadStore
from sdm.ui.controller import DownloadController
from sdm.ui.main_window import MainWindow
from sdm.ui.theme import apply_theme

NAMES = ("holiday.mp4", "lecture-07.mp4", "setup.exe", "notes.pdf", "mix.mp3", "photos.zip",
         "thesis.docx", "talk.mp4", "slides.pptx", "data.zip", "song.mp3", "manual.pdf",
         )  # fmt: skip
SIZE = 6_200_000_000


def cycles() -> int:
    """Processor cycles this process has used. time.process_time() is counted in steps of about
    16 ms on Windows and misses most of a window's short bursts of work."""
    kernel32 = ctypes.windll.kernel32
    kernel32.GetCurrentProcess.restype = wintypes.HANDLE
    kernel32.QueryProcessCycleTime.argtypes = [wintypes.HANDLE, ctypes.POINTER(ctypes.c_uint64)]
    used = ctypes.c_uint64()
    if not kernel32.QueryProcessCycleTime(kernel32.GetCurrentProcess(), ctypes.byref(used)):
        raise ctypes.WinError()
    return used.value


def cycles_per_second() -> float:
    """What one fully busy core uses in a second."""
    start, before = time.perf_counter(), cycles()
    while time.perf_counter() - start < 0.5:
        pass
    return (cycles() - before) / (time.perf_counter() - start)


def main() -> None:
    parser = argparse.ArgumentParser(description=__doc__.splitlines()[0])
    parser.add_argument("--glow", choices=("on", "off"), default="on")
    parser.add_argument("--theme", choices=("dark", "light"), default="dark")
    parser.add_argument("--size", default="1100x640")
    parser.add_argument("--seconds", type=float, default=6)
    parser.add_argument("--shot")
    args = parser.parse_args()
    folder = Path(tempfile.mkdtemp(prefix="sdm-glow-"))
    core = cycles_per_second()
    app = QApplication([])
    store = DownloadStore(folder / "sdm.db")
    for name in NAMES:
        done = store.add(f"https://example.com/{name}", str(folder))
        store.mark_downloading(done.id)
        store.set_file_info(done.id, name, 50_000_000)
        store.mark_completed(
            done.id, path=str(folder / name), size=50_000_000, verified_complete=True
        )
    live = store.add("https://example.com/big.iso", str(folder))
    store.mark_downloading(live.id)
    store.set_file_info(live.id, "big.iso", SIZE)
    controller = DownloadController(store)  # not started: no network
    has_glow = hasattr(controller.preferences, "glow")
    if has_glow:
        controller.preferences = replace(controller.preferences, theme=args.theme, glow=args.glow)
        apply_theme(app, args.theme, glow=args.glow == "on")
    else:
        apply_theme(app, args.theme)
    window = MainWindow(controller, default_folder=folder)
    window.resize(*map(int, args.size.split("x")))
    window.show()
    window.raise_()
    window.activateWindow()
    window.select_id(live.id)

    def spend(seconds: float) -> float:
        loop = QEventLoop()
        QTimer.singleShot(int(seconds * 1000), loop.quit)
        cpu, start = cycles(), time.perf_counter()
        loop.exec()
        return 100 * (cycles() - cpu) / core / (time.perf_counter() - start)

    spend(1.5)
    pictures = [0]
    if has_glow:  # count what is really painted, so a stopped glow can't look cheap
        paint = window.glow.paint

        def counted(painter) -> None:
            pictures[0] += 1
            paint(painter)

        window.glow.paint = counted
    moving = has_glow and window.glow.running
    active = window.isActiveWindow()
    if moving is False and has_glow and args.glow == "on":  # another window has the focus
        window.isActiveWindow = lambda: True
        window.glow.refresh()
        moving = window.glow.running
    pictures[0] = 0
    idle = spend(args.seconds)
    idle_pictures = pictures[0] / args.seconds
    percent = [10.0]

    def feed() -> None:
        percent[0] = (percent[0] + 0.4) % 100
        controller.model.set_live(live.id, int(SIZE * percent[0] / 100), SIZE, 11e6, 300.0, 8)

    timer = QTimer()
    timer.timeout.connect(feed)
    timer.start(250)
    spend(0.5)
    busy = spend(args.seconds)
    timer.stop()
    print(
        f"{app.platformName()} {args.size} {args.theme}: idle {idle:.1f}%, downloading "
        f"{busy:.1f}% of one core (glow {args.glow if has_glow else 'not in this version'}, "
        f"moving: {moving}, {idle_pictures:.0f} pictures/s idle, window in front: {active})",
        flush=True,
    )
    if args.shot:
        window.screen().grabWindow(window.winId()).save(args.shot)
    window.confirm_quit = lambda active: True
    window._quitting = True
    window.close()
    store.close()
    shutil.rmtree(folder, ignore_errors=True)


if __name__ == "__main__":
    main()
