#!/usr/bin/env bash
DIR="$(cd "$(dirname "$0")" && pwd)"
APP_FILE="$DIR/BasicCDRAnalyzerPro-Laptop.html"
if command -v open >/dev/null 2>&1; then
  open "$APP_FILE"
elif command -v xdg-open >/dev/null 2>&1; then
  xdg-open "$APP_FILE"
else
  echo "Open this file in your browser: $APP_FILE"
fi
