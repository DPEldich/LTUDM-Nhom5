#!/usr/bin/env bash
# ==============================================================================
# AlgoVisual - Server RSA-3072 Key Generation Bootstrap Script (POSIX)
# Safely and idempotently bootstraps PKCS12 server keystore and prints public pin.
# ==============================================================================
set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
ROOT_DIR="$(cd "${SCRIPT_DIR}/.." && pwd)"
cd "${ROOT_DIR}"

echo "[INFO] Compiling AlgoVisual reactor..."
./mvnw -q compile

JAVA_CMD="java"
if [[ -n "${JAVA_HOME:-}" && -x "${JAVA_HOME}/bin/java" ]]; then
    JAVA_CMD="${JAVA_HOME}/bin/java"
fi

echo "[INFO] Running AlgoVisual Server Key Bootstrap Tool..."
"${JAVA_CMD}" -cp "server/target/classes:protocol/target/classes" com.algorithmstudio.server.security.ServerKeyBootstrap "$@"
echo "[INFO] Key bootstrap finished successfully."
