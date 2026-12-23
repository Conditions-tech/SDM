"""Widgets for the main window (M11): the list's progress bars and the details panel."""

from collections.abc import Callable
from datetime import datetime
from urllib.parse import urlsplit

from PySide6.QtCore import (
    QItemSelection,
    QItemSelectionModel,
    QModelIndex,
    QPoint,
    QRect,
    QSize,
    Qt,
    Signal,
)
from PySide6.QtGui import QColor, QPainter, QPixmap, QRegion
from PySide6.QtWidgets import (
    QApplication,
    QFormLayout,
    QFrame,
    QHBoxLayout,
    QLabel,
    QPushButton,
    QRubberBand,
    QStyle,
    QStyledItemDelegate,
    QStyleOptionProgressBar,
    QStyleOptionViewItem,
    QTableView,
    QVBoxLayout,
    QWidget,
)

from sdm.core.downloads import DownloadRecord, DownloadState
from sdm.core.units import format_duration, format_size, format_speed
from sdm.core.urls import redact_url
from sdm.ui.download_model import CHECKSUM_LABELS, ID_ROLE, PROGRESS_ROLE, STATE_LABELS


class GlowDelegate(QStyledItemDelegate):
    """Draws a row's short glow (motion.RowMotion) under its usual content."""

    def __init__(self, parent=None, motion=None) -> None:
        super().__init__(parent)
        self.motion = motion

    def paint(self, painter: QPainter, option: QStyleOptionViewItem, index: QModelIndex) -> None:
        self.paint_glow(painter, option, index)
        super().paint(painter, option, index)

    def paint_glow(self, painter: QPainter, option, index: QModelIndex) -> None:
        colour = self.motion.glow_colour(index.data(ID_ROLE)) if self.motion else None
        if colour is not None:
            painter.fillRect(option.rect, colour)


class ProgressDelegate(GlowDelegate):
    """Draws the Progress column as a bar that glides to its value; unknown sizes keep the
    plain text."""

    def paint(self, painter: QPainter, option: QStyleOptionViewItem, index: QModelIndex) -> None:
        percent = index.data(PROGRESS_ROLE)
        if percent is None:
            super().paint(painter, option, index)
            return
        if option.state & QStyle.StateFlag.State_Selected:
            painter.fillRect(option.rect, option.palette.highlight())
        self.paint_glow(painter, option, index)
        shown = self.motion.progress(index.data(ID_ROLE), percent) if self.motion else percent
        bar = QStyleOptionProgressBar()
        bar.rect = QRect(option.rect.adjusted(6, 6, -6, -6))
        bar.minimum, bar.maximum, bar.progress = 0, 1000, round(shown * 10)
        bar.text = f"{int(percent)}%"
        bar.textVisible = True
        bar.textAlignment = Qt.AlignmentFlag.AlignCenter
        bar.state = QStyle.StateFlag.State_Enabled | QStyle.StateFlag.State_Horizontal
        style = option.widget.style() if option.widget else QApplication.style()
        style.drawControl(QStyle.ControlElement.CE_ProgressBar, bar, painter, option.widget)


ALWAYS_SHOWN = frozenset({"File", "Address", "Folder", "Status"})


