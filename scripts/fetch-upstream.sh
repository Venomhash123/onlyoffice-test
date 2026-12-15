#!/usr/bin/env bash
# Fetches the big upstream repositories at the commits pinned in upstream.txt
# (core, sdkjs, fonts, ...). Their source is not copied into this repository.
set -euo pipefail
cd "$(dirname "${BASH_SOURCE[0]}")/.."
while read -r name sha; do
    [ -z "${name:-}" ] && continue
    if [ -f "$name/.vendored" ]; then
        echo "$name is stored in this repository"
        continue
    fi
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

# Libraries that were git submodules inside the vendored repos: path, url, commit
while read -r path url sha; do
    [ -z "${path:-}" ] && continue
    if [ -f "$path/.vendored" ]; then
        echo "$path is stored in this repository"
        continue
    fi
    if [ -d "$path/.git" ] && [ "$(git -C "$path" rev-parse HEAD)" = "$sha" ]; then
        echo "$path already at $sha"
        continue
    fi
    rm -rf "$path"
    mkdir -p "$path"
    git -C "$path" init -q
    git -C "$path" remote add origin "$url"
    git -C "$path" fetch -q --depth 1 origin "$sha"
    git -C "$path" checkout -q FETCH_HEAD
    echo "fetched $path @ $sha"
done < upstream-extra.txt
