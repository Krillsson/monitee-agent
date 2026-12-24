#!/usr/bin/env bash
#
# usage: service-test.sh [shell]
# Runs src/mac/install-service.sh and uninstall-service.sh under the given shell (default sh) with
# MONITEE_PREFIX pointing into a scratch directory and fakes for id, launchctl, visudo, chown, sudo
# and java_home, whose behaviour each case picks through FAKE_* variables.
#
# Each check is a condition string evaluated later, so the single quotes are deliberate.
# shellcheck disable=SC2016,SC2034,SC2294
set -uo pipefail

shell="${1:-sh}"
repo="$(cd "$(dirname "$0")/../../.." && pwd)"
work="$(cd "$(mktemp -d)" && pwd -P)"
trap 'rm -rf "$work"' EXIT
failures=0
label=com.krillsson.monitee.agent

make_jdk() {
    mkdir -p "$1/bin"
    cat > "$1/bin/java" <<FAKE
#!/bin/sh
echo 'openjdk version "$2.0.1" 2026-01-20' >&2
FAKE
    chmod +x "$1/bin/java"
}

setup() {
    root="$work/root"
    dist="$work/dist"
    app_home="$root/Library/Application Support/Monitee Agent"
    plist="$root/Library/LaunchDaemons/$label.plist"
    sudoers="$root/etc/sudoers.d/monitee-agent"
    rm -rf "${work:?}/root" "${work:?}/dist" "${work:?}/bin" "${work:?}/calls" "${work:?}/jdks"
    mkdir -p "$dist/lib" "$dist/config" "$dist/macos" "$work/bin" "$work/calls" "$root/usr/libexec"
    echo new > "$dist/lib/sysapi-all.jar"
    echo run > "$dist/run.sh"
    echo launcher > "$dist/sysapi-launcher"
    echo shipped > "$dist/config/configuration.yml"
    echo shipped > "$dist/config/application.properties"
    cp "$repo/src/mac/"* "$dist/macos/"

    cat > "$work/bin/id" <<'FAKE'
#!/bin/sh
echo "${FAKE_UID:-0}"
FAKE
    cat > "$work/bin/launchctl" <<FAKE
#!/bin/sh
echo "\$*" >> "$work/calls/launchctl"
FAKE
    cat > "$work/bin/visudo" <<FAKE
#!/bin/sh
cp "\$2" "$work/calls/visudo-checked"
exit "\${FAKE_VISUDO_EXIT:-0}"
FAKE
    cat > "$work/bin/chown" <<'FAKE'
#!/bin/sh
FAKE
    cat > "$work/bin/sudo" <<FAKE
#!/bin/sh
echo "\$*" >> "$work/calls/sudo"
shift 2
FAKE_AS_USER=1 exec "\$@"
FAKE
    cat > "$root/usr/libexec/java_home" <<'FAKE'
#!/bin/sh
if [ -n "${FAKE_AS_USER:-}" ]; then home=${FAKE_USER_JDK:-}; else home=${FAKE_SYSTEM_JDK:-}; fi
[ -n "$home" ] || exit 1
echo "$home"
FAKE
    chmod +x "$work/bin/"* "$root/usr/libexec/java_home"
}

run_script() {
    (cd "$work" && unset JAVA_HOME SUDO_USER && export PATH="$work/bin:$PATH" MONITEE_PREFIX="$root" \
        ${FAKE_JAVA_HOME:+JAVA_HOME="$FAKE_JAVA_HOME"} ${FAKE_SUDO_USER:+SUDO_USER="$FAKE_SUDO_USER"} \
        && "$shell" "$dist/macos/$1" > "$work/calls/output" 2>&1)
    status=$?
}

check() {
    local description="$1"
    shift
    if ! eval "$@"; then
        echo "FAIL [$current]: $description"
        sed 's/^/    | /' "$work/calls/output" 2>/dev/null
        failures=$((failures + 1))
    fi
}

plist_java_home() { grep -A1 '<key>JAVA_HOME</key>' "$plist" | sed -n 's|.*<string>\(.*\)</string>.*|\1|p'; }
bootstrapped() { grep -qx "bootstrap system $plist" "$work/calls/launchctl" 2>/dev/null; }

run_case() {
    current="$1"
    shift
    unset FAKE_UID FAKE_JAVA_HOME FAKE_SUDO_USER FAKE_SYSTEM_JDK FAKE_USER_JDK FAKE_VISUDO_EXIT
    "$@"
}

case_refuses_to_run_without_root() {
    setup
    export FAKE_UID=501 FAKE_JAVA_HOME="$work/jdks/21"
    make_jdk "$work/jdks/21" 21
    run_script install-service.sh
    check "exits 1" '[ "$status" = 1 ]'
    check "asks for sudo" 'grep -q "Run this with sudo" "$work/calls/output"'
    check "installs nothing" '[ ! -e "$app_home" ]'
}

