# Porelo Journeys Modules

The modules, surfaces, and readers with which the journeys in [`journeys/`](../journeys) work through Porelo. What any
product could use belongs in Provewalk.

- `PoreloProject` binds everything together.
- `IdeReview` works with Porelo's plugin in IntelliJ. A person's approval is read from Git, never from the IDE.
- `WindowTasks` works with Porelo's window. It finds the controls by their English text.
- The tests replace `porelo`, `podman`, and `apt` with small scripts and the IDE and the window with stand-ins, so they prove the modules,
  not Porelo.
