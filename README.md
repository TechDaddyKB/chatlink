# ChatLink

A Fabric mod for Minecraft 26.3 that links your game to Cuebot:

- **Stats for stream**: deaths, days since last death, longest streak, kills, travel, progress,
  fun stats and a chat scoreboard, per world and across all your hardcore runs.
- **Chat plays with you**: gifts, mob spawns in tiers, inventory mischief and world chaos,
  bought with channel points (refunded if they can't run) or bits (queued, never lost).
- **Hardcore revive**: respawn automatically, wait for chat to revive you, or get back up where you fell.

The protocol, every stat key and effect, and a Cuebot setup guide are in [docs/PROTOCOL.md](docs/PROTOCOL.md).

## Install

```bash
./gradlew build
```

Copy `build/libs/chatlink-<version>.jar` into the instance's `mods` folder
(`~/.local/share/PrismLauncher/instances/Tech Daddy's Hardcore/minecraft/mods`). Needs Fabric API;
the settings screen needs Mod Menu and YACL (both already in that instance).

## In game

- **Settings**: Mod Menu › ChatLink (Cuebot address, what chat may do, safety rails, queue, revive mode, HUD).
- **Keys** (Controls › ChatLink): F8 pause/resume chat effects, F9 remove chat mobs, revive (unbound).
- **Commands**: `/chatlink` status, `/chatlink effects`, `/chatlink test <effect> [key=value…]`,
  `/chatlink queue [fire|clear]`, `/chatlink pause|resume|revive|clearmobs|reconnect|stats`.

Files: `config/chatlink/chatlink.json` (settings), `config/chatlink/profile.json` (lifetime stats),
`config/chatlink/queue.json` (bits queue), `saves/<world>/chatlink/run.json` (this world's extra stats).

## Develop

- Gradle runs on the instance's Java 25 (`org.gradle.java.home` in `gradle.properties`).
- Unit tests: `./gradlew test`.
- End-to-end test in a real client with a mock Cuebot: `xvfb-run -a ./gradlew runClientGameTest`.
- Manual testing without Cuebot: `python3 tools/mock_cuebot.py`, then `./gradlew runClient`.

v1 is single-player only. Server-side logic (`dev.chatlink.server`) is kept apart from client-only
code (`src/client`) and talks to the client through `ClientBridge`, so a dedicated-server version can follow.
