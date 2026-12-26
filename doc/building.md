# Building Porelo Journeys

```sh
./mvnw -B -s settings.xml clean verify
```

It needs JDK 25, Git, and the program `script`. `settings.xml` names where the snapshots of
[Provewalk](https://github.com/fuinorg/provewalk) come from. To build with your own Provewalk, call `./mvnw install` in its
checkout first and leave out `-s settings.xml` here.

Afterwards `./provewalk` runs the journeys with what was built.

## What the tests prove

The tests play every journey with stand-ins: small scripts in place of `porelo`, the agent, `podman`, and `apt`, and a
replacement for the IDE and the window. **They prove the modules, not Porelo.** Only a run with a real Porelo proves a
journey.

## Every night

The workflow [Journeys](../.github/workflows/journeys.yml) runs every night and can be started by hand. On a fresh Ubuntu
26.04 machine of GitHub, it

1. builds the modules and runs their tests,
2. makes a new account with [`ci/prepare-account.sh`](../ci/prepare-account.sh),
3. runs *Install*, *Work with an agent*, and *Review in IntelliJ* with
   [`ci/run-journeys.sh`](../ci/run-journeys.sh), with the newest published packages of Porelo and a real agent,
4. shows the journeys on the page of the run with [`ci/show-journeys.sh`](../ci/show-journeys.sh), also after a failure.

The first journey that stops ends the run. What the journeys have saved is kept with the run for 14 days.

If a journey stops, the folder `stopped` of the kept results shows why: Porelo's tasks, what waits at the gate, and for each
running task the agent's commands, their outputs, and its answers. Long outputs lose their beginning. What cannot be read
or searched for secrets is left out, and the log says so.

The page shows a journey as passed only if its records prove every step. If a green run lacks that proof, the run fails.
What a command wrote is never on the page: it says at which step a journey failed, and the log and the records say why.

- **Secret:** `OPEN_ROUTER_API_KEY`, the key of OpenRouter that serves the agent's model. The results are searched for it before
  they are kept.
- **Model:** `z-ai/glm-5.3-flash`, named in `ci/run-journeys.sh`. Claude Code's own key in the account is an invented one.
- **Claude Code itself is not installed**, only its account file, because Porelo reads nothing else of it.

### The journey in Porelo's window is switched off

*One task, several repositories* is part of the run, but it is skipped, and the run says so. The first line of
[`start-in-window.feature`](../journeys/start-in-window.feature) switches it off at night and names the reason. By hand, it runs
as before. To switch it on:

1. Remove that line.
2. Add two secrets: a private SSH key that may read `utils4j`, `units4j`, and `objects4j` on GitHub, and a token that lists the
   repositories of `fuinorg`.
3. Let `ci/run-journeys.sh` put both into the vault, as it does with the key of OpenRouter.
4. Give the agent a key that works. The window starts it with its own provider, Anthropic, and the vault only has an invented key
   for that.
5. Let `ci/prepare-account.sh` install the programs that Provewalk's
   [desktop surface](https://github.com/fuinorg/provewalk/blob/main/surface-desktop/README.md) names.
