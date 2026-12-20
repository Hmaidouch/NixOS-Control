# Linux Remote Control 🐧📱

**🌐 English | [العربية](README.ar.md)**

[![Download APK](https://img.shields.io/badge/Download-APK-green?style=for-the-badge&logo=android)](https://github.com/Hmaidouch/NixOS-Control/releases/latest/download/NixOS-Control-latest.apk)

**Linux Remote Control** is a clean, modern Android dashboard designed to control **any Linux distribution** (NixOS, Ubuntu, Arch, Fedora, Debian, etc.) over a local network via SSH.

While it was originally developed for NixOS, it works with any Linux machine that has an SSH server. The core dashboard only needs SSH; the Mouse & Keyboard page additionally needs two small Wayland tools (`wlrctl` and `wtype`) on the PC, described in [Getting Started](#-getting-started).

---
## Screenshots :

<div align="center">
  <img width="220" alt="Dashboard" src="screenshots/dashboard.jpg" />
  <img width="220" alt="Mouse &amp; Keyboard" src="screenshots/mouse-keyboard.jpg" />
  <img width="220" alt="Settings - Connection" src="screenshots/settings-connection-v2.jpg" />
  <img width="220" alt="Settings - Buttons" src="screenshots/settings-buttons.jpg" />
</div>

## 🚀 Key Features

### 🛠️ Universal Linux Compatibility
- **Works with any Distro:** Whether it's a powerful NixOS workstation, an Ubuntu laptop, or a Raspberry Pi server.
- **Dynamic Dashboard:** Add, edit, and delete buttons for any command directly from the app interface.
- **2-Column Grid:** Optimized UI for quick access to multiple controls.

### ⚡ Smart Execution
- **Sudo Integration:** Automatically handles privileged commands by securely piping passwords to `sudo -S`.
- **Customizable Actions:** Create buttons for anything: Shutdown, Volume control, Service restarts, or custom shell scripts.
- **Zero Latency:** Commands are executed instantly over your local Wi-Fi.

### 🖱️ Remote Mouse & Keyboard
- **Touchpad Control:** Open the mouse page from the top bar (next to Settings) and drag to move the PC pointer.
- **Mouse Buttons:** Dedicated right-click and left-click buttons; tap the touchpad for left click, or two-finger tap for right click.
- **Scrolling:** Drag with two fingers on the touchpad to scroll.
- **Remote Keyboard:** Tap the keyboard button to type on the PC live, including Arabic text, with special keys (Tab, Enter, Esc, arrows, Home, End, Backspace).
- **Keyboard Lock Card:** A status card on the dashboard (next to the Firefox card) shows whether the PC keyboard is locked, and tapping it toggles `keyboard-lock.service` via `keyboard_toggle`.
- **Limitations:** Works on Wayland compositors that support `wlr-virtual-pointer` and `virtual-keyboard` (niri, Sway, Hyprland, …); X11 is not supported. Press-and-hold drag is not available because `wlrctl` only performs full clicks.
- **Requirements:** Install `wlrctl` and `wtype` on the PC — see [Required tools for Mouse & Keyboard](#required-tools-for-mouse--keyboard). The app shows a warning with the NixOS install line when either tool is missing.

### 🔒 Security & Privacy
- **Encrypted Credentials:** SSH and Sudo passwords are encrypted at rest using **Android Keystore** via `EncryptedSharedPreferences`.
- **Local Network Only:** Communication happens strictly on your local network. No cloud, no telemetry, no tracking.
- **Modern Cryptography:** Full support for high-security SSH key exchanges (like X25519) via BouncyCastle.

---

## 📦 Getting Started

### Requirements

| Component | Requirement |
|---|---|
| Phone | Android 7.0 (API 24) or newer |
| PC (core dashboard) | An SSH server reachable on the same LAN |
| Mouse & Keyboard page | Wayland compositor with `wlr-virtual-pointer` + `virtual-keyboard` protocols (niri, Sway, Hyprland, …) and the `wlrctl` + `wtype` tools installed on the PC |
| Volume card | PipeWire / WirePlumber (`wpctl`) on the PC |
| Firefox Network card | `firefox-net-status`, `firefox-net-on`, `firefox-net-off` helpers with passwordless sudo on the PC |
| Keyboard Lock card | `keyboard_toggle` script, `keyboard-lock.service`, and a polkit rule allowing the desktop user to manage that service |

> Only the SSH server is required for custom buttons and volume. The optional cards show an error in the app if their helper tools are missing; the Mouse & Keyboard page also shows a warning card with the exact install line.

### 1. Prepare your Linux Machine

Install and start an SSH server:

**For Ubuntu/Debian:**
```bash
sudo apt update && sudo apt install openssh-server
```

**For Arch Linux:**
```bash
sudo pacman -S openssh && sudo systemctl enable --now sshd
```

**For NixOS:**
Add this to your `configuration.nix`:
```nix
services.openssh.enable = true;
networking.firewall.allowedTCPPorts = [ 22 ];
```

#### Required tools for Mouse & Keyboard

The Mouse & Keyboard page sends input through Wayland's virtual input protocols using two CLI tools:

- **`wlrctl`** — move the pointer, click and scroll (`wlr-virtual-pointer-unstable-v1`).
- **`wtype`** — type text (including Arabic/Unicode) and special keys (`virtual-keyboard-unstable-v1`).

Install both on the PC.

**On NixOS**, add them to your system packages and rebuild:

```nix
environment.systemPackages = with pkgs; [
  wlrctl
  wtype
];
```

```bash
sudo nixos-rebuild switch --flake .#<host>
```

**On other distributions**, install `wlrctl` and `wtype` from your package manager (or build them from source). Both protocols are supported by wlroots-based compositors such as niri, Sway and Hyprland; X11 sessions are not supported.

Important notes:

- **Same user:** The SSH user configured in the app must be the same user that owns the graphical Wayland session, because it needs access to the Wayland socket under `/run/user/<uid>`. The app sets `XDG_RUNTIME_DIR` and auto-detects `WAYLAND_DISPLAY`; no extra session configuration is needed.
- **Verify over SSH** (as the user configured in the app):
  ```bash
  command -v wlrctl wtype
  ```
  Both paths should be printed. The app's Mouse & Keyboard page checks these tools too and shows a warning if they are missing.
- **Keyboard Lock card:** The app calls `keyboard_toggle status` and `keyboard_toggle toggle`, which must be in the user's PATH (`/etc/profiles/per-user/<user>/bin` or `~/.nix-profile/bin`) and allowed to start/stop `keyboard-lock.service` via polkit without a password.
- **Firefox Network card:** The app runs `firefox-net-status`, `firefox-net-on` and `firefox-net-off` through `sudo`, so those helpers must be installed and allowed in sudoers.

### 2. App Setup

1. Download and install the [latest Release APK](https://github.com/Hmaidouch/NixOS-Control/releases/latest/download/NixOS-Control-latest.apk).
2. Tap the **Settings (⚙️)** icon.
3. Enter your PC's IP (or `.local` hostname), port (default `22`), username, and password — or enable **Use SSH Key** and choose a private key (optional passphrase).
4. Enter the **Sudo Password** (used for actions that require sudo, such as Shutdown and Firefox Network).
5. Tap **Save Connection**. The app connects automatically when you use a control; the status is shown at the top of the dashboard.
6. (Optional) Change the app language (System default / English / العربية) from Settings.

---

## 🖥️ Local Build & Publish (No Android Studio)

You can build a signed release APK and publish it to GitHub Releases entirely from the terminal.

### One-time setup

1. **Release keystore** — place your existing `release.keystore` in the project root (same keystore used by GitHub Actions secrets).
2. **Signing credentials** — create `keystore.properties` (gitignored):
   ```bash
   cp keystore.properties.example keystore.properties
   ```
   Fill in the same values as the `RELEASE_KEYSTORE_PASSWORD`, `RELEASE_KEY_ALIAS` and `RELEASE_KEY_PASSWORD` GitHub secrets.
3. **GitHub token** (only needed to publish) — export a token with **Contents: Read and write**:
   ```bash
   export GITHUB_TOKEN=github_pat_...
   ```
4. **JDK 25** — if Android Studio is installed, its bundled JBR 25 is reused automatically (no download). Otherwise `nix-shell` fetches JDK 25 via `shell.nix`.

### Build a release APK

```bash
./scripts/build-release.sh
```

Omit the version to automatically use the next patch version after the latest local tag (e.g. after `v1.0.30` it builds `1.0.31`). You can also pass one explicitly:

```bash
./scripts/build-release.sh 1.0.31
```

Output is written to `build-artifacts/`:

- `NixOS-Control-v1.0.31.apk`
- `NixOS-Control-latest.apk`

### Publish to GitHub Releases

```bash
./scripts/publish-release.sh
```

Or pass the version explicitly:

```bash
./scripts/publish-release.sh 1.0.31
```

The script checks that the current commit is pushed, creates the GitHub Release (tag `v1.0.31`) and uploads both APKs. The README "latest release" download link keeps working because `NixOS-Control-latest.apk` is always updated.

> **Note:** Use the same `release.keystore` as GitHub Actions so locally built and CI-built APKs can update each other without a signature mismatch.

### Install on your phone with Obtainium

Obtainium cannot read SMB shares or local paths; it needs a direct HTTP(S) URL. Build output is automatically copied to `~/Share` when that folder exists. Serve it with HTTP Range support:

```bash
python3 scripts/serve-share.py ~/Share --port 8000
```

Then add this URL in Obtainium (replace `<PC-IP>` with your PC's LAN IP):

```text
http://<PC-IP>:8000/NixOS-Control-latest.apk
```

> Do not use `python3 -m http.server`: it ignores HTTP `Range` requests, and Obtainium needs them to read the APK version, otherwise it reports "Could not determine release version".

On NixOS, the same server can run permanently as the `share-http` systemd service with TCP port `8000` opened in the firewall.

### Detailed guides

- [LOCAL_BUILD_GUIDE.pdf](LOCAL_BUILD_GUIDE.pdf) — local build, `~/Share` and Obtainium (Arabic).
- [GITHUB_ACTIONS_GUIDE.pdf](GITHUB_ACTIONS_GUIDE.pdf) — CI/release workflow (Arabic).

---

## 🧪 Troubleshooting

| Problem | Fix |
|---|---|
| Mouse page shows **"Input tools not installed"** | Install `wlrctl` and `wtype` on the PC (see above) and run `sudo nixos-rebuild switch --flake .#<host>` on NixOS. |
| **"Virtual Pointer interface not found"** or **"Compositor does not support the virtual keyboard protocol"** | The session is X11 or the compositor lacks `wlr-virtual-pointer` / `virtual-keyboard`. Use a Wayland compositor such as niri, Sway or Hyprland. |
| Mouse/keyboard commands do nothing | Make sure the SSH user is the same user logged into the desktop session and that a `wayland-*` socket exists in `/run/user/<uid>`. |
| **Keyboard Lock** card fails | Check `keyboard_toggle status` over SSH; ensure the script is in the user's PATH and the polkit rule allows managing `keyboard-lock.service`. |
| **Firefox Network** card fails | Check `firefox-net-status` and the passwordless sudo rules for `firefox-net-on` / `firefox-net-off`. |
| Volume card fails | Ensure PipeWire/WirePlumber is running and `wpctl` is available on the PC. |
| Obtainium: **"Could not determine release version"** | Serve the APK over HTTP with `Range` support (`scripts/serve-share.py`), not `python3 -m http.server`. |
| APK update fails with a signature mismatch | Builds must use the same `release.keystore` locally and in GitHub Actions. |
| Connection refused / timed out | Verify the SSH server is running, the firewall allows port `22`, and the phone is on the same network. |

---

## 🛠️ Tech Stack
- **Language:** Kotlin
- **UI Framework:** Jetpack Compose (Material 3)
- **Database:** Room Persistence Library
- **Networking:** SSHJ + BouncyCastle
- **Security:** Jetpack Security (Crypto)
- **Architecture:** MVVM (Model-View-ViewModel)

---
*Empowering Linux users to control their world, one tap at a time.*
