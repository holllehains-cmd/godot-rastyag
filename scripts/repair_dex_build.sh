#!/usr/bin/env bash
set -u

DEX_NAME="${1:-classes2.dex}"
MIN_API="${2:-21}"

log() {
  echo "[REPAIR-DEX] $*"
}

find_android_jar() {
  local cand=""
  for base in "${ANDROID_HOME:-}" "${ANDROID_SDK_ROOT:-}" "/usr/local/lib/android/sdk"; do
    if [ -n "$base" ] && [ -d "$base/platforms" ]; then
      cand=$(find "$base/platforms" -name "android.jar" 2>/dev/null | sort -V | tail -n 1)
      if [ -n "$cand" ] && [ -f "$cand" ]; then
        echo "$cand"
        return 0
      fi
    fi
  done
  return 1
}

find_d8() {
  local cand=""
  for base in "${ANDROID_HOME:-}" "${ANDROID_SDK_ROOT:-}" "/usr/local/lib/android/sdk"; do
    if [ -n "$base" ] && [ -d "$base/build-tools" ]; then
      cand=$(find "$base/build-tools" -name "d8" -type f 2>/dev/null | sort -V | tail -n 1)
      if [ -n "$cand" ] && [ -x "$cand" ]; then
        echo "$cand"
        return 0
      fi
    fi
  done
  if command -v d8 >/dev/null 2>&1; then
    command -v d8
    return 0
  fi
  return 1
}

run_compile_attempt() {
  local api_level="$1"
  local android_jar="$2"
  local d8_bin="$3"

  rm -rf build/classes build/dex_out
  mkdir -p build/classes build/dex_out

  if [ ! -d "dex_src" ]; then
    log "ERROR: directory dex_src does not exist"
    return 2
  fi

  mapfile -t java_files < <(find dex_src -name "*.java" 2>/dev/null | sort)
  if [ "${#java_files[@]}" -eq 0 ]; then
    log "ERROR: no .java files found in dex_src"
    return 2
  fi

  log "Compiling ${#java_files[@]} Java source(s) with target 1.8..."
  if ! javac -source 1.8 -target 1.8 -cp "$android_jar" -d build/classes "${java_files[@]}"; then
    log "WARN: javac failed on attempt with min-api=${api_level}"
    return 3
  fi

  mapfile -t class_files < <(find build/classes -name "*.class" 2>/dev/null | sort)
  if [ "${#class_files[@]}" -eq 0 ]; then
    log "ERROR: no .class files produced by javac"
    return 3
  fi

  log "Running d8 with --min-api ${api_level}..."
  if ! "$d8_bin" --min-api "$api_level" --output build/dex_out "${class_files[@]}"; then
    log "WARN: d8 failed with --min-api ${api_level}"
    return 4
  fi

  if [ ! -f "build/dex_out/classes.dex" ]; then
    log "ERROR: d8 did not produce build/dex_out/classes.dex"
    return 4
  fi

  mv -f "build/dex_out/classes.dex" "build/dex_out/${DEX_NAME}"
  if [ ! -s "build/dex_out/${DEX_NAME}" ]; then
    log "ERROR: resulting DEX build/dex_out/${DEX_NAME} is empty"
    return 5
  fi

  log "SUCCESS: built build/dex_out/${DEX_NAME} ($(wc -c < "build/dex_out/${DEX_NAME}") bytes, min-api=${api_level})"
  return 0
}

main() {
  if ! command -v javac >/dev/null 2>&1; then
    log "ERROR: javac not found in PATH"
    exit 1
  fi

  local android_jar
  local d8_bin
  android_jar=$(find_android_jar)
  d8_bin=$(find_d8)

  if [ -z "$android_jar" ]; then
    log "ERROR: android.jar not found in Android SDK paths"
    exit 1
  fi
  if [ -z "$d8_bin" ]; then
    log "ERROR: d8 binary not found in Android SDK build-tools"
    exit 1
  fi

  chmod +x "$d8_bin" 2>/dev/null || true

  # Попытка 1: запрошенный min_api
  run_compile_attempt "$MIN_API" "$android_jar" "$d8_bin"
  local rc=$?
  if [ "$rc" -eq 0 ]; then
    exit 0
  fi

  # Попытка 2: авто-починка и повтор для сбоев d8 (код 4)
  if [ "$rc" -eq 4 ]; then
    for fallback_api in 21 19; do
      if [ "$fallback_api" -lt "$MIN_API" ]; then
        log "Auto-retrying with fallback --min-api ${fallback_api}..."
        run_compile_attempt "$fallback_api" "$android_jar" "$d8_bin"
        rc=$?
        if [ "$rc" -eq 0 ]; then
          exit 0
        fi
      fi
    done
  fi

  log "FAILED: could not build ${DEX_NAME} after recovery attempts (exit code ${rc})"
  exit "$rc"
}

main "$@"
