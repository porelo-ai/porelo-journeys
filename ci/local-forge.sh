# shellcheck shell=bash disable=SC2154
# A Forgejo on this machine for the journey "start-in-window", with copies of its three repositories. The journey then needs
# neither an SSH key nor a token of GitHub. Sourced by run-journeys.sh, whose functions and variables it uses. Everything
# secret in it is made here, lies only in the folder "$forge", which only root may enter, and ends with the machine.

forge_image=$(grep -v "^#" "$(dirname "${BASH_SOURCE[0]}")/local-forge.image")
# Porelo sends a token only over https, and asks no other forge than one on this machine for a port of its own.
forge_url=https://localhost:3443

start_forge() {
	local fetch repository branch definition
	fetch=$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)/.github/actions/porelo-fetch
	# shellcheck source=../.github/actions/porelo-fetch/porelo-image.sh
	. "$fetch/porelo-image.sh"

	# For the forge and Porelo's window. Not before the journey "install": apt asks its question there only while the machine
	# lacks something that Porelo needs, and these packages bring it along.
	NEEDRESTART_SUSPEND=1 DEBIAN_FRONTEND=noninteractive \
		apt-get install -y -qq at-spi2-core gnome-keyring libglib2.0-bin skopeo openssl >/dev/null

	openssl req -x509 -newkey rsa:2048 -nodes -days 2 -keyout "$forge/key.pem" -out "$forge/cert.pem" \
		-subj /CN=localhost -addext 'subjectAltName=DNS:localhost' 2>"$forge/openssl.txt" ||
		{ cat "$forge/openssl.txt" >&2; return 1; }
	# Git trusts what the system trusts, and Porelo's adapter for Forgejo what the account names.
	cp "$forge/cert.pem" /usr/local/share/ca-certificates/journeys-forge.crt
	update-ca-certificates >/dev/null
	as_account 'umask 077; mkdir -p ~/.config/porelo; cat >~/.config/porelo/ca-certificates.pem' <"$forge/cert.pem"

	porelo_image fetch "$forge_image" /var/tmp/journeys-forge
	porelo_image load "$forge_image" /var/tmp/journeys-forge
	# Forgejo's own user in the container has this number. The folder around the key stays closed to it on this machine.
	chown 1000 "$forge/key.pem"
	podman run --detach --quiet --pull=never --name journeys-forge --publish 127.0.0.1:3443:3000 \
		--volume "$forge/key.pem:/tls/key.pem:ro" --volume "$forge/cert.pem:/tls/cert.pem:ro" \
		--env FORGEJO__security__INSTALL_LOCK=true --env FORGEJO__database__DB_TYPE=sqlite3 \
		--env FORGEJO__server__PROTOCOL=https --env FORGEJO__server__ROOT_URL="$forge_url/" \
		--env FORGEJO__server__CERT_FILE=/tls/cert.pem --env FORGEJO__server__KEY_FILE=/tls/key.pem "$forge_image" >/dev/null
	curl -fsS --retry 60 --retry-delay 1 --retry-all-errors --max-time 120 -o /dev/null "$forge_url/api/v1/version" \
		2>"$forge/curl.txt" ||
		{ echo "Forgejo does not answer: $(tail -1 "$forge/curl.txt")" >&2; podman logs --tail 20 journeys-forge >&2; return 1; }

	# It prints the password and the token, so what it says stays in the folder.
	podman exec --user git journeys-forge forgejo admin user create --username alex --email alex@example.com \
		--random-password --must-change-password=false --access-token --access-token-scopes all >"$forge/user.txt" ||
		{ echo "Forgejo could not create its user" >&2; return 1; }
	grep -oE '\b[0-9a-f]{40}\b' "$forge/user.txt" >"$forge/token" || true
	sed -n "s/^generated random password is '\(.*\)'$/\1/p" "$forge/user.txt" >"$forge/password"
	[ -s "$forge/token" ] && [ -s "$forge/password" ] || { echo "Forgejo named no token or no password" >&2; return 1; }

	for repository in utils4j units4j objects4j; do
		pinned_retry --attempt 300 "the copy of $repository" \
			bash -c 'rm -rf "$2" && git clone --quiet --bare --single-branch "$1" "$2"' clone \
			"https://github.com/fuinorg/$repository.git" "$forge/$repository.git"
		branch=$(git -C "$forge/$repository.git" symbolic-ref --short HEAD)
		printf 'header = "Authorization: token %s"\n' "$(cat "$forge/token")" |
			curl -sS --fail-with-body --max-time 60 -o "$forge/answer.txt" -K - -H 'Content-Type: application/json' \
				-d "{\"name\": \"$repository\", \"default_branch\": \"$branch\"}" "$forge_url/api/v1/user/repos" ||
			{ echo "Forgejo did not create $repository: $(cat "$forge/answer.txt")" >&2; return 1; }
		GIT_CONFIG_COUNT=1 GIT_CONFIG_KEY_0=http.extraHeader \
			GIT_CONFIG_VALUE_0="Authorization: token $(cat "$forge/token")" \
			git -C "$forge/$repository.git" push --quiet "$forge_url/alex/$repository.git" "$branch:$branch"
	done
	as_account "porelo credentials declare --id=journeys-forge --instance=forgejo@$forge_url/ --kind=token --holder=PERSON \
		--account=alex" <"$forge/token"

	# A way around a fault of Porelo: its window starts an agent only with the agent's own provider, also when the person has
	# signed in to another one alone. So the account's own file gives that provider the address of OpenRouter. It goes, with
	# the second copy of the key, once the window takes the provider that the person has.
	definition=$(sed -e 's/^name: .*/name: anthropic/' -e 's/^label: .*/label: OpenRouter for Claude Code/' \
		-e 's/OPENROUTER_API_KEY/ANTHROPIC_API_KEY/' /usr/share/porelo/providers/openrouter.yaml)
	[ "$(grep -cE '^name: anthropic$|^label: OpenRouter for|ANTHROPIC_API_KEY' <<<"$definition")" -ge 3 ] ||
		{ echo "Porelo's file for OpenRouter has another form now" >&2; return 1; }
	as_account 'mkdir -p ~/.local/share/porelo/providers; cat >~/.local/share/porelo/providers/anthropic.yaml' <<<"$definition"
	as_account "porelo vault put anthropic --type api-key" <<<"$key"
}

# What must not be in the results: the token, the password, and the certificate's key without its first and last line.
forge_secrets() {
	cat "$forge/token" "$forge/password" 2>/dev/null
	[ ! -f "$forge/key.pem" ] || grep -v -- '-----' "$forge/key.pem"
}
