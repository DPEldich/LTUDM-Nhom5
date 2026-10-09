#!/usr/bin/env bash
# ==============================================================================
# AlgoVisual - Standalone PING Client CLI Script (POSIX)
# Runs PingClientCli over encrypted channel without JavaFX dependencies.
# ==============================================================================
set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
ROOT_DIR="$(cd "${SCRIPT_DIR}/.." && pwd)"
cd "${ROOT_DIR}"

JAVA_CMD="java"
if [[ -n "${JAVA_HOME:-}" && -x "${JAVA_HOME}/bin/java" ]]; then
    JAVA_CMD="${JAVA_HOME}/bin/java"
fi

if [[ ! -d "protocol/target/classes" ]]; then
    echo "[INFO] Compiling protocol module..."
    ./mvnw -q compile
fi

CP="protocol/target/classes:server/target/dependency/*"

exec "${JAVA_CMD}" -Dfile.encoding=UTF-8 -cp "${CP}" com.algorithmstudio.protocol.transport.PingClientCli "$@"
