#!/usr/bin/env bash
#
# Writes the signed Sparkle feed for a dmg, with that release as its only item. The app reads it from
# the latest GitHub release. Takes the private key from SPARKLE_PRIVATE_KEY and checks the signature
# against the public key in the app, so a mismatch fails here and not on every Mac.
#
# usage: appcast.sh <app> <dmg> <release notes> <output file>
#
set -euo pipefail

usage="usage: appcast.sh <app> <dmg> <release notes> <output file>"
app=${1:?$usage}
dmg=${2:?$usage}
notes=${3:?$usage}
output=${4:?$usage}
: "${SPARKLE_PRIVATE_KEY:?is not set}"
here=$(CDPATH='' cd -- "$(dirname -- "$0")" && pwd -P)
repository=https://github.com/Krillsson/monitee-agent
work=$(mktemp -d)
trap 'rm -rf "$work"' EXIT

plist() {
    /usr/libexec/PlistBuddy -c "Print :$1" "$app/Contents/Info.plist"
}

sign_update() {
    printf '%s' "$SPARKLE_PRIVATE_KEY" | "$work/bin/sign_update" --ed-key-file - "$@"
}

"$here/fetch.sh" "$work"
version=$(plist CFBundleVersion)
signature=$(sign_update -p "$dmg")
swift "$here/verify.swift" "$(plist SUPublicEDKey)" "$signature" "$dmg"

cat > "$output" <<XML
<?xml version="1.0" encoding="utf-8"?>
<rss version="2.0" xmlns:sparkle="http://www.andymatuschak.org/xml-namespaces/sparkle">
  <channel>
    <title>Monitee Agent</title>
    <sparkle:bundleIdentifier>$(plist CFBundleIdentifier)</sparkle:bundleIdentifier>
    <item>
      <title>$version</title>
      <pubDate>$(LC_ALL=C date -u '+%a, %d %b %Y %H:%M:%S +0000')</pubDate>
      <sparkle:version>$version</sparkle:version>
      <sparkle:shortVersionString>$version</sparkle:shortVersionString>
      <sparkle:minimumSystemVersion>$(plist LSMinimumSystemVersion)</sparkle:minimumSystemVersion>
      <sparkle:hardwareRequirements>$(lipo -archs "$app/Contents/MacOS/monitee-agent-helper")</sparkle:hardwareRequirements>
      <description sparkle:format="markdown"><![CDATA[$(sed "s#](docs/#]($repository/blob/$version/docs/#g" "$notes")]]></description>
      <enclosure url="$repository/releases/download/$version/$(basename "$dmg")" length="$(stat -f %z "$dmg")" type="application/octet-stream" sparkle:edSignature="$signature"/>
    </item>
  </channel>
</rss>
XML
sign_update "$output"
sign_update --verify "$output"
