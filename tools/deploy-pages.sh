#!/usr/bin/env bash
# Publishes the built static site (build/dist/js/productionExecutable) to the gh-pages branch of a repository.
# usage: tools/deploy-pages.sh <git remote url>        (run ./gradlew jsBrowserDistribution first)
set -euo pipefail
remote=${1:?git remote url, for example https://github.com/<user>/<repository>.git}
site=build/dist/js/productionExecutable
[ -f "$site/index.html" ] || { echo "build the site first: ./gradlew jsBrowserDistribution" >&2; exit 1; }
tmp=$(mktemp -d)
cp -r "$site"/. "$tmp"
touch "$tmp/.nojekyll"
git -C "$tmp" init -q -b gh-pages
git -C "$tmp" add -A
git -C "$tmp" -c user.name="${GIT_AUTHOR_NAME:-apogee}" -c user.email="${GIT_AUTHOR_EMAIL:-apogee@users.noreply.github.com}" commit -q -m "Publish site"
git -C "$tmp" push -q -f "$remote" gh-pages
rm -rf "$tmp"
echo "published to the gh-pages branch of $remote"
