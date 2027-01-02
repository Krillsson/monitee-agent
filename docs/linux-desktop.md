## For Debian based desktops (e.g Ubuntu / Linux Mint)

This installs the agent together with *Monitee Agent*, a small app that sits in the system tray. Is it a server without a desktop? Use the [deb package](https://github.com/Krillsson/monitee-agent/blob/master/docs/deb-package.md) on its own instead.

## 1. Installation

Download these two files from [https://github.com/Krillsson/monitee-agent/releases/latest](https://github.com/Krillsson/monitee-agent/releases/latest). They need to be the same version

- *sysapi_x.x.x_all.deb*, the agent
- *monitee-desktop_x.x.x_amd64.deb*, the tray app

Then install both with apt. **Remember to change x.x.x to the actual version when copy pasting**

```bash
sudo apt install ./sysapi_x.x.x_all.deb ./monitee-desktop_x.x.x_amd64.deb
```

To allow monitee agent monitor temperature of disks, we need smartmontools

```bash
sudo apt install smartmontools
```

## 2. Configuration

Use your favorite text editor to edit the user & password of the config

```bash
sudo nano /opt/sys-api/config/configuration.yml
```

```yaml
user: 
  username: user # <--- CHANGE ME
  password: password  # <--- AND ME
```

If you need to change the default application ports *8080* and *8443*, you can do so in the */opt/sys-api/config/application.properties* file

## 3. The tray app

Open *Monitee Agent* from your application menu and press **Start**. The agent then starts at boot, and the tray app starts when you log in.

From the window you can:

- See whether the agent is running, and start, stop or restart it
- Press **Show QR code** and scan it in the Monitee app to add this computer. The code contains the username and password of the agent
- Install a new version when there is one, agent included

The tray icon has the same controls in its menu. Closing the window leaves the app in the tray, and quitting it leaves the agent running.

You may be asked for your password when you start or stop the agent. Log out and in once after the installation to get rid of that. On Ubuntu 22.04 it always asks.

No icon in the tray? GNOME needs the [AppIndicator extension](https://extensions.gnome.org/extension/615/appindicator-support/), which Ubuntu comes with. Without it, the app works as a normal window.

If the agent doesn't start, read its log output with

```bash
journalctl -u sys-api.service
```

Now you are ready to proceed to next step

**Connect App to Server**
