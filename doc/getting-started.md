# Getting started

How to run the journeys through Porelo that are in this repository.

**You want to test your own software, or make a video of it?** Then you need only the tool, Provewalk:
[Getting started with Provewalk](https://github.com/fuinorg/provewalk/blob/main/doc/getting-started.md).

**Use an account or a virtual machine that is used for nothing else.** A journey installs, creates, and approves for real.

## You want to try it on a fresh machine

On an Ubuntu 26.04 machine that you throw away afterwards, two scripts do everything:

1. [Build](building.md) the journeys.
2. Make a new account with IntelliJ:

   ```sh
   sudo bash ci/prepare-account.sh journey ide
   ```

3. Run three journeys, one after the other, with an API key of [OpenRouter](https://openrouter.ai):

   ```sh
   sudo bash ci/run-journeys.sh journey <new folder for the results> \
     install work-with-agent review-in-intellij < <file with the API key>
   ```

The run takes about seven minutes. Each passed step appears in the terminal:

```text
Install Porelo on a PC that already runs Claude Code
  passed  a PC on which Claude Code is signed in with "an API key" and Porelo is not installed (0.1 s)
  passed  the person adds the package source on cli (3.7 s)
```

A journey that stops says why, and its files lie in the folder for the results. To try again, take a new machine.

## You want to run a single journey

This and everything below runs in your own test account, and `runs` lies in this folder.

1. Look up what it needs in the [list of journeys](../journeys/README.md).
2. Check the journey without acting:

   ```sh
   ./provewalk check journeys/work-with-agent.feature
   ```

3. Run it:

   ```sh
   ./provewalk run journeys/work-with-agent.feature
   ```

What the run saves lies in `runs/<run>`.

## A journey has stopped

1. Read the last lines: they name the step, what was expected, and what was found. Nothing has been cleaned up.
2. Fix the cause.
3. Go on where it ended. `<run>` is the name of the folder below `runs`:

   ```sh
   ./provewalk resume <run>
   ```

## You want to remove what a run has created

```sh
./provewalk clean <run>
```

This removes the tasks, the checkouts, and the files of the run. Three things stay:

- **Porelo itself**, if the journey has installed it. Return to a snapshot of the machine instead.
- **An approval.** The next review needs a new change.
- **The task images**, so that the next run starts faster. `podman rmi localhost/porelo/default_utils4j
  localhost/porelo/default` removes them.

## You want a video

1. Remove what an earlier run of this journey has left, with `./provewalk clean <run>`.
2. Record a terminal in which the journey is played for a viewer. The commands are typed there, and a journey with a window
   records its screen itself:

   ```sh
   ./provewalk present journeys/work-with-agent.feature
   ```

3. Put the recording into `runs/<run>` and make the videos from it:

   ```sh
   ./provewalk render <run>
   ```

How to record, and what `render` needs, is described in Provewalk's
[video module](https://github.com/fuinorg/provewalk/blob/main/video/README.md). The voices are named in
`journeys/voice.<language>.yaml`.

In detail: [How it works](how-it-works.md)
