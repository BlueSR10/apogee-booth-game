# Measurements

Every number in the README and the Devpost text comes from a file here. The machine is a Raspberry Pi class board (4 cores, no GPU, software rendering, Chromium 156 headless, Node 26, JDK 25 from the IntelliJ IDEA 2026.3.2 runtime). Dates are 2026-12-30/31. Rules version: 1.

| File | What | Notes |
|---|---|---|
| `tests.txt` | Gradle test summary (JVM and Kotlin/JS on Node) | after the final formatter pass |
| `chromium-verify.json` | the twelve house runs re-simulated inside Chromium | `tools/verify-houses.mjs` |
| `e2e.txt` | browser checks with real input events | `tools/e2e.mjs` |
| `soak-500-rounds-full-board.json` | 500 accelerated rounds, board pre-filled to 590 entries | `tools/soak.mjs`; run on the build before three small later changes (service-worker cache stamp, license files in the site, a course and round-length check when the board re-simulates entries) |
| `live-soak-60min.jsonl` | 59-minute real-time unattended run, one sample per minute | `tools/soak-live.mjs`; run on the build before three small later changes (service-worker cache stamp, license files in the site, a course and round-length check when the board re-simulates entries) |
| `hard-reset-latency.json` | hard reset from the operator panel in the middle of a round, 20 tries | `tools/reset-latency.mjs` |
| `bot-sweep.txt` | score statistics of bots of four skill levels | `./gradlew botSweep` |
| `trig-probe.json` | bit-for-bit comparison of math functions on the JVM, Node and Chromium | `TrigProbe.kt` and `tools/trig-probe.mjs` |
| `orbit-share.txt` | share of orbiting satellites per layer on the twelve shipped courses | `OrbitShare.kt` |
| `soak-300-rounds.json` | earlier accelerated soak with an empty board; superseded by the 500-round file (the board grows during that run, so its heap curve mixes data growth with settling) | kept for transparency |
