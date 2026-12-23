"""SDM's look (M11): Qt's "Fusion" style with a light or dark palette and a small stylesheet.

"system" follows Windows' own setting (Settings > Personalization > Colors) and switches when
it changes; "light" and "dark" force one. Colours meet WCAG AA contrast for text.
"""

from PySide6.QtCore import Qt
from PySide6.QtGui import QColor, QFont, QPalette
from PySide6.QtWidgets import QApplication

MODES = ("system", "light", "dark")
MODE_LABELS = {"system": "Same as Windows", "light": "Light", "dark": "Dark"}

_LIGHT = {
    "window": "#f5f6f8", "base": "#ffffff", "alt": "#f7f8fa", "text": "#1f2328",
    "muted": "#5b636e", "accent": "#1f6feb", "accent_text": "#ffffff", "grid": "#e1e4e8",
    "header": "#eef0f3", "hover": "#e6eaf0", "button": "#ffffff", "accent_hover": "#1a5fd0",
}  # fmt: skip
_DARK = {
    "window": "#1c1f24", "base": "#22262c", "alt": "#272b32", "text": "#e6e8eb",
    "muted": "#9aa3ad", "accent": "#4c8dff", "accent_text": "#0d1117", "grid": "#343a42",
    "header": "#2a2f36", "hover": "#2f353d", "button": "#2a2f36", "accent_hover": "#6ea2ff",
}  # fmt: skip

_STYLE = """
QToolBar {{ spacing: 2px; padding: 4px 6px; border: none; background: {window}; }}
QToolBar QToolButton {{ padding: 4px 8px; border-radius: 6px; color: {text}; min-width: 52px; }}
QListWidget#sidebar {{ border: none; border-right: 1px solid {grid}; background: {window};
                       padding: 8px 6px; outline: none; }}
QListWidget#sidebar::item {{ padding: 7px 8px; margin: 1px 0; border-radius: 6px;
                             color: {text}; }}
QListWidget#sidebar::item:selected {{ background: {accent}; color: {accent_text}; }}
QListWidget#sidebar::item:hover:!selected {{ background: {hover}; }}
QListWidget#sidebar::item:disabled {{ color: {muted}; padding-top: 16px; font-size: 8pt;
                                      font-weight: 600; }}
QToolBar QToolButton:hover {{ background: {hover}; }}
QToolBar QToolButton:disabled {{ color: {muted}; }}
QTableView {{ border: none; gridline-color: {grid}; background: {base};
              alternate-background-color: {alt}; selection-background-color: {accent};
              selection-color: {accent_text}; }}
QHeaderView::section {{ padding: 6px 8px; border: none; border-bottom: 1px solid {grid};
                        border-right: 1px solid {grid}; background: {header}; color: {text};
                        font-weight: 600; }}
QStatusBar {{ border-top: 1px solid {grid}; color: {muted}; }}
QSplitter::handle {{ background: {grid}; }}
QFrame#details {{ background: {base}; border-top: 1px solid {grid}; }}
QLabel#detailsTitle {{ font-size: 11pt; font-weight: 600; }}
QLabel[muted="true"] {{ color: {muted}; }}
QLabel#dialogTitle {{ font-size: 13pt; font-weight: 600; }}
QLineEdit#bigAddress {{ font-size: 11pt; padding: 4px 8px; border: 1px solid {grid};
                        border-radius: 6px; background: {base}; }}
QLineEdit#bigAddress:focus {{ border: 1px solid {accent}; }}
QPushButton#primary {{ background: {accent}; color: {accent_text}; border: none;
                       border-radius: 6px; padding: 6px 18px; font-weight: 600; }}
QPushButton#primary:hover {{ background: {accent_hover}; }}
QPushButton#choice {{ border: 1px solid {grid}; border-radius: 6px; padding: 5px 12px;
                      background: {button}; color: {text}; }}
QPushButton#choice:hover {{ background: {hover}; }}
QPushButton#choice:checked {{ background: {accent}; color: {accent_text};
                              border: 1px solid {accent}; font-weight: 600; }}
QProgressBar {{ border: 1px solid {grid}; border-radius: 4px; background: {alt};
                text-align: center; color: {text}; }}
QProgressBar::chunk {{ background: {accent}; border-radius: 3px; }}
"""


