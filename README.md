# Porelo Journeys

<img src="doc/images/crazy-chicken.svg" width="350" alt="Crazy chicken - just hatched">

> **Crazy chicken - just hatched.** Interfaces, formats and even the purpose may change any day. Use it only to try ideas, never to build on.

Porelo Journeys plays the ways in which people work with Porelo, from the installation to the approved change, on the
real product.

- **Readable**: each journey is a scenario in plain sentences that everybody can follow.
- **A test**: every step is checked, and the first one that does not hold stops the journey and says why.
- **A video**: the same journey, played for a viewer, becomes a narrated video.

For example, this is how a person reviews what an agent has written:

```gherkin
Given the change of "console" waits at the gate
When the person opens "utils4j" on ide
And the person opens the review of "console" on ide
And the person approves "console" on ide
And the person looks at the branch of "console" on ide
Then the change of "console" is on its own branch in "utils4j"
```

What the narrator says is written beside it, in one file per language. Each sentence of the scenario gets its spoken text
(`speech`) and a short caption for the picture (`bubble`):

```yaml
- step: the person approves "console" on ide
  bubble: Approve what I have read
  speech: >
    This looks good, so I approve it. What gets accepted is exactly the commit that I have just read.
```

From this text, an AI voice speaks the narration of the video. The complete files of this example:
[scenario](journeys/review-in-intellij.feature), [English text](journeys/review-in-intellij.explain.en.yaml),
[German text](journeys/review-in-intellij.explain.de.yaml).

All scenarios: [Journeys](journeys/README.md).

## How it is installed

There is no package. The journeys are built from this repository and run in an account that is used for nothing else:
[Getting started](doc/getting-started.md).

## A short technical overview

- **The tool is [Provewalk](https://github.com/fuinorg/provewalk).** It plays the journeys and makes the videos, and knows
  nothing of Porelo.
- **This project** holds everything that is specific to Porelo.
- **For your own software**, you need only the tool:
  [Getting started with Provewalk](https://github.com/fuinorg/provewalk/blob/main/doc/getting-started.md).

Each sentence calls a module written in Java. It acts in a terminal, in IntelliJ, or in
Porelo's window, and the result is read in another way, such as from Git.

- [journeys](journeys/README.md) - the scenarios, with their explanations for the videos.
- [modules](modules/README.md) - the code behind the sentences.
- [Getting started](doc/getting-started.md) - run the journeys through Porelo yourself.
- [Building it from source](doc/building.md) - the build, its tests, and the run every night.
- [All documents](doc/README.md)
