#!/usr/bin/env bash
# Publica a pasta $1 num branch próprio ($2), para revisar resultados sem precisar de login.
set -e
SRC="$1"; BRANCH="$2"
[ -d "$SRC" ] || { echo "nada para publicar"; exit 0; }
TMP=$(mktemp -d)
cp -r "$SRC"/. "$TMP"/
git config user.name "ci"
git config user.email "ci@users.noreply.github.com"
git checkout --orphan "tmp-$BRANCH"
git rm -rfq . || true
git clean -fdxq || true
cp -r "$TMP"/. .
echo "run=${GITHUB_RUN_NUMBER} sha=${GITHUB_SHA}" > RUN.txt
git add -A
git commit -qm "CI ${GITHUB_RUN_NUMBER}: $BRANCH"
git push -f origin "HEAD:$BRANCH"
