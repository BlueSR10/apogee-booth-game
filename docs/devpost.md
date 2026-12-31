# Devpost submission text (English)

Category: **Category 3 (Event Mini Game)**

## Project name

APOGEE

## Tagline

A one-button booth game: grab a passing satellite, fling yourself higher, and carry a verifiable replay of your score on a QR code, no server needed.

## What it does

APOGEE is a 75-second arcade game built for event booths such as the Cloud9 and JetBrains booths, where it has to run unattended. You hold one button (any key, mouse, touch or gamepad button) to reel in the satellite the on-screen ring points at, and release to fling yourself upward at the speed you built. Satellites drift on their own orbits, more of them the higher you climb (each satellite has a 40 % chance to orbit in the Troposphere and 100 % in the top two layers), so there are two timings to master: *when to grab* and *when to let go*. Swing games usually hang you from fixed hooks, where only the release matters; here the hook is moving when you latch on, so the same course plays differently every attempt. Catches that gain height chain into a multiplier. You climb through five atmosphere layers, from the Troposphere to the Exosphere, and a safety net rescues you when you fall.

Around the game sits a booth kit that staff can actually run:

* attract loop with a looping house-pro run and one-line captions, so nobody needs a tutorial;
* a state machine that resets everything between visitors, ends the round if someone walks away, and keeps one full cycle under 100 seconds (measured 89 s, so one screen serves up to about 40 visitors an hour back to back);
* a leaderboard whose entries carry their button presses. Each entry is re-simulated in the background after load and after every import, and an entry that does not reproduce its score is deleted. That shows the inputs produce the score; it cannot show that a person pressed the button;
* a result card with a QR code. Scanning it opens a page that replays the run on the phone, re-checks the score and shows it as verified. There is no account and nothing is uploaded;
* a "house pro" ghost to beat on every course, which staff can replace with any visitor's round;
* a shared **booth ascent** bar: everyone's altitude adds up, and at half of the daily goal the **aurora** unlocks for later players (perfect chains worth double). The flag travels inside the replay, so verification still works;
* a hidden operator panel with an optional PIN (volume, motion, color-blind palette, toggle input for players who cannot hold a button, one input device per round, course, goal, export, hard reset, live statistics), a spectator scoreboard for a second display, offline operation after the first load (designed in, with a service worker; not yet tested offline), and accessibility settings.

## How it was built and which JetBrains tools did what

* **Kotlin Multiplatform (Kotlin 2.4.21, JetBrains)**: the entire rules engine is one Kotlin module compiled to JavaScript for the browser and to the JVM for bots, tests and verification. Sharing one codebase is what makes the verified leaderboard possible.
* **Kover 0.9.11 (JetBrains)**: line coverage of the JVM tests, simulation 92.4 %, replay codec 94.7 % (`docs/jetbrains/kover-summary.txt`).
* **IntelliJ IDEA 2026.3.2 command-line formatter**: applied the Kotlin official code style to all sources and re-checked them (`format-check.log` in the repository).
* **IntelliJ IDEA runtime (JBR 25)** runs Gradle, the tests and the bot tools; shared run configurations for IDE users are in `.run/`.
* **kotlinx.serialization and kotlinx-browser** (JetBrains libraries) for persistence and DOM access; **JetBrains Mono** for the on-screen digits.

Not used: IntelliJ IDEA's graphical interface, JetBrains Air, Junie and Rider. The repository documents exactly what ran in `docs/jetbrains/README.md`.

## Methodology (how the tool solves the category's problem)

A booth game has to work with zero explanation, finish quickly, survive a whole day with nobody babysitting it, and produce scores that staff and visitors can trust. We turned each of those into something we could test:

1. **Zero explanation**: a single input and a visible target ring. The attract loop plays a real run with captions.
2. **Short rounds and a hard cycle limit**: 75 s round, 2.5 s countdown, 12 s result page. The kiosk state machine is pure code covered by unit tests; walking away ends a round after 20 seconds.
3. **Built for a full day, measured for an hour**: no network needed after the first load (the service worker for hosted copies is designed for offline use but not yet tested offline), no external assets, bounded storage. We measured it: 500 accelerated rounds on a full board with zero errors, and a 59-minute real-time unattended run (39 rounds, zero errors, average cycle 89 s). On our GPU-less test machine the game ran at about 24 fps at 1080p; we have not measured a machine with a GPU. All raw files are in `docs/measurements`.
4. **Trustworthy scores without a server**: the simulation is deterministic. It uses only addition, subtraction, multiplication, division, square root and floor on doubles, because trigonometry gives different results on the JVM and in JavaScript (we measured it with a script, `tools/trig-probe.mjs`: the results differ between the JVM, Node and Chromium). A conformance test replays twelve JVM-recorded runs on the JVM and in Node and requires an identical score and rolling state digest; the same runs were also verified inside Chromium. The kiosk board re-simulates its stored entries in the background, and ten browser checks cover that, the one-device-per-round rule, toggle input and the operator PIN (they use real mouse and key events; the PIN check opens the panel through a test hook).
5. **Tuned difficulty**: a look-ahead bot, with adjustable timing jitter, plays seeded courses on the JVM. We used its score distributions to tune the physics: a novice-level bot still scores a few hundred points and a pro-level bot scores around 5,500. We have not run a playtest with people.

## Challenges

Replays can only be trusted if every device computes the same result, and JavaScript engines do not agree on trigonometry. We measured it bit for bit (`tools/trig-probe.mjs`), then wrote the simulation with only addition, subtraction, multiplication, division, square root and floor, and orbits that rotate by literal pre-computed steps. Keeping a kiosk honest for a full day was the other: the board has a hard size cap, every stored entry is re-checked, and the cycle timer counts simulation ticks.

## Accomplishments

Twelve recorded runs reproduce the same score and state digest on the JVM, in Node and in Chromium, and the phone replay page, the kiosk board and the tests all run the same Kotlin code.

## What's next

Testing with real visitors at a real booth: the difficulty was tuned with bots only, and we have not measured the game on a machine with a GPU.

The name fits the theme: the limit is a number on screen (7,000 m), and the booth's shared climb changes the rules for the next visitor when it is half way there.

## What is original

All code, graphics and sounds are written for this project (graphics are drawn at run time, sounds are synthesized at run time). The third-party code and fonts in the build (kotlinx libraries, a QR encoder, the webpack runtime, three open fonts) are listed in `NOTICE`, with their license texts in `THIRD_PARTY_LICENSES/`. The game uses no Riot Games assets or names and no GRID data.

## Built with

Kotlin, Kotlin Multiplatform, Kotlin/JS, Gradle, kotlinx.serialization, Canvas 2D, WebAudio, Service Worker, IntelliJ IDEA (command-line tools), JetBrains Mono

## Try it

* Play: https://bluesr10.github.io/apogee-booth-game/
* Source (Apache-2.0): https://github.com/BlueSR10/apogee-booth-game
* Video: the YouTube link in this submission's video field
* Testing instructions: open the play link, hold any key, the mouse button or a touch to start. A round takes 75 seconds. To see the operator panel press Ctrl+Shift+O. To test a result link, scan the QR code at the end of a round or open `?r=<code>` from the result card.
