# What the run every night uses

The scripts that prepare a fresh account, start a forge, run the journeys and show their results, as
[Building it from source](../doc/building.md#every-night) describes them.

`pom.xml` builds nothing and is no module of the root. It names Porelo's shared build tools, whose `check-fetches` reads
[`downloads.yml`](../downloads.yml) with the pins it names and refuses a workflow that downloads past the shared scripts.
