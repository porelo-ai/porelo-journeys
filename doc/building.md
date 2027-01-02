# Building Porelo Journeys

```sh
./mvnw -B -s settings.xml clean verify
```

It needs JDK 25, Git, OpenSSL, curl, and the program `script`. `settings.xml` names where the snapshots of
[Provewalk](https://github.com/fuinorg/provewalk) come from. To build with your own Provewalk, call `./mvnw install` in its
checkout first and leave out `-s settings.xml` here.

Afterwards `./provewalk` runs the journeys with what was built.

## What the tests prove

The tests play every journey with stand-ins: small scripts in place of `porelo`, the agent, `podman`, `journalctl`, and `apt`, and a
replacement for the IDE and the window. **They prove the modules, not Porelo.** Only a run with a real Porelo proves a
journey.

## Every night

The workflow [Journeys](../.github/workflows/journeys.yml) runs every night and can be started by hand. On a fresh Ubuntu
26.04 machine of GitHub, it

1. checks with `check-fetches` of Porelo's build tools that `downloads.yml` is valid and no workflow downloads past the
   shared scripts,
2. builds the modules and runs their tests,
3. makes a new account with [`ci/prepare-account.sh`](../ci/prepare-account.sh),
4. runs *Install*, *Work with an agent* twice, *Review in IntelliJ*, and *One task, several repositories* with
   [`ci/run-journeys.sh`](../ci/run-journeys.sh), with the newest published packages of Porelo, a real agent, and the
   [simulated model](how-it-works.md#with-the-simulated-model), and compares the two runs of *Work with an agent*,
5. runs *Work with an agent* once more with a real model,
6. shows the journeys on the page of the run with [`ci/show-journeys.sh`](../ci/show-journeys.sh), also after a failure.

The first journey that stops ends the run, and so does a difference between the two runs: in what the agents asked, or in the
files that they handed in. What the journeys have saved is kept with the run for 14 days.

If a journey stops, the folder `stopped` of the kept results shows why: Porelo's tasks, what waits at the gate, and for each
running task the agent's commands, their outputs, and its answers. Long outputs lose their beginning. What cannot be read
or searched for secrets is left out, and the log says so. The saved run itself holds `terminal.txt`, the last text of the
terminal, if the journey used one.

The page shows a journey as passed only if its records prove every step. If a green run lacks that proof, the run fails.
For each journey with an agent it says whether the model was simulated, and the record has to confirm that. What a command
wrote is never on the page: it says at which step a journey failed, and the log and the records say why.

- **Secret:** `OPEN_ROUTER_API_KEY`, the key of OpenRouter that serves the real model. Only the step with the real model gets it,
  and it ends by removing the key from the vault. The results are searched for it before they are kept.
- **Real model:** `z-ai/glm-5.3-flash`, named in `ci/run-journeys.sh`. Claude Code's own key in the account is an invented one,
  which leaves the vault after *Install*.
- **Claude Code itself is not installed**, only its account file, because Porelo reads nothing else of it.

### The forge of the journey in Porelo's window

*One task, several repositories* chooses its repositories from a forge that takes the account's token over https. The run has its
own one, so it needs neither an SSH key nor a token for GitHub: [`ci/local-forge.sh`](../ci/local-forge.sh) starts a Forgejo on the
machine, copies `utils4j`, `units4j`, and `objects4j` to it, and puts its token into the vault. The token and the key of its
certificate are made on the machine and end with it, and the results are searched for both before they are kept.

By hand, the journey works as well with GitHub and an SSH key. It uses SSH if the window offers it.
