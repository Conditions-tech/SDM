"""A login page instead of the file (ADR-0031; the owner's admit card, 2026-12-23)."""

import pytest

from sdm.bridge.protocol import USE_BROWSER, DownloadRequest
from sdm.core.downloads import BrowserContext, DownloadState
from sdm.core.errors import LoginPageError, WebPageError
from sdm.core.login_sites import REMEMBER_SECONDS, LoginSites
from sdm.ui.handoff import HandoffReceiver

LOGIN = b"""\n<!DOCTYPE html><html><head><title>Student Portal</title></head><body>
<form method="post"><input name="id"><input type="password" name="pw"></form></body></html>"""
PAGE = b"<html><body>This file was removed.</body></html>"
CARD = BrowserContext(suggested_name="Final-Admit-Card.pdf")


def portal(server):
    """As the portal answered: the file's address leads a stranger to the login page."""
    server.add("/student/final-admit-card/92/1", server.redirect("/index.php/login/"))
    server.add("/index.php/login/", server.file(LOGIN, headers={"Content-Type": "text/html"}))
    return server.url("/student/final-admit-card/92/1")


def test_a_login_page_is_never_saved_as_the_pdf(fetch, mock_server, tmp_path):
    with pytest.raises(LoginPageError, match="login page"):
        fetch(portal(mock_server), context=CARD, keep_partial=True)
    assert list(tmp_path.iterdir()) == []
    assert mock_server.hits["/index.php/login/"] == 1  # asking again wouldn't help


def test_the_links_own_name_is_enough(fetch, mock_server):
    mock_server.add("/files/a.zip", mock_server.file(PAGE))
    with pytest.raises(WebPageError, match="web page") as caught:
        fetch(mock_server.url("/files/a.zip"))
    assert not isinstance(caught.value, LoginPageError)


@pytest.mark.parametrize(
    ("path", "name", "body", "kind"),
    [
        ("/a.pdf", None, b"%PDF-1.7 <html> inside", "text/html"),  # a real file, wrong type
        ("/page.html", None, LOGIN, "text/html"),  # a page was asked for
        ("/export", "marks.xls", PAGE, "application/vnd.ms-excel"),  # HTML "Excel" exports
        ("/thing", None, PAGE, "text/html"),  # nothing says what it should be
    ],
)
def test_other_files_are_saved_as_before(fetch, mock_server, path, name, body, kind):
    mock_server.add(path, mock_server.file(body, headers={"Content-Type": kind}))
    result = fetch(mock_server.url(path), context=BrowserContext(suggested_name=name))
    assert result.path.read_bytes() == body


def test_the_next_captured_download_is_left_to_the_browser(
    qtbot, make_controller, mock_server, tmp_path
):
    controller = make_controller()
    url = portal(mock_server)
    receiver = HandoffReceiver()
    receiver.needs_browser = controller.login_sites.needs_browser
    assert receiver.offer(DownloadRequest(url, source="capture")) is True
    record = controller.add(url, tmp_path, context=CARD)
    qtbot.waitUntil(
        lambda: controller.store.get(record.id).state == DownloadState.FAILED, timeout=10000
    )
    assert "login page" in controller.store.get(record.id).error
    assert receiver.offer(DownloadRequest(url, source="capture")) == USE_BROWSER
    assert receiver.offer(DownloadRequest(url, source="menu")) is True  # the user's choice
    assert receiver.offer(DownloadRequest("https://example.com/a", source="capture")) is True


def test_login_sites_are_kept_for_a_month_and_survive_bad_data():
    now, saved = [1000.0], []
    sites = LoginSites(None, saved.append, clock=lambda: now[0])
    sites.remember("https://portal.example.edu/card?token=secret")
    assert "secret" not in saved[0] and "card" not in saved[0]  # only the site's name
    again = LoginSites(saved[0], saved.append, clock=lambda: now[0])
    assert again.needs_browser("https://portal.example.edu/other")
    now[0] += REMEMBER_SECONDS + 1
    assert not again.needs_browser("https://portal.example.edu/other")
    for bad in ("not json", "[1]", '{"a": "x"}'):
        assert not LoginSites(bad, saved.append).needs_browser("https://a/")


def test_the_browser_hears_why(bridge):
    from sdm.bridge.pipe import send_request

    bridge.accept = USE_BROWSER
    reply = send_request(DownloadRequest("https://example.com/a.zip", source="capture"),
                         key=bridge.key, address=bridge.address, timeout=5)  # fmt: skip
    assert reply == {"ok": False, "error": USE_BROWSER}
