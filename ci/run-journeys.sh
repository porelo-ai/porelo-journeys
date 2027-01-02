#!/usr/bin/env bash
# Runs journeys one after the other in an account that prepare-account.sh has made, and stops at the first that fails.
# One that is marked with "# Disabled at night: <reason>" is named as skipped:
#   run-journeys.sh <account> <folder for the results> simulated <journey>...
#   run-journeys.sh <account> <folder with the results> real <journey>... < <API key of OpenRouter>
# Runs as root. With "simulated", a test program answers the agents, and no key of a provider is on the machine. A journey that
# is named twice in a row must take the same course in both runs. With "real", which comes second, the key goes into the vault
# for the journeys and is removed at the end. What is left of a run is removed before the next journey that needs an account
# without tasks. The folder gets what each run has saved, and the versions of Porelo's packages. If a journey fails, it also
# gets what the agents did.
set -euo pipefail
account=$1
results=$2
mode=$3
shift 3
home=$(getent passwd "$account" | cut -d: -f6)
uid=$(id -u "$account")
provider=openrouter
# The one that Porelo's own tests of this agent use.
model=z-ai/glm-5.3-flash
key=
case $mode in
simulated)
	[ ! -e "$results" ] || { echo "$results exists already" >&2; exit 2; } ;;
real)
	IFS= read -r key || [ -n "$key" ] || { echo "The API key is missing on standard input" >&2; exit 2; }
	[[ $key =~ ^[A-Za-z0-9_-]{20,}$ ]] || { echo "What is on standard input is no API key" >&2; exit 2; }
	[ -d "$results/runs" ] || { echo "$results holds no results of the runs with the simulated model" >&2; exit 2; } ;;
*)
	echo "The model is \"simulated\" or \"real\", not \"$mode\"" >&2; exit 2 ;;
esac
# Nothing lies in the folder for the results before it was searched for secrets.
unsearched=$(mktemp -d)
# Only root may enter it. Both calls use the same one, since the forge's token must not be in the results of either.
forge=/var/lib/journeys-forge
install -d -m 700 "$forge"
# shellcheck source=ci/local-forge.sh
. "$(dirname "$0")/local-forge.sh"

model_settings=
# The runs whose tasks and repositories are still there, the newest last.
left=()

# su reads /etc/environment as a sign-in does; runuser would leave out the folders of the system programs.
as_account() {
	su -l "$account" -c "export XDG_RUNTIME_DIR=/run/user/$uid DBUS_SESSION_BUS_ADDRESS=unix:path=/run/user/$uid/bus \
		TERM=xterm-256color $model_settings; $1"
}

# The key, the passphrase of the vault, and what is secret in the forge on this machine, one per line.
secrets() {
	local passphrase=$home/.config/porelo-journeys/vault-passphrase
	[ -z "$key" ] || printf '%s\n' "$key"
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
	# What the results hold already stays as it is.
	local run
	for run in "$results"/runs/*/; do
		[ ! -d "$run" ] || rm -rf "$unsearched/runs/$(basename "$run")"
	done
}

# The name of the account's newest run.
newest_run() {
	# shellcheck disable=SC2012 # Provewalk's names are a time and the journey
	ls "$home/journeys-run/runs" | sort | tail -n 1
}

# Removes what the runs have left, the newest first. Provewalk then calls a run cleaned, which would no longer show that it has
# passed, so its record is put back as it was.
clean_runs() {
	local run i
	for ((i = ${#left[@]} - 1; i >= 0; i--)); do
		run=${left[i]}
		echo "== clean $run"
		as_account "set -e; cd ~/journeys-run; cp -r 'runs/$run' record
			timeout --kill-after=10 180 ./provewalk clean '$run'
			rm -r 'runs/$run'; mv record 'runs/$run'" </dev/null
	done
	left=()
}

remove_key() {
	local removed
	removed=$(as_account "timeout --kill-after=5 30 porelo vault remove $1" </dev/null) || return 1
	echo "$removed"
	# Porelo does not call it an error if there was nothing to remove.
	grep -q '^removed ' <<<"$removed"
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

# grep ends with 1 only if it has searched everything and found nothing. Without a pattern it has nothing to find, which is
# right only before the journey "install" has made the first secret.
holds_no_secret() {
	local patterns
	patterns=$(secrets) || return 1
	[ -n "$patterns" ] || return 0
	grep -rqaF -f <(printf '%s\n' "$patterns") "$1"
	[ $? = 1 ]
}

keep() {
	local status=$?
	set +e
	if [ "$key_in_vault" = yes ] && ! remove_key "$provider"; then
		echo "::error::The key of $provider could not be removed from the vault" >&2
		[ "$status" != 0 ] || status=1
	fi
	collect || echo "::warning::The results could not be copied completely" >&2
	# What was collected is published with the run.
	if ! holds_no_secret "$unsearched"; then
		rm -rf "$unsearched"
		echo "::error::The results hold a secret or could not be searched for one, so they are not kept" >&2
		exit 1
	fi
	chmod -R a+rX "$unsearched"
	mkdir -p "$results" && cp -r "$unsearched/." "$results/" || exit 1
	rm -rf "$unsearched"
	[ "$status" = 0 ] || keep_stopped
	exit "$status"
}
key_in_vault=no
trap keep EXIT

if [ "$mode" = real ]; then
	model_settings="PORELO_JOURNEYS_PROVIDER=$provider PORELO_JOURNEYS_MODEL=$model"
	key_in_vault=yes
	as_account "porelo vault put $provider --type api-key" <<<"$key"
fi

before=
for journey in "$@"; do
	echo "== $journey"
	file=$home/journeys-run/journeys/$journey.feature
	reason=$(sed -n 's/^# Disabled at night: //p' "$file")
	if [ -n "$reason" ]; then
		echo "::warning title=Skipped: $journey::$reason"
		echo "$journey: $reason" >>"$unsearched/skipped.txt"
		continue
	fi
	if grep -q '^ *Given the environment is ready$' "$file"; then
		clean_runs
	fi
	if [ "$journey" = start-in-window ]; then
		# Not with "||", which would let it go on after a failure.
		start_forge
	fi
	if [ "$mode" = simulated ]; then
		# "install" asks no agent, and ends with the account's own key in the vault, which the simulated model refuses.
		if [ "$journey" = install ]; then model_settings=; else model_settings="PORELO_JOURNEYS_SIMULATED=yes"; fi
	fi
	# The limit leaves time to remove the key and to keep the results within that of the workflow's step.
	as_account "cd ~/journeys-run && timeout --kill-after=30 900 ./provewalk run 'journeys/$journey.feature'" </dev/null
	run=$(newest_run)
	if [ "$journey" = install ]; then
		# The invented key has served its purpose. The simulated model wants an empty vault, and a real key would be used after
		# this one. In the account's file it would make Porelo ask at every start whether to refresh it.
		remove_key anthropic || { echo "The vault did not hold the invented key as anthropic" >&2; exit 1; }
		rm "$home/.claude.json"
		continue
	fi
	left+=("$run")
	if [ "$mode" = simulated ] && [[ $before == *-"$journey" ]]; then
		echo "== compare $before and $run"
		as_account "cd ~/journeys-run && java -cp 'modules/target/lib/*' org.fuin.porelo.journeys.SameCourse \
			'runs/$before' 'runs/$run'" </dev/null
	fi
	before=$run
done
clean_runs
