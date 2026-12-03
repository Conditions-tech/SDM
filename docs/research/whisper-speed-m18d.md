# Whisper speed test on the owner's phone (M18d-0, 2026-12-04)

Goal: decide whether making subtitles on the phone (whisper.cpp) is fast enough, and with
which model, before building M18d (ADR-0026 deferred it to this test).

## Setup

- Phone: Snapdragon 7s Gen 3 (SM7635), 8 cores, 12 GB RAM, arm64-v8a, Android (minSdk 29 app).
- whisper.cpp v1.9.6 (commit 96ec4d98, MIT), built with NDK r30 (30.0.16248370), CMake 4.1.2,
  `-march=armv8.2-a+dotprod+fp16`, static, no OpenMP, CPU only. Tool: `whisper-cli`, 6 threads.
- Models: the multilingual 5-bit models from huggingface.co/ggerganov/whisper.cpp; SHA-256
  checked against the published LFS hashes:
  - `ggml-tiny-q5_1.bin` 32 MB `818710568da3ca15689e31a743197b520007872ff9576237bda97bd1b469c3d7`
  - `ggml-base-q5_1.bin` 60 MB `422f1ae452ade6f30a004d7e5c6a43195e4433bc370bf23fac9cc591f01a8898`
  - `ggml-small-q5_1.bin` 190 MB `ae85e4a935d7a567bd102fe55afc16bb595bdb618e11b2fc7591bc08120411bb`
- Audio: whisper.cpp's own `samples/jfk.wav` (11 s of English speech) repeated with 2 s of
  silence to 312 s, 16 kHz mono. Options: `-l auto -tr` (detect the language, translate to
  English), as SDM would use them.

## Results (wall-clock, measured with the phone's `time`)

| Model | 312 s of audio took | Faster than real time | A 2-hour film (estimate) |
|---|---|---|---|
| tiny | 101 s | 3.1x | about 40 min |
| base | 113 s | 2.8x | about 45 min |
| small | 176 s | 1.8x | about 70 min |

All three wrote the speech correctly; tiny lost punctuation and capitals, base and small kept
them. small dropped a few words in 3 of 28 repeats (repeated, identical audio is a known
weak spot for Whisper's context; real films don't repeat).

## Not yet measured

- Translation quality from Korean or Japanese: needs a clip of the owner's own (tests never
  use third-party sites). To do with the first app build (M18d-4).
- Heat and battery over a full film; whether 4 threads (cooler) is nearly as fast.

## Decision (proposed)

Worth building. Offer **base** (60 MB, fast) as the default and **small** (190 MB, better
translations, about 70 min per film) as an option, both downloaded only when the user asks
and checked against the SHA-256 values above.
