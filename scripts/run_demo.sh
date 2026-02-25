#!/usr/bin/env bash
set -euo pipefail

ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
OUT_DIR="$ROOT_DIR/out"

mkdir -p "$OUT_DIR"

javac -d "$OUT_DIR" $(find "$ROOT_DIR/src/main/java" -name "*.java")
java -cp "$OUT_DIR" com.dpi.DpiDemo
