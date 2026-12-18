#!/usr/bin/env bash
set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
ROOT="$(cd "$SCRIPT_DIR/.." && pwd)"
SCRIPT_PATH="$SCRIPT_DIR/$(basename "${BASH_SOURCE[0]}")"

if [[ "${1:-}" == "-h" || "${1:-}" == "--help" ]]; then
  cat <<'EOF'
Usage: ./scripts/build-release.sh [version]

Builds a signed release APK locally without Android Studio.

Arguments:
  version   Optional version like 1.0.28 (with or without leading "v").
            If omitted, the next patch version after the latest local git tag is used.

Configuration:
  Passwords/alias can be supplied through keystore.properties (gitignored) or env vars:
    RELEASE_KEYSTORE_PATH, RELEASE_KEYSTORE_PASSWORD, RELEASE_KEY_ALIAS, RELEASE_KEY_PASSWORD

Java:
  Uses an installed JDK 25, or Android Studio's bundled JBR 25 automatically.
  Falls back to downloading JDK 25 through nix-shell only if neither is available.

Output:
  build-artifacts/NixOS-Control-v<version>.apk
  build-artifacts/NixOS-Control-latest.apk
  build-artifacts/version.txt
  ~/Share/NixOS-Control-latest.apk (when ~/Share exists)
EOF
  exit 0
fi

cd "$ROOT"

java_major() {
  local version
  version="$(java -version 2>&1 | awk -F'"' '/version/ {print $2; exit}')"
  case "$version" in
    1.*) echo "$version" | cut -d. -f2 ;;
    *) echo "${version%%.*}" ;;
  esac
}

if [[ -n "${JAVA_HOME:-}" && -x "$JAVA_HOME/bin/java" ]]; then
  export PATH="$JAVA_HOME/bin:$PATH"
fi

# Android Studio ships its own JetBrains Runtime 25, but on NixOS it lives in
# a read-only store path that cannot be executed directly. Reuse it through
# Android Studio's FHS sandbox so local builds do not need to download JDK 25.
detect_android_studio_jbr() {
  local studio_bin wrapper fhs_env studio_entry fhs_script jbr_major
  studio_bin="$(command -v android-studio 2>/dev/null || true)"
  [[ -n "$studio_bin" ]] || return 1
  wrapper="$(readlink -f "$studio_bin" 2>/dev/null || true)"
  [[ -f "$wrapper" ]] || return 1
  fhs_env="$(grep -oE '/nix/store/[^ ]+/bin/android-studio-fhs-env' "$wrapper" | head -1 || true)"
  studio_entry="$(grep -oE '/nix/store/[^ ]+/bin/studio' "$wrapper" | head -1 || true)"
  [[ -n "$fhs_env" && -n "$studio_entry" ]] || return 1
  fhs_script="$(readlink -f "$fhs_env")"
  [[ -f "$fhs_script" ]] || return 1
  STUDIO_BWRAP="$(grep -oE '/nix/store/[^ ]+/bin/bwrap' "$fhs_script" | head -1 || true)"
  STUDIO_ROOTFS="$(grep -oE '/nix/store/[^ ]+-fhsenv-rootfs' "$fhs_script" | head -1 || true)"
  STUDIO_JBR="$(dirname "$(dirname "$studio_entry")")/jbr"
  [[ -x "$STUDIO_BWRAP" && -d "$STUDIO_ROOTFS/usr" && -x "$STUDIO_JBR/bin/java" ]] || return 1
  jbr_major="$(sed -n 's/^JAVA_VERSION="\([0-9][0-9]*\).*/\1/p' "$STUDIO_JBR/release" 2>/dev/null | head -1)"
  [[ "$jbr_major" == "25" ]]
}

