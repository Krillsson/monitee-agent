## 1. Installation

Download *Monitee-Agent-x.x.x.dmg* from [https://github.com/Krillsson/monitee-agent/releases/latest](https://github.com/Krillsson/monitee-agent/releases/latest), drag *Monitee Agent* to *Applications* and open it. It needs a Mac with Apple silicon and macOS 13 or later.

The first time it opens, the menu bar app adds the agent as a service. macOS asks you to allow it: turn on *Monitee Agent* under *System Settings → General → Login Items*. The agent then starts at boot, and the menu bar app starts when you log in.

![](https://raw.githubusercontent.com/Krillsson/monitee-agent/master/docs/images/desktop-app-macos.png)

## 2. Configuration

Edit the user & password in */Library/Application Support/Monitee Agent/config/configuration.yml* (it is readable by root only, so use `sudo`), then restart the agent from the menu bar app. Logs are in */Library/Logs/monitee-agent*.

The menu bar app tells you when there is a new version and installs it, agent included, when you choose *Update*.

To remove it, stop the agent from the menu bar app before moving *Monitee Agent* to the Trash.
