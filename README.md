# Linux Remote Control 🐧📱

[![Download APK](https://img.shields.io/badge/Download-APK-green?style=for-the-badge&logo=android)](https://github.com/Hmaidouch/NixOS-Control/releases/latest/download/NixOS-Control-latest.apk)

**Linux Remote Control** is a clean, modern Android dashboard designed to control **any Linux distribution** (NixOS, Ubuntu, Arch, Fedora, Debian, etc.) over a local network via SSH. 

While it was originally developed for NixOS, it works perfectly with any Linux machine—all you need is a running SSH server.

---
## Screenshots :

<div align="center">
  <img width="220" alt="Dashboard" src="https://github.com/user-attachments/assets/c35dfb63-023c-4716-a046-585a08f067e1" />
  <img width="220" alt="Settings" src="https://github.com/user-attachments/assets/a96316c1-d1fc-4769-b9ad-bd0273f63a8a" />
  <img width="220" alt="Control" src="https://github.com/user-attachments/assets/a76b92db-cc06-4525-b5a4-13f7ff6c207b" />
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
- **Requirements (Wayland/niri):** Install `wlrctl` and `wtype` on the PC: `environment.systemPackages = with pkgs; [ wlrctl wtype ];` (the app shows a warning with this command if either is missing).

### 🔒 Security & Privacy
- **Encrypted Credentials:** SSH and Sudo passwords are encrypted at rest using **Android Keystore** via `EncryptedSharedPreferences`.
- **Local Network Only:** Communication happens strictly on your local network. No cloud, no telemetry, no tracking.
- **Modern Cryptography:** Full support for high-security SSH key exchanges (like X25519) via BouncyCastle.

---

## 📦 Getting Started

### 1. Prepare your Linux Machine
The only requirement is a running SSH server.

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

### 2. App Setup
1. Download and install the [latest Release APK](https://github.com/Hmaidouch/NixOS-Control/releases/latest/download/NixOS-Control-latest.apk).
2. Tap the **Settings (⚙️)** icon.
3. Enter your PC's IP (or `.local` hostname), Username, and Password.
4. Save and use the **Test Connection** button to verify.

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

Omit the version to automatically use the next patch version after the latest local tag (e.g. `v1.0.27` → `1.0.28`). You can also pass one explicitly:

```bash
./scripts/build-release.sh 1.0.28
```

Output is written to `build-artifacts/`:

- `NixOS-Control-v1.0.28.apk`
- `NixOS-Control-latest.apk`

### Publish to GitHub Releases

```bash
./scripts/publish-release.sh
```

Or pass the version explicitly:

```bash
./scripts/publish-release.sh 1.0.28
```

The script checks that the current commit is pushed, creates the GitHub Release (tag `v1.0.28`) and uploads both APKs. The README "latest release" download link keeps working because `NixOS-Control-latest.apk` is always updated.

> **Note:** Use the same `release.keystore` as GitHub Actions so locally built and CI-built APKs can update each other without a signature mismatch.

### Install on your phone with Obtainium

Obtainium cannot read SMB shares or local paths; it needs a direct HTTP(S) URL. Build output is automatically copied to `~/Share` when that folder exists. Serve it with HTTP Range support:

```bash
python3 scripts/serve-share.py ~/Share --port 8000
```

Then add this URL in Obtainium (use your PC's LAN IP):

```text
http://192.168.8.150:8000/NixOS-Control-latest.apk
```

> Do not use `python3 -m http.server`: it ignores HTTP `Range` requests, and Obtainium needs them to read the APK version, otherwise it reports "Could not determine release version".

On NixOS, the same server can run permanently as the `share-http` systemd service with TCP port `8000` opened in the firewall.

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
