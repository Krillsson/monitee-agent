#!/usr/bin/env bash
#
# Turns the tray app's app image into "Monitee Agent.app" with the agent, its launchd daemon and
# Sparkle inside. The tray app and the agent share one runtime, so it is a full jlink of the build
# JDK, java launcher included, in place of the trimmed one jpackage made. The app is not signed,
# package-dmg.sh does that.
#
# Without sparkle/public-key the app has no Sparkle and links to the release page for updates.
#
# usage: assemble-app.sh <app image> <agent dir> <output dir> <version>
#
set -euo pipefail

usage="usage: assemble-app.sh <app image> <agent dir> <output dir> <version>"
app_image=${1:?$usage}
agent=${2:?$usage}
out=${3:?$usage}
version=${4:?$usage}
here=$(CDPATH='' cd -- "$(dirname -- "$0")" && pwd -P)
java_home=${JAVA_HOME:-$(/usr/libexec/java_home -v 21)}
app="$out/Monitee Agent.app"
public_key=$(cat "$here/sparkle/public-key" 2> /dev/null || true)

plist() {
    /usr/libexec/PlistBuddy -c "$1" "$app/Contents/Info.plist"
}

rm -rf "$out"
mkdir -p "$out"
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

# jpackage refuses versions that start with 0, and Sparkle compares these
plist "Set :CFBundleVersion $version"
plist "Set :CFBundleShortVersionString $version"

if [ -n "$public_key" ]; then
    echo "Adding Sparkle"
    sparkle="$out/sparkle"
    "$here/sparkle/fetch.sh" "$sparkle"
    mkdir -p "$app/Contents/Frameworks"
    ditto "$sparkle/Sparkle.framework" "$app/Contents/Frameworks/Sparkle.framework"
    # Only sandboxed apps need the XPC services
    rm -rf "$app/Contents/Frameworks/Sparkle.framework/XPCServices" "$app/Contents/Frameworks/Sparkle.framework/Versions/B/XPCServices"
    clang -dynamiclib -fobjc-arc -O2 -Wall -Werror -target "$(uname -m)-apple-macos13" \
        -I "$java_home/include" -I "$java_home/include/darwin" -F "$sparkle" -framework Sparkle -framework Cocoa \
        -Wl,-rpath,@loader_path -install_name @rpath/libmonitee-sparkle.dylib \
        -o "$app/Contents/Frameworks/libmonitee-sparkle.dylib" "$here/sparkle/bridge.m"
    rm -rf "$sparkle"
    plist "Add :SUFeedURL string https://github.com/Krillsson/monitee-agent/releases/latest/download/appcast.xml"
    plist "Add :SUPublicEDKey string $public_key"
    # The agent's update check offers the update, Sparkle installs it
    plist "Add :SUEnableAutomaticChecks bool false"
    plist "Add :SUAllowsAutomaticUpdates bool false"
    plist "Add :SUVerifyUpdateBeforeExtraction bool true"
    plist "Add :SURequireSignedFeed bool true"
    plist "Add :SURequireFeedBundleIdentifier bool true"
    plist "Add :SUAllowsPackageUpdates bool false"
fi
