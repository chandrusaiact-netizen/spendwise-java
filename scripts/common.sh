# Shared by the other scripts (sourced, not run).
set -euo pipefail
ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
ENV_FILE="$ROOT/backend/.env"

env_value() { [ -f "$ENV_FILE" ] && sed -n "s/^$1=//p" "$ENV_FILE" | tail -1 || true; }

# Find Java 21 or newer.
java_ok() { [ -x "$1/bin/java" ] && [ "$("$1/bin/java" -version 2>&1 | sed -n '1s/[^"]*"\([0-9]*\).*/\1/p')" -ge 21 ] 2>/dev/null; }
use_java() {
  for home in "${JAVA_HOME:-}" /opt/homebrew/opt/openjdk@21/libexec/openjdk.jdk/Contents/Home /usr/local/opt/openjdk@21/libexec/openjdk.jdk/Contents/Home "$(/usr/libexec/java_home -v 21+ 2>/dev/null || true)"; do
    if [ -n "$home" ] && java_ok "$home"; then export JAVA_HOME="$home"; return; fi
  done
  echo "Java 21 or newer was not found. Install it with: brew install openjdk@21" >&2
  exit 1
}

uses_dev_db() { local url; url="$(env_value DB_URL)"; [ -z "$url" ] || [[ "$url" == *"127.0.0.1:3307/"* ]]; }
