"""One-click setup of the video tools (M17, ADR-0025): the site-terms notice, what will be
fetched, and progress. The work runs on a background thread; results come back as signals."""

import threading
from pathlib import Path

from PySide6.QtCore import Signal
from PySide6.QtWidgets import (
    QDialog,
    QDialogButtonBox,
    QLabel,
    QProgressBar,
    QPushButton,
    QVBoxLayout,
    QWidget,
)

from sdm.core.errors import SDMError
from sdm.core.units import format_size
from sdm.engine.models import DownloadSettings
from sdm.media.tools import TOOLS, Tool, install_all, missing_tools
from sdm.media.ytdlp import TERMS_NOTICE

ABOUT_SIZE = "about 270 MB to download (470 MB on disk)"  # measured 2026-12-04


class ToolSetupDialog(QDialog):
    progress = Signal(str, int, object)  # tool, bytes so far, total (None: unknown)
    finished_setup = Signal(str)  # "" when done, else what went wrong

    def __init__(
        self,
        *,
        update: bool = False,
        folder: Path | None = None,
        proxy: str | None = None,
        parent: QWidget | None = None,
    ) -> None:
        super().__init__(parent)
        self._folder = folder
        self._proxy = proxy
        self._tools: list[Tool] = list(TOOLS) if update else missing_tools(folder)
        self.setWindowTitle("Update video tools" if update else "Set up video downloads")
        self.setMinimumWidth(500)
        names = "\n".join(f"  •  {t.label}" for t in self._tools)
        intro = QLabel(
            ("SDM will download the newest versions of:\n" if update else
             "To download videos and convert files, SDM needs three free tools. SDM will "
             "download them from their official pages and check each file:\n")
            + f"{names}\n\nIn all {ABOUT_SIZE}, once. They are kept in SDM's own folder."
        )  # fmt: skip
        intro.setWordWrap(True)
        terms = QLabel(TERMS_NOTICE)
        terms.setWordWrap(True)
        terms.setProperty("muted", True)
        self.status = QLabel("")
        self.status.setWordWrap(True)
        self.bar = QProgressBar()
        self.bar.hide()
        self.buttons = QDialogButtonBox(QDialogButtonBox.StandardButton.Cancel)
        self.start_button = QPushButton("Update" if update else "Set up")
        self.start_button.setDefault(True)
        self.buttons.addButton(self.start_button, QDialogButtonBox.ButtonRole.ActionRole)
        self.start_button.clicked.connect(self.start)
        self.buttons.rejected.connect(self.reject)
        layout = QVBoxLayout(self)
        layout.addWidget(intro)
        if not update:
            layout.addWidget(terms)
        layout.addWidget(self.bar)
        layout.addWidget(self.status)
        layout.addWidget(self.buttons)
        self.progress.connect(self._show_progress)
        self.finished_setup.connect(self._done)
        self._running = False

    def start(self) -> None:
        if self._running:
            return
        self._running = True
        self.start_button.setEnabled(False)
        self.buttons.button(QDialogButtonBox.StandardButton.Cancel).setEnabled(False)
        self.bar.show()
        self.status.setText("Starting…")
        threading.Thread(target=self._work, name="sdm-tool-setup", daemon=True).start()

    def _work(self) -> None:
        settings = DownloadSettings(proxy=self._proxy, max_attempts=3)
        try:
            install_all(
                self._tools,
                self._folder,
                settings=settings,
                on_status=lambda label, got, total: self.progress.emit(label, got, total),
            )
        except SDMError as exc:
            self.finished_setup.emit(str(exc))
        except OSError as exc:
            self.finished_setup.emit(f"SDM couldn't save the tools: {exc.strerror or exc}")
        else:
            self.finished_setup.emit("")

    def _show_progress(self, label: str, got: int, total) -> None:
        if total:
            self.bar.setRange(0, 1000)
            self.bar.setValue(min(1000, got * 1000 // total))
            self.status.setText(f"{label}: {format_size(got)} of {format_size(total)}")
        else:
            self.bar.setRange(0, 0)
            self.status.setText(f"{label}: {format_size(got)}")

    def _done(self, problem: str) -> None:
        self._running = False
        if not problem:
            self.accept()
            return
        self.bar.hide()
        self.status.setText(f"Setup didn't finish: {problem}")
        self.start_button.setText("Try again")
        self.start_button.setEnabled(True)
        self.buttons.button(QDialogButtonBox.StandardButton.Cancel).setEnabled(True)

    def reject(self) -> None:
        if not self._running:  # the download can't be stopped halfway
            super().reject()
