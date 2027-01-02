# How it works

Two things work together here:

- **[Provewalk](https://github.com/fuinorg/provewalk) is the tool.** It plays journeys through
  software in a terminal, in an IntelliJ-based IDE, or in a desktop app.
- **Porelo Journeys is one project that uses it.** It holds what only fits Porelo.

If you want to test your own software, you need the tool and not this project:
[Getting started with Provewalk](https://github.com/fuinorg/provewalk/blob/main/doc/getting-started.md).

## The tool: Provewalk

1. It reads the sentences of a journey and finds the Java class, the *module*, that belongs to each.
2. For each sentence, the module says what must be true before, acts, and says what must be true afterward.
3. After each passed sentence, Provewalk saves the progress. At the first that does not hold, it stops, and it can go on
   there later.
4. For a video, it plays the same journey at the pace of a viewer. Then it adds the narrator, the captions, and the subtitles to
   the recording.

In detail: [Provewalk's documents](https://github.com/fuinorg/provewalk/blob/main/doc/README.md)

## This project: Porelo Journeys

| Part | What it adds to the tool |
|---|---|
| [`journeys`](../journeys/README.md) | What a person does with Porelo, and what the narrator says |
| [`modules`](../modules/README.md) | How to do it in Porelo, and how to see that it worked |
| [`ci`](../ci) | A fresh account, and the run every night |

### The example repositories

- **[utils4j](https://github.com/fuinorg/utils4j)** is a small public Java library with tests, built with Maven. *Work with an
  agent* always starts from the same commit. It clones the library into a local bare repository that plays the person's
  `origin`, so nothing reaches the public repository.
- **utils4j, units4j, and objects4j** are chosen in Porelo's window. Porelo clones them from GitHub. The journey ends before
  anything is approved, so nothing is pushed there.

The agent is a real one. A journey checks the workflow and never the exact code, so it does not depend on how the agent
solves its task.

### How a result is verified

What acts never confirms its own act.

| Question | Read from |
|---|---|
| Is Porelo installed? | The package manager |
| Is the vault open, and is the agent signed in? | `porelo` with `--json` |
| Does the task run, and has its agent finished? | `porelo task list --json` |
| Which commit waits at the gate, and what does it change? | Git, in the gate's mirror of the repository |
| Did the tests of the project pass? | Maven's test report in the container |
| Has nothing reached the person's repository? | Git, in the checkout and in `origin` |
| Is the approved change on its own branch? | Git, in the checkout |

The gate's mirror is an internal detail of Porelo, which can change without notice.

### In IntelliJ

- The plugin gives its controls fixed names for end-to-end tests. The Git views of the IDE are found by the class of the
  component.
- The IDE runs on a display of its own, with a fresh configuration, and never opens a window on the desktop.
- Its remote control has no authentication, so nobody else may use the machine.
- A question that nobody expects is never answered. It stops the journey.
- Pictures of the review, the approval, and the branch are saved in `porelo-journeys/screenshots` in the cache folder of the
  account.

### In Porelo's window

The controls are found by their English text, as a screen reader gets it. So the window has to be in English, and a renamed
control stops the journey.

### What differs from a person

*Work with an agent* starts its tasks with the inexpensive model `claude-haiku-5-5`, and with `--clearance deny`, which blocks
unexpected connections without asking.

Another model is chosen with the environment variable `PORELO_JOURNEYS_MODEL`, and its provider with
`PORELO_JOURNEYS_PROVIDER`. The run every night uses OpenRouter in this way for its one run with a real model.

### With the simulated model

With `PORELO_JOURNEYS_SIMULATED=yes`, *Work with an agent*, *One task, several repositories*, *Have a pull request reviewed*, and
*The deputy of a plan* run without a real model. Claude Code itself is real, and so are its
commands, the tests, the commit, and the push. Only its model is replaced: a small test program of Porelo answers each request
with a text from a file, so two runs take the same course and cost nothing. This proves Porelo's part of the journey, not that
an agent solves the task.

- **The vault must be empty**, so that no real key is in reach. The run puts an invented one in.
- **The account is changed for the run**: the address of the provider `anthropic` and the certificate authorities of Porelo.
  `provewalk clean` puts both back, removes the key, and ends the program.
- **The tasks of *Work with an agent* get two switches** that stop Claude Code's contacts with its maker. They are in the file
  `.porelo.yml` of the checkout. The tasks that the window starts need none: in them Porelo lets nothing reach the maker.
- **A request without an answer stops the journey within seconds** and is named.
- **Porelo's own logs of each task show** that no request reached a real provider or the agent's maker.
- **Two runs are compared** by `model.requests` and `model.outcomes` in the saved run: what each agent asked, and the files it
  handed in. *The deputy of a plan* saves `plan.course` instead of the files: what happened in each story.

The answers of each journey are written by hand, in a file of its own beside the
[answers of *Work with an agent*](../modules/src/main/resources/org/fuin/porelo/journeys/work-with-agent.answers.yml). A change of
a journey's requests needs a look at them.

- *Work with an agent*: they fit one commit of `utils4j`.
- *One task, several repositories*: they add a section at the end of each README, whatever the files say.
- *Have a pull request reviewed*: they fit the code that the journey puts into the pull request. The address of the repository
  and the commit differ in each run, so the command that hands in the comments reads them from what Porelo gave to the task.
- *The deputy of a plan*: its issues get new numbers in each run, so the answers name an issue by its title between two `@`, and
  the journey puts the number there before an agent asks.

### The account

- Its only real credentials are those in the vault: the API key of the agent, and for the window an SSH key and a token.
- The vault is unlocked without a time limit, since a limit can expire when a snapshot is restored.
- *Install* writes the passphrase of its test vault into the file `porelo-journeys/vault-passphrase` below the configuration folder of the
  account.
- The first task of an account also builds the task image, which takes about a minute longer.
