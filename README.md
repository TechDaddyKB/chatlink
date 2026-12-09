<p align="center">
  <picture>
    <source media="(prefers-color-scheme: dark)" srcset="docs/brand/chatlink-banner-dark.svg">
    <img src="docs/brand/chatlink-banner-light.svg" width="560" alt="ChatLink: let your chat play Minecraft with you">
  </picture>
</p>

<p align="center">
  <a href="https://github.com/TechDaddyKB/chatlink/releases/latest"><img alt="Download" src="https://img.shields.io/github/v/release/TechDaddyKB/chatlink?label=download&color=0195DA"></a>
  <img alt="Minecraft 1.20 to 26.4" src="https://img.shields.io/badge/Minecraft-1.20%20to%2026.4-00B361">
  <img alt="Fabric, Quilt, NeoForge, Forge" src="https://img.shields.io/badge/loaders-Fabric%20%7C%20Quilt%20%7C%20NeoForge%20%7C%20Forge-AF0070">
  <a href="LICENSE"><img alt="MIT licence" src="https://img.shields.io/badge/licence-MIT-6E0075"></a>
</p>

**ChatLink connects Minecraft to your stream bot.** Your game's stats go to the bot for overlays and
chat commands, and your viewers' channel points and bits come back as things that happen in your
game: gifts, mobs, inventory pranks, weather, lightning, TNT and more.

It works with [Cuebot](https://techdaddydigital.com/cuebot/), [Streamer.bot](https://streamer.bot)
or anything that can run a WebSocket server.

![ChatLink in game: status line with timers, a toast, colour-coded chat lines and an on-screen title](docs/images/in-game.png)

## What it does

- 📊 **Stats out:** deaths, days since your last death, your best streak ever, a kill count for
  every mob, travel, mining, fun stats and a chat scoreboard, for this world and across all your
  hardcore worlds. Plus instant events: deaths, revives, boss kills, advancements, new records.
- 🎁 **Chaos in:** 34 effects in five danger tiers, from "heal" to "TNT at your feet", with mob
  tiers you control and lists you can edit.
- 🛡️ **Fair to everyone:** channel-point effects wait for a safe moment and are refunded if it
  doesn't come; bits effects are saved and always happen. Grace periods, a low-health guard and a
  panic key (F8) keep a run from ending unfairly.
- 💀 **Hardcore revives:** respawn normally, wait for chat to pay for a revive, or get back up on
  the spot.

## Get started

1. **Download** the jar for your Minecraft version and loader from
   [Releases](https://github.com/TechDaddyKB/chatlink/releases/latest). Which one?
   See the table in [Getting Started](https://github.com/TechDaddyKB/chatlink/wiki/Getting-Started#2-pick-the-right-jar).
   Fabric and Quilt also need [Fabric API](https://modrinth.com/mod/fabric-api).
2. **Drop it** in your game's `mods` folder.
3. **Start a WebSocket server** in your bot on `ws://127.0.0.1:9000/`:
   [Cuebot guide](https://github.com/TechDaddyKB/chatlink/wiki/Using-with-Cuebot) (with a
   ready-made import) · [Streamer.bot guide](https://github.com/TechDaddyKB/chatlink/wiki/Using-with-Streamer.bot) ·
   [anything else](https://github.com/TechDaddyKB/chatlink/wiki/Other-Bots-and-Using-It-on-Its-Own).
4. **Open a single-player world.** The status line in the corner says **ChatLink ● live**.

Try it with `/chatlink test heal` in game, or send `{"cmd":"heal","viewer":"me"}` from your bot.

## Learn more in the wiki

The **[ChatLink wiki](https://github.com/TechDaddyKB/chatlink/wiki)** explains everything, step by
step:

| | |
|---|---|
| [How ChatLink Works](https://github.com/TechDaddyKB/chatlink/wiki/How-ChatLink-Works) | Channel points vs bits, tiers, safety rails, the queue |
| [Effects](https://github.com/TechDaddyKB/chatlink/wiki/Effects) | All 34 effects and their options |
| [Stats and Events](https://github.com/TechDaddyKB/chatlink/wiki/Stats-and-Events) | Every number and event ChatLink sends |
| [Settings](https://github.com/TechDaddyKB/chatlink/wiki/Settings) · [Commands and Keys](https://github.com/TechDaddyKB/chatlink/wiki/Commands-and-Keys) | Every setting, command and key |
| [Redeem Ideas](https://github.com/TechDaddyKB/chatlink/wiki/Redeem-Ideas) | Ready-made rewards, bits tiers, Power-ups, chat commands |
| [Minecraft Versions](https://github.com/TechDaddyKB/chatlink/wiki/Minecraft-Versions) · [Mod Loaders](https://github.com/TechDaddyKB/chatlink/wiki/Mod-Loaders) | What differs where (very little) |
| [Troubleshooting and FAQ](https://github.com/TechDaddyKB/chatlink/wiki/Troubleshooting-and-FAQ) | When something doesn't work |

## Good to know

- Works in **single-player** worlds, hardcore or survival. Multiplayer servers aren't supported yet.
- Runs on every Minecraft release from **1.20 to 26.4** on Fabric, Quilt, NeoForge and Forge
  (a few combinations don't exist; see [Mod Loaders](https://github.com/TechDaddyKB/chatlink/wiki/Mod-Loaders)).
- Talks only to your bot. No accounts, no telemetry.
- Refunds go through your bot's Twitch connection, so make the rewards in your bot.

## Building

```bash
git clone https://github.com/TechDaddyKB/chatlink.git && cd chatlink
./gradlew collectJars -Pmc=1.21.1   # one Minecraft version, every loader → dist/
tools/build-all.sh                  # every version
```

See [Building from Source](https://github.com/TechDaddyKB/chatlink/wiki/Building-from-Source).
Issues and pull requests are welcome.

## Licence

[MIT](LICENSE). Made by [Tech Daddy Digital](https://techdaddydigital.com).
