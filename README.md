# Porelo Journeys

End-to-end journeys for Porelo, built with [Provewalk](https://github.com/fuinorg/provewalk).

Porelo runs AI agents in containers and holds back what they produce until a person approves it. This repository
describes how people really work with it, as readable Gherkin sentences, and is where those workflows become automated
tests and narrated videos.

It contains everything that is specific to Porelo: journeys, modules, readers, explanations, and test data. The
generic parts, such as the runner and the surfaces, live in Provewalk.

| Journey | Status |
|---|---|
| [First task in an existing Maven repository](journeys/first-task.feature): an agent changes Java code, and the change waits at the gate | Implemented; passes ten clean runs in a row against a real Porelo |
| Review the new code in IntelliJ: a person reads exactly that change in the IDE and approves it | Designed |

## Content

| Path | Content |
|---|---|
| `journeys/` | Feature files |
| `modules/` | Modules, surfaces, and readers |
| `examples/greeting/` | The existing Maven project a person works on |
| `modules/src/main/resources/changes/` | Changes the scripted agent delivers |

## Building

Requires JDK 25, Git, and Provewalk installed in the local Maven repository (`./mvnw install` in a checkout of it).

```sh
./mvnw clean verify
./provewalk check journeys/first-task.feature
```

The tests use small scripts in place of `porelo` and `podman`. They prove the modules, not Porelo.

## Running a journey

**Only on an account that is used for nothing else.** The journey creates `~/greeting` and `~/origins/greeting.git`,
starts a task, and leaves everything in place. The preflight check refuses an account that already has tasks or
repositories in Porelo's project `default`.

The account needs:

- Porelo with a running daemon and an open vault
- the agent `stub` and its provider `provider-a` from the same Porelo build
- a fake credential for `provider-a` in the vault

```sh
./provewalk run journeys/first-task.feature
```

To watch the journey as a person works through it, with the commands typed into your terminal:

```sh
./provewalk present journeys/first-task.feature
```

If a run stops, fix the cause and continue it where it ended. `<run>` is the directory name below `runs`:

```sh
./provewalk resume <run>
```

To remove the task, the repository in Porelo, the checkout, and the origin of a run:

```sh
./provewalk clean <run>
```

The task image stays, because Porelo uses it for every task in `default`. `podman rmi localhost/porelo/default` removes
it.
