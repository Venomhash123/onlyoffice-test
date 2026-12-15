#!/usr/bin/env bash
# Fetches the big upstream repositories at the commits pinned in upstream.txt
# (core, sdkjs, fonts, ...). Their source is not copied into this repository.
set -euo pipefail
cd "$(dirname "${BASH_SOURCE[0]}")/.."
while read -r name sha; do
    [ -z "${name:-}" ] && continue
    if [ -d "$name/.git" ] && [ "$(git -C "$name" rev-parse HEAD)" = "$sha" ]; then
        echo "$name already at $sha"
        continue
    fi
    rm -rf "$name"
    mkdir "$name"
    git -C "$name" init -q
    git -C "$name" remote add origin "https://github.com/Euro-Office/$name.git"
    GIT_LFS_SKIP_SMUDGE=1 git -C "$name" fetch -q --depth 1 origin "$sha"
    git -C "$name" checkout -q FETCH_HEAD
    echo "fetched $name @ $sha"
done < upstream.txt
