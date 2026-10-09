#!/usr/bin/env bash
# ==============================================================================
# AlgoVisual - Headless Standalone TCP Server Execution Script (POSIX)
# Runs production ServerApp with correct dependency classpath.
# ==============================================================================
set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
ROOT_DIR="$(cd "${SCRIPT_DIR}/.." && pwd)"
cd "${ROOT_DIR}"

JAVA_CMD="java"
if [[ -n "${JAVA_HOME:-}" && -x "${JAVA_HOME}/bin/java" ]]; then
    JAVA_CMD="${JAVA_HOME}/bin/java"
fi

echo "[INFO] Ensuring AlgoVisual project classes and dependencies are up to date..."
./mvnw -q compile

CP="server/target/classes:protocol/target/classes:algorithm-core/target/classes:server/target/dependency/*"

echo "[INFO] Starting AlgoVisual Headless Server..."
exec "${JAVA_CMD}" -Dfile.encoding=UTF-8 -Djava.awt.headless=true -cp "${CP}" com.algorithmstudio.server.ServerApp "$@"
