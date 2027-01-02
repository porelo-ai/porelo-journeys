# Porelo Journeys Modules

The modules, surfaces, and readers with which the journeys in [`journeys/`](../journeys) work through Porelo. What any
product could use belongs in Provewalk.

- `PoreloProject` binds everything together.
- `IdeReview` works with Porelo's plugin in IntelliJ. A person's approval is read from Git, never from the IDE.
- `WindowTasks` works with Porelo's window. It finds the controls by their English text.
- `StepLogWaits` ends a start in the terminal within seconds when Porelo asks something that no sentence expects. It reads
  Porelo's step log in the journal of the account.
- `SimulatedModel` starts the program that answers the agents in place of a real model, and puts the account back afterwards.
  `ModelTraffic` reads from Porelo's logs that nothing went elsewhere.
- `TaskTranscript` picks an agent's commands, their outputs, and its answers out of a transcript, for a run that has stopped.
- `RunPage` shows the journeys of a run every night on its page on GitHub. It never shows a text out of the records.
- The tests replace `porelo`, `podman`, `journalctl`, and `apt` with small scripts and the IDE and the window with stand-ins, so they prove the modules,
  not Porelo.