# Over the moving colours (glow.py): the main window's own parts become see-through. Names
# keep these rules off the dialogs, which are the window's children and stay plain.
# How much of the panel's own colour covers the clouds (test_glow.py checks the contrast).
# The clouds make the background lighter or darker, so the quiet grey text needs more contrast.
GLASS_MUTED = {False: "#4a515b", True: "#b4bcc6"}
GLASS = {"window": 0.28, "sidebar": 0.40, "panel": 0.45, "header": 0.50}
_GLASS_STYLE = """
QToolBar#mainToolbar, QMainWindow > QMenuBar {{ background: {glass_window}; }}
QMainWindow > QStatusBar {{ background: {glass_sidebar}; color: {quiet}; }}
QMainWindow > QStatusBar QLabel, QFrame#details QLabel[muted="true"] {{ color: {quiet}; }}
QListWidget#sidebar::item:disabled {{ color: {quiet}; }}
QMainWindow > QMenuBar::item {{ background: transparent; padding: 4px 8px; }}
QMainWindow > QMenuBar::item:selected {{ background: {hover}; }}
QListWidget#sidebar {{ background: {glass_sidebar}; }}
QTableView#downloads {{ background: transparent; alternate-background-color: {glass_alt}; }}
QTableView#downloads QHeaderView {{ background: transparent; }}
QTableView#downloads QHeaderView::section {{ background: {glass_header}; }}
QFrame#details {{ background: {glass_panel}; }}
QMainWindow > QSplitter, QMainWindow QSplitter::handle {{ background: transparent; }}
QTableView#downloads QScrollBar:vertical, QListWidget#sidebar QScrollBar:vertical {{
    background: transparent; width: 12px; margin: 0; }}
QTableView#downloads QScrollBar:horizontal, QListWidget#sidebar QScrollBar:horizontal {{
    background: transparent; height: 12px; margin: 0; }}
QTableView#downloads QScrollBar::handle, QListWidget#sidebar QScrollBar::handle {{
    background: {muted}; border-radius: 4px; margin: 2px; min-width: 28px; min-height: 28px; }}
QTableView#downloads QScrollBar::add-line, QListWidget#sidebar QScrollBar::add-line,
QTableView#downloads QScrollBar::sub-line, QListWidget#sidebar QScrollBar::sub-line,
QTableView#downloads QScrollBar::add-page, QListWidget#sidebar QScrollBar::add-page,
QTableView#downloads QScrollBar::sub-page, QListWidget#sidebar QScrollBar::sub-page {{
    background: transparent; width: 0; height: 0; }}
"""


def glass(dark: bool, part: str) -> QColor:
    """The see-through colour of a part of the main window (a key of GLASS)."""
    key = {"sidebar": "window", "panel": "base"}.get(part, part)
    colour = QColor(colors_for(dark)[key])
    colour.setAlphaF(GLASS[part])
    return colour


def alternate_glass(dark: bool) -> QColor:
    """The faint stripe on every second row."""
    return QColor(255, 255, 255, 10) if dark else QColor(80, 96, 160, 10)


def _css(colour: QColor) -> str:
    return f"rgba({colour.red()}, {colour.green()}, {colour.blue()}, {colour.alpha()})"


def colors_for(dark: bool) -> dict[str, str]:
    return dict(_DARK if dark else _LIGHT)


def is_dark(mode: str, app: QApplication) -> bool:
    if mode == "dark":
        return True
    if mode == "light":
        return False
    return app.styleHints().colorScheme() == Qt.ColorScheme.Dark


def apply_theme(app: QApplication, mode: str, *, glow: bool | None = None) -> bool:
    """Apply the look for `mode` ("system", "light" or "dark"); returns True when dark.
    `glow`: whether the main window is see-through over moving colours (None: as before)."""
    if glow is None:
        glow = bool(app.property("sdm_glow"))
    mode = mode if mode in MODES else "system"
    dark = is_dark(mode, app)
    colors = colors_for(dark)
    if not app.property("sdm_fusion"):
        # Only once: setStyle() destroys the previous style object, and an open QWizard keeps
        # using it, which crashed SDM when the theme changed during the welcome assistant
        # (test_changing_the_theme_with_the_assistant_open). Later changes only swap colours.
        app.setStyle("Fusion")
        app.setProperty("sdm_fusion", True)
    app.setFont(QFont("Segoe UI", 10))
    palette = QPalette()
    for role, key in (
        (QPalette.ColorRole.Window, "window"),
        (QPalette.ColorRole.WindowText, "text"),
        (QPalette.ColorRole.Base, "base"),
        (QPalette.ColorRole.AlternateBase, "alt"),
        (QPalette.ColorRole.Text, "text"),
        (QPalette.ColorRole.Button, "button"),
        (QPalette.ColorRole.ButtonText, "text"),
        (QPalette.ColorRole.ToolTipBase, "base"),
        (QPalette.ColorRole.ToolTipText, "text"),
        (QPalette.ColorRole.PlaceholderText, "muted"),
        (QPalette.ColorRole.Highlight, "accent"),
        (QPalette.ColorRole.HighlightedText, "accent_text"),
        (QPalette.ColorRole.Link, "accent"),
    ):
        palette.setColor(role, QColor(colors[key]))
    for role in (QPalette.ColorRole.WindowText, QPalette.ColorRole.Text,
                 QPalette.ColorRole.ButtonText):  # fmt: skip
        palette.setColor(QPalette.ColorGroup.Disabled, role, QColor(colors["muted"]))
    app.setPalette(palette)
    style = _STYLE.format(**colors)
    if glow:
        parts = {f"glass_{part}": _css(glass(dark, part)) for part in GLASS}
        style += _GLASS_STYLE.format(
            **colors, **parts, quiet=GLASS_MUTED[dark], glass_alt=_css(alternate_glass(dark))
        )
    app.setProperty("sdm_glow", glow)
    app.setStyleSheet(style)
    app.setProperty("sdm_theme_mode", mode)
    app.setProperty("sdm_dark", dark)
    return dark


def follow_windows(app: QApplication) -> None:
    """Re-apply "system" when Windows switches between light and dark."""

    def changed(*_args: object) -> None:
        if app.property("sdm_theme_mode") == "system":
            apply_theme(app, "system")

    app.styleHints().colorSchemeChanged.connect(changed)
