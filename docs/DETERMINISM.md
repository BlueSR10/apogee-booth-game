# Determinism rules

APOGEE verifies every leaderboard entry and every shared link by **re-simulating the run**. That only works if the simulation gives bit-identical results on every device. The rules below are enforced by tests.

## What the simulation may use

* `Double` and `Int` values.
* `+ - * /`, `sqrt`, `floor`, `abs`, `min`, `max` and comparisons.
* The integer PRNG in `Rng.kt` (xorshift32 plus a murmur-style mixer).

## What it must not use

| Forbidden | Why |
|---|---|
| `sin cos tan atan atan2 exp ln pow hypot tanh cbrt` | Measured with `tools/trig-probe.mjs` (200 fixed inputs per function, raw bits compared, output in [trig-probe.json](measurements/trig-probe.json)): on these inputs `sin cos tan pow hypot cbrt` differ between the JVM and Node, `sin cos tan atan atan2 exp ln cbrt` differ between Node 26 (V8 14.6) and Chromium 156 (V8 15.6), and `hypot` differs by up to 68 of 200 inputs. `tanh` matched on these inputs but is not specified to match, so it is forbidden too. A kiosk browser that auto-updates could silently change replay results. |
| `Float` | Kotlin/JS represents `Float` as a 64-bit double, so arithmetic differs from the JVM. |
| `Long` in hot loops | Emulated in JavaScript, slow and a source of platform differences. |
| `toString()` of numbers in hashes | Formats differ (`100.0` vs `100`). The digest hashes quantized integers. |
| Wall clock, random seeds from the platform | Time is the tick counter only. |
| Unordered collections | Iteration order must not matter; the course is an `Array`. |

Orbits are advanced by rotating a relative position with literal cos/sin step values (`Tables.kt`), generated once offline and pasted as decimal literals. A decimal literal parses to the same double on every platform.

## How it is enforced

* `ConformanceTest.houseRunsReproduceJvmDigestsOnEveryPlatform`: twelve runs recorded by the JVM bot carry the score and rolling digest the JVM computed. The test replays them and requires both to match exactly. It runs in `jvmTest` (JVM) and `jsNodeTest` (Node). The same replays were checked in headless Chromium through `window.__apogee.verify`.
* `ConformanceTest.tamperedReplayDoesNotMatchTheClaimedScore`: shifting one input by one tick changes the digest.
* The digest folds position, velocity, attachment and score every 30 ticks, so a tiny numeric difference shows up immediately.

## Replay format

`base64url( rulesAndVariant(1), seed(4), ticks(varint), edgeCount(varint), edgeDeltas(varint)..., score(varint), digest(4) )`. Only button edges are stored (the twelve house-pro runs are 223 to 430 bytes). The score and digest in the link are claims; the viewer and the board always recompute them.
