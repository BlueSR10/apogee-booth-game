# APOGEE demo video: storyboard

Length: 2 min 39 s (limit: under 3 minutes). Every frame of game footage is the real build, rendered
frame by frame through its capture mode (`?capture`) and Chromium; nothing is mocked up. Inputs in the footage come from
recorded bot runs, which the captions say. Narration is synthesized speech (Piper, voice "joe", dataset license CC0: https://huggingface.co/rhasspy/piper-voices, en/en_US/joe/medium/MODEL_CARD). Sound effects are re-created from the recipes in `src/jsMain/kotlin/apogee/web/Audio.kt` at the moments the game logged its events.

| # | Time | On screen | Narration (docs/video/narration.json) |
|---|---|---|---|
| 1 | 0:00 | Attract loop with the title and a house run | The three jobs of a booth game |
| 2 | 0:12 | Card: fixed hooks versus orbiting satellites, then slow-motion play | HOLD to reel in, RELEASE to fling; two timings |
| 3 | 0:28 | One full round against the house-pro ghost, middle section at 3x | Round length, ring, perfect chain, net, ghost, layers |
| 4 | 1:22 | Result card with rank and QR, then the phone replay page (emulated phone frame, same page) | QR replays and re-checks the score |
| 5 | 1:41 | Attract with booth ascent and aurora, aurora play, operator panel, second-screen scoreboard | Booth kit |
| 6 | 2:00 | Evidence cards: tests, cross-engine digests, soak, formatter | One Kotlin simulation, checked on three engines |
| 7 | 2:24 | Closing card with the play and source links | Close |
