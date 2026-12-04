"""One-click setup of the video tools (M17, ADR-0028): yt-dlp, ffmpeg and Deno, fetched from
their official GitHub releases into %LOCALAPPDATA%\\SDM\\tools.

The owner's friends installed SDM and found YouTube downloads and conversion didn't work: the
tools had to be installed by hand (ADR-0020). Now SDM fetches them itself, with its own
engine (so the network policy applies), checks every file against the SHA-256 the project
publishes next to it, and unpacks only the programs it needs from the zips.
"""

import asyncio
import hashlib
import os
import re
import tempfile
import zipfile
from collections.abc import Callable
from dataclasses import dataclass
from pathlib import Path

from sdm.core.errors import DownloadError
from sdm.core.paths import app_data_dir
from sdm.engine.http_download import download
from sdm.engine.models import DownloadSettings
from sdm.engine.policy import NetworkPolicy


@dataclass(frozen=True)
class Tool:
    key: str
    label: str
    url: str  # the file itself
    sums_url: str  # where the project publishes its SHA-256
    asset: str  # the file's name in the checksum list
    programs: tuple[str, ...]  # what SDM keeps: the file itself, or these names from the zip


_GITHUB = "https://github.com"
TOOLS = (
    Tool(
        "ytdlp",
        "yt-dlp (downloads videos)",
        f"{_GITHUB}/yt-dlp/yt-dlp/releases/latest/download/yt-dlp.exe",
        f"{_GITHUB}/yt-dlp/yt-dlp/releases/latest/download/SHA2-256SUMS",
        "yt-dlp.exe",
        ("yt-dlp.exe",),
    ),
    Tool(
        "ffmpeg",
        "ffmpeg (converts and merges)",
        f"{_GITHUB}/yt-dlp/FFmpeg-Builds/releases/download/latest/"
        "ffmpeg-master-latest-win64-gpl.zip",
        f"{_GITHUB}/yt-dlp/FFmpeg-Builds/releases/download/latest/checksums.sha256",
        "ffmpeg-master-latest-win64-gpl.zip",
        ("ffmpeg.exe", "ffprobe.exe"),
    ),
    Tool(
        "deno",
        "Deno (YouTube needs it)",
        f"{_GITHUB}/denoland/deno/releases/latest/download/deno-x86_64-pc-windows-msvc.zip",
        f"{_GITHUB}/denoland/deno/releases/latest/download/"
        "deno-x86_64-pc-windows-msvc.zip.sha256sum",
        "deno-x86_64-pc-windows-msvc.zip",
        ("deno.exe",),
    ),
)


def tools_dir() -> Path:
    return app_data_dir() / "tools"


def installed(name: str, folder: Path | None = None) -> Path | None:
    """SDM's own copy of a program ("yt-dlp.exe", "ffmpeg.exe", "deno.exe"), if set up."""
    path = (folder or tools_dir()) / name
    return path if path.is_file() else None


def missing_tools(folder: Path | None = None) -> list[Tool]:
    return [t for t in TOOLS if not all(installed(p, folder) for p in t.programs)]


_HEX = re.compile(r"\b[0-9a-fA-F]{64}\b")


def expected_sha256(sums: str, asset: str) -> str:
    """The SHA-256 for `asset` from a checksum file: "<hash>  <name>" lines (yt-dlp, ffmpeg)
    or a single hash, as in Deno's PowerShell-style "Hash : <HASH>" file."""
    lines = sums.splitlines()
    for line in lines:
        parts = line.split()
        if len(parts) >= 2 and parts[-1].lstrip("*") == asset and _HEX.fullmatch(parts[0]):
            return parts[0].lower()
    found = {m.lower() for m in _HEX.findall(sums)}
    if len(found) == 1:  # a file about one download only
        return found.pop()
    raise DownloadError(f"The checksum for {asset} wasn't found, so SDM didn't install it.")


def file_sha256(path: Path) -> str:
    digest = hashlib.sha256()
    with path.open("rb") as file:
        for block in iter(lambda: file.read(1024 * 1024), b""):
            digest.update(block)
    return digest.hexdigest()


def unpack(archive: Path, programs: tuple[str, ...], folder: Path) -> None:
    """Copy only the named programs out of the zip (by their base name, wherever they are in
    it), so a crafted archive can't write anywhere else."""
    with zipfile.ZipFile(archive) as zf:
        members = {}
        for info in zf.infolist():
            name = info.filename.replace("\\", "/").rsplit("/", 1)[-1]
            if name in programs and not info.is_dir():
                members.setdefault(name, info)
        for program in programs:
            info = members.get(program)
            if info is None:
                raise DownloadError(f"{program} wasn't in the download, so SDM didn't install it.")
            _place(lambda target, i=info: target.write_bytes(zf.read(i)), folder / program)


def _place(write: Callable[[Path], None], target: Path) -> None:
    """Write next to the target, then swap it in, so a half-written program is never used."""
    temporary = target.with_name(target.name + ".new")
    write(temporary)
    os.replace(temporary, target)


Status = Callable[[str, int, int | None], None]  # label, bytes so far, total


async def install(
    tool: Tool,
    folder: Path,
    *,
    policy: NetworkPolicy | None = None,
    settings: DownloadSettings | None = None,
    on_status: Status | None = None,
) -> None:
    """Fetch one tool, check its SHA-256, and put its programs in `folder`."""
    folder.mkdir(parents=True, exist_ok=True)
    with tempfile.TemporaryDirectory(dir=folder, prefix=".setup-") as scratch:
        work = Path(scratch)
        sums = await _fetch(tool.sums_url, work / "sums", policy, settings)
        want = expected_sha256(sums.read_text("utf-8", errors="replace"), tool.asset)

        def progress(received: int, total: int | None) -> None:
            if on_status:
                on_status(tool.label, received, total)

        file = await _fetch(tool.url, work / "file", policy, settings, progress)
        if file_sha256(file) != want:
            raise DownloadError(
                f"{tool.label}: the file didn't match its published checksum, so SDM didn't "
                "install it. Try again later."
            )
        if file.read_bytes()[:2] == b"PK":
            unpack(file, tool.programs, folder)
        else:
            _place(lambda target: target.write_bytes(file.read_bytes()), folder / tool.programs[0])


async def _fetch(url, folder: Path, policy, settings, progress=None) -> Path:
    folder.mkdir()
    result = await download(url, folder, policy=policy, settings=settings, on_progress=progress)
    return result.path


def install_all(
    tools: list[Tool] | tuple[Tool, ...],
    folder: Path | None = None,
    *,
    policy: NetworkPolicy | None = None,
    settings: DownloadSettings | None = None,
    on_status: Status | None = None,
) -> None:
    """Install the tools one after another (run it off the UI thread)."""
    for tool in tools:
        asyncio.run(install(tool, folder or tools_dir(), policy=policy, settings=settings,
                            on_status=on_status))  # fmt: skip
