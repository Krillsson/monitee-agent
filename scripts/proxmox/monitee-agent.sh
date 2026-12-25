#!/usr/bin/env bash
set -Eeuo pipefail

repo="Krillsson/monitee-agent"
config="/opt/sys-api/config/configuration.yml"
properties="/opt/sys-api/config/application.properties"
marker="# Managed by the Monitee Proxmox VE installer. Run it again to change these, edits here are overwritten."
pve_user="monitee@pve"
power_role="MoniteePower"
user_comment="Created by the Monitee Proxmox VE installer"
node="$(hostname)"
token="agent-${node}"
token_id="${pve_user}!${token}"

red=$'\e[31m'
green=$'\e[32m'
yellow=$'\e[33m'
blue=$'\e[36m'
bold=$'\e[1m'
reset=$'\e[0m'

info() { echo "${blue}•${reset} $*"; }
ok() { echo "${green}✔${reset} $*"; }
warn() { echo "${yellow}!${reset} $*" >&2; }
fail() {
  echo "${red}✖${reset} $*" >&2
  exit 1
}

trap 'fail "Stopped at line ${LINENO}: ${BASH_COMMAND%% *} failed"' ERR

require_host() {
  [[ "$(id -u)" -eq 0 ]] || fail "Run this as root on the Proxmox VE host."
  { command -v pveversion >/dev/null && [[ -d /etc/pve ]]; } || fail "This is not a Proxmox VE host."
  [[ $- != *x* ]] || fail "Run this without tracing (bash -x), it would print the API token."
  case "$(uname -m)" in
  x86_64 | amd64) arch="amd64" ;;
  aarch64 | arm64) arch="arm64" ;;
  *) fail "There is no Monitee agent build for $(uname -m)." ;;
  esac
}

installed() {
  [[ "$(dpkg-query -W -f='${Status}' sysapi 2>/dev/null || true)" == "install ok installed" ]]
}

require_installed() {
  installed || fail "The Monitee agent is not installed. Run this without arguments to install it."
}

confirm() {
  local question="$1"
  [[ "${MONITEE_YES:-}" == "1" ]] && return 0
  [[ -t 0 ]] || fail "${question} Set MONITEE_YES=1 to answer yes without a terminal."
  whiptail --title "Monitee agent" --yesno "$question" 12 70
}

choose_power() {
  case "${MONITEE_POWER:-}" in
  yes) return 0 ;;
  no) return 1 ;;
  esac
  [[ -t 0 ]] || return 1
  whiptail --title "Monitee agent" --defaultno --yesno \
    "Allow the app to start, shut down and reboot VMs and containers?\n\nThis gives the API token VM.PowerMgmt on /vms. Everything else stays read-only." 12 70
}

