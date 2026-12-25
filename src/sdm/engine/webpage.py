"""A web page that arrived in place of the file (ADR-0031).

The owner's report (2026-12-23): an admit card from a university portal was "Completed", but
the .pdf held the portal's login page. The portal gives files only to the signed-in browser,
and SDM never has the browser's cookies, so it was redirected to the login form.
"""

import re
from pathlib import Path
from urllib.parse import urlsplit

from sdm.core.errors import LoginPageError, WebPageError
from sdm.core.filenames import filename_from_url

# Types that are never a web page. Left out on purpose: txt, csv, md and scripts (plain text can
# start like HTML), and doc/xls (portals often "export to Excel" as HTML with that name).
_NEVER_HTML = frozenset(
    "zip rar 7z gz tgz bz2 xz zst tar cab iso img pdf docx xlsx pptx odt ods odp epub mp3 flac "
    "wav ogg opus m4a aac wma mp4 mkv avi mov webm wmv m4v mpg mpeg flv exe msi msix appx apk "
    "dmg deb rpm jpg jpeg png gif webp".split()
)
_LOOK_AT = 256 * 1024  # bytes: enough to reach a login form below a long <head>
_PASSWORD_FIELD = re.compile(rb"<input[^>]{0,500}type\s*=\s*[\"']?password", re.IGNORECASE)
_LOGIN_PATH = re.compile(r"/(log-?in|sign-?in|log-?out|sso)(/|\.|$)", re.IGNORECASE)


def _is_binary_name(name: str | None) -> bool:
    return bool(name) and "." in name and name.rsplit(".", 1)[1].strip().lower() in _NEVER_HTML


def check_not_a_web_page(
    file: Path, *, names: tuple[str | None, ...], url: str, final_url: str
) -> None:
    """Raise if `file` is a web page although one of its `names`, or its address, says PDF,
    ZIP... Looks at the bytes: servers often give a real file the wrong Content-Type."""
    if not any(_is_binary_name(name) for name in (*names, filename_from_url(url))):
        return
    with open(file, "rb") as opened:
        head = opened.read(_LOOK_AT)
    start = head[:4096].removeprefix(b"\xef\xbb\xbf").lstrip().lower()
    is_page = start.startswith((b"<!doctype html", b"<html"))
    if not is_page and not (start.startswith((b"<!--", b"<?xml")) and b"<html" in start):
        return
    if _PASSWORD_FIELD.search(head) or _LOGIN_PATH.search(urlsplit(final_url).path):
        raise LoginPageError(
            "The site sent its login page instead of the file: SDM doesn't have your browser's "
            "login. Click the download on the site again, and your browser will download it."
        )
    raise WebPageError(
        "The site sent a web page instead of the file. Open the link in your browser to see why."
    )
