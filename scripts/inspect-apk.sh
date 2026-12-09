#!/data/data/com.termux/files/usr/bin/bash
set -euo pipefail

APK="${1:-reverse/original/InfoAND-Browser-debug.apk}"
OUT="reverse/reports"
mkdir -p "$OUT"
REPORT="$OUT/inspection-$(date +%Y%m%d-%H%M%S).txt"

{
  echo "=== INFOAND BROWSER APK ==="
  date
  echo
  echo "=== HASH ==="
  sha256sum "$APK"
  echo
  echo "=== ZIP ==="
  unzip -l "$APK"
  echo
  echo "=== MANIFEST / PACKAGE ==="
  if command -v aapt >/dev/null 2>&1; then
    aapt dump badging "$APK"
    aapt dump permissions "$APK"
  else
    echo "aapt indisponivel"
  fi
  echo
  echo "=== DECODE APK ==="
  if command -v apktool >/dev/null 2>&1; then
    apktool d -f "$APK" -o "$OUT/decoded" 
    cat "$OUT/decoded/AndroidManifest.xml"
    grep -RniE 'https?://|wss?://|lightpanda|chromium|webview|3460|9222' "$OUT/decoded" 2>/dev/null | head -250 || true
  else
    echo "apktool indisponivel"
  fi
  echo
  echo "=== DEX E BIBLIOTECAS ==="
  unzip -Z1 "$APK" | grep -E 'classes.*dex|^lib/|AndroidManifest.xml' || true
} 2>&1 | tee "$REPORT"

echo "Relatorio: $REPORT"
