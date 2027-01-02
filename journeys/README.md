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
| [The deputy of a plan](#the-deputy-of-a-plan) | Porelo's window | The planner has stopped a stalled task on the report of the deputy, and asks the person |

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

**It needs** Porelo with the package `porelo-frontend`, in English, without tasks and repositories in Porelo's project `default`,
the agent `claude`, and an open vault with an API key, and a token that lists `utils4j`, `units4j`, and `objects4j` on their forge. If the token may not push there, it also needs an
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
about 25 cents. With the [simulated model](../doc/how-it-works.md#with-the-simulated-model) it costs nothing.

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

## The deputy of a plan

[deputy.feature](deputy.feature): *The deputy reports a stalled task, and the planner stops it and asks the person*

A person makes a plan of two stories in Porelo's window, lets an agent analyze it, accepts the analysis, and releases the plan
with a deputy. One agent does its work, which lands and is read. The other one hangs in a command. The deputy, itself an agent,
reports that, the planner stops the task, and the person finds the question and the reason in the window. The stop is read from
the planner and from Porelo's list of tasks, and the state of the issues from GitHub.

**It runs only with the [simulated model](../doc/how-it-works.md#with-the-simulated-model)**, since no real agent hangs on
request. So it proves that Porelo acts on the report of a deputy, not that a real deputy would notice the stalled task. A run
takes about eight minutes.

**It is started by hand and is no part of the run every night**, since no token that may write at GitHub goes into that run.

**It needs** what *One task, several repositories* names for the window, but an empty vault, and no plan that has not ended. It also needs:

- Porelo with the package `porelo-planner` and a Matrix homeserver on the same PC, over which the agents of a plan talk,
- the person's SSH key in their SSH agent, with which they release the plan,
- a GitHub project of an organization that is used for nothing else, whose address is in `PORELO_JOURNEYS_BOARD`, and
- a token in `PORELO_JOURNEYS_BOARD_TOKEN` that may read and write this project, and the contents and issues of its two
  repositories. Porelo gets it for the run as the person's token.

**The GitHub project is made once by hand.** The file
[`board.yml`](../modules/src/main/resources/org/fuin/porelo/journeys/deputy-journey/board.yml) says what a run puts there:

1. Create the two private repositories `deputy-journey` and `deputy-journey-words` with a branch `main`, and turn GitHub Actions
   off in both. The organization needs the issue type *Story*.
2. Create a private project without issues, and give it the fields *Status*, *Size*, *Risk* and *Worker* with a single choice,
   *Plan* for text, and *Rank*, *Estimate*, *Minutes*, *VM minutes*, *Tokens*, and *Stages* for numbers. *Status* needs the
   states of Porelo's planner.

Each run writes the files there and makes its own two stories and two issues, since Porelo's planner does not build an issue
again that it has built once. It changes nothing when the project holds an issue already or a repository has a branch beside
`main`. `clean` needs both variables as well, with the same GitHub project: it ends the plan, puts the files and branches
back, closes the issues, takes them off the GitHub project, and takes the project and the token off this PC. The closed
issues stay in the two repositories, and the ended plan stays in Porelo's planner.

## Files beside a journey

| File | Content |
|---|---|
| `<journey>.explain.<language>.yaml` | What the video says and shows for each sentence |
| `voice.<language>.yaml` | The voice of the videos |
| `pronunciation.<language>.yaml` | Words that the voice gets in another spelling |
