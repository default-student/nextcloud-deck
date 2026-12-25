#!/usr/bin/env bash
# Fails if the fork changes code that defines how the app talks to the Nextcloud Deck server,
# compared with the upstream version it is based on.
#
# The fork must stay compatible with every server upstream supports: fork features are client-only.
# A change in one of the protected paths needs a deliberate review; once reviewed, list the file in
# .github/server-compat-allowlist with the reason.
#
# Usage: check_server_compat.sh <upstream-ref> [<source-ref>]
set -euo pipefail

upstream_ref="${1:?upstream ref required}"
source_ref="${2:-HEAD}"
allowlist="$(dirname "$0")/../server-compat-allowlist"
base='app/src/main/java/it/niedermann/nextcloud/deck'

# Sync and server communication (all of remote/), serialized models, database schema. See AGENTS.md.
protected_regex="^(${base}/remote/|${base}/repository/(SyncRepository|FullSynchronization)\.java|${base}/model/(?!internal/)|${base}/database/(DeckDatabase\.java|migration/)|app/schemas/)"

changed="$(git diff --name-only "${upstream_ref}" "${source_ref}" | grep -P "${protected_regex}" || true)"

allowed=''
if [[ -f "$allowlist" ]]; then
  allowed="$(grep -v '^\s*#' "$allowlist" | awk 'NF {print $1}' || true)"
fi

violations=''
while IFS= read -r file; do
  [[ -z "$file" ]] && continue
  if ! grep -qxF -- "$file" <<<"$allowed"; then
    violations+="${file}"$'\n'
  fi
done <<<"$changed"

if [[ -n "$violations" ]]; then
  echo "::error::The fork changes server-facing code compared with upstream ${upstream_ref}. Fork features must stay client-only so that every server upstream supports keeps working. Review these files and either revert the change or list them in .github/server-compat-allowlist with a reason:" >&2
  printf '%s' "$violations" >&2
  exit 1
fi
echo "Server compatibility guard: no unreviewed fork changes in server-facing code since ${upstream_ref}."
