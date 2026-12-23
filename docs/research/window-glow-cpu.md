# Processor use of the moving colours (2026-12-23)

Measured on the owner's PC (i3-8100, 4 cores, no separate graphics card, Windows 10) with
`scripts/perf/measure_glow.py --seconds 4`: a real window in front, dark look, a made-up
history of 13 downloads. "Downloading" is one made-up download whose progress changes 4 times
a second, so it is the cost of showing it, not of the transfer. Shares are of one core; divide
by 4 for the whole processor. One run each.

| Window | Version | Idle | Downloading |
|---|---|---|---|
| 1100x640 | 1.4.1 (before) | 0.0 % | 33.1 % |
| 1100x640 | new, colours off | 0.0 % | 2.7 % |
| 1100x640 | new, colours on | 7.9 % | 13.4 % |
| 1900x1000 | 1.4.1 (before) | 0.0 % | 50.7 % |
| 1900x1000 | new, colours off | 0.0 % | 2.7 % |
| 1900x1000 | new, colours on | 13.1 % | 17.0 % |

The light look: 7.8 % and 11.1 % at 1100x640. The script counts processor cycles, because
Windows' ordinary process clock moves in steps of about 16 ms and showed 0.4-0.8 % here.

## Real downloads

Four 64 MiB files at once through SDM's engine from a local server, two runs each:

| Colours | Time | Main thread late, 99th percentile | Latest |
|---|---|---|---|
| off | 1.75 s, 1.58 s | 24 ms, 32 ms | 71 ms, 62 ms |
| on | 2.21 s, 1.65 s | 50 ms, 64 ms | 73 ms, 70 ms |

That is 115-160 MiB/s, far above a home connection. At such speeds the colours may cost a
little time (two runs are too few to say how much), and the window answers a little later.
