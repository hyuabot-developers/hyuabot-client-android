#!/bin/bash
# Copies the GraphQL schema from the backend repository into the app and watch modules.
# The production backend does not serve introspection, so the schema source of truth
# is hyuabot-backend-kotlin/src/main/resources/schema/schema.graphqls.
#
# Usage:
#   scripts/sync-graphql-schema.sh                 # download from the backend main branch
#   scripts/sync-graphql-schema.sh <path-to-file>  # copy from a local backend checkout
set -euo pipefail

repo_root="$(cd "$(dirname "$0")/.." && pwd)"
targets=(
  "$repo_root/app/src/main/graphql/schema.graphqls"
  "$repo_root/watch/src/main/graphql/schema.graphqls"
)
source_url="https://raw.githubusercontent.com/hyuabot-developers/hyuabot-backend-kotlin/main/src/main/resources/schema/schema.graphqls"

temporary="$(mktemp)"
trap 'rm -f "$temporary"' EXIT

if [ "$#" -ge 1 ]; then
  cp "$1" "$temporary"
else
  curl --fail --silent --show-error --location "$source_url" -o "$temporary"
fi

for target in "${targets[@]}"; do
  cp "$temporary" "$target"
  echo "Updated $target"
done
