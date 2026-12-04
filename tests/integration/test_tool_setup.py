"""The one-click setup of the video tools (M17, ADR-0025): checksums, safe unpacking, and a
whole install from SDM's local test server."""

import asyncio
import hashlib
import io
import zipfile
from dataclasses import replace

import pytest

from sdm.core.errors import DownloadError
from sdm.media import tools
from sdm.media.tools import Tool, expected_sha256, install, missing_tools, unpack


def sha(data: bytes) -> str:
    return hashlib.sha256(data).hexdigest()


def a_zip(files: dict[str, bytes]) -> bytes:
    buffer = io.BytesIO()
    with zipfile.ZipFile(buffer, "w") as zf:
        for name, data in files.items():
            zf.writestr(name, data)
    return buffer.getvalue()


def test_reading_each_projects_checksum_file():
    # yt-dlp's SHA2-256SUMS and ffmpeg's checksums.sha256 list many files (seen 2026-12-04)
    listing = f"{'a' * 64}  yt-dlp\n{'b' * 64}  yt-dlp.exe\n{'c' * 64}  yt-dlp.tar.gz\n"
    assert expected_sha256(listing, "yt-dlp.exe") == "b" * 64
    # Deno's .sha256sum is PowerShell's Get-FileHash output for one file
    deno = f"\nAlgorithm : SHA256\nHash      : {'D' * 64}\nPath      : C:\\a\\deno.zip\n"
    assert expected_sha256(deno, "deno-x86_64-pc-windows-msvc.zip") == "d" * 64
    with pytest.raises(DownloadError):
        expected_sha256(listing, "missing.exe")


def test_only_the_wanted_programs_leave_the_zip(tmp_path):
    archive = tmp_path / "a.zip"
    archive.write_bytes(a_zip({
        "ffmpeg-master/bin/ffmpeg.exe": b"MZ ffmpeg", "ffmpeg-master/bin/ffprobe.exe": b"MZ p",
        "../../evil.exe": b"x", "ffmpeg-master/doc/readme.txt": b"r",
    }))  # fmt: skip
    folder = tmp_path / "tools"
    folder.mkdir()
    unpack(archive, ("ffmpeg.exe", "ffprobe.exe"), folder)
    assert sorted(p.name for p in folder.iterdir()) == ["ffmpeg.exe", "ffprobe.exe"]
    assert not (tmp_path.parent / "evil.exe").exists()
    with pytest.raises(DownloadError, match="deno.exe"):
        unpack(archive, ("deno.exe",), folder)


def _served(mock_server, tool: Tool, data: bytes, sums: str) -> Tool:
    mock_server.add(f"/{tool.key}/file", mock_server.file(data))
    mock_server.add(f"/{tool.key}/sums", mock_server.file(sums.encode()))
    return replace(tool, url=mock_server.url(f"/{tool.key}/file"),
                   sums_url=mock_server.url(f"/{tool.key}/sums"))  # fmt: skip


def test_setting_up_all_three_from_the_local_server(
    tmp_path, mock_server, loopback_policy, fast_settings
):
    ytdlp, ffmpeg, deno = tools.TOOLS
    exe = b"MZ yt-dlp"
    ff = a_zip({"x/bin/ffmpeg.exe": b"MZ f", "x/bin/ffprobe.exe": b"MZ p"})
    dn = a_zip({"deno.exe": b"MZ d"})
    served = [
        _served(mock_server, ytdlp, exe, f"{sha(exe)}  yt-dlp.exe\n{'0' * 64}  other\n"),
        _served(mock_server, ffmpeg, ff, f"{sha(ff)}  {ffmpeg.asset}\n"),
        _served(mock_server, deno, dn, f"Hash      : {sha(dn).upper()}\n"),
    ]
    folder = tmp_path / "tools"
    assert len(missing_tools(folder)) == 3
    seen = []
    for tool in served:
        asyncio.run(install(tool, folder, policy=loopback_policy, settings=fast_settings,
                            on_status=lambda *a: seen.append(a)))  # fmt: skip
    assert missing_tools(folder) == []
    assert (folder / "yt-dlp.exe").read_bytes() == exe
    assert (folder / "deno.exe").read_bytes() == b"MZ d"
    assert sorted(p.name for p in folder.iterdir()) == [
        "deno.exe",
        "ffmpeg.exe",
        "ffprobe.exe",
        "yt-dlp.exe",
    ]  # nothing left behind
    assert seen


def test_a_file_that_doesnt_match_its_checksum_is_not_installed(
    tmp_path, mock_server, loopback_policy, fast_settings
):
    tool = _served(mock_server, tools.TOOLS[0], b"MZ tampered", f"{'1' * 64}  yt-dlp.exe\n")
    folder = tmp_path / "tools"
    with pytest.raises(DownloadError, match="checksum"):
        asyncio.run(install(tool, folder, policy=loopback_policy, settings=fast_settings))
    assert not (folder / "yt-dlp.exe").exists()


def test_the_setup_never_reaches_this_computer_by_default(tmp_path, mock_server):
    # The real setup uses SDM's ordinary policy: a local address is refused.
    from sdm.core.errors import BlockedDestinationError

    tool = _served(mock_server, tools.TOOLS[0], b"MZ", f"{sha(b'MZ')}  yt-dlp.exe\n")
    with pytest.raises(BlockedDestinationError):
        asyncio.run(install(tool, tmp_path / "tools"))


def test_the_setup_window_lists_what_it_will_fetch(qtbot, tmp_path):
    from sdm.ui.tool_setup_dialog import ToolSetupDialog

    dialog = ToolSetupDialog(folder=tmp_path / "tools")
    qtbot.addWidget(dialog)
    assert [t.key for t in dialog._tools] == ["ytdlp", "ffmpeg", "deno"]
    assert dialog.start_button.text() == "Set up"
    dialog._done("The server took too long to respond.")  # a failure can be retried
    assert dialog.start_button.text() == "Try again" and dialog.start_button.isEnabled()
    assert "took too long" in dialog.status.text()
