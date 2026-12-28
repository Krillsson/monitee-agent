![Monitee agent for Linux, Windows, Docker, Raspberry Pi, Unraid, TrueNAS, Proxmox and Home Assistant, shown with the Monitee app on iPhone and Android](https://raw.githubusercontent.com/Krillsson/monitee-agent/master/docs/images/agent-header.png)

# Monitee agent

Monitor your servers from your phone — alerts that reach you with the app closed, a year of history, and a daily briefing.

There is no account and no cloud: your metrics stay on your network. This image is the agent that runs on the server; the Monitee app runs on your phone.

<a href="https://play.google.com/store/apps/details?id=com.krillsson.monitee"><img src="https://play.google.com/intl/en_us/badges/images/generic/en_badge_web_generic.png" alt="Get it on Google Play" height="80" align="middle"></a>
<a href="https://apps.apple.com/us/app/monitee-server-monitor/id6816927291"><img src="https://toolbox.marketingtools.apple.com/api/v2/badges/download-on-the-app-store/black/en-us" alt="Download on the App Store" width="162" height="54" align="middle"></a>

[monitee.app](https://monitee.app/) · [Source and docs on GitHub](https://github.com/Krillsson/monitee-agent)

<img src="https://raw.githubusercontent.com/Krillsson/monitee-agent/master/docs/images/app-fleet.png" alt="Fleet overview" width="200"> <img src="https://raw.githubusercontent.com/Krillsson/monitee-agent/master/docs/images/app-server-overview.png" alt="Server overview" width="200"> <img src="https://raw.githubusercontent.com/Krillsson/monitee-agent/master/docs/images/app-docker.png" alt="Docker containers" width="200"> <img src="https://raw.githubusercontent.com/Krillsson/monitee-agent/master/docs/images/app-monitors.png" alt="Monitors" width="200">

## What it does

- Threshold monitors with push alerts through ntfy and webhooks: CPU, memory, drive space, temperatures, SMART health, containers, UPS and more.
- Uptime checks for HTTP, TCP, ping and DNS, and a forecast of when each disk fills up.
- CPU, drive and GPU temperatures, SMART health, ZFS, mdadm and Unraid array state, and UPS battery and load in watts.
- Docker container control and logs, and container image update detection with updates from the app.
- systemd and Windows services, logs, pending package updates, Proxmox VE and Unraid VMs, and a file browser.
- MQTT publishing to Home Assistant.

Runs on Ubuntu and Debian, Raspberry Pi, Unraid, TrueNAS Scale, Proxmox VE and Home Assistant. Images are published for amd64 and arm64.

## Tags

- `latest`, `X.Y.Z` — the JVM image
- `native`, `X.Y.Z-native` — the GraalVM native image

## Run it

Install guides: [Docker Compose](https://github.com/Krillsson/monitee-agent/blob/master/docs/docker-compose.md) · [Docker](https://github.com/Krillsson/monitee-agent/blob/master/docs/docker.md) · [Unraid](https://github.com/Krillsson/monitee-agent/blob/master/docs/unraid.md) · [TrueNAS Scale](https://github.com/Krillsson/monitee-agent/blob/master/docs/truenas.md) · [Home Assistant](https://github.com/Krillsson/monitee-agent/blob/master/docs/home-assistant.md)

Then install Monitee from Google Play or the App Store and tap **+**. On your own network the app usually finds the agent by itself. See the [connection guide](https://github.com/Krillsson/monitee-agent/blob/master/docs/connect-app-to-server.md).

## For developers

The agent exposes a GraphQL API at `/graphql`, built on [OSHI](https://github.com/oshi/oshi) and Spring. Schema and sample queries are in the [GitHub repo](https://github.com/Krillsson/monitee-agent).
