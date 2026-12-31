#!/usr/bin/env bash
#
# Prints the notes of a version from CHANGES.md.
#
# usage: release-notes.sh <version>
#
set -euo pipefail

version=${1:?usage: release-notes.sh <version>}
awk -v heading="### $version" '$0 == heading {found=1; next} found && /^### /{exit} found{print}' "$(dirname "$0")/../CHANGES.md"
