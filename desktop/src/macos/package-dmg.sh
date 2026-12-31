#!/usr/bin/env bash
#
# Turns the tray app's app image into "Monitee Agent.app" with the agent and its launchd daemon
# inside, and wraps it in a dmg. The tray app and the agent share one runtime, so it is a full jlink
# of the build JDK, java launcher included, in place of the trimmed one jpackage made.
#
# Signs with MACOS_SIGNING_IDENTITY (ad hoc when it is unset) and notarizes when
# MACOS_NOTARY_KEY, MACOS_NOTARY_KEY_ID and MACOS_NOTARY_ISSUER are set.
#
# usage: package-dmg.sh <app image> <agent dir> <output dir> <version>
#
set -euo pipefail

usage="usage: package-dmg.sh <app image> <agent dir> <output dir> <version>"
app_image=${1:?$usage}
agent=${2:?$usage}
out=${3:?$usage}
version=${4:?$usage}
identity=${MACOS_SIGNING_IDENTITY:--}
here=$(CDPATH='' cd -- "$(dirname -- "$0")" && pwd -P)
java_home=${JAVA_HOME:-$(/usr/libexec/java_home -v 21)}
name="Monitee Agent"
stage="$out/stage"
app="$stage/$name.app"
dmg="$out/Monitee-Agent-$version.dmg"
entitlements="$here/entitlements.plist"

if [ "$identity" = "-" ]; then
    timestamp=--timestamp=none
else
    timestamp=--timestamp
fi

sign() {
    local output
    if ! output=$(codesign --force --options runtime --entitlements "$entitlements" "$timestamp" --sign "$identity" "$@" 2>&1); then
        echo "$output" >&2
        return 1
    fi
}

is_mach_o() {
    file -b "$1" | grep -q 'Mach-O'
}

sign_jar_natives() {
    local jar=$1 work entries
    if unzip -Z1 "$jar" | grep -qE '^META-INF/[^/]+\.SF$'; then
        return 0
    fi
    entries=$(unzip -Z1 "$jar" | grep -E '\.(dylib|jnilib)$' || true)
    if [ -n "$entries" ]; then
        work=$(mktemp -d)
        printf '%s\n' "$entries" | (cd "$work" && xargs unzip -q "$jar")
        printf '%s\n' "$entries" | while IFS= read -r entry; do
            if is_mach_o "$work/$entry"; then
                sign "$work/$entry"
            fi
        done
        printf '%s\n' "$entries" | (cd "$work" && xargs zip -q "$jar")
        rm -rf "$work"
    fi
}

rm -rf "$out"
mkdir -p "$stage"
ditto "$app_image" "$app"

echo "Building the helper"
swiftc -O -target "$(uname -m)-apple-macos13" -o "$app/Contents/MacOS/monitee-agent-helper" "$here/helper/main.swift"

echo "Replacing the runtime"
runtime_home="$app/Contents/runtime/Contents/Home"
rm -rf "$runtime_home"
"$java_home/bin/jlink" --add-modules ALL-MODULE-PATH --strip-debug --no-man-pages --no-header-files \
    --compress=zip-6 --output "$runtime_home"

echo "Adding the agent"
mkdir -p "$app/Contents/Resources/agent" "$app/Contents/Library/LaunchDaemons"
ditto "$agent" "$app/Contents/Resources/agent"
cp "$here/com.krillsson.monitee.agent.plist" "$app/Contents/Library/LaunchDaemons/"

echo "Signing as $identity"
find "$app" -name '*.jar' -type f | while IFS= read -r jar; do
    sign_jar_natives "$(cd "$(dirname "$jar")" && pwd -P)/$(basename "$jar")"
done
main_executable="$app/Contents/MacOS/$(/usr/libexec/PlistBuddy -c 'Print :CFBundleExecutable' "$app/Contents/Info.plist")"
find "$app" -type f | awk '{ print gsub("/", "/"), $0 }' | sort -rn | cut -d' ' -f2- | while IFS= read -r file; do
    if [ "$file" != "$main_executable" ] && is_mach_o "$file"; then
        sign "$file"
    fi
done
if [ -d "$app/Contents/runtime" ]; then
    sign "$app/Contents/runtime"
fi
sign "$app"
codesign --verify --deep --strict "$app"

echo "Building $dmg"
python3 -m venv "$out/venv"
"$out/venv/bin/pip" install --quiet --disable-pip-version-check --only-binary :all: --require-hashes -r "$here/dmg/requirements.txt"
"$out/venv/bin/dmgbuild" -s "$here/dmg/settings.py" -D app="$app" -D background="$here/dmg/background.png" "$name" "$dmg" > /dev/null
rm -rf "$stage" "$out/venv"
if [ "$identity" != "-" ]; then
    codesign --force --timestamp --sign "$identity" "$dmg"
fi

if [ -n "${MACOS_NOTARY_KEY:-}" ] && [ -n "${MACOS_NOTARY_KEY_ID:-}" ] && [ -n "${MACOS_NOTARY_ISSUER:-}" ]; then
    echo "Notarizing"
    result=$(xcrun notarytool submit "$dmg" --key "$MACOS_NOTARY_KEY" --key-id "$MACOS_NOTARY_KEY_ID" \
        --issuer "$MACOS_NOTARY_ISSUER" --wait --output-format json)
    echo "$result"
    if ! echo "$result" | grep -q '"status":"Accepted"'; then
        id=$(echo "$result" | sed -n 's/.*"id":"\([^"]*\)".*/\1/p')
        xcrun notarytool log "$id" --key "$MACOS_NOTARY_KEY" --key-id "$MACOS_NOTARY_KEY_ID" --issuer "$MACOS_NOTARY_ISSUER" || true
        exit 1
    fi
    xcrun stapler staple "$dmg"
fi

echo "Built $dmg"