class DetailsPanel(QFrame):
    """Everything about the selected download, under the list."""

    show_in_folder = Signal()
    copy_address = Signal()

    FIELDS = ("File", "Address", "Folder", "Size", "Progress", "Speed", "Connections",
              "Status", "Checksum", "From the browser", "Added", "Finished")  # fmt: skip
    # M13: two columns side by side, so the panel leaves the list more room.
    LEFT = ("File", "Address", "Folder", "Status", "Checksum")

    def __init__(self, parent: QWidget | None = None) -> None:
        super().__init__(parent)
        self.setObjectName("details")
        self.title = QLabel("No download selected")
        self.title.setObjectName("detailsTitle")
        self.title.setTextFormat(Qt.TextFormat.PlainText)
        self.values: dict[str, QLabel] = {}
        self._forms: dict[str, QFormLayout] = {}
        columns = QHBoxLayout()
        columns.setSpacing(28)
        left, right = QFormLayout(), QFormLayout()
        for form in (left, right):
            form.setHorizontalSpacing(14)
            form.setVerticalSpacing(3)
        for name in self.FIELDS:
            value = QLabel("")
            value.setTextFormat(Qt.TextFormat.PlainText)  # names and addresses are never HTML
            value.setTextInteractionFlags(Qt.TextInteractionFlag.TextSelectableByMouse)
            value.setWordWrap(True)
            label = QLabel(name)
            label.setProperty("muted", True)
            form = left if name in self.LEFT else right
            form.addRow(label, value)
            self.values[name] = value
            self._forms[name] = form
        columns.addLayout(left, 3)
        columns.addLayout(right, 2)
        self.folder_button = QPushButton("Show in folder")
        self.folder_button.clicked.connect(self.show_in_folder)
        self.copy_button = QPushButton("Copy address")
        self.copy_button.clicked.connect(self.copy_address)
        buttons = QHBoxLayout()
        buttons.addWidget(self.folder_button)
        buttons.addWidget(self.copy_button)
        buttons.addStretch()
        layout = QVBoxLayout(self)
        layout.setContentsMargins(14, 10, 14, 10)
        layout.addWidget(self.title)
        layout.addLayout(columns)
        layout.addLayout(buttons)
        self.show_record(None)

    def show_record(
        self,
        record: DownloadRecord | None,
        *,
        speed: float | None = None,
        time_left: float | None = None,
        connections: int = 1,
        finished_file_ok: bool = False,
    ) -> None:
        if record is None:
            self.title.setText("No download selected")
            for value in self.values.values():
                value.setText("")
            self.folder_button.setEnabled(False)
            self.copy_button.setEnabled(False)
            return
        downloading = record.state == DownloadState.DOWNLOADING
        self.title.setText(record.file_name or redact_url(record.url))
        total, received = record.total_bytes, record.received_bytes
        progress = (
            f"{format_size(received)} of {format_size(total)}"
            if total is not None
            else format_size(received)
        )
        if downloading and time_left is not None:
            progress += f", {format_duration(time_left)} left"
        status = STATE_LABELS[record.state]
        if record.error:
            status += f": {record.error}"
        page = urlsplit(record.referrer).hostname if record.referrer else None
        browser = ", ".join(
            part
            for part in (
                f"page on {page}" if page else "",
                f"named {record.suggested_name}" if record.suggested_name else "",
            )
            if part
        )
        texts = {
            "File": record.path or record.file_name or "(not known yet)",
            # The query string may hold an access token: the panel shows the address without
            # it; Copy address copies the full address, which is the user's own.
            "Address": redact_url(record.url),
            "Folder": record.folder,
            "Size": format_size(total) if total is not None else "Unknown",
            "Progress": progress,
            "Speed": format_speed(speed) if downloading and speed is not None else "",
            "Connections": str(connections) if downloading else "",
            "Status": status,
            "Checksum": _checksum_text(record),
            "From the browser": browser or "No",
            "Added": _local(record.created_at),
            "Finished": _local(record.finished_at) if record.finished_at else "",
        }
        for name, text in texts.items():
            self.values[name].setText(text)
            # Rows with nothing to say (speed of a finished download...) are hidden.
            self._forms[name].setRowVisible(self.values[name], bool(text) or name in ALWAYS_SHOWN)
        self.folder_button.setEnabled(finished_file_ok)
        self.copy_button.setEnabled(True)


def _checksum_text(record: DownloadRecord) -> str:
    if not record.expected_sha256:
        return "Not checked"
    result = CHECKSUM_LABELS.get(record.checksum_state or "", "waiting for the download")
    return f"SHA-256 {record.expected_sha256[:16]}…: {result}"


def _local(iso_utc: str | None) -> str:
    if not iso_utc:
        return ""
    try:
        return datetime.fromisoformat(iso_utc).astimezone().strftime("%Y-%m-%d %H:%M")
    except ValueError:
        return ""


