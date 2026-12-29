# Journeys

Each file is one journey: a scenario in the notation Given, When, Then. The sentences are the test, so the files always say
exactly what happens.

| Journey | Surface | At the end |
|---|---|---|
| [Install Porelo](#install-porelo) | Terminal | Porelo is ready, and its vault holds the agent's key |
| [Work with an agent](#work-with-an-agent) | Terminal | Two changes of an agent wait at the gate |
| [Review in IntelliJ](#review-in-intellij) | IntelliJ | The approved change is on a branch of its own |
| [One task, several repositories](#one-task-several-repositories) | Porelo's window and terminal | One change for three repositories waits at the gate |
| [Have a pull request reviewed](#have-a-pull-request-reviewed) | Window, IntelliJ, and Firefox | One comment and a repair are at the pull request, each when the person decided it |
| [Set up a server](#set-up-a-server) | Porelo's window | A rented server is ready for work, only a key opens it, and Porelo can be taken off again |

The first three build on each other and run in this order.

## Install Porelo

[install.feature](install.feature): *Porelo is ready and its vault holds the API key of Claude Code*

A person already uses Claude Code. They add Porelo's package source, install Porelo, set up their account, let Porelo check
the PC, and put the key of Claude Code into the vault.

**It needs** Ubuntu 26.04 without Porelo, an account that may use `sudo` without a password, and Claude Code signed in with
an API key. It changes the whole machine, and `clean` does not take that back.

## Work with an agent

[work-with-agent.feature](work-with-agent.feature): *First in the agent's console, then unattended with a look at its log*

A person starts an agent in an existing Java project, asks it about the project, and lets it write a new method. The agent
cannot reach a private file of the person. A second agent then works alone, while the person watches its log. Both changes
wait at the gate, and the person's own project is untouched.

**It needs** what *Install Porelo* leaves, and `utils4j` built once with Maven, because Porelo reads the Java version from its
parent POM. It refuses an account that already has tasks or repositories in Porelo's project `default`. A run costs about
five cents for the model.

## Review in IntelliJ

[review-in-intellij.feature](review-in-intellij.feature): *The person reads the change and approves it in the IDE*

A person opens the waiting change in their IDE, reads it, approves it, and looks at the new branch. Nothing is pushed.

**It needs** the change that *Work with an agent* has left, so do not clean up that run before. It also needs IntelliJ
IDEA 2026.1 in `/opt/idea`, Porelo's plugin as `porelo-journeys/porelo-intellij.zip` in the cache folder of the account,
`Xvfb`, and `openbox`. `present` also needs `ffmpeg`.

## One task, several repositories

[start-in-window.feature](start-in-window.feature): *The person starts in the window and goes on in the console*

A person chooses three repositories in Porelo's window and starts one task for all of them. They go on in the console, where
the agent changes all three, and see in the window that the change waits at the gate.

**It needs** Porelo with the package `porelo-frontend`, in English, the agent `claude`, and an open vault with an API key,
and a token that lists `utils4j`, `units4j`, and `objects4j` on their forge. If the token may not push there, it also needs an
SSH key. It also needs the programs that Provewalk's
[desktop surface](https://github.com/fuinorg/provewalk/blob/main/surface-desktop/README.md) names.

## Have a pull request reviewed

[review-pull-request.feature](review-pull-request.feature): *An agent reviews the pull request of a colleague, and the person
decides what reaches the pull request*

A person lets an agent review a pull request with two mistakes and also repair them. They read its comments in IntelliJ, reword
one and release it, and refuse another. The released comment is at the pull request at once, while the code there is still the
old one. Then they approve the repair, which so far reaches only the checkout, merge it into the branch of the pull request
and push it. Only then does the browser show the changed lines as well.

**It needs** Porelo with the package `porelo-frontend`, in English, with the agent `claude` and without tasks, what *Review in
IntelliJ* names for the IDE, Firefox, and a Forgejo on the same PC with an account for the person and one for the colleague.
[`ci/start-review-forge.sh`](../ci/start-review-forge.sh) starts it with rootless Podman, gives Porelo the person's token, and
gives Git another one that may only read and write repositories. It uses `sudo`, since the machine has to trust the forge's
certificate. The journey makes the colleague's repository there, and `clean` deletes it.

A review has no choice of a model, so the agent uses its own. A run took two and a half minutes for the review and cost
about 25 cents.

## Set up a server

[set-up-server.feature](set-up-server.feature): *A rented server with nothing but Ubuntu becomes a machine for work, and is
given back without Porelo*

A person lets Porelo's window suggest a size for a server, adds a new one there, compares its key, chooses what gets
installed, and reads everything once more before it runs. The setup closes the server, so that only a key opens it. They
create a vault there, and at the end they take Porelo off again. The outcomes are read over SSH on the server itself, and the
firewall is also tried from the person's PC, while a small listener runs on the server for a moment.

**It needs a server that has never been used**, and `clean` takes the server out of the window but changes nothing on it. After
the whole journey the server has the packages it had before, but its firewall and the login by key stay. It also needs what
*One task, several repositories* names for the window, and:

- the person's SSH key as `id_ed25519` and `id_ed25519.pub` in the SSH folder, and in their SSH agent,
- a new server with Ubuntu 26.04 where root logs in with this key,
- the file `.config/porelo-journeys/server-address` in the home directory with its address,
- the file `server-fingerprint` beside it with the fingerprint of the server's ED25519 key, as `SHA256:...`,
- the program `xclip`, and
- the window's option *Hide addresses*. Without it the journey does not begin, because every picture would show the address.

**Read the fingerprint on the provider's console, never over SSH**, with
`ssh-keygen -lf /etc/ssh/ssh_host_ed25519_key.pub`: only then does the comparison show that nobody stands between.

The address goes into the window through the clipboard, and neither it nor the passphrase of the new vault is saved with a
run. **Look at every picture of a recording all the same before you show it to somebody.**

## Files beside a journey

| File | Content |
|---|---|
| `<journey>.explain.<language>.yaml` | What the video says and shows for each sentence |
| `voice.<language>.yaml` | The voice of the videos |
| `pronunciation.<language>.yaml` | Words that the voice gets in another spelling |
