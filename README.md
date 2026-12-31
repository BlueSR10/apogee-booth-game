# APOGEE

**A one-button booth game. Hold to reel in a passing satellite, release to fling yourself higher.**
Seventy-five seconds, five layers of sky, no tutorial, and a result QR code that replays and verifies your run on any phone with no server.

Entry for the **Cloud9 x JetBrains: Sky's The Limit Hackathon 2026**, Category 3 (Event Mini Game).

| | |
|---|---|
| Play in the browser | https://bluesr10.github.io/apogee-booth-game/ (static site; designed to run offline after the first load: a service worker precaches it when served over https; offline use has not been tested in this project) |
| Demo video (under 3 minutes) | linked from the Devpost entry for this project |
| License | Apache-2.0 (see [LICENSE](LICENSE) and [NOTICE](NOTICE)) |
| Stack | Kotlin Multiplatform 2.4.21 (JS + JVM), Gradle 9.7.0, Canvas2D, WebAudio |

<p align="center">
  <img src="docs/media/attract.jpg" alt="Attract screen with title, top pilots and booth ascent" width="49%">
  <img src="docs/media/play.jpg" alt="Mid-round view in the Mesosphere with a perfect chain running" width="49%">
  <img src="docs/media/result.jpg" alt="Result card with score, rank and the QR code that replays the run" width="49%">
  <img src="docs/media/aurora.jpg" alt="Aurora unlocked by the booth's shared climb" width="49%">
</p>

## How it plays

* **HOLD** the button (any key, mouse, touch or gamepad button): the tether latches onto the satellite the ring is pointing at and reels you in. Reeling in while you swing speeds you up.
* **RELEASE**: you fly on with all that speed. Catch the next satellite on the way up.
* Two timings decide everything: *when to grab* (each satellite has a 40 % chance to drift on its own orbit in the Troposphere, 70 % in the Stratosphere, 85 % in the Mesosphere and 100 % above; on the twelve shipped courses that comes to about 40 %, 65 %, 88 % and 100 %) and *when to let go*.
* A catch that gains height chains into a **perfect chain** and a growing multiplier. Missing the next catch breaks it.
* Fall below the safety net and it throws you back up, at the cost of about a second of stun and a short climb back.
* Five layers: Troposphere, Stratosphere, Mesosphere, Thermosphere, Exosphere. Reach 7,000 m ("the limit") and the round ends early with a time bonus.

## How it differs from other swing games

Swing games usually hang you from fixed hooks: the only question is when to let go. In APOGEE most hooks are **satellites on their own orbits**: each satellite has a 40 % chance to orbit in the Troposphere, 70 % in the Stratosphere, 85 % in the Mesosphere and 100 % in the two top layers (`Course.kt`; about 40 %, 65 %, 88 % and 100 % on the twelve shipped courses), so the first layer plays like a swing game and the upper layers add the second timing. That adds a second question, *when to grab*, because the anchor is moving when you latch on, and reeling in a moving anchor trades its motion and the tether's length for speed. A catch that is early, late or on the wrong side of the orbit gives a different launch, so the same course plays differently from one attempt to the next. Around that single mechanic the project adds what a booth needs and a jam game usually lacks: a serverless replay QR, a shared booth goal that changes the rules for later players, and an operator panel.

## Built for the booth, not just for one player

