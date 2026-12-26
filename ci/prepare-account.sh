#!/usr/bin/env bash
# Makes a fresh account on this machine that is ready for the journey "Install Porelo", with the built journeys in it:
#   prepare-account.sh <account> [ide]
# Runs as root on Ubuntu 26.04, on a machine that is thrown away afterwards. "ide" also brings IntelliJ IDEA with Porelo's
# latest plugin, and what Porelo's window and the forge for it need. The program Claude Code itself is not installed: Porelo reads only its account file, whose key is an invented
# one. The agent works with the key that run-journeys.sh gets.
set -euo pipefail
account=$1
ide=${2:-}
here=$(cd "$(dirname "$0")/.." && pwd)
fetch=$here/.github/actions/porelo-fetch
# shellcheck source=../.github/actions/porelo-fetch/pinned.sh
. "$fetch/pinned.sh"

idea=https://download.jetbrains.com/idea/idea-2026.1.5.3.tar.gz
idea_sha256=69be989d331747d843db6beac1adaeeb2975bf9851ab66ac504f6d8ac3bf09d1
plugins=https://fuinorg.jfrog.io/artifactory/porelo-dist-intellij/snapshots/latest/updatePlugins.xml

if id "$account" >/dev/null 2>&1; then echo "The account $account exists already" >&2; exit 2; fi

bash "$fetch/porelo-packages.sh" mirrors ubuntu-26.04
packages=(openjdk-25-jdk-headless git curl gpg acl)
[ "$ide" != ide ] || packages+=(openjdk-25-jdk xvfb openbox xdotool ffmpeg unzip gnome-keyring libglib2.0-bin skopeo openssl)
# An index that could not be read is an error here; apt itself only warns.
pinned_retry --attempt 300 "the package lists" apt-get update -qq -o APT::Update::Error-Mode=any
NEEDRESTART_SUSPEND=1 DEBIAN_FRONTEND=noninteractive apt-get install -y -qq "${packages[@]}" >/dev/null

# A runner of GitHub gives every account settings of its own there, such as another JDK and the runner's own folders.
echo 'PATH="/usr/local/sbin:/usr/local/bin:/usr/sbin:/usr/bin:/sbin:/bin:/usr/games:/usr/local/games:/snap/bin"' >/etc/environment
update-alternatives --set java /usr/lib/jvm/java-25-openjdk-amd64/bin/java >/dev/null
# It also lets apt answer its own question. A person is asked, so the last word in apt's settings is the usual one.
echo 'APT::Get::Assume-Yes "false";' >/etc/apt/apt.conf.d/99zz-ask-as-usual

# Default rights on /home would reach into the new account and open its files to others, whatever Porelo's umask says.
setfacl --remove-default /home
useradd --create-home --shell /bin/bash "$account"
echo "$account ALL=(ALL) NOPASSWD:ALL" >"/etc/sudoers.d/$account"
chmod 0440 "/etc/sudoers.d/$account"
# Porelo's daemon is a service of the account, which runs only while the account has a session or lingers.
loginctl enable-linger "$account"
home=$(getent passwd "$account" | cut -d: -f6)

# As a sign-in with the Console leaves it. Nobody uses this key.
install -m 600 -o "$account" -g "$account" /dev/null "$home/.claude.json"
printf '{"hasCompletedOnboarding": true, "primaryApiKey": "%s"}\n' "sk-ant-invented-$(head -c 16 /dev/urandom | od -An -tx1 | tr -d ' \n')" >"$home/.claude.json"

install -d -o "$account" -g "$account" "$home/journeys-run"
tar -C "$here" -cf - provewalk journeys modules/target/lib | runuser -u "$account" -- tar -C "$home/journeys-run" -xf -

# shellcheck disable=SC2016 # the account's own shell expands it
pinned_retry --attempt 300 "the build of utils4j" su -l "$account" -c 'set -e
	git config --global user.name "Alex Example"
	git config --global user.email alex@example.com
	# A person who works on utils4j has built it before. Porelo reads the Java version from its parent.
	work=$(mktemp -d)
	git clone --quiet --depth 1 https://github.com/fuinorg/utils4j.git "$work/utils4j"
	cd "$work/utils4j"
	sh ./mvnw -B -q validate
	rm -rf "$work"'

if [ "$ide" = ide ]; then
	file=/var/tmp/idea.tar.gz
	pinned_fetch "$idea" "$idea_sha256" "$file"
	mkdir -p /opt/idea
	tar -C /opt/idea --strip-components=1 -xzf "$file"
	rm "$file"
	list=$(mktemp)
	pinned_retry --attempt 60 "the list of Porelo's plugin" curl -fsSL -o "$list" "$plugins"
	plugin=$(sed -n 's/.*<plugin id="org.fuin.porelo" url="\([^"]*\)".*/\1/p' "$list")
	rm "$list"
	[[ $plugin == https://fuinorg.jfrog.io/artifactory/porelo-dist-intellij/*.zip ]] ||
		{ echo "The list of Porelo's plugin names no address of it: '$plugin'" >&2; exit 1; }
	sha256=$(pinned_retry --attempt 60 "the digest of Porelo's plugin" curl -fsSLI "$plugin" | tr -d '\r' |
		awk 'tolower($1) == "x-checksum-sha256:" {print $2}' | tail -1)
	[[ $sha256 =~ ^[0-9a-f]{64}$ ]] || { echo "Artifactory names no digest of $plugin" >&2; exit 1; }
	runuser -u "$account" -- mkdir -p "$home/.cache/porelo-journeys"
	pinned_fetch "$plugin" "$sha256" "$home/.cache/porelo-journeys/porelo-intellij.zip"
	chown "$account:" "$home/.cache/porelo-journeys/porelo-intellij.zip"
	echo "IntelliJ IDEA from $idea with $plugin"
fi
