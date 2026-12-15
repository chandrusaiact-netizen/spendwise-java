#!/usr/bin/env bash
# Starts MySQL if needed, then the Spring Boot API on port 8080. Extra arguments go to the app.
source "$(dirname "$0")/common.sh"
use_java
[ -f "$ENV_FILE" ] || "$ROOT/scripts/setup.sh"
if uses_dev_db; then "$ROOT/scripts/dev-db.sh" start; fi
cd "$ROOT/backend"
./mvnw -q -DskipTests package
# Run from a copy, so rebuilding or seeding never changes the file a running server is using.
JAR="target/${JAR_COPY:-api}.jar"
rm -f "$JAR"
cp target/spendwise-backend.jar "$JAR"
exec "$JAVA_HOME/bin/java" -jar "$JAR" "$@"
