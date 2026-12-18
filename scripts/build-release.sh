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

Output:
  build-artifacts/NixOS-Control-v<version>.apk
  build-artifacts/NixOS-Control-latest.apk
  build-artifacts/version.txt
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

if ! command -v java >/dev/null 2>&1 || [[ "$(java_major)" != "25" ]]; then
  if command -v nix-shell >/dev/null 2>&1; then
    echo "JDK 25 not found. Entering Nix shell from shell.nix..."
    ARGS="$(printf '%q ' "$SCRIPT_PATH" "$@")"
    exec nix-shell "$ROOT/shell.nix" --run "bash $ARGS"
  fi
  echo "Error: JDK 25 is required. Install it or run inside 'nix-shell'." >&2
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
"$ROOT/gradlew" assembleRelease --stacktrace -PrequireReleaseSigning=true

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

echo
echo "Build complete:"
echo "  build-artifacts/NixOS-Control-v$VERSION.apk"
echo "  build-artifacts/NixOS-Control-latest.apk"
echo "Publish with: ./scripts/publish-release.sh $VERSION"
