#!/bin/sh
set -eu

label=com.krillsson.monitee.agent
prefix=${MONITEE_PREFIX:-}
minimum_java=21
here=$(CDPATH='' cd -- "$(dirname -- "$0")" && pwd -P)
dist=$(dirname -- "$here")
app_home="$prefix/Library/Application Support/Monitee Agent"
log_dir="$prefix/Library/Logs/monitee-agent"
plist="$prefix/Library/LaunchDaemons/$label.plist"
sudoers="$prefix/etc/sudoers.d/monitee-agent"
java_home_tool="$prefix/usr/libexec/java_home"

java_major() {
    "$1/bin/java" -version 2>&1 | sed -n 's/.*version "\([0-9]*\).*/\1/p' | head -n 1
}

usable_java() {
    [ -n "$1" ] && [ -x "$1/bin/java" ] && [ "$(java_major "$1")" -ge "$minimum_java" ] 2>/dev/null
}

candidates() {
    printf '%s\n' "${JAVA_HOME:-}"
    "$java_home_tool" -v "$minimum_java+" 2>/dev/null || true
    if [ -n "${SUDO_USER:-}" ]; then
        sudo -u "$SUDO_USER" "$java_home_tool" -v "$minimum_java+" 2>/dev/null || true
    fi
    for brew in "$prefix/opt/homebrew/opt" "$prefix/usr/local/opt"; do
        for jdk in "$brew"/openjdk*/libexec/openjdk.jdk/Contents/Home; do
            printf '%s\n' "$jdk"
        done
    done
}

find_java() {
    candidates | while IFS= read -r home; do
        if usable_java "$home"; then
            printf '%s\n' "$home"
            break
        fi
    done
}

if [ "$(id -u)" != 0 ]; then
    echo "Run this with sudo: sudo $0"
    exit 1
fi

java_home=$(find_java)
if [ -z "$java_home" ]; then
    echo "The agent needs Java $minimum_java or later. Install one (for example: brew install openjdk@21),"
    echo "or point to it: sudo JAVA_HOME=/path/to/jdk $0"
    exit 1
fi
echo "Using Java in $java_home"

launchctl bootout "system/$label" 2>/dev/null || true

mkdir -p "$app_home/config" "$app_home/data" "$log_dir" "$(dirname -- "$plist")" "$(dirname -- "$sudoers")"
rm -rf "$app_home/lib"
cp -R "$dist/lib" "$app_home/lib"
cp "$dist/run.sh" "$dist/sysapi-launcher" "$app_home/"
for file in "$dist"/config/*; do
    target="$app_home/config/$(basename -- "$file")"
    [ -e "$target" ] || cp "$file" "$target"
done
chown -R root:wheel "$app_home" "$log_dir"
chmod -R go-w "$app_home"
chmod -R go-rwx "$app_home/config" "$app_home/data"

sed -e "s|@APP_HOME@|$app_home|g" -e "s|@JAVA_HOME@|$java_home|g" -e "s|@LOG_DIR@|$log_dir|g" \
    "$here/$label.plist" > "$plist"
chown root:wheel "$plist"
chmod 644 "$plist"

rule=$(mktemp)
echo "%admin ALL=(root) NOPASSWD: /bin/launchctl bootstrap system $plist, /bin/launchctl bootout system/$label" > "$rule"
if visudo -cf "$rule" > /dev/null; then
    chown root:wheel "$rule"
    chmod 440 "$rule"
    mv "$rule" "$sudoers"
else
    rm -f "$rule"
    echo "Skipped the sudoers rule for the tray app, visudo rejected it"
fi

launchctl enable "system/$label"
launchctl bootstrap system "$plist"

echo "The agent is installed in $app_home and starts at boot."
echo "Set your user and password in $app_home/config/configuration.yml,"
echo "then restart it: sudo launchctl kickstart -k system/$label"
echo "Logs are in $log_dir"
