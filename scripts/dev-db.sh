#!/usr/bin/env bash
# A private MySQL just for this project: own data folder (.mysql), port 3307, this computer only.
# It does not touch any MySQL server you already run.   Usage: dev-db.sh start | stop | status | shell
source "$(dirname "$0")/common.sh"
DATA="$ROOT/.mysql"
PORT=3307
SOCK="/tmp/spendwise-mysql-$(id -u).sock"
export PATH="$PATH:/usr/local/mysql/bin:/opt/homebrew/opt/mysql/bin:/opt/homebrew/bin"

running() { [ -f "$DATA/mysqld.pid" ] && kill -0 "$(cat "$DATA/mysqld.pid")" 2>/dev/null; }
# Password goes through the environment, so it never shows in the process list.
ready() { MYSQL_PWD="$(env_value DB_PASSWORD)" mysql --no-defaults -h127.0.0.1 -P$PORT -u"$(env_value DB_USER)" -e 'select 1' spendwise >/dev/null 2>&1; }

start() {
  if running; then echo "MySQL is already running on port $PORT."; return; fi
  command -v mysqld >/dev/null || { echo "MySQL is not installed. Run: brew install mysql" >&2; exit 1; }
  [ -f "$ENV_FILE" ] || { echo "Run scripts/setup.sh first." >&2; exit 1; }
  if (exec 3<>/dev/tcp/127.0.0.1/$PORT) 2>/dev/null; then echo "Port $PORT is used by another program." >&2; exit 1; fi
  local init=()
  umask 077
  if [ ! -d "$DATA/data/mysql" ]; then
    mkdir -p "$DATA"
    echo "Creating the database files (first time only)..."
    mysqld --no-defaults --initialize-insecure --datadir="$DATA/data" --log-error="$DATA/mysql.log"
    cat > "$DATA/init.sql" <<SQL
ALTER USER 'root'@'localhost' IDENTIFIED BY '$(env_value DEV_DB_ROOT_PASSWORD)';
CREATE DATABASE IF NOT EXISTS spendwise CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci;
CREATE USER IF NOT EXISTS '$(env_value DB_USER)'@'localhost' IDENTIFIED BY '$(env_value DB_PASSWORD)';
GRANT ALL PRIVILEGES ON spendwise.* TO '$(env_value DB_USER)'@'localhost';
SQL
    init=(--init-file="$DATA/init.sql")
  fi
  nohup mysqld --no-defaults --datadir="$DATA/data" --port=$PORT --bind-address=127.0.0.1 --socket="$SOCK" --mysqlx=OFF \
    --pid-file="$DATA/mysqld.pid" --log-error="$DATA/mysql.log" ${init[@]+"${init[@]}"} >/dev/null 2>&1 &
  for _ in $(seq 1 60); do
    if ready; then rm -f "$DATA/init.sql"; echo "MySQL is ready on port $PORT."; return; fi
    sleep 0.5
  done
  echo "MySQL did not start. See .mysql/mysql.log" >&2
  tail -5 "$DATA/mysql.log" >&2 || true
  exit 1
}

case "${1:-start}" in
  start) start ;;
  stop) if running; then kill "$(cat "$DATA/mysqld.pid")"; echo "MySQL is stopping."; else echo "MySQL is not running."; fi ;;
  status) if running; then echo "Running on port $PORT."; else echo "Not running."; fi ;;
  shell) MYSQL_PWD="$(env_value DB_PASSWORD)" exec mysql --no-defaults -h127.0.0.1 -P$PORT -u"$(env_value DB_USER)" spendwise ;;
  *) echo "Usage: dev-db.sh start | stop | status | shell" >&2; exit 1 ;;
esac
