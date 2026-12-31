# Operator guide

1. Open `index.html` full screen (Chromium `--kiosk` works well). Touch or press a button once so audio is allowed.
2. **Before opening the booth**: open the panel and set an **operator PIN**, so visitors who press the corner cannot change settings. The panel then asks for it every time. Wrong tries are counted in the panel.
3. **Operator panel**: press and hold the top-left corner for 2 seconds, or press Ctrl+Shift+O. Settings are stored in the browser profile.
4. **Spectator screen**: open the same address with `?screen=board` in a second window on another display.
5. **House ghost**: open the panel, press "Save next round as house ghost", close it, and let a pro play one round. It replaces the bundled bot run on that course.
6. **Result QR**: put the public address of the hosted game in "Public URL for result QR" so phones can open it (the QR contains the replay, no server needed).
7. **Reset gesture**: hold the top-left corner for 2 seconds and use "Hard reset to attract". Nothing carries over to the next visitor.
8. **End of day**: "Export JSON" saves the board, then "Clear board". The booth ascent bar restarts each day automatically.

Two input options are in the panel. **One input device per round** (default on): only the kind of device that started the round (pointer, keyboard or gamepad) is read until it ends. **Toggle input**: one press grabs, the next press releases, for players who cannot hold a button.

Cycle time, walk-aways and frame rate are shown in the panel. The target is a cycle under 120 seconds.