| Booth need | What the build does |
|---|---|
| Zero explanation | One input. The next satellite is ringed and joined to you by a dotted line before you press. The attract loop shows a house run with the HOLD/RELEASE captions. |
| Round under 3 minutes | 75 s round, 2.5 s countdown, result page that returns to attract after 12 s. One cycle is under 100 s (measured: 89 s), so one screen serves up to about 40 visitors an hour (back-to-back rounds). |
| Clean reset between players | The kiosk state machine ([Kiosk.kt](src/commonMain/kotlin/apogee/booth/Kiosk.kt)) owns every timer. Walking away mid-round ends the round after 20 s; a result screen nobody touches returns to the attract loop after 12 s. Tested in [KioskTest.kt](src/commonTest/kotlin/apogee/booth/KioskTest.kt). |
| Stable over long sessions | See "Measured" below. The page needs no network once loaded from a file; when hosted, a service worker is designed to precache it (not yet tested offline). |
| Tamper-evident leaderboard without a server | Every board entry carries its input log. After load and after every import, each entry is re-simulated in the background while the kiosk is idle; an entry that does not reproduce its claimed score is deleted, and an entry that has not been checked yet is not shown. This shows that the inputs produce the score. It cannot show that a person, not a script, pressed the button. |
| Share a result | The result card shows a QR code. It opens `?r=<replay>`, which re-simulates the run on the phone, shows it as verified and offers a button to play. No account, nothing uploaded. |
| Beat the pro | Every course ships a house pro run. Staff can record any visitor's round as the new house ghost from the operator panel. |
| Crowd goal | Everyone's altitude adds to the **booth ascent** bar. At half of the daily goal the **aurora** unlocks for later players: perfect chains are worth double. The flag is part of the replay, so verification still works. |
| One player at a time | During a round only the kind of input device that started it counts (pointer, keyboard or gamepad), so a bystander on another kind of device cannot interrupt. Can be switched off in the operator panel. |
| Staff controls | Hidden operator panel (press and hold the top-left corner for 2 seconds, or Ctrl+Shift+O; optional PIN): volume, motion and color-blind palette, toggle input, course of the day, goal, public URL for the QR, hard reset, clear board, export and import JSON, live statistics including cycle time and frame-time p99. |
| Second screen | Open the same address with `?screen=board` on another display for a live scoreboard (BroadcastChannel, still no server). |
| Accessibility | Color-blind safe palette, reduced motion, an optional toggle input (press to grab, press again to release) for players who cannot hold a button, large HUD type with drop shadows and dark plates behind the instructions, Atkinson Hyperlegible Next for text. |

## Determinism: one Kotlin simulation, verified on three engines

The whole game rules live in `src/commonMain/kotlin/apogee/sim`. The step function uses only basic arithmetic (`+ - * /`), `sqrt`, `floor`, `abs`, `min`, `max` and comparisons on doubles, plus integer arithmetic. Trigonometry is forbidden in the simulation because `sin`, `cos`, `atan2`, `exp`, `pow` and friends give different results on the JVM and in JavaScript (and even between Node and Chromium). Orbits advance by rotating with literal pre-computed cos/sin steps ([Tables.kt](src/commonMain/kotlin/apogee/sim/Tables.kt)).

`ConformanceTest` replays twelve runs recorded on the JVM and asserts that the score and the rolling state digest match **exactly** on the JVM (`jvmTest`) and in Node (`jsNodeTest`); the same twelve codes were also verified inside Chromium (`window.__apogee.verify`). Details: [docs/DETERMINISM.md](docs/DETERMINISM.md).

## Measured

Measured on a Raspberry Pi class machine (4 cores, no GPU, software rendering) with the scripts in `tools/`. Raw output is committed in `docs/measurements/`.

| Check | Result | Raw data |
|---|---|---|
| Unit and conformance tests | JVM 18 of 18, Kotlin/JS on Node 18 of 18 (2026-12-30/31) | [tests.txt](docs/measurements/tests.txt) |
| House runs re-simulated in Chromium 156 | 12 of 12 identical score and digest | [chromium-verify.json](docs/measurements/chromium-verify.json) |
| Browser checks with real input events (replay-checked board, one device per round, toggle input, operator PIN) | 10 of 10 | [e2e.txt](docs/measurements/e2e.txt) |
| Accelerated soak, 500 full rounds, board pre-filled to 590 entries | 0 errors; heap 3.6 MB at round 5, 4.9 MB at round 100 and 5.4 MB at round 500: +11.1 % from round 100 to 500 (+6.2 % from 100 to 200, +4.6 % from 200 to 500, +1.7 % from 300 to 500), so growth slows but the 10 % target is missed by about one point | [soak-500-rounds-full-board.json](docs/measurements/soak-500-rounds-full-board.json) |
| Real-time unattended run, 59 minutes | 39 rounds, 0 errors; average cycle 89 s, longest 89 s (limit 120 s); heap 3.4 MB at minute 5, 3.7 MB at minute 59 while the board grew by 36 entries | [live-soak-60min.jsonl](docs/measurements/live-soak-60min.jsonl) |
| Hard reset from the operator panel, mid-round, 20 tries | worst 13.3 ms, always back in the attract loop | [hard-reset-latency.json](docs/measurements/hard-reset-latency.json) |
| Frame rate on this machine (no GPU, software rendering, 1920x1080) | median 24 fps; per-minute p99 frame interval median 83 ms, worst minute 883 ms. The renderer lowers its canvas resolution automatically below 28 fps. Not measured on a machine with a GPU. | live-soak-60min.jsonl |
| Difficulty sweep, 8 seeded rounds per bot level | median score pro 5,545, good 3,328, average 996, novice 449; nobody hits the limit | [bot-sweep.txt](docs/measurements/bot-sweep.txt) |

