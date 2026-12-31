# Publishing the game

The game is a static site. `./gradlew jsBrowserDistribution` writes it to `build/dist/js/productionExecutable` (`index.html`, `apogee.js`, fonts, manifest, service worker).

## GitHub Pages (what this repository uses)

1. In the repository settings, set **Pages > Source** to **GitHub Actions**.
2. Push to `main`. `.github/workflows/pages.yml` runs the JVM and Node tests, builds the site and deploys it to `https://<user>.github.io/<repository>/`.
3. Open the address on another device. Check the attract screen, a round, a result link (`?r=<code>` from the QR code) and the second screen (`?screen=board`).

Without Actions, build locally and publish the folder yourself, for example to a `gh-pages` branch together with an empty `.nojekyll` file.

## Any other static host

Copy the contents of `build/dist/js/productionExecutable` to the host. Use https: the service worker that precaches the game for offline use only registers on https (or http) addresses, not on `file://`.

## Kiosk

See [OPERATOR.md](OPERATOR.md). Set "Public URL for result QR" in the operator panel to the address phones can open; when the page runs from a file or localhost, QR codes fall back to the hosted copy.
