#!/usr/bin/env bash
# Puts the journeys of a run on its page on GitHub:
#   show-journeys.sh <account> <folder with the results> <how run-journeys.sh ended> <journey>[=simulated|=real]...
# A cancelled run has kept no results. Then it reads what lies in the account, which only root may do.
set -uo pipefail
account=$1
results=$2
outcome=$3
shift 3
here=$(cd "$(dirname "$0")/.." && pwd)
page=$(timeout 120 sudo "${JAVA_HOME_25_X64:?this machine has no Java 25}/bin/java" -cp "$here/modules/target/lib/*" \
	org.fuin.porelo.journeys.RunPage "$here/journeys" "$outcome" "$results" "/home/$account/journeys-run" "$@")
status=$?
if [ -z "$page" ]; then
	page=$'# Journeys\n\n❌ This page could not be made, so it says nothing about the journeys. The log says why.'
	[ "$status" != 0 ] || status=1
fi
printf '%s\n' "$page" >>"${GITHUB_STEP_SUMMARY:?}" || exit 1
[ "$status" = 0 ] || echo "::error::The page of this run does not confirm the journeys" >&2
exit "$status"