if ! command -v java >/dev/null 2>&1 || [[ "$(java_major)" != "25" ]]; then
  if [[ -z "${NIXOS_CONTROL_JBR_ACTIVE:-}" ]] && detect_android_studio_jbr; then
    echo "JDK 25 not in PATH. Using Android Studio's bundled JBR 25 (no download)..."
    exec env -u LD_LIBRARY_PATH \
      JAVA_HOME="$STUDIO_JBR" \
      PATH="$STUDIO_JBR/bin:$PATH" \
      NIXOS_CONTROL_JBR_ACTIVE=1 \
      "$STUDIO_BWRAP" --die-with-parent \
      --dev-bind /dev /dev --proc /proc \
      --bind /nix /nix --bind /home /home --bind /tmp /tmp \
      --bind /run /run --bind /var /var --bind /sys /sys \
      --ro-bind /etc /etc \
      --ro-bind "$STUDIO_ROOTFS/usr" /usr \
      --symlink /usr/bin /bin --symlink /usr/lib /lib \
      --symlink /usr/lib64 /lib64 --symlink /usr/lib32 /lib32 \
      --symlink /usr/libexec /libexec --symlink /usr/sbin /sbin \
      --chdir "$ROOT" \
      /bin/bash "$SCRIPT_PATH" "$@"
  fi
  if command -v nix-shell >/dev/null 2>&1; then
    echo "JDK 25 not found. Entering Nix shell from shell.nix..."
    ARGS="$(printf '%q ' "$SCRIPT_PATH" "$@")"
    exec nix-shell "$ROOT/shell.nix" --run "bash $ARGS"
  fi
  echo "Error: JDK 25 is required. Install Android Studio, a JDK 25, or run inside 'nix-shell'." >&2
  exit 1
fi

VERSION="${1:-}"
if [[ -z "$VERSION" ]]; then
  LATEST_TAG="$(git tag -l 'v[0-9]*' --sort=-v:refname | head -1 || true)"
  if [[ -z "$LATEST_TAG" ]]; then
    VERSION="1.0.0"
  else
    BASE="${LATEST_TAG#v}"
    IFS='.' read -r MAJOR MINOR PATCH <<< "$BASE"
    PATCH="${PATCH%%-*}"
    VERSION="$MAJOR.$MINOR.$((PATCH + 1))"
  fi
fi
VERSION="${VERSION#v}"

if [[ ! "$VERSION" =~ ^[0-9]+\.[0-9]+\.[0-9]+$ ]]; then
  echo "Error: invalid version '$VERSION'. Expected format like 1.0.28." >&2
  exit 1
fi

IFS='.' read -r V_MAJOR V_MINOR V_PATCH <<< "$VERSION"
VERSION_CODE="${VERSION_CODE:-$((V_MAJOR * 10000 + V_MINOR * 100 + V_PATCH))}"

