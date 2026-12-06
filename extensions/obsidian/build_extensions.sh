#!/usr/bin/env bash
set -euo pipefail

# Reproducible builder for PatchLab Obsidian Advanced native Android DEX extension
# and TypeScript/CSS WebView runtime.
ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/../.." && pwd)"
ANDROID_SDK="${ANDROID_HOME:-${ANDROID_SDK_ROOT:-/content/android-sdk}}"
ANDROID_JAR="${ANDROID_SDK}/platforms/android-35/android.jar"
D8_BIN="${ANDROID_SDK}/build-tools/35.0.0/d8"
JAVA_SRC="${ROOT_DIR}/extensions/obsidian/android/src/main/java/app/patchlab/obsidian"
TS_ROOT="${ROOT_DIR}/extensions/obsidian/typescript"
RES_OUT="${ROOT_DIR}/patches/src/main/resources/app/morphe/patches/obsidian"
BUILD_TMP="$(mktemp -d)"
trap 'rm -rf "${BUILD_TMP}"' EXIT

mkdir -p "${BUILD_TMP}/classes" "${BUILD_TMP}/dex" "${RES_OUT}/web"

echo "[1/3] Compiling Android Java extension -> classes.dex (min-api 23)..."
javac --release 11 -cp "${ANDROID_JAR}" -d "${BUILD_TMP}/classes" "${JAVA_SRC}"/*.java
mapfile -t CLASS_FILES < <(find "${BUILD_TMP}/classes" -name '*.class' | sort)
"${D8_BIN}" --min-api 23 --lib "${ANDROID_JAR}" --output "${BUILD_TMP}/dex" "${CLASS_FILES[@]}"
cp "${BUILD_TMP}/dex/classes.dex" "${RES_OUT}/patchlab-obsidian-ext.dex"
base64 -w 0 "${BUILD_TMP}/dex/classes.dex" > "${RES_OUT}/patchlab-obsidian-ext.dex.b64"

echo "[2/3] Compiling TypeScript runtime -> patchlab-runtime.js..."
tsc -p "${TS_ROOT}/tsconfig.json"
{
  echo "/* PatchLab Obsidian Advanced Runtime — Built from TypeScript */"
  for jf in "${TS_ROOT}"/dist/*.js; do
    echo ""
    echo "/* === $(basename "${jf}") === */"
    cat "${jf}"
  done
} > "${RES_OUT}/web/patchlab-runtime.js"

echo "[3/3] Validating JS syntax..."
node --check "${RES_OUT}/web/patchlab-preboot.js"
node --check "${RES_OUT}/web/patchlab-runtime.js"
echo "Done: ${RES_OUT}/patchlab-obsidian-ext.dex + web runtime ready."
