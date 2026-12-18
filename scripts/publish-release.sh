#!/usr/bin/env bash
set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
ROOT="$(cd "$SCRIPT_DIR/.." && pwd)"

if [[ "${1:-}" == "-h" || "${1:-}" == "--help" ]]; then
  cat <<'EOF'
Usage: GITHUB_TOKEN=... ./scripts/publish-release.sh [version]

Creates (or updates) a GitHub Release and uploads the locally built APK files.

Environment:
  GITHUB_TOKEN  Personal access token with permission to write repository contents.
                (A fine-grained token needs "Contents: Read and write".)

Files required (created by ./scripts/build-release.sh):
  build-artifacts/NixOS-Control-v<version>.apk
  build-artifacts/NixOS-Control-latest.apk
EOF
  exit 0
fi

cd "$ROOT"

command -v curl >/dev/null 2>&1 || { echo "Error: curl is required." >&2; exit 1; }
command -v jq >/dev/null 2>&1 || { echo "Error: jq is required." >&2; exit 1; }

VERSION="${1:-}"
if [[ -z "$VERSION" && -f "$ROOT/build-artifacts/version.txt" ]]; then
  VERSION="$(cat "$ROOT/build-artifacts/version.txt")"
fi
if [[ -z "$VERSION" ]]; then
  echo "Error: version is required. Run ./scripts/build-release.sh first or pass a version." >&2
  exit 1
fi
VERSION="${VERSION#v}"
if [[ ! "$VERSION" =~ ^[0-9]+\.[0-9]+\.[0-9]+$ ]]; then
  echo "Error: invalid version '$VERSION'. Expected format like 1.0.28." >&2
  exit 1
fi

TAG="v$VERSION"
APK="$ROOT/build-artifacts/NixOS-Control-v$VERSION.apk"
LATEST_APK="$ROOT/build-artifacts/NixOS-Control-latest.apk"
if [[ ! -f "$APK" || ! -f "$LATEST_APK" ]]; then
  echo "Error: built APK files are missing. Run ./scripts/build-release.sh $VERSION first." >&2
  exit 1
fi

TOKEN="${GITHUB_TOKEN:-${GH_TOKEN:-}}"
if [[ -z "$TOKEN" ]]; then
  echo "Error: GITHUB_TOKEN is not set." >&2
  echo "Export a token with Contents read/write permission, e.g.:" >&2
  echo "  export GITHUB_TOKEN=github_pat_..." >&2
  exit 1
fi

ORIGIN="$(git remote get-url origin)"
case "$ORIGIN" in
  git@github.com:*) REPO="${ORIGIN#git@github.com:}" ;;
  https://github.com/*) REPO="${ORIGIN#https://github.com/}" ;;
  ssh://git@github.com/*) REPO="${ORIGIN#ssh://git@github.com/}" ;;
  *)
    echo "Error: could not parse GitHub repository from origin: $ORIGIN" >&2
    exit 1
    ;;
esac
REPO="${REPO%.git}"

API="https://api.github.com"
AUTH_HEADERS=(
  -H "Authorization: Bearer $TOKEN"
  -H "Accept: application/vnd.github+json"
  -H "X-GitHub-Api-Version: 2022-11-28"
)

TMP_DIR="$(mktemp -d)"
trap 'rm -rf "$TMP_DIR"' EXIT

echo "Checking for existing release $TAG in $REPO..."
HTTP_CODE="$(curl -sS -o "$TMP_DIR/release.json" -w '%{http_code}' \
  "${AUTH_HEADERS[@]}" "$API/repos/$REPO/releases/tags/$TAG")"

if [[ "$HTTP_CODE" == "200" ]]; then
  RELEASE_ID="$(jq -r '.id' "$TMP_DIR/release.json")"
  UPLOAD_URL="$(jq -r '.upload_url' "$TMP_DIR/release.json" | sed 's/{.*}//')"
  echo "Found existing release $TAG (id $RELEASE_ID). Updating assets..."
elif [[ "$HTTP_CODE" == "404" ]]; then
  BRANCH="$(git rev-parse --abbrev-ref HEAD)"
  HEAD_SHA="$(git rev-parse HEAD)"
  if [[ "$BRANCH" == "HEAD" ]]; then
    echo "Error: detached HEAD. Check out a branch before publishing." >&2
    exit 1
  fi
  REMOTE_SHA="$(git ls-remote origin "refs/heads/$BRANCH" | awk '{print $1}')"
  if [[ "$REMOTE_SHA" != "$HEAD_SHA" ]]; then
    echo "Error: local '$BRANCH' ($HEAD_SHA) is not pushed to origin (remote is ${REMOTE_SHA:-missing})." >&2
    echo "Run: git push origin $BRANCH" >&2
    exit 1
  fi

  echo "Creating GitHub release $TAG..."
  PAYLOAD="$(jq -n \
    --arg tag "$TAG" \
    --arg sha "$HEAD_SHA" \
    --arg name "Release $TAG" \
    '{tag_name: $tag, target_commitish: $sha, name: $name, generate_release_notes: true, draft: false, prerelease: false}')"
  RESPONSE="$(curl -fsS -X POST "${AUTH_HEADERS[@]}" \
    -H "Content-Type: application/json" \
    "$API/repos/$REPO/releases" -d "$PAYLOAD")"
  RELEASE_ID="$(jq -r '.id' <<< "$RESPONSE")"
  UPLOAD_URL="$(jq -r '.upload_url' <<< "$RESPONSE" | sed 's/{.*}//')"
else
  echo "Error: GitHub API returned HTTP $HTTP_CODE while checking release $TAG." >&2
  cat "$TMP_DIR/release.json" >&2 || true
  exit 1
fi

ASSETS_JSON="$(curl -fsS "${AUTH_HEADERS[@]}" "$API/repos/$REPO/releases/$RELEASE_ID/assets")"

delete_existing_asset() {
  local asset_name="$1"
  local asset_id
  asset_id="$(jq -r --arg name "$asset_name" '.[] | select(.name == $name) | .id' <<< "$ASSETS_JSON" | head -1)"
  if [[ -n "$asset_id" && "$asset_id" != "null" ]]; then
    echo "Removing existing asset: $asset_name"
    curl -fsS -X DELETE "${AUTH_HEADERS[@]}" "$API/repos/$REPO/releases/assets/$asset_id" >/dev/null
  fi
}

upload_asset() {
  local file="$1"
  local asset_name="$2"
  echo "Uploading $asset_name..."
  local encoded_name
  encoded_name="$(jq -rn --arg n "$asset_name" '$n | @uri')"
  curl -fsS -X POST "${AUTH_HEADERS[@]}" \
    -H "Content-Type: application/vnd.android.package-archive" \
    --data-binary "@$file" \
    "$UPLOAD_URL?name=$encoded_name" >/dev/null
}

delete_existing_asset "NixOS-Control-v$VERSION.apk"
delete_existing_asset "NixOS-Control-latest.apk"

upload_asset "$APK" "NixOS-Control-v$VERSION.apk"
upload_asset "$LATEST_APK" "NixOS-Control-latest.apk"

git fetch --tags origin >/dev/null 2>&1 || true

echo
echo "Published release $TAG:"
echo "  https://github.com/$REPO/releases/tag/$TAG"
echo "  https://github.com/$REPO/releases/latest/download/NixOS-Control-latest.apk"
