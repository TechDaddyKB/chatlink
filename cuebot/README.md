# ChatLink in Cuebot

These actions live in your Cuebot (created over Cuebot's MCP server). To set them up on another
Cuebot, open `chatlink-actions.cuebot` on **Settings › Import / Export**, tab **Import**. The C# step is also kept as
[ingest.cs](ingest.cs) for reading and diffs.

Needs the custom WebSocket server **ChatLink** on `127.0.0.1:9000`, path `/`, started with Cuebot.

## Group "ChatLink" (runs by itself)

| Action | Trigger | Does |
|---|---|---|
| ChatLink - Ingest | Custom server: message (ChatLink) | Stores everything the mod sends in globals (below). Refunds refused channel-point effects and marks done ones fulfilled when the message carries `rewardId` and `redemptionId`. Runs in queue "ChatLink" so messages are handled in order. |
| ChatLink - Connected | Custom server: connection opened | `~mc_connected~` = true |
| ChatLink - Disconnected | Custom server: connection closed | `~mc_connected~` and `~mc_in_world~` = false |

### Globals for overlays and chat commands

- **Every stat** as `~mc_<key>~`, kept after restarts: `~mc_deaths~`, `~mc_days_since_death~`,
  `~mc_longest_streak~`, `~mc_best_streak_ever~`, `~mc_hostile_kills~`, `~mc_passive_kills~`,
  `~mc_last_adv~`, `~mc_life_deaths~`, and `~mc_kills_<mob>~` for every mob (0 until killed)… (full list in [../docs/PROTOCOL.md](../docs/PROTOCOL.md)).
  Numbers and true/false are stored as real numbers/yes-no values, so overlay counters and
  greater-than checks work.
- `~mc_connected~` `~mc_in_world~` `~mc_world~` `~mc_hardcore~` `~mc_mod_version~` `~mc_revive_mode~`
- `~mc_cap_<key>~`: what chat may do right now, e.g. `~mc_cap_paused~`, `~mc_cap_fx_tnt~`, `~mc_cap_effects~`.
- `~mc_last_event~`, `~mc_last_death_message~`, `~mc_last_result~` (e.g. "done spawn for bob: 2× Zombie"),
  `~mc_last_update~`, `~mc_last_pong~`, `~mc_stat_<key>~` (answer to a `get`).
- Inside the ingest run, later steps can use `%mcType%`, `%mcEvent%` and `%mc_<field>%` of the
  message (for example `%mc_cause%` on a death) to add alerts.

## Group "ChatLink Tests" (run by hand)

39 actions without triggers. Each sends one command to the game and logs how many clients got
it. Watch the result in game, in `~mc_last_result~`, or in the history of "ChatLink - Ingest".

- Stats and control: Ping, Request all stats, Get one stat, Capabilities, Pause, Resume, Clear chat mobs, Revive.
- Channel points (`refundable`, no real redemption, so nothing is refunded on Twitch): heal, feed,
  gifts, buff, pet, passive/low/medium/named mobs, hotbar shuffle, swap hands, rename (with
  quotes), junk fill, weather, time, creeper hiss, bad potion, lightning, launch, random teleport,
  spin, title.
- Bits (queued, skip the safety rails): high mob, boss (held while the boss tier is off),
  TNT (held while Lethal is off), Bits burst (3 at once, to watch the metered queue).
- Protocol edge cases: broken JSON with unescaped quotes, line form, unknown effect.
- Safe tour: 7 harmless effects 4 seconds apart, then a full stats request.

## Wiring real rewards

Twitch reward redemption → *Custom server: send message* (server `ChatLink`):

```
{"cmd":"spawn","tier":"medium","viewer":"%user%","rewardId":"%rewardId%","redemptionId":"%redemptionId%"}
```

Bits (Cheer trigger): `{"cmd":"tnt","viewer":"%user%","source":"bits"}`. Put any viewer-typed
text last: `..."msg":"%userInput%"}`. The ingest action handles the refund.
