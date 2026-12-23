# velocity-limbo-wait

A Velocity plugin for backends that [AutoStopper](https://github.com/Criseda/AutoStopper) starts on demand. While the backend is starting, the player waits in a limbo server with an action bar notice, so the client does not time out.

## Requirements

- Velocity 4.4.1 (Java 25)
- AutoStopper 3.0.1
- A limbo server such as [PicoLimbo](https://github.com/Quozul/PicoLimbo)
- In `velocity.toml`, the limbo server is named `limbo` and the backend is named `lobby`. The names are not configurable.

## Install

Put the jar from [Releases](https://github.com/novis10813/velocity-limbo-wait/releases) in Velocity's `plugins/` directory and restart Velocity.

## Develop

- Build: `scripts/build` (needs Docker). The jar is written to `build/libs/`.
- End-to-end check: `test/e2e/e2e.sh` (needs Docker, Node.js, and local Velocity and AutoStopper jars given by `VELOCITY_JAR` and `AUTOSTOPPER_JAR`).
- Release: raise `version` in `gradle.properties` and push to `main`.
