# Architecture

```mermaid
flowchart LR
  subgraph common["commonMain (Kotlin, runs on JVM and JS)"]
    SIM["sim: World, Course, Rng, Tables"]
    REP["replay: Run, Recorder, Replay, Codec"]
    BOOTH["booth: Kiosk, Board, Callsign, Qr, HouseRuns"]
  end
  subgraph js["jsMain (browser)"]
    GAME["Game: loop, kiosk wiring, result card"]
    REND["Renderer: Canvas2D"]
    AUD["Audio: WebAudio synth"]
    UI["Ui, Operator, Viewer, Spectator"]
    STORE["Persist: localStorage"]
  end
  subgraph jvm["jvmMain"]
    BOT["Bot + Planner: look-ahead macros"]
    TOOLS["Sweep, GenHouse"]
  end
  SIM --> REP --> BOOTH
  BOOTH --> GAME
  SIM --> REND
  GAME --> REND
  GAME --> AUD
  GAME --> UI
  GAME --> STORE
  SIM --> BOT --> TOOLS
  TOOLS -- "house runs (generated Kotlin)" --> BOOTH
```

## Rules of the road

1. `sim` knows nothing about the platform. Rendering and audio only read it.
2. A round is `(rules version, variant, seed, button edges)`. The score is always recomputed.
3. The kiosk state machine is pure: it gets `tick()`, `press()`, `release()` and decides the mode. All visitor-specific state is rebuilt on `hardReset()`.
4. The browser app has no network dependency. Everything is bundled and precached.
5. Randomness in the renderer (clouds, stars, particles) is visual only and never feeds back.

## Difficulty tuning with bots

`Planner` plays macro actions (wait, press until latched, hold n ticks, release) on copies of the world and ranks them by mechanical energy plus a reach bonus. `Bot` perturbs the timing (jitter in ticks) and picks among its top-k choices to imitate less precise players. `botSweep` prints score statistics per skill level; the rules constants in `Constants.kt` were tuned so a "pro" bot scores around 5,500 points, an "average" bot around 1,000 and a "novice" still scores a few hundred (see `docs/measurements/bot-sweep.txt`).
