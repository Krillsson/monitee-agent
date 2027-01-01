#!/usr/bin/env bash
#
# Downloads the pinned Sparkle release and unpacks it.
#
# usage: fetch.sh <directory>
#
set -euo pipefail

version=2.11.2
sha256=5bf1bedbee125ed4de7fa2499969976ba5bd8e2a5bd0c2e3a6ad8757178ac528
directory=${1:?usage: fetch.sh <directory>}

mkdir -p "$directory"
archive="$directory/Sparkle-$version.tar.xz"
curl -fsSL -o "$archive" "https://github.com/sparkle-project/Sparkle/releases/download/$version/Sparkle-$version.tar.xz"
echo "$sha256  $archive" | shasum -a 256 -c - > /dev/null
tar -xf "$archive" -C "$directory"