install_dependencies() {
  local missing=()
  command -v smartctl >/dev/null || missing+=(smartmontools)
  command -v jq >/dev/null || missing+=(jq)
  if ((${#missing[@]})); then
    info "Installing ${missing[*]}"
    apt-get update -qq || warn "apt-get update failed for some repositories, installing from the ones that answered"
    DEBIAN_FRONTEND=noninteractive apt-get install -y -qq --no-install-recommends "${missing[@]}" >/dev/null
  fi
}

latest_release() {
  curl -fsSL "https://api.github.com/repos/${repo}/releases/latest"
}

installed_version() {
  dpkg-query -W -f='${Version}' sysapi 2>/dev/null || true
}

deploy_release() {
  local release="$1" url version workdir
  version="$(jq -r '.tag_name' <<<"$release")"
  url="$(jq -r 'first(.assets[] | select(.name | endswith("_all.deb")) | .browser_download_url) // empty' <<<"$release")"
  [[ -n "$url" ]] || fail "Release ${version} has no .deb to install."
  workdir="$(mktemp -d)"
  info "Downloading the Monitee agent ${version}"
  curl -fsSL -o "${workdir}/sysapi.deb" "$url"
  chmod 644 "${workdir}/sysapi.deb"
  info "Installing the Monitee agent ${version}"
  DEBIAN_FRONTEND=noninteractive apt-get install -y -qq --no-install-recommends \
    -o Dpkg::Options::=--force-confold "${workdir}/sysapi.deb" >/dev/null
  rm -rf "$workdir"
  ok "Installed the Monitee agent ${version}"
}

check_native_runtime() {
  local binary="/opt/sys-api/native/linux-${arch}/sysapi"
  [[ -x "$binary" ]] || fail "The package has no native build for linux-${arch}."
  "$binary" --native-probe >/dev/null 2>&1 ||
    fail "The native build cannot run on this host. Install Java 21 (apt install openjdk-21-jre-headless on Proxmox VE 9) and run this again."
}

managed_value() {
  local key="$1"
  [[ -f "$config" ]] || return 0
  awk -v marker="$marker" -v key="$key" '
    $0 == marker { managed = 1; next }
    managed && $1 == key ":" { sub(/^[^:]*:[ ]*/, ""); gsub(/^"|"$/, ""); print; exit }
  ' "$config"
}

pve_json() {
  pveum "$@" --output-format json
}

ensure_user() {
  if ! pve_json user list | jq -e --arg id "$pve_user" '.[] | select(.userid == $id)' >/dev/null; then
    pveum user add "$pve_user" --comment "$user_comment"
    ok "Created the Proxmox VE user ${pve_user}"
  fi
  pveum acl modify / --users "$pve_user" --roles PVEAuditor
}

token_exists() {
  pve_json user token list "$pve_user" | jq -e --arg t "$token" '.[] | select(.tokenid == $t)' >/dev/null
}

api_answers() {
  [[ "$(curl -s -o /dev/null -w '%{http_code}' "$@" "https://${node}:8006/api2/json/version" || true)" != "000" ]]
}

ca_option() {
  if api_answers --cacert /etc/pve/pve-root-ca.pem; then
    echo "/etc/pve/pve-root-ca.pem"
  elif api_answers; then
    echo ""
  else
    fail "Cannot reach the Proxmox VE API at https://${node}:8006 with a verified certificate."
  fi
}

token_works() {
  local secret="$1" ca="$2"
  [[ -n "$secret" ]] || return 1
  curl -fs -o /dev/null ${ca:+--cacert "$ca"} -H @- "https://${node}:8006/api2/json/version" <<<"Authorization: PVEAPIToken=${token_id}=${secret}"
}

ensure_token() {
  local ca="$1"
  secret="$(managed_value secret)"
  if token_exists && token_works "$secret" "$ca"; then
    ok "Kept the API token ${token_id}"
  else
    if token_exists; then
      pveum user token remove "$pve_user" "$token"
    fi
    secret="$(pve_json user token add "$pve_user" "$token" --privsep 1 | jq -r '.value')"
    [[ -n "$secret" && "$secret" != "null" ]] || fail "Proxmox VE did not return a secret for ${token_id}."
    ok "Created the API token ${token_id}"
  fi
  pveum acl modify / --tokens "$token_id" --roles PVEAuditor
}

apply_power() {
  if choose_power; then
    if ! pve_json role list | jq -e --arg r "$power_role" '.[] | select(.roleid == $r)' >/dev/null; then
      pveum role add "$power_role" --privs VM.PowerMgmt
    fi
    pveum acl modify /vms --users "$pve_user" --roles "$power_role"
    pveum acl modify /vms --tokens "$token_id" --roles "$power_role"
    ok "The app can start, shut down and reboot guests"
  elif pve_json acl list | jq -e --arg t "$token_id" --arg r "$power_role" '.[] | select(.path == "/vms" and .ugid == $t and .roleid == $r)' >/dev/null; then
    pveum acl delete /vms --tokens "$token_id" --roles "$power_role"
    ok "Removed power control from ${token_id}"
  fi
}

choose_credentials() {
  local random
  username="${MONITEE_USER:-$(managed_value username)}"
  username="${username:-monitee}"
  password="${MONITEE_PASSWORD:-$(managed_value password)}"
  if [[ -z "$password" || "${reset_password:-0}" == "1" ]]; then
    random="$(openssl rand -base64 48 | tr -dc 'A-Za-z0-9')"
    password="${random:0:24}"
    new_password=1
  fi
  [[ "$username$password" != *[\"\\]* && "$username" =~ ^[^:[:space:]]+$ ]] ||
    fail "The username and password cannot contain quotes or backslashes, and the username no colons or spaces."
}

write_config() {
  local ca="$1" tmp
  tmp="$(mktemp "${config}.XXXXXX")"
  chmod 600 "$tmp"
  awk -v marker="$marker" '
    $0 == marker { exit }
    { lines[++n] = $0 }
    END {
      while (n > 0 && (lines[n] == "---" || lines[n] == "")) n--
      for (i = 1; i <= n; i++) print lines[i]
    }
  ' "$config" >"$tmp"
  cat >>"$tmp" <<EOF
---
${marker}
user:
  username: "${username}"
  password: "${password}"
proxmox:
  enabled: true
  host: "${node}"
  port: 8006
  tokenId: "${token_id}"
  secret: "${secret}"
  verifyTls: true
EOF
  if [[ -n "$ca" ]]; then
    echo "  caCertificatePath: \"${ca}\"" >>"$tmp"
  fi
  mv "$tmp" "$config"
  chown root:root "$config"
  chmod 600 "$config"
  ok "Wrote ${config}"
}

https_port() {
  local port
  port="$(awk -F= '$1 == "server.port" { gsub(/[[:space:]]/, "", $2); print $2 }' "$properties" 2>/dev/null)"
  echo "${port:-8443}"
}

start_agent() {
  local port="$1"
  info "Starting the Monitee agent"
  systemctl enable -q sys-api
  systemctl restart sys-api
  for _ in $(seq 1 90); do
    if curl -fsk -o /dev/null "https://localhost:${port}/actuator/health"; then
      ok "The Monitee agent is running"
      return 0
    fi
    sleep 1
  done
  fail "The Monitee agent did not start. See journalctl -u sys-api"
}

proxmox_status() {
  local port="$1"
  curl -fsk -K - "https://localhost:${port}/graphql" \
    -H "Content-Type: application/json" \
    -d '{"query":"{ proxmox { __typename ... on ProxmoxInfoAvailable { pveVersion warnings } ... on ProxmoxInfoUnavailable { reason } } }"}' \
    <<<"user = \"${username}:${password}\"" | jq -c '.data.proxmox'
}

check_proxmox() {
  local port="$1" status=""
  for _ in $(seq 1 12); do
    status="$(proxmox_status "$port" || true)"
    [[ "$(jq -r '.__typename' <<<"$status" 2>/dev/null)" == "ProxmoxInfoAvailable" ]] && break
    sleep 5
  done
  if [[ "$(jq -r '.__typename' <<<"$status" 2>/dev/null)" == "ProxmoxInfoAvailable" ]]; then
    ok "The agent reads Proxmox VE $(jq -r '.pveVersion' <<<"$status")"
    jq -r '.warnings[]' <<<"$status" | while read -r line; do warn "$line"; done
  else
    warn "The agent cannot read the Proxmox VE API yet: $(jq -r '.reason // "no answer"' <<<"$status" 2>/dev/null)"
  fi
  if [[ "$(pveversion)" == pve-manager/8.* ]]; then
    warn "On Proxmox VE 8, VM IP addresses need VM.Monitor, which the token is not given. See docs/proxmox.md"
  fi
}

host_address() {
  ip -4 route get 1.1.1.1 2>/dev/null | awk '{ for (i = 1; i < NF; i++) if ($i == "src") { print $(i + 1); exit } }'
}

summary() {
  local port="$1" address
  address="$(host_address)"
  echo
  ok "${bold}Monitee agent is ready on ${node}${reset}"
  echo "  Add this server in the Monitee app:"
  echo "    ${bold}https://${address:-$node}:${port}${reset}"
  echo "    username: ${bold}${username}${reset}"
  if [[ "${new_password:-0}" == "1" ]]; then
    echo "    password: ${bold}${password}${reset}  (shown once, run this again and pick Reset password to change it)"
  else
    echo "    password: unchanged"
  fi
  echo
  echo "  Reach it over your LAN or Tailscale. Don't forward the port on your router."
  echo "  Android: https://play.google.com/store/apps/details?id=com.krillsson.monitee&referrer=utm_source%3Dproxmox-script"
  echo "  iOS:     https://apps.apple.com/app/monitee-server-monitor/id6816927291"
  echo "  More:    https://monitee.app/?utm_source=proxmox-script&utm_medium=cli"
}

configure() {
  local port ca
  port="$(https_port)"
  ensure_user
  ca="$(ca_option)"
  ensure_token "$ca"
  apply_power
  choose_credentials
  write_config "$ca"
  start_agent "$port"
  check_proxmox "$port"
  summary "$port"
}

install_agent() {
  confirm "Install the Monitee agent on this Proxmox VE host (${node})?\n\nIt runs as a service on the host, creates the read-only Proxmox VE API token ${token_id} and listens on port $(https_port) for the Monitee app." ||
    exit 0
  install_dependencies
  deploy_release "$(latest_release)"
  check_native_runtime
  configure
}

update_agent() {
  local release latest current ca
  install_dependencies
  release="$(latest_release)"
  latest="$(jq -r '.tag_name' <<<"$release")"
  current="$(installed_version)"
  if [[ "$latest" == "$current" ]]; then
    ok "The Monitee agent is already up to date (${current})"
  else
    username="$(managed_value username)"
    password="$(managed_value password)"
    secret="$(managed_value secret)"
    ca="$(managed_value caCertificatePath)"
    deploy_release "$release"
    check_native_runtime
    if [[ -n "$secret" ]] && ! grep -qxF "$marker" "$config"; then
      write_config "$ca"
    fi
    chmod 600 "$config"
    start_agent "$(https_port)"
  fi
}

reset_password_agent() {
  reset_password=1
  configure
}

installer_user() {
  pve_json user list | jq -e --arg id "$pve_user" --arg c "$user_comment" '.[] | select(.userid == $id and .comment == $c)' >/dev/null
}

remove_token() {
  pve_json acl list | jq -r --arg t "$token_id" '.[] | select(.ugid == $t) | "\(.path) \(.roleid)"' |
    while read -r path role; do
      pveum acl delete "$path" --tokens "$token_id" --roles "$role"
    done
  if token_exists; then
    pveum user token remove "$pve_user" "$token"
  fi
}

uninstall_agent() {
  confirm "Remove the Monitee agent, its data and the API token ${token_id} from ${node}?" || exit 0
  systemctl disable -q --now sys-api 2>/dev/null || true
  DEBIAN_FRONTEND=noninteractive apt-get purge -y -qq sysapi >/dev/null
  rm -rf /opt/sys-api
  remove_token
  if installer_user && ! pve_json user token list "$pve_user" | jq -e 'length > 0' >/dev/null; then
    pveum user delete "$pve_user"
    if pve_json role list | jq -e --arg r "$power_role" '.[] | select(.roleid == $r)' >/dev/null &&
      ! pve_json acl list | jq -e --arg r "$power_role" '.[] | select(.roleid == $r)' >/dev/null; then
      pveum role delete "$power_role"
    fi
  fi
  ok "Removed the Monitee agent (smartmontools stays installed)"
}

require_host
action="${1:-}"
if [[ -z "$action" ]] && installed; then
  [[ -t 0 ]] || fail "The Monitee agent is installed. Pass update, reconfigure, reset-password or uninstall."
  action="$(whiptail --title "Monitee agent" --menu "The Monitee agent is installed on ${node}." 15 70 4 \
    update "Update to the latest release" \
    reconfigure "Recreate the API token and settings" \
    reset-password "Generate a new password" \
    uninstall "Remove the agent and its API token" 3>&1 1>&2 2>&3)" || exit 0
fi

case "${action:-install}" in
install) install_agent ;;
update) require_installed && update_agent ;;
reconfigure) require_installed && configure ;;
reset-password) require_installed && reset_password_agent ;;
uninstall) require_installed && uninstall_agent ;;
*) fail "Unknown action '${action}'. Use install, update, reconfigure, reset-password or uninstall." ;;
esac