class DownloadTable(QTableView):
    """The download list, plus drag-to-select from empty space (the owner's report,
    2026-11-22): like File Explorer, pressing below the rows and dragging draws a box and
    selects every row it touches. Dragging that starts on a row is Qt's own range select."""

    def __init__(self, parent=None) -> None:
        super().__init__(parent)
        self._band = QRubberBand(QRubberBand.Shape.Rectangle, self.viewport())
        self._origin = None
        self._keep = False
        # Over the moving colours (glow.py): `glass` is the see-through sheet under the rows
        # (None: the plain look), and `glow_frame` says whether only the colours are new.
        self.glass: QColor | None = None
        self.glow_frame: Callable[[], bool] = lambda: False
        self._kept: QPixmap | None = None  # the sheet and rows as last drawn
        self._stale = QRegion()  # the parts of it that changed since
        self._keeping = False

    def keep_rows(self) -> None:
        """Bring the kept picture of the rows up to date. Drawing their text is by far the
        costliest part of the window, so each new picture of the colours reuses it."""
        if self.glass is None:
            self._kept = None
            return
        viewport = self.viewport()
        ratio = viewport.devicePixelRatioF()
        size = viewport.size() * ratio
        if self._kept is None or self._kept.size() != size:
            self._kept = QPixmap(size)
            self._kept.setDevicePixelRatio(ratio)
            self._kept.fill(Qt.GlobalColor.transparent)  # without this it has no see-through
            self._stale = QRegion(viewport.rect())
        stale = self._stale.intersected(viewport.rect())
        self._stale = QRegion()
        if stale.isEmpty():
            return
        painter = QPainter(self._kept)
        painter.setCompositionMode(QPainter.CompositionMode.CompositionMode_Source)
        for rect in stale:
            painter.fillRect(rect, Qt.GlobalColor.transparent)
        painter.end()
        self._keeping = True
        try:
            viewport.render(
                self._kept, stale.boundingRect().topLeft(), stale, QWidget.RenderFlag(0)
            )
        finally:
            self._keeping = False

    def paintEvent(self, event) -> None:
        if self.glass is None:
            super().paintEvent(event)
            return
        if self.glow_frame() and self._kept is not None and not self._keeping:
            painter = QPainter(self.viewport())
            painter.drawPixmap(QPoint(0, 0), self._kept)
            return
        if not self._keeping:
            self._stale = self._stale.united(event.region())
        painter = QPainter(self.viewport())
        for rect in event.region():
            painter.fillRect(rect, self.glass)
        painter.end()
        super().paintEvent(event)

    def mousePressEvent(self, event) -> None:
        point = event.position().toPoint()
        if event.button() == Qt.MouseButton.LeftButton and not self.indexAt(point).isValid():
            self._origin = point
            mods = event.modifiers()
            self._keep = bool(mods & (Qt.KeyboardModifier.ControlModifier
                                      | Qt.KeyboardModifier.ShiftModifier))  # fmt: skip
            if not self._keep:
                self.clearSelection()
            self._band.setGeometry(QRect(point, QSize()))
            self._band.show()
            return
        super().mousePressEvent(event)

    def mouseMoveEvent(self, event) -> None:
        if self._origin is None:
            super().mouseMoveEvent(event)
            return
        box = QRect(self._origin, event.position().toPoint()).normalized()
        self._band.setGeometry(box)
        self.select_rows_in(box)

    def mouseReleaseEvent(self, event) -> None:
        if self._origin is None:
            super().mouseReleaseEvent(event)
            return
        self._origin = None
        self._band.hide()

    def select_rows_in(self, box: QRect) -> None:
        """Select every row the box (viewport coordinates) touches."""
        model = self.model()
        selection = QItemSelection()
        for row in range(model.rowCount()):
            top = self.rowViewportPosition(row)
            if top + self.rowHeight(row) > box.top() and top < box.bottom():
                selection.select(model.index(row, 0), model.index(row, model.columnCount() - 1))
        flags = QItemSelectionModel.SelectionFlag.Rows | (
            QItemSelectionModel.SelectionFlag.Select if self._keep
            else QItemSelectionModel.SelectionFlag.ClearAndSelect
        )  # fmt: skip
        self.selectionModel().select(selection, flags)
