#!/usr/bin/env bash
set -euo pipefail

# Reproducible builder for PatchLab YouTube 21.49.124 native Android DEX extension.
ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/../.." && pwd)"
ANDROID_SDK="${ANDROID_HOME:-${ANDROID_SDK_ROOT:-/usr/local/lib/android/sdk}}"
if [[ ! -d "${ANDROID_SDK}" && -d "/content/android-sdk" ]]; then
  ANDROID_SDK="/content/android-sdk"
fi

ANDROID_JAR="$(ls -1 "${ANDROID_SDK}"/platforms/android-*/android.jar 2>/dev/null | sort -V | tail -n 1 || true)"
D8_BIN="$(ls -1 "${ANDROID_SDK}"/build-tools/*/d8 2>/dev/null | sort -V | tail -n 1 || true)"

if [[ -z "${ANDROID_JAR}" || ! -f "${ANDROID_JAR}" ]]; then
  echo "ERROR: android.jar not found under ${ANDROID_SDK}/platforms/" >&2
  exit 1
fi
if [[ -z "${D8_BIN}" || ! -x "${D8_BIN}" ]]; then
  echo "ERROR: d8 not found under ${ANDROID_SDK}/build-tools/" >&2
  exit 1
fi

JAVA_SRC="${ROOT_DIR}/extensions/youtube/android/src/main/java"
RES_OUT="${ROOT_DIR}/patches/src/main/resources/app/morphe/patches/youtube"
BUILD_TMP="$(mktemp -d)"
trap 'rm -rf "${BUILD_TMP}"' EXIT

mkdir -p "${BUILD_TMP}/classes" "${BUILD_TMP}/dex" "${RES_OUT}"

# androidx classes the extension extends (PatchLabSwitchPreference). They are compile-time only:
# the YouTube app already contains them at runtime, so they are not put into the DEX.
ANDROIDX_JARS=()
ANDROIDX_REPO="https://dl.google.com/dl/android/maven2/androidx"
fetch_androidx_jar() {
  local artifact="$1"
  local base="${ANDROIDX_REPO}/${artifact}/${artifact}"
  # The latest release, read from the repository index, so the version does not have to be pinned here.
  local version
  version="$(curl -fsSL "${base}/maven-metadata.xml" | sed -n 's:.*<release>\(.*\)</release>.*:\1:p' | head -n 1)"
  if [[ -z "${version}" ]]; then
    echo "ERROR: no release version found for androidx.${artifact}" >&2
    exit 1
  fi
  local aar="${BUILD_TMP}/${artifact}-${version}.aar"
  local jar_dir="${BUILD_TMP}/androidx-${artifact}"
  curl -fsSL -o "${aar}" "${base}/${version}/${artifact}-${version}.aar"
  mkdir -p "${jar_dir}"
  unzip -q -o "${aar}" classes.jar -d "${jar_dir}"
  ANDROIDX_JARS+=("${jar_dir}/classes.jar")
  echo "androidx.${artifact} ${version}"
}
fetch_androidx_jar preference
fetch_androidx_jar core
ANDROIDX_CLASSPATH="$(IFS=:; echo "${ANDROIDX_JARS[*]}")"

mapfile -t JAVA_FILES < <(find "${JAVA_SRC}" -name '*.java' | sort)
echo "[1/2] Compiling ${#JAVA_FILES[@]} PatchLab YouTube Java extension files -> classes.dex (min-api 26)..."
javac --release 11 -encoding UTF-8 -cp "${ANDROID_JAR}:${ANDROIDX_CLASSPATH}" -d "${BUILD_TMP}/classes" "${JAVA_FILES[@]}"
mapfile -t CLASS_FILES < <(find "${BUILD_TMP}/classes" -name '*.class' | sort)
D8_CLASSPATH_ARGS=()
for jar in "${ANDROIDX_JARS[@]}"; do
  D8_CLASSPATH_ARGS+=(--classpath "${jar}")
done
"${D8_BIN}" --min-api 26 --lib "${ANDROID_JAR}" "${D8_CLASSPATH_ARGS[@]}" --output "${BUILD_TMP}/dex" "${CLASS_FILES[@]}"
cp "${BUILD_TMP}/dex/classes.dex" "${RES_OUT}/patchlab-youtube-ext.dex"
base64 -w 0 "${BUILD_TMP}/dex/classes.dex" > "${RES_OUT}/patchlab-youtube-ext.dex.b64"

echo "[2/2] Built ${RES_OUT}/patchlab-youtube-ext.dex ($(wc -c < "${RES_OUT}/patchlab-youtube-ext.dex") bytes)"
