# Porelo Journeys

End-to-end journeys for Porelo, built with [Provewalk](https://github.com/fuinorg/provewalk).

Porelo runs AI agents in containers and holds back what they produce until a person approves it. This repository
describes how people really work with it, as readable Gherkin sentences, and is where those workflows become automated
tests and narrated videos.

It contains everything that is specific to Porelo: journeys, modules, readers, explanations, and test data. The
generic parts, such as the runner and the surfaces, live in Provewalk.

| Journey | Status |
|---|---|
| [Install Porelo](journeys/install.feature) on a PC that already runs Claude Code: Porelo is installed and checked, and its vault holds the API key of Claude Code | Implemented |
| [Work with an agent in an existing Maven repository](journeys/work-with-agent.feature): first in the console of the agent, then unattended with its log in a second terminal. Porelo sets up the container, a private file stays out of reach, and both changes wait at the gate. At the end, the person looks at the `porelo.yml` that Porelo wrote | Implemented, with a real agent. It stops if Porelo installs the JDK of Ubuntu, since a test of utils4j fails with that one |
| [Review the new code in IntelliJ](journeys/review-in-intellij.feature): a person reads exactly that change in the IDE, approves it, and looks at its new branch. Nothing is pushed | Implemented, not yet run as a whole |
| [Start a task with several repositories in the window](journeys/start-in-window.feature): a person chooses three repositories in Porelo's window, starts one task for all of them, gives the agent its work in the console, and sees in the window that the change waits at the gate | Implemented, with a real agent |

## Content

| Path | Content |
|---|---|
| `journeys/` | Feature files |
| [`modules/`](modules/README.md) | Modules, surfaces, and readers |
| [`doc/pilot.md`](doc/pilot.md) | The pilot in five stages: from a command line test to a narrated video |

## Building

Requires JDK 25, Git, and Provewalk installed in the local Maven repository (`./mvnw install` in a checkout of it).

```sh
./mvnw clean verify
./provewalk check journeys/work-with-agent.feature
```

The tests need the program `script` and use small scripts in place of `porelo`, the agent, and `podman`,
and a stand-in for the IDE. They prove the modules, not Porelo.

## Running a journey

**Only on an account that is used for nothing else.** The journey clones the public library
[utils4j](https://github.com/fuinorg/utils4j) to `~/utils4j`, with `~/origins/utils4j.git` as its `origin`, starts two tasks, and leaves everything in place. The preflight check refuses an account that already has tasks or
repositories in Porelo's project `default`.

**To install Porelo**, `journeys/install.feature` needs a PC without it: Ubuntu 26.04, an account that may use `sudo` without a
password, and Claude Code signed in with an API key. It changes the whole machine, and `clean` does not take that back.
Use a virtual machine and return to a snapshot. Afterwards the account has everything that the work with an agent needs except the
parent POM below.

**To work with an agent**, the account needs:

- Porelo with a running daemon and an open vault
- the agent `claude` and the ecosystem adapter `maven`, both from builds that fit this Porelo
- `utils4j` built once with Maven, so that its parent POM is in the local Maven repository. Porelo reads the Java version from it
- an API key for `anthropic` in the vault. A run uses the inexpensive model `claude-haiku-5-5` and costs about a cent

```sh
./provewalk run journeys/work-with-agent.feature
```

**To review the change in IntelliJ**, run the journey with the agent first and do not clean it up. The account also needs:

- IntelliJ IDEA 2026.1 in `/opt/idea`
- the Porelo plugin that fits this Porelo, as `porelo-journeys/porelo-intellij.zip` in the cache folder of the account
- `Xvfb` and `openbox`. The IDE runs on a display of its own, with a fresh configuration, and never opens a window on the desktop

```sh
./provewalk run journeys/review-in-intellij.feature
```

With `present` instead of `run`, it also records the screen of the IDE as `porelo-journeys/screen.mkv` in the cache folder of
the account. That needs `ffmpeg`.

It saves pictures in `porelo-journeys/screenshots` in the cache folder of the account. The approval cannot be taken back, so another run needs a new
change. `clean` for this run removes only what the IDE left; clean the run with the agent as well.

**To start in the window**, the account needs an open vault with an SSH key and a token that lists the repositories of
`fuinorg`, the agent `claude`, and:

- the package `porelo-frontend`, in English
- the programs that the [desktop surface](https://github.com/fuinorg/provewalk/blob/main/surface-desktop/README.md) names

```sh
./provewalk run journeys/start-in-window.feature
```

The window is opened on a display of its own. The journey ends before anything is approved, so nothing reaches GitHub.

To watch the journey as a person works through it, with the commands typed into your terminal:

```sh
./provewalk present journeys/work-with-agent.feature
```

To make the narrated videos of a recorded run, see the [video module](https://github.com/fuinorg/provewalk/blob/main/video/README.md)
of Provewalk. The voices are named in `journeys/voice.<language>.yaml`:

```sh
./provewalk render <run>
```

If a run stops, fix the cause and continue it where it ended. `<run>` is the directory name below `runs`:

```sh
./provewalk resume <run>
```

To remove the tasks, the private file, the repository in Porelo, the checkout, and the origin of a run:

```sh
./provewalk clean <run>
```

The task images stay, so the next run starts faster. `podman rmi localhost/porelo/default_utils4j
localhost/porelo/default` removes them.
