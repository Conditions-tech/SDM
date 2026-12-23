# SDM for Android: third-party software

SDM for Android is licensed under the Apache License 2.0 (see `LICENSE` in the repository).
It includes the following software, under these licences:

| Component | Licence |
|---|---|
| OkHttp, Okio | Apache-2.0 |
| Kotlin standard library, kotlinx.coroutines | Apache-2.0 |
| AndroidX, Jetpack Compose | Apache-2.0 |
| Chaquopy (Python for Android) | MIT |
| Python 3.13 | Python Software Foundation License |
| yt-dlp | Unlicense |
| whisper.cpp, ggml (Copyright (c) 2023-2026 The ggml authors) | MIT, text below |
| lameenc, LAME MP3 encoder | LGPL-2.0 (LAME is a separate shared library inside the app) |

This file is published with every Android release (ADR-0024). The app's About screen shows
only the name and version, at the owner's request (2026-11-23).

## Speech models (not in the app)

SDM downloads these from Hugging Face only when you ask:

- Whisper base and small, by OpenAI (MIT), in whisper.cpp's format.
- Bengali.AI's Whisper medium for Bangla (Apache-2.0): trained by the tugstugi team for Bengali.AI
  (`bengaliAI/tugstugi_bengaliai-asr_whisper-medium`), converted by WinShades
  (`winshades/bengaliai-whisper-medium-ggml`).

## whisper.cpp and ggml

```text
MIT License

Copyright (c) 2023-2026 The ggml authors

Permission is hereby granted, free of charge, to any person obtaining a copy
of this software and associated documentation files (the "Software"), to deal
in the Software without restriction, including without limitation the rights
to use, copy, modify, merge, publish, distribute, sublicense, and/or sell
copies of the Software, and to permit persons to whom the Software is
furnished to do so, subject to the following conditions:

The above copyright notice and this permission notice shall be included in all
copies or substantial portions of the Software.

THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR
IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY,
FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE
AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER
LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM,
OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN THE
SOFTWARE.
```
