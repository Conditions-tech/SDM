"""The moving colours in the real main window (off-screen)."""

from dataclasses import replace

import pytest
from PySide6.QtGui import QImage
from PySide6.QtWidgets import QApplication, QDialog

from sdm.ui import glow as glow_module
from sdm.ui.main_window import MainWindow
from sdm.ui.preferences import Preferences, load_preferences, save_preferences
from sdm.ui.settings_dialog import SettingsDialog
from sdm.ui.theme import apply_theme


@pytest.fixture
def window(qtbot, make_controller, tmp_path):
    app = QApplication.instance()
    apply_theme(app, "dark", glow=True)
    controller = make_controller()
    controller.set_preferences(replace(controller.preferences, theme="dark", glow="on"))
    for name in ("a.zip", "b.mp4", "c.pdf"):
        record = controller.store.add(f"https://example.com/{name}", str(tmp_path), start=False)
        controller.model.upsert(record)
    window = MainWindow(controller, default_folder=tmp_path)
    window.confirm_quit = lambda active: True
    qtbot.addWidget(window)
    window.show()
    window.glow._timer.stop()  # the test makes each picture itself
    app.processEvents()
    yield window
    apply_theme(app, "light", glow=False)


def rows_of(window) -> QImage:
    """The kept picture of the list, and the same rows drawn anew."""
    table = window.download_table
    table.keep_rows()
    kept = table._kept.toImage()
    table._stale = table._stale.united(table.viewport().rect())
    table.keep_rows()
    return kept, table._kept.toImage()


def test_the_kept_rows_are_never_out_of_date(window, qtbot):
    app = QApplication.instance()
    model, table = window.controller.model, window.download_table
    first = model.record_at(0)
    seen = []

    def check():
        app.processEvents()
        window.glow.tick()
        kept, fresh = rows_of(window)
        assert kept == fresh
        assert kept not in seen  # and the change really shows
        seen.append(kept)

    check()
    table.selectRow(1)
    check()
    model.set_live(first.id, 500, 1000, 100.0, 5.0, 4)
    window.motion.set_enabled(False)
    check()
    model.set_live(first.id, 900, 1000, 100.0, 1.0, 4)
    check()
    window.motion.set_enabled(True)
    window.motion.glow(first.id, "done")
    window.motion.tick()
    app.processEvents()
    window.motion._glows.clear()
    window.motion._timer.stop()
    window.resize(1000, 620)
    check()
    model.remove(first.id)
    check()
    window.sidebar.select_view("finished")
    check()


def test_a_change_waiting_to_be_drawn_is_not_lost(window):
    app = QApplication.instance()
    window.glow.tick()
    window.download_table.selectRow(2)  # its repaint is still waiting when the picture comes
    window.glow.tick()
    app.processEvents()
    kept, fresh = rows_of(window)
    assert kept == fresh


def test_a_picture_with_kept_rows_looks_like_a_full_one(window):
    window.glow.tick()
    window.glow._clock = lambda: window.glow._last  # the clouds stand still
    window.glow.painting = True
    reused = window.grab().toImage()
    window.glow.painting = False
    full = window.grab().toImage()
    assert full.size() == reused.size()
    differs = max(
        abs(a - b)
        for x in range(0, full.width(), 3)
        for y in range(0, full.height(), 3)
        for a, b in zip(
            full.pixelColor(x, y).getRgb(), reused.pixelColor(x, y).getRgb(), strict=True
        )
    )
    assert differs <= 3  # only rounding: see-through sheets are blended in another order


def test_turning_it_off_and_on_in_settings(window, monkeypatch):
    app = QApplication.instance()
    dialog = SettingsDialog(window.controller.preferences, tray_available=False, parent=window)
    assert dialog.glow_box.currentData() == "on"
    dialog.glow_box.setCurrentIndex(dialog.glow_box.findData("off"))
    monkeypatch.setattr(SettingsDialog, "exec", lambda self: QDialog.DialogCode.Accepted)
    window.apply_preferences(dialog.preferences())
    assert not window.glow.running and window.download_table.glass is None
    assert "#downloads" not in app.styleSheet()
    assert load_preferences(window.controller.store).glow == "off"
    window.apply_preferences(replace(window.controller.preferences, glow="on"))
    assert window.download_table.glass is not None and "#downloads" in app.styleSheet()
    apply_theme(app, "light")  # Windows switched its look: the see-through panels stay
    assert "#downloads" in app.styleSheet()


def test_the_choice_is_saved_and_checked(make_controller):
    store = make_controller(start=False).store
    assert load_preferences(store).glow == "system"
    save_preferences(store, Preferences(glow="on"))
    assert load_preferences(store).glow == "on"
    store.set_setting("prefs.glow", "disco")
    assert load_preferences(store).glow == "system"


def test_settings_say_when_windows_holds_the_colours_still(qtbot, monkeypatch):
    from PySide6.QtWidgets import QLabel

    from sdm.ui import settings_dialog

    for moving, words in ((False, "stand still"), (True, "they move")):
        monkeypatch.setattr(settings_dialog, "windows_animations_on", lambda m=moving: m)
        dialog = SettingsDialog(Preferences(), tray_available=False)
        qtbot.addWidget(dialog)
        assert any(words in label.text() for label in dialog.findChildren(QLabel))
    assert glow_module.GLOW_LABELS.keys() == set(glow_module.GLOW_MODES)