## Run it

```bash
# needs a JDK 21+ (the IntelliJ IDEA 2026.3 runtime works: JAVA_HOME=<idea>/jbr)
./gradlew jvmTest jsNodeTest            # simulation, replay codec, kiosk and cross-engine determinism tests
./gradlew jsBrowserDistribution          # static site in build/dist/js/productionExecutable
```

Open `build/dist/js/productionExecutable/index.html` in a browser (it also works from `file://`), or host the folder on any static server. Kiosk mode example:

```bash
chromium --kiosk --noerrdialogs --autoplay-policy=no-user-gesture-required file:///path/to/index.html
```

Phones cannot open a `file://` address, so when the page runs from a file or localhost the result QR points to the hosted copy (or to the "Public URL for result QR" set in the operator panel).

Useful extras:

```bash
./gradlew botSweep -Prounds=5            # bots of four skill levels play seeded courses and print score statistics
./gradlew runMain -Pmain=apogee.tools.GenHouseKt -Pargs="src/commonMain/kotlin/apogee/booth/HouseRuns.kt 28 12"
node tools/soak.mjs 500 build/dist/js/productionExecutable/index.html out.json 590   # 500 accelerated rounds on a full board
node tools/soak-live.mjs 60 out.jsonl     # real-time unattended run, one sample per minute
node tools/e2e.mjs                        # browser checks with real input events
node tools/screens.mjs /tmp/out          # deterministic screenshots of every screen
```

## Repository map

```
src/commonMain/kotlin/apogee/sim      deterministic simulation (rules, course generator, physics)
src/commonMain/kotlin/apogee/replay   replay recording, text codec, re-simulation
src/commonMain/kotlin/apogee/booth    kiosk state machine, board, callsigns, QR matrix, house runs
src/jsMain/kotlin/apogee/web          browser app: renderer, audio, input, UI, operator panel, viewer
src/jvmMain/kotlin/apogee/bots        look-ahead bot used to tune difficulty and to record house runs
src/jvmMain/kotlin/apogee/tools       sweep and house-run generators
tools/                                Chromium (DevTools protocol) screenshot, soak and capture scripts
docs/                                 architecture, determinism, operator guide, measurements
```

## JetBrains tools used

See [docs/jetbrains/README.md](docs/jetbrains/README.md) for what was run, with logs. In short: Kotlin (compiler and Multiplatform plugin), Kover for coverage, IntelliJ IDEA 2026.3.2 command-line tools (`format.sh` for style checks), the IntelliJ IDEA runtime (JBR 25) as the build JDK, and the shared run configurations in `.run/`.

## Originality, data and trademarks

* All code, art and sound are original to this project and generated procedurally; the third-party code and fonts that ship in the build (kotlinx libraries, a QR encoder, the webpack runtime and three open fonts) are listed in [NOTICE](NOTICE), each with its license text in `THIRD_PARTY_LICENSES/`.
* The game uses no Riot Games names, art, maps, characters or mechanics, and does not use the GRID data set.
* "Cloud9", "JetBrains" and "Riot Games" are trademarks of their owners and are used here only to name the hackathon and tools. No logos are bundled. QR is a registered trademark of DENSO WAVE INCORPORATED.

## Project log

* 2026-12-31: project started. Rules re-read (v2). Toolchain verified on the build machine (Gradle 9.7.0, Kotlin 2.4.21). Simulation, replay codec, kiosk state machine, renderer, audio, bots and tools written; cross-engine determinism tests green.
