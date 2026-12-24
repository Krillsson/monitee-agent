#!/bin/sh
set -eu

label=com.krillsson.monitee.agent
prefix=${MONITEE_PREFIX:-}
app_home="$prefix/Library/Application Support/Monitee Agent"
plist="$prefix/Library/LaunchDaemons/$label.plist"
sudoers="$prefix/etc/sudoers.d/monitee-agent"

if [ "$(id -u)" != 0 ]; then
    echo "Run this with sudo: sudo $0"
    exit 1
fi

launchctl bootout "system/$label" 2>/dev/null || true
rm -f "$plist" "$sudoers"
rm -rf "$app_home/lib" "$app_home/run.sh" "$app_home/sysapi-launcher"

echo "The agent service is removed. Your config and data are left in $app_home"
