![Monitee agent for Linux, Windows, Docker, Raspberry Pi, Unraid, TrueNAS, Proxmox and Home Assistant, shown with the Monitee app on iPhone and Android](docs/images/agent-header.png)

# Monitee agent

Monitor your servers from your phone — alerts that reach you with the app closed, a year of history, and a daily briefing.

There is no account and no cloud: your metrics stay on your network. The agent runs on the server, the Monitee app on your phone.

<p>
  <a href="https://play.google.com/store/apps/details?id=com.krillsson.monitee"><img src="https://play.google.com/intl/en_us/badges/images/generic/en_badge_web_generic.png" alt="Get it on Google Play" height="80" align="middle"></a>
  <a href="https://apps.apple.com/us/app/monitee-server-monitor/id6816927291"><img src="https://toolbox.marketingtools.apple.com/api/v2/badges/download-on-the-app-store/black/en-us" alt="Download on the App Store" width="162" height="54" align="middle"></a>
</p>

[monitee.app](https://monitee.app/) · [Docker Hub](https://hub.docker.com/r/krillsson/sys-api)

<p>
  <img src="docs/images/app-fleet.png" alt="Fleet overview with servers, VMs and ongoing events" width="200">
  <img src="docs/images/app-server-overview.png" alt="Server overview" width="200">
  <img src="docs/images/app-docker.png" alt="Docker containers" width="200">
  <img src="docs/images/app-monitors.png" alt="Monitors with alert thresholds" width="200">
</p>

Runs on the machines a homelab is made of: Ubuntu and Debian servers, a Raspberry Pi, Unraid, TrueNAS Scale, a Proxmox VE host, Home Assistant, Docker anywhere, and Windows.

## What it does

### Know when something goes wrong
- Threshold monitors on CPU load and temperature, memory, drive space and temperature, SMART health, GPU temperature and VRAM, network rates, processes, containers, UPS load and more. Pick a warning and a critical level and how long it has to last.
- Push alerts through [ntfy](https://ntfy.sh) and webhooks, so they reach you with the app closed. Quiet hours keep the night silent and can still let critical events through.
- Uptime checks for HTTP, TCP, ping and DNS, with latency history and a warning before a certificate expires.
- A disk-space forecast that estimates how many days a filesystem has left before it fills up.
- A notification when your public IP changes or the internet goes down.

### See what the hardware is doing
- CPU, memory, network and disk usage, live and with history kept for up to two years.
- CPU, drive and GPU temperatures, fans and voltages.
- SMART health for every drive, and the state of ZFS and mdadm pools and the Unraid array.
- UPS status, battery, runtime and load in watts through Network UPS Tools.
- Running processes, the motherboard and the operating system.

### Manage Docker
- Start, stop, restart and pause containers, and read their logs.
- Container image update detection: see which containers are behind their registry, get one alert per container or a daily digest, and update them from the app.
- Containers grouped by their Compose project.

### Manage the rest of the server
- systemd services and Windows services: list, start, stop and restart them.
- Logs from files, the systemd journal and the Windows event log.
- Pending package updates and security updates, and new Unraid releases and plugin updates.
- Proxmox VE nodes, VMs and containers ([setup](docs/proxmox.md)), and Unraid VMs ([setup](docs/unraid.md#vms)).
- A file browser for the directories you choose to share.
- Everything published over MQTT to Home Assistant, where the server shows up as a device with sensors.

## Get started

Monitee is two pieces: the app on your phone, and an agent you run on the server you want to watch. The agent does the work — install it first, then point the app at it.

### 1. Install the agent on your server

- [Docker Compose](docs/docker-compose.md)
- [Docker](docs/docker.md)
- [Unraid](docs/unraid.md)
- [TrueNAS Scale](docs/truenas.md)
- [Proxmox VE host](docs/proxmox.md)
- [Home Assistant](docs/home-assistant.md)
- [Deb package](docs/deb-package.md)
- [Linux desktop](docs/linux-desktop.md)
- [Command line](docs/command-line.md)
- [Windows setup.exe](docs/windows-setup-exe.md)
- [macOS dmg](docs/macos-dmg.md)

### 2. Add the server in the app

Install Monitee from [Google Play](https://play.google.com/store/apps/details?id=com.krillsson.monitee) or the [App Store](https://apps.apple.com/us/app/monitee-server-monitor/id6816927291) and tap **+**. On your own network it usually finds the server by itself — the agent announces itself over DNS-SD, so there is often nothing to type at all. On an iPhone, allow Monitee to find devices on your local network when iOS asks, or the search comes up empty.

- [Connection guide](docs/connect-app-to-server.md)
- [SSL troubleshooting](docs/ssl-troubleshooting.md)

### 3. Decide where alerts go

- [Notifications](docs/notifications.md)
- [MQTT and Home Assistant](docs/home-assistant.md)

## Configuration
The application expects a user config file (_configuration.yml_) and a spring configuration file (_application.properties_) in the _/config_ directory.
See the sample files in the [/config](/config) repository directory.

### Self-signed certificates
By default, the Monitee agent will generate a self-signed certificate to enable HTTPS. This is to lower the barrier for encrypted traffic between the client and the server.
Please note that using properly signed certificates is better. Let's Encrypt is a free and good alternative.

For convenience, the certificates are persisted using a java keystore. If you wish to re-generate the certificates, delete the _keystorewww.jks_ file. But note that this will require re-adding the server in Monitee.

## For developers

The agent exposes a [GraphQL API](https://graphql.org/) to your computer's hardware, and the app is a client of it.

It publishes and monitors values from [OSHI](https://github.com/oshi/oshi) with the help of [Spring](https://spring.io/). On Windows, CPU temperature, fan and voltage come from a running [OpenHardwareMonitor](https://github.com/openhardwaremonitor/openhardwaremonitor) or [LibreHardwareMonitor](https://github.com/LibreHardwareMonitor/LibreHardwareMonitor) 0.9.4.

### GraphQL

GraphQL is available through the `/graphql` endpoint. Checkout the [schema](agent/src/main/resources/graphql). There's also a set of sample queries in the [sample-queries](agent/src/dist/sample-queries) directory

A GraphQL playground for trying out the API is available at `<IP>:8080/graphiql`. If you don't want to expose it, turn it off in _application.properties_:

```properties
spring.graphql.graphiql.enabled=false
```

### Development
Setup
```sh
git clone [this repo] monitee-agent
```
```sh
./gradlew :sysapi:run
```

License
-------

    Licensed under the Apache License, Version 2.0 (the "License");
    you may not use this file except in compliance with the License.
    You may obtain a copy of the License at

       http://www.apache.org/licenses/LICENSE-2.0

    Unless required by applicable law or agreed to in writing, software
    distributed under the License is distributed on an "AS IS" BASIS,
    WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
    See the License for the specific language governing permissions and
    limitations under the License.
