# Independent live video evidence review — 2026-12-09

Original runtime run: [48275971468](https://github.com/hp8crn9vmd-code/DriveBridge/actions/runs/48275971468), artifact 16273895211, commit 553777cb84f6134f1afd57e2220ad49592f75afc.

The original H.264 file was decoded again with FFmpeg into grayscale frames. All three actual Binder source PNGs (1280x800) were letterboxed to 640x480 and reduced to 160x120 for luma comparisons. Pairwise source MAE: 15.134, 14.489, 14.854. Each exceeds the pre-existing 10-unit distinct-content threshold. Every one of the 12 decoded frames matched its nearest source within the 4-unit threshold and with at least 5 units of separation from the next candidate.

| Source | Decoded indices | MAE range |
|---|---|---|
| 0 | 0–2 | 0.670–0.676 |
| 1 | 3–4 | 0.657–0.659 |
| 2 | 5–11 | 0.583–0.652 |

Result: all 12 decoded frames matched distinct source content in the correct order. This independently confirms short ordered live-frame transfer across the experimental Android processes. It does not establish sustained FPS, latency, background display, stable guest boot, phone or CarLife operation. No additional long runtime was needed for this reanalysis.
