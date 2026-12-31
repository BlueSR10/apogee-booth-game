# Publishing the game

The game is a static site. `./gradlew jsBrowserDistribution` writes it to `build/dist/js/productionExecutable` (`index.html`, `apogee.js`, fonts, manifest, service worker).

## GitHub Pages (what this repository uses)

1. Build: `./gradlew jvmTest jsNodeTest jsBrowserDistribution`.
2. Publish: `tools/deploy-pages.sh https://github.com/<user>/<repository>.git` copies the site to the `gh-pages` branch (with an empty `.nojekyll` file).
3. In the repository settings set **Pages > Source** to **Deploy from a branch**, branch `gh-pages`, folder `/ (root)`. The site is then served at `https://<user>.github.io/<repository>/`.
4. Open the address on another device. Check the attract screen, a round, a result link (`?r=<code>` from the QR code) and the second screen (`?screen=board`).

A GitHub Actions workflow that runs the same Gradle tasks and deploys with `actions/deploy-pages` works as well; it needs a token with the `workflow` scope to be pushed.

## Any other static host

Copy the contents of `build/dist/js/productionExecutable` to the host. Use https: the service worker that precaches the game for offline use only registers on https (or http) addresses, not on `file://`.

## Kiosk

See [OPERATOR.md](OPERATOR.md). Set "Public URL for result QR" in the operator panel to the address phones can open; when the page runs from a file or localhost, QR codes fall back to the hosted copy.
