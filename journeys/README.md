# Journeys

Each file is one journey: a scenario in the notation Given, When, Then. The sentences are the test, so the files always say
exactly what happens.

| Journey | Surface | At the end |
|---|---|---|
| [Install Porelo](#install-porelo) | Terminal | Porelo is ready, and its vault holds the agent's key |
| [Work with an agent](#work-with-an-agent) | Terminal | Two changes of an agent wait at the gate |
| [Review in IntelliJ](#review-in-intellij) | IntelliJ | The approved change is on a branch of its own |
| [One task, several repositories](#one-task-several-repositories) | Porelo's window and terminal | One change for three repositories waits at the gate |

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

## Files beside a journey

| File | Content |
|---|---|
| `<journey>.explain.<language>.yaml` | What the video says and shows for each sentence |
| `voice.<language>.yaml` | The voice of the videos |
| `pronunciation.<language>.yaml` | Words that the voice gets in another spelling |
