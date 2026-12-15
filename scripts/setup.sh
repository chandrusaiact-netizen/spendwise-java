#!/usr/bin/env bash
# First-time setup: creates backend/.env with random secrets and starts the project's own MySQL.
source "$(dirname "$0")/common.sh"
use_java
if [ -f "$ENV_FILE" ]; then
  echo "backend/.env already exists, keeping it."
else
  umask 077
  {
    echo "# Created by scripts/setup.sh. Never commit this file."
    echo "JWT_ACCESS_SECRET=$(openssl rand -hex 32)"
    echo "JWT_REFRESH_SECRET=$(openssl rand -hex 32)"
    echo "DB_USER=spendwise"
    echo "DB_PASSWORD=$(openssl rand -hex 16)"
    echo "DEV_DB_ROOT_PASSWORD=$(openssl rand -hex 16)"
    echo "OPENAI_API_KEY="
  } > "$ENV_FILE"
  echo "Created backend/.env with new random secrets."
fi
if uses_dev_db; then "$ROOT/scripts/dev-db.sh" start; fi
[ -d "$ROOT/frontend/node_modules" ] || (cd "$ROOT/frontend" && npm install)
echo "Setup finished."
