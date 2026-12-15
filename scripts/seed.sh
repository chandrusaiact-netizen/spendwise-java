#!/usr/bin/env bash
# Creates (or resets) the demo account with about four months of sample data. Other accounts are not touched.
JAR_COPY=seed exec "$(dirname "$0")/api.sh" --app.seed=true --app.jobs-enabled=false --server.port=0
