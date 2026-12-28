#!/usr/bin/env bash
# Starts a Forgejo in this account for the journey "review-pull-request", with an account for the person and one for a
# colleague, and gives Porelo the person's token. Only for an account and a machine that are used for nothing else: the
# machine then trusts a certificate made here. "podman rm --force --volumes journeys-forge" ends it.
set -euo pipefail
umask 077

image=$(grep -v "^#" "$(dirname "$0")/local-forge.image")
url=https://localhost:3443
directory=$HOME/.config/porelo-journeys/forge

if podman container exists journeys-forge || [ -e "$directory" ]; then
	echo "There is already a forge: the container journeys-forge or the folder $directory" >&2
	exit 1
fi
mkdir -p "$directory" "$HOME/.config/porelo"
work=$(mktemp -d)
trap 'rm -rf "$work"' EXIT

# Firefox takes an authority but no certificate that signs itself. The authority's key is gone when this script ends.
openssl req -x509 -newkey rsa:2048 -nodes -days 30 -keyout "$work/ca.key" -out "$directory/ca.pem" -subj "/CN=Journeys" \
	-addext basicConstraints=critical,CA:TRUE 2>/dev/null
openssl req -newkey rsa:2048 -nodes -keyout "$directory/key.pem" -out "$work/forge.csr" -subj /CN=localhost 2>/dev/null
printf 'subjectAltName=DNS:localhost\nbasicConstraints=CA:FALSE\nextendedKeyUsage=serverAuth\n' >"$work/extensions"
openssl x509 -req -in "$work/forge.csr" -CA "$directory/ca.pem" -CAkey "$work/ca.key" -CAcreateserial -days 30 \
	-extfile "$work/extensions" -out "$directory/cert.pem" 2>/dev/null

# Git trusts what the system trusts, Porelo's adapter what the account names, and Firefox what its policies name.
sudo install -m 644 "$directory/ca.pem" /usr/local/share/ca-certificates/journeys-forge.crt
sudo update-ca-certificates >/dev/null 2>&1
cat "$directory/ca.pem" >>"$HOME/.config/porelo/ca-certificates.pem"
# Firefox runs as the person and has to read them, whatever the umask above.
sudo install -d -m 755 /etc/firefox /etc/firefox/policies
sudo tee /etc/firefox/policies/policies.json >/dev/null <<'POLICIES'
{"policies": {"Certificates": {"Install": ["/etc/firefox/policies/journeys-forge.pem"]}, "DisableTelemetry": true,
 "OverrideFirstRunPage": "", "DontCheckDefaultBrowser": true}}
POLICIES
sudo install -m 644 "$directory/ca.pem" /etc/firefox/policies/journeys-forge.pem
sudo chmod 644 /etc/firefox/policies/policies.json

# Forgejo's own user in the container has this number.
podman unshare chown 1000:1000 "$directory/key.pem" "$directory/cert.pem"
podman run --detach --quiet --name journeys-forge --publish 127.0.0.1:3443:3000 \
	--volume "$directory/key.pem:/tls/key.pem:ro" --volume "$directory/cert.pem:/tls/cert.pem:ro" \
	--env FORGEJO__security__INSTALL_LOCK=true --env FORGEJO__database__DB_TYPE=sqlite3 \
	--env FORGEJO__server__PROTOCOL=https --env FORGEJO__server__ROOT_URL="$url/" \
	--env FORGEJO__server__CERT_FILE=/tls/cert.pem --env FORGEJO__server__KEY_FILE=/tls/key.pem "$image" >/dev/null
curl -fsS --retry 60 --retry-delay 1 --retry-all-errors --max-time 120 -o /dev/null "$url/api/v1/version" 2>"$work/curl.txt" ||
	{ echo "Forgejo does not answer: $(tail -1 "$work/curl.txt")" >&2; exit 1; }

# <account> <name>: what Forgejo prints has the token, so it goes into a file
add_person() {
	podman exec --user git journeys-forge forgejo admin user create --username "$1" --email "$1@example.com" \
		--random-password --must-change-password=false --access-token --access-token-scopes all >"$work/$1.txt"
	grep -oE '\b[0-9a-f]{40}\b' "$work/$1.txt" >"$directory/$1.token"
	printf 'header = "Authorization: token %s"\n' "$(cat "$directory/$1.token")" |
		curl -fsS --max-time 30 -K - -X PATCH -H 'Content-Type: application/json' -d "{\"full_name\": \"$2\"}" -o /dev/null \
			"$url/api/v1/user/settings"
}
add_person alex "Alex Example"
add_person kim "Kim Berger"
# <account>: the settings with which Git pushes as this account. The empty line takes back what another file has set.
write_settings() {
	printf '[http "%s/"]\n\textraHeader =\n\textraHeader = "Authorization: token %s"\n' "$url" "$(cat "$directory/$1.token")" \
		>"$directory/$1.gitconfig"
}
write_settings kim

porelo credentials declare --id=journeys-forge --instance="forgejo@$url/" --kind=token --holder=PERSON --account=alex \
	<"$directory/alex.token"
# The person pushes themselves, with a token of their own that can do nothing else.
podman exec --user git journeys-forge forgejo admin user generate-access-token --username alex --token-name git-push \
	--scopes write:repository --raw >"$directory/alex.token"
write_settings alex
rm "$directory/alex.token"
git config --global --get-all include.path 2>/dev/null | grep -qxF "$directory/alex.gitconfig" ||
	git config --global --add include.path "$directory/alex.gitconfig"
echo "The forge answers at $url"