if [[ -f "$ROOT/keystore.properties" ]]; then
  while IFS='=' read -r KEY VALUE || [[ -n "$KEY" ]]; do
    KEY="$(echo "$KEY" | xargs)"
    VALUE="${VALUE%$'\r'}"
    [[ -z "$KEY" || "$KEY" == \#* ]] && continue
    case "$KEY" in
      storeFile)
        if [[ -z "${RELEASE_KEYSTORE_PATH:-}" ]]; then
          if [[ "$VALUE" == /* ]]; then
            RELEASE_KEYSTORE_PATH="$VALUE"
          else
            RELEASE_KEYSTORE_PATH="$ROOT/$VALUE"
          fi
        fi
        ;;
      storePassword)
        RELEASE_KEYSTORE_PASSWORD="${RELEASE_KEYSTORE_PASSWORD:-$VALUE}"
        ;;
      keyAlias)
        RELEASE_KEY_ALIAS="${RELEASE_KEY_ALIAS:-$VALUE}"
        ;;
      keyPassword)
        RELEASE_KEY_PASSWORD="${RELEASE_KEY_PASSWORD:-$VALUE}"
        ;;
    esac
  done < "$ROOT/keystore.properties"
fi

RELEASE_KEYSTORE_PATH="${RELEASE_KEYSTORE_PATH:-$ROOT/release.keystore}"
RELEASE_KEYSTORE_PASSWORD="${RELEASE_KEYSTORE_PASSWORD:-}"
RELEASE_KEY_ALIAS="${RELEASE_KEY_ALIAS:-}"
RELEASE_KEY_PASSWORD="${RELEASE_KEY_PASSWORD:-$RELEASE_KEYSTORE_PASSWORD}"

if [[ ! -s "$RELEASE_KEYSTORE_PATH" ]]; then
  echo "Error: release keystore not found or empty: $RELEASE_KEYSTORE_PATH" >&2
  echo "Place release.keystore in the project root or set RELEASE_KEYSTORE_PATH." >&2
  exit 1
fi
if [[ -z "$RELEASE_KEYSTORE_PASSWORD" || -z "$RELEASE_KEY_ALIAS" ]]; then
  echo "Error: signing passwords/alias are missing." >&2
  echo "Create keystore.properties from keystore.properties.example or export RELEASE_KEYSTORE_* variables." >&2
  exit 1
fi

SDK_DIR="${ANDROID_SDK_ROOT:-${ANDROID_HOME:-}}"
if [[ -z "$SDK_DIR" && -f "$ROOT/local.properties" ]]; then
  SDK_DIR="$(grep -E '^sdk\.dir=' "$ROOT/local.properties" | head -1 | cut -d= -f2- | sed 's/\\:/:/g')"
fi
if [[ -n "$SDK_DIR" ]]; then
  export ANDROID_SDK_ROOT="${ANDROID_SDK_ROOT:-$SDK_DIR}"
  export ANDROID_HOME="${ANDROID_HOME:-$SDK_DIR}"
fi

export RELEASE_KEYSTORE_PATH
export RELEASE_KEYSTORE_PASSWORD
export RELEASE_KEY_ALIAS
export RELEASE_KEY_PASSWORD
export VERSION_NAME="$VERSION"
export VERSION_CODE

echo "Building NixOS Control v$VERSION (versionCode $VERSION_CODE)..."
chmod +x "$ROOT/gradlew"
GRADLE_ARGS=(assembleRelease --stacktrace -PrequireReleaseSigning=true)
if [[ -n "${NIXOS_CONTROL_JBR_ACTIVE:-}" ]]; then
  # Avoid leaving a Gradle daemon tied to the temporary sandbox namespace.
  GRADLE_ARGS+=(--no-daemon)
fi
"$ROOT/gradlew" "${GRADLE_ARGS[@]}"

APK="$(ls -t "$ROOT"/app/build/outputs/apk/release/*.apk | head -1)"
if [[ -z "$APK" || ! -f "$APK" ]]; then
  echo "Error: release APK was not produced." >&2
  exit 1
fi

if [[ -n "$SDK_DIR" ]]; then
  APKSIGNER="$(find "$SDK_DIR/build-tools" -maxdepth 2 -type f -name apksigner 2>/dev/null | sort -V | tail -1)"
  if [[ -n "$APKSIGNER" ]]; then
    SIGNING_INFO="$("$APKSIGNER" verify --print-certs "$APK")"
    if grep -q "CN=Android Debug" <<< "$SIGNING_INFO"; then
      echo "Error: APK was signed with the debug key instead of the release keystore." >&2
      exit 1
    fi
    echo "$SIGNING_INFO" | grep -E "Signer #1 certificate (DN|SHA-256)" || true
  fi
fi

mkdir -p "$ROOT/build-artifacts"
cp "$APK" "$ROOT/build-artifacts/NixOS-Control-v$VERSION.apk"
cp "$APK" "$ROOT/build-artifacts/NixOS-Control-latest.apk"
printf '%s\n' "$VERSION" > "$ROOT/build-artifacts/version.txt"

# Keep the phone-facing share in sync so Obtainium can pick up the new build.
SHARE_DIR="${NIXOS_CONTROL_SHARE_DIR:-$HOME/Share}"
if [[ -d "$SHARE_DIR" ]]; then
  cp "$APK" "$SHARE_DIR/NixOS-Control-latest.apk"
fi

echo
echo "Build complete:"
echo "  build-artifacts/NixOS-Control-v$VERSION.apk"
echo "  build-artifacts/NixOS-Control-latest.apk"
if [[ -d "$SHARE_DIR" ]]; then
  echo "  $SHARE_DIR/NixOS-Control-latest.apk"
fi
echo "Publish with: ./scripts/publish-release.sh $VERSION"
