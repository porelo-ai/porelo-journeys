#!/usr/bin/env bash
# Runs journeys one after the other in an account that prepare-account.sh has made, and stops at the first that fails.
# One that is marked with "# Disabled at night: <reason>" is named as skipped:
#   run-journeys.sh <account> <folder for the results> <journey>... < <API key of OpenRouter>
# Runs as root. After the journey "install", the key goes into the vault, and the agent uses it from then on. The folder
# gets what each run has saved, and the versions of Porelo's packages. If a journey fails, it also gets what the agents did.
set -euo pipefail
account=$1
results=$2
shift 2
home=$(getent passwd "$account" | cut -d: -f6)
uid=$(id -u "$account")
provider=openrouter
# The one that Porelo's own tests of this agent use.
model=z-ai/glm-5.3-flash
IFS= read -r key || [ -n "$key" ] || { echo "The API key is missing on standard input" >&2; exit 2; }
[[ $key =~ ^[A-Za-z0-9_-]{20,}$ ]] || { echo "What is on standard input is no API key" >&2; exit 2; }
[ ! -e "$results" ] || { echo "$results exists already" >&2; exit 2; }
# Nothing lies in the folder for the results before it was searched for secrets.
unsearched=$(mktemp -d)
# Only root may enter it.
# shellcheck disable=SC2034 # local-forge.sh uses it
forge=$(mktemp -d)
# shellcheck source=ci/local-forge.sh
. "$(dirname "$0")/local-forge.sh"

# su reads /etc/environment as a sign-in does; runuser would leave out the folders of the system programs.
as_account() {
	su -l "$account" -c "export XDG_RUNTIME_DIR=/run/user/$uid DBUS_SESSION_BUS_ADDRESS=unix:path=/run/user/$uid/bus \
		TERM=xterm-256color PORELO_JOURNEYS_PROVIDER=$provider PORELO_JOURNEYS_MODEL=$model; $1"
}

# The key, the passphrase of the vault, and what is secret in the forge on this machine, one per line.
secrets() {
	local passphrase=$home/.config/porelo-journeys/vault-passphrase
	printf '%s\n' "$key"
	[ ! -f "$passphrase" ] || grep . "$passphrase"
	# An empty line would be found everywhere.
	forge_secrets | grep . || true
}

collect() {
	# shellcheck disable=SC2016 # dpkg-query's own fields
	dpkg-query --show --showformat '${Package} ${Version}\n' 'porelo*' >"$unsearched/packages.txt" 2>/dev/null || true
	[ ! -d "$home/journeys-run/runs" ] || cp -rL "$home/journeys-run/runs" "$unsearched/" || return 1
	[ ! -d "$home/.cache/porelo-journeys/screenshots" ] ||
		cp -rL "$home/.cache/porelo-journeys/screenshots" "$unsearched/" || return 1
}

# For a run that has stopped: the tasks, what waits at the gate, and what each agent did, in "stopped". Of a transcript only
# the commands, their outputs, and the answers are kept. Whatever cannot be read or searched for secrets is left out.
keep_stopped() {
	local folder raw task tasks
	if ! folder=$(mktemp -d) || ! raw=$(mktemp); then
		echo "::warning::There is no place for the state of the stopped run, so it is not kept" >&2
		return
	fi
	as_account "timeout --kill-after=5 30 porelo task list 2>&1 | head -c 100000" >"$folder/tasks.txt" </dev/null
	as_account "timeout --kill-after=5 30 porelo gate pending 2>&1 | head -c 100000" >"$folder/gate.txt" </dev/null
	tasks=$(as_account "timeout --kill-after=5 30 podman ps --filter name=^porelo-default_ --format '{{.Names}}'" </dev/null) ||
		echo "::warning::The running tasks could not be read, so what their agents did is not kept" >&2
	for task in $tasks; do
		[[ $task =~ ^porelo-default_[A-Za-z0-9._-]+$ ]] || continue
		# Searched before anything is cut, since a secret cut in two would not be found.
		if as_account "set -o pipefail; timeout --kill-after=5 60 podman exec --user agent $task \
				sh -c 'cat /home/agent/.claude/projects/*/*.jsonl' | head -c 50000000" >"$raw" </dev/null &&
			holds_no_secret "$raw" &&
			as_account "timeout --kill-after=5 60 java -cp 'journeys-run/modules/target/lib/*' \
				org.fuin.porelo.journeys.TaskTranscript" <"$raw" >"$folder/$task.txt"; then
			echo "Kept what the agent of $task did"
		else
			rm -f "$folder/$task.txt"
			echo "::warning::What the agent of $task did could not be read or searched for secrets, so it is not kept" >&2
		fi
	done
	rm -f "$raw"
	if holds_no_secret "$folder"; then
		chmod -R a+rX "$folder"
		mv "$folder" "$results/stopped"
	else
		rm -rf "$folder"
		echo "::warning::The state of the stopped run holds a secret or could not be searched for one, so it is not kept" >&2
	fi
}

# grep ends with 1 only if it has searched everything and found nothing.
holds_no_secret() {
	grep -rqaF -f <(secrets) "$1"
	[ $? = 1 ]
}

keep() {
	local status=$?
	set +e
	collect || echo "::warning::The results could not be copied completely" >&2
	# What was collected is published with the run.
	if ! holds_no_secret "$unsearched"; then
		rm -rf "$unsearched"
		echo "::error::The results hold a secret or could not be searched for one, so they are not kept" >&2
		exit 1
	fi
	chmod -R a+rX "$unsearched"
	mv "$unsearched" "$results" || exit 1
	[ "$status" = 0 ] || keep_stopped
	exit "$status"
}
trap keep EXIT

# Measured with a fresh account: 80 s, 275 s and 60 s.
for journey in "$@"; do
	echo "== $journey"
	reason=$(sed -n 's/^# Disabled at night: //p' "$home/journeys-run/journeys/$journey.feature")
	if [ -n "$reason" ]; then
		echo "::warning title=Skipped: $journey::$reason"
		echo "$journey: $reason" >>"$unsearched/skipped.txt"
		continue
	fi
	if [ "$journey" = start-in-window ]; then
		# Not with "||", which would let it go on after a failure.
		start_forge
	fi
	as_account "cd ~/journeys-run && timeout --kill-after=30 900 ./provewalk run 'journeys/$journey.feature'" </dev/null
	if [ "$journey" = install ]; then
		as_account "porelo vault put $provider --type api-key" <<<"$key"
		# The invented key has served its purpose. In the vault it would be used before the real one, and in the account's
		# file Porelo would ask at every start whether to refresh it.
		removed=$(as_account "porelo vault remove anthropic" </dev/null)
		echo "$removed"
		# Porelo does not call it an error if there was nothing to remove.
		grep -q '^removed ' <<<"$removed" || { echo "The vault did not hold the invented key as anthropic" >&2; exit 1; }
		rm "$home/.claude.json"
	fi
done
