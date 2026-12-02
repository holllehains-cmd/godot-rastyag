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

repair_java_file() {
  local src_file="$1"
  local dst_file="$2"

  mkdir -p "$(dirname "$dst_file")"

  # Нормализуем переносы строк (CRLF -> LF), снимаем UTF-8 BOM и чистим невалидные UTF-8 байты
  if command -v iconv >/dev/null 2>&1; then
    LC_ALL=C sed 's/\r$//; 1s/^\xEF\xBB\xBF//' "$src_file" \
      | iconv -f UTF-8 -t UTF-8//IGNORE > "${dst_file}.tmp"
  else
    LC_ALL=C sed 's/\r$//; 1s/^\xEF\xBB\xBF//' "$src_file" > "${dst_file}.tmp"
  fi

  python3 - "$src_file" "${dst_file}.tmp" "$dst_file" <<'PY'
import re
import sys

orig_path, tmp_path, out_path = sys.argv[1], sys.argv[2], sys.argv[3]

with open(tmp_path, "r", encoding="utf-8", errors="replace") as f:
    text = f.read()

# Убираем символ замены U+FFFD, если он появился от битых байтов в исходнике
text = text.replace("\ufffd", "")

common_imports = {
    "Activity": "android.app.Activity",
    "Bundle": "android.os.Bundle",
    "Build": "android.os.Build",
    "Handler": "android.os.Handler",
    "Looper": "android.os.Looper",
    "Color": "android.graphics.Color",
    "PixelFormat": "android.graphics.PixelFormat",
    "GradientDrawable": "android.graphics.drawable.GradientDrawable",
    "DisplayMetrics": "android.util.DisplayMetrics",
    "Log": "android.util.Log",
    "TypedValue": "android.util.TypedValue",
    "Gravity": "android.view.Gravity",
    "MotionEvent": "android.view.MotionEvent",
    "View": "android.view.View",
    "ViewGroup": "android.view.ViewGroup",
    "WindowManager": "android.view.WindowManager",
    "Button": "android.widget.Button",
    "FrameLayout": "android.widget.FrameLayout",
    "LinearLayout": "android.widget.LinearLayout",
    "SeekBar": "android.widget.SeekBar",
    "TextView": "android.widget.TextView",
    "Toast": "android.widget.Toast",
    "Runnable": "java.lang.Runnable",
    "StringBuilder": "java.lang.StringBuilder",
    "Math": "java.lang.Math",
}

existing_imports = set(re.findall(r"^\s*import\s+(?:static\s+)?
