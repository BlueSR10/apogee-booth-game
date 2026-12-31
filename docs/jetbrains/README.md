# JetBrains tools in this project

This page lists what was actually run, so every claim can be checked against a file in the repository.

| Tool | What it did here | Evidence |
|---|---|---|
| **Kotlin 2.4.21 and the Kotlin Multiplatform Gradle plugin** (JetBrains) | One simulation compiled to JavaScript (Kotlin/JS IR, ES2015) for the browser and to JVM bytecode for bots and verification. `commonMain` is shared by both targets. | [build.gradle.kts](../../build.gradle.kts), `jvmTest` and `jsNodeTest` results in the README, [DETERMINISM.md](../DETERMINISM.md) |
| **IntelliJ IDEA 2026.3.2 command-line formatter** (`bin/format.sh`) | Applied the Kotlin official code style to all Kotlin sources, then re-checked them in `-dry` mode: every scanned file is well formed (the count is in the log). | [format-check.log](format-check.log), [.editorconfig](../../.editorconfig), [.idea/codeStyles](../../.idea/codeStyles) |
| **Kover 0.9.11** (JetBrains Kotlin code coverage Gradle plugin) | Measured line coverage of the `jvmTest` run: simulation 92.4 %, replay codec 94.7 %, booth logic 74.2 %. The bot and tool packages are run by hand and show 0 %. | [kover-summary.txt](kover-summary.txt) |
| **IntelliJ IDEA runtime (JBR 25)** | The JDK that runs Gradle, the tests and the bot tools. | `JAVA_HOME` in the commands in the README |
| **Shared run configurations** | One-click Gradle tasks for IDE users: `jvmTest`, `jsNodeTest`, `jsBrowserDistribution`, `botSweep`. Provided for IDE users; they have not been run inside an IDE in this project (the same Gradle tasks were run from the command line). | [.run/](../../.run) |
| **kotlinx.serialization, kotlinx-browser** (JetBrains libraries) | Settings, board persistence and the DOM bindings. | `build.gradle.kts` |
| **JetBrains Mono** (OFL font) | Digits for altitude, timer and scores on screen. | [NOTICE](../../NOTICE) |

## Tried but not working in this environment

* `bin/inspect.sh` (headless inspections): the IDE opened a hand-written project model but stopped with "The JDK is not configured properly ... not found", so no inspection report is claimed.

## Not used

IntelliJ IDEA's graphical interface, JetBrains Air, Junie and Rider were not used to build this project, and no screenshots of them are included. The `.idea/` folder contains only shared code-style files; `.junie/` and `.air/` are absent because those tools were not run.
