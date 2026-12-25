"""Sites whose downloads need the browser's login (ADR-0031).

After a site sent SDM its login page, captured downloads from it are left to the browser for
30 days: the browser is signed in, and SDM never reads its cookies.
"""

import json
import time
from collections.abc import Callable
from urllib.parse import urlsplit

REMEMBER_SECONDS = 30 * 24 * 3600
MAX_SITES = 200


def _host(url: str) -> str | None:
    try:
        return urlsplit(url).hostname
    except ValueError:
        return None


class LoginSites:
    """`remember` runs on the main thread; `needs_browser` on any (the bridge's). The dict is
    replaced, never changed, so a reader always sees a whole one."""

    def __init__(
        self, saved: str | None, save: Callable[[str], None], clock: Callable[[], float] = time.time
    ) -> None:
        self._save = save
        self._clock = clock
        self._until: dict[str, float] = {}
        try:
            stored = json.loads(saved or "{}")
        except ValueError:
            stored = {}
        if isinstance(stored, dict):
            self._until = {
                host: float(until)
                for host, until in list(stored.items())[:MAX_SITES]
                if isinstance(until, int | float)
            }

    def remember(self, url: str) -> None:
        host = _host(url)
        if host is None:
            return
        now = self._clock()
        kept = {h: until for h, until in self._until.items() if until > now and h != host}
        kept[host] = now + REMEMBER_SECONDS
        self._until = dict(list(kept.items())[-MAX_SITES:])
        self._save(json.dumps(self._until))

    def needs_browser(self, url: str) -> bool:
        host = _host(url)
        return host is not None and self._until.get(host, 0) > self._clock()
