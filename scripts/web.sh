#!/usr/bin/env bash
# Starts the React + Vite site on port 5175.
source "$(dirname "$0")/common.sh"
cd "$ROOT/frontend"
[ -d node_modules ] || npm install
exec npm run dev