case_installs_and_starts_the_daemon() {
    setup
    make_jdk "$work/jdks/21" 21
    export FAKE_JAVA_HOME="$work/jdks/21"
    run_script install-service.sh
    check "exits 0" '[ "$status" = 0 ]'
    check "copies the jar" 'grep -q new "$app_home/lib/sysapi-all.jar"'
    check "copies the launcher and run.sh" '[ -f "$app_home/sysapi-launcher" ] && [ -f "$app_home/run.sh" ]'
    check "copies the config" 'grep -q shipped "$app_home/config/configuration.yml"'
    check "creates the data directory" '[ -d "$app_home/data" ]'
    check "points the plist at run.sh" 'grep -q "<string>$app_home/run.sh</string>" "$plist"'
    check "bakes JAVA_HOME into the plist" '[ "$(plist_java_home)" = "$work/jdks/21" ]'
    check "leaves no placeholders" '! grep -q "@[A-Z_]*@" "$plist"'
    check "stops a running copy first" '[ "$(head -n 1 "$work/calls/launchctl")" = "bootout system/$label" ]'
    check "bootstraps the daemon" bootstrapped
    check "lets admins start and stop it" 'grep -qx "%admin ALL=(root) NOPASSWD: /bin/launchctl bootstrap system $plist, /bin/launchctl bootout system/$label" "$sudoers"'
}

case_keeps_the_config_on_reinstall() {
    setup
    make_jdk "$work/jdks/21" 21
    export FAKE_JAVA_HOME="$work/jdks/21"
    mkdir -p "$app_home/config" "$app_home/lib"
    echo edited > "$app_home/config/configuration.yml"
    echo old > "$app_home/lib/stale.jar"
    run_script install-service.sh
    check "keeps the edited config" 'grep -q edited "$app_home/config/configuration.yml"'
    check "adds a config file that was missing" 'grep -q shipped "$app_home/config/application.properties"'
    check "replaces the old jars" '[ ! -e "$app_home/lib/stale.jar" ] && grep -q new "$app_home/lib/sysapi-all.jar"'
}

case_skips_a_java_older_than_21() {
    setup
    make_jdk "$work/jdks/17" 17
    make_jdk "$work/jdks/system" 21
    export FAKE_JAVA_HOME="$work/jdks/17" FAKE_SYSTEM_JDK="$work/jdks/system"
    run_script install-service.sh
    check "uses the system JDK" '[ "$(plist_java_home)" = "$work/jdks/system" ]'
}

case_finds_the_java_of_the_user_running_sudo() {
    setup
    make_jdk "$work/jdks/user" 25
    export FAKE_SUDO_USER=alice FAKE_USER_JDK="$work/jdks/user"
    run_script install-service.sh
    check "asks java_home as that user" 'grep -q "^-u alice " "$work/calls/sudo"'
    check "uses their JDK" '[ "$(plist_java_home)" = "$work/jdks/user" ]'
}

case_finds_a_homebrew_java() {
    setup
    make_jdk "$root/opt/homebrew/opt/openjdk@21/libexec/openjdk.jdk/Contents/Home" 21
    run_script install-service.sh
    check "uses the Homebrew JDK" '[ "$(plist_java_home)" = "$root/opt/homebrew/opt/openjdk@21/libexec/openjdk.jdk/Contents/Home" ]'
}

case_stops_when_there_is_no_java() {
    setup
    run_script install-service.sh
    check "exits 1" '[ "$status" = 1 ]'
    check "says what to install" 'grep -q "brew install openjdk@21" "$work/calls/output"'
    check "installs nothing" '[ ! -e "$app_home" ] && [ ! -e "$plist" ]'
    check "starts nothing" '! bootstrapped'
}

case_still_installs_when_visudo_rejects_the_rule() {
    setup
    make_jdk "$work/jdks/21" 21
    export FAKE_JAVA_HOME="$work/jdks/21" FAKE_VISUDO_EXIT=1
    run_script install-service.sh
    check "exits 0" '[ "$status" = 0 ]'
    check "writes no sudoers rule" '[ ! -e "$sudoers" ]'
    check "says so" 'grep -q "Skipped the sudoers rule" "$work/calls/output"'
    check "bootstraps the daemon" bootstrapped
}

case_uninstall_keeps_config_and_data() {
    setup
    make_jdk "$work/jdks/21" 21
    export FAKE_JAVA_HOME="$work/jdks/21"
    run_script install-service.sh
    echo history > "$app_home/data/sysapi.db"
    run_script uninstall-service.sh
    check "exits 0" '[ "$status" = 0 ]'
    check "stops the daemon" '[ "$(tail -n 1 "$work/calls/launchctl")" = "bootout system/$label" ]'
    check "removes the plist and the sudoers rule" '[ ! -e "$plist" ] && [ ! -e "$sudoers" ]'
    check "removes the program" '[ ! -e "$app_home/lib" ] && [ ! -e "$app_home/sysapi-launcher" ]'
    check "keeps config and data" '[ -f "$app_home/config/configuration.yml" ] && [ -f "$app_home/data/sysapi.db" ]'
}

for test_case in $(declare -F | awk '{print $3}' | grep '^case_'); do
    run_case "$test_case" "$test_case"
done

if [ "$failures" -gt 0 ]; then
    echo "$failures macOS service check(s) failed under $shell"
    exit 1
fi
echo "All macOS service checks passed under $shell"
