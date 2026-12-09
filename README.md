# ChatLink

**Let your Twitch chat play Minecraft with you, and put your run's stats on stream.**

ChatLink is a client-side mod for **Minecraft 1.20 – 26.4** on **Fabric, Quilt, NeoForge and
Forge**. It connects to your stream bot over a WebSocket and does two jobs:

1. **Stats out.** It reports deaths, days since your last death, your longest streak, kills for
   every mob, travel, mining, advancements, fun stats and a chat leaderboard, for the current
   world and across all your hardcore runs. Use them in overlays, alerts and `!chat` commands.
2. **Chaos in.** Your bot sends it commands when viewers spend channel points or bits, and the mod
   runs them in your game: gifts, mob spawns, inventory pranks, weather, lightning, TNT and more,
   with safety rails, refunds and a queue so nothing paid for is lost.

It was built for [Cuebot](https://github.com/TechDaddyKB/cuebot) and also works with
[Streamer.bot](https://streamer.bot) or anything else that can run a WebSocket server.

![ChatLink in game: status line with timers, a chat toast, colour-coded chat lines and an on-screen title](docs/images/in-game.png)

---

## Contents

- [What it can do](#what-it-can-do)
- [Requirements and install](#requirements-and-install)
- [Quick start](#quick-start)
- [In the game](#in-the-game)
- [Settings](#settings)
- [Stats](#stats)
- [Effects chat can buy](#effects-chat-can-buy)
- [Channel points, bits, refunds and safety](#channel-points-bits-refunds-and-safety)
- [Hardcore and revives](#hardcore-and-revives)
- [Using it with Cuebot](#using-it-with-cuebot)
- [Using it with Streamer.bot](#using-it-with-streamerbot)
- [Using it with anything else](#using-it-with-anything-else)
- [Ideas](#ideas)
- [Building, testing, contributing](#building-testing-contributing)
- [Limits and status](#limits-and-status)

---

## What it can do

**Stats** (about 240 values, sent when you open a world and kept up to date):

- Deaths, in-game days since the last death, longest streak, best streak across all runs.
- Hostile and passive kills, a kill count for **every** mob (zero included), bosses killed,
  deadliest mob, closest call, last death cause and place, totems used.
- Distance walked, sprinted, swum, flown, by elytra, boat, horse…; biomes found; deepest and
  highest point; time in each dimension; current biome, dimension and (optionally) coordinates.
- Blocks mined, diamonds and ancient debris, items crafted, food eaten, animals bred, fish caught,
  trades, enchants, advancements earned and the **name of the last one**, XP level, play time.
- Fun stats: jumps, times slept, set on fire, falls and creeper blasts survived, time in menus,
  cake slices, chests opened, bells rung…
- A chat scoreboard: effects redeemed, damage chat caused you, deaths caused by chat, chat mobs
  you killed, **top troublemaker** and **top helper**.
- Lifetime totals over every hardcore world (each world is a "run").

**Events**, sent the moment they happen: death (with cause, killer and the viewer if a chat mob
did it), revive, new in-game day, new record streak, boss kill, advancement, pause and resume.

**34 effects** in four groups (full list [below](#effects-chat-can-buy)):

| Gifts and help | Mobs | Inventory pranks | World and player chaos |
|---|---|---|---|
| items (junk, useful, rare), heal, feed, XP, buffs, a tamed pet, an iron golem bodyguard, repair | hostile mobs in **low / medium / high / boss** tiers or by name, passive mobs, all named after the viewer | shuffle hotbar or inventory, drop held item, swap hands, junk fill, rename item, wear down tool, steal an item, lock the hotbar | weather, time, lightning, bad potions, launch, random teleport, TNT, fire, freeze, fake creeper hiss, hunger drain, inverted or slow mouse, spin, big on-screen text |

**Built for live streams:**

- Every effect has a danger tier (helpful, harmless, annoying, dangerous, lethal) and its own
  switch. Mob tiers have their own switches and editable mob lists.
- **Channel points** wait out short blocks (pause menu, grace period, low health…) and are
  **refused so your bot can refund them** if they still can't run.
- **Bits** are never lost: they go into a saved queue that survives a crash, and play one at a time
  (or all at once in chaos mode).
- Safety rails: grace periods, low-health guard, a gap between harmful effects, a cap on live chat
  mobs, and a **panic key** that pauses everything.
- Three ways to handle a hardcore death: respawn normally, wait for chat to pay for a revive, or
  get back up where you fell.
- In game: a small status line, toasts and sounds, colour-coded chat lines, mobs and gifts tagged
  with the viewer's name. Everything is switchable in ChatLink's own settings screen.
- It reconnects to your bot every 30 seconds if the connection drops, and re-sends everything when
  it comes back.

---

## Requirements and install

- Minecraft **1.20 to 26.4**: every release from 1.20 through 1.21.11, and 26.1 to 26.4. The Java
  version is whatever your game already uses (17, 21 or 25).
- One of these loaders:

| Loader | Needs | Download |
|---|---|---|
| **Fabric** | Fabric Loader and **Fabric API** for your Minecraft version | `chatlink-fabric-<mc range>-<version>.jar` |
| **Quilt** | Quilt Loader and **Fabric API** | the **Fabric** jar |
| **NeoForge** | NeoForge for your Minecraft version | `chatlink-neoforge-<mc range>-<version>.jar` |
| **Forge** | Forge for your Minecraft version | `chatlink-forge-<mc range>-<version>.jar` |

- One jar often covers several Minecraft versions: `chatlink-fabric-1.21.2-1.21.4-0.3.0.jar` runs
  on 1.21.2, 1.21.3 and 1.21.4. Pick the jar whose range includes your version; the support
  table below lists them. A name ending in `-beta` means it was built against a beta build of
  that loader.
- Optional: **Mod Menu** (Fabric/Quilt) adds a settings button to the mod list. NeoForge and Forge
  have one in their own Mods screen. `/chatlink config` opens the settings anywhere.
- A bot with a WebSocket server: Cuebot, Streamer.bot or your own.

**Install:** download the jar for your loader and version from
[Releases](https://github.com/TechDaddyKB/chatlink/releases) (or [build it](#building-testing-contributing))
and put it in your instance's `mods` folder (Prism Launcher: right-click the instance › Folder ›
`minecraft/mods`).

ChatLink is client-side. It works in **single-player worlds** (new or existing, hardcore or
survival); multiplayer servers are planned.

### Where it runs

Every jar was tested in a real production game of each loader, installed with that loader's own
installer or profile (`tools/test-prod.py`), on every Minecraft version its range covers, 91
runs in all. Each run checks that the mod loads, applies its mixins and draws the status line,
and passes the smoke checks: join snapshot, channel-point and bits effects, mob spawns, stat
requests, broken JSON and tier refusal. The full Fabric game test (every effect, reconnects, all
revive modes, hardcore and survival worlds) also passes on 26.x.

The cells name the jar to download (`chatlink-<loader>-<cell>-0.3.0.jar`):

| Minecraft | Fabric and Quilt¹ | NeoForge | Forge |
|---|---|---|---|
| 1.20, 1.20.1 | `1.20-1.20.1` | —² | `1.20-1.20.1-beta`⁵ |
| 1.20.2 | `1.20.2` | —³ | `1.20.2` |
| 1.20.3 | `1.20.3-1.20.4` | —³ | `1.20.3-1.20.4-beta`⁵ |
| 1.20.4 | `1.20.3-1.20.4` | `1.20.4` | `1.20.3-1.20.4-beta`⁵ |
| 1.20.5 | `1.20.5-1.20.6` | —³ | —⁴ |
| 1.20.6 | `1.20.5-1.20.6` | `1.20.6` | `1.20.6` |
| 1.21 | `1.21-1.21.1` | `1.21-1.21.1` | `1.21-beta`⁵ |
| 1.21.1 | `1.21-1.21.1` | `1.21-1.21.1` | `1.21.1` |
| 1.21.2 | `1.21.2-1.21.4` | `1.21.2-1.21.4-beta`⁵ | —⁴ |
| 1.21.3, 1.21.4 | `1.21.2-1.21.4` | `1.21.2-1.21.4-beta`⁵ | `1.21.3-1.21.4` |
| 1.21.5 | `1.21.5` | `1.21.5` | `1.21.5` |
| 1.21.6, 1.21.7 | `1.21.6-1.21.8` | `1.21.6-1.21.8-beta`⁵ | `1.21.6-1.21.7-beta`⁵ |
| 1.21.8 | `1.21.6-1.21.8` | `1.21.6-1.21.8-beta`⁵ | `1.21.8` |
| 1.21.9, 1.21.10 | `1.21.9-1.21.10` | `1.21.9-1.21.10-beta`⁵ | `1.21.9-1.21.10-beta`⁵ |
| 1.21.11 | `1.21.11` | `1.21.11` | `1.21.11` |
| 26.1, 26.1.1 | `26.1-26.1.2` | `26.1-26.1.1-beta`⁵ | `26.1-26.1.2-beta`⁵ |
| 26.1.2 | `26.1-26.1.2` | `26.1.2` | `26.1-26.1.2-beta`⁵ |
| 26.2 | `26.2` | `26.2` | `26.2` |
| 26.3 | `26.3` | `26.3` | `26.3` |
| 26.4 | `26.4` (Fabric only¹) | `26.4-beta`⁵ | —⁴ |

1. Quilt runs the Fabric jar; tested with Quilt Loader 0.30.2 and Fabric API on every version
   except 26.4, which Quilt Loader does not list yet.
2. NeoForge for 1.20.1 is a fork of Forge and loads Forge mods: use the Forge jar (not tested).
3. No NeoForge build: ChatLink's build tool (ModDevGradle) does not support NeoForge 1.20.2, the
   1.20.5 beta cannot be downloaded for building, and 1.20.3 only ever had a short-lived beta.
4. Forge has no build for this Minecraft version.
5. Built against a beta of that loader, marked `-beta`. A range jar can be built on a beta and
   also cover later stable versions (it was tested on each of them).

Notes:
- On Forge before 1.20.6 (which still uses SRG names), ChatLink ships without mixins and uses
  Forge's own events instead; it behaves the same.
- On Forge 1.21, 1.21.6 and 1.21.7, which have no HUD layer event, the status line is drawn
  together with the chat overlay.
- On 26.4, `/chatlink test` has no tab completion for effect names (26.4 only allows its own
  suggestion types); the command itself works.

---

## Quick start

1. In your bot, create a **WebSocket server** on `127.0.0.1`, port `9000`, path `/`.
   ([Cuebot](#using-it-with-cuebot), [Streamer.bot](#using-it-with-streamerbot), [other](#using-it-with-anything-else))
2. Start Minecraft. The status line in the top-left corner says **ChatLink ● live** when connected.
   Different address? Open the settings (Mod Menu, the Mods screen, or `/chatlink config`) › Connection.
3. Open a world. The mod sends every stat. Point your overlays at them.
4. Make your rewards send commands, for example:

   ```json
   {"cmd":"spawn","tier":"medium","viewer":"%user%","rewardId":"%rewardId%","redemptionId":"%redemptionId%"}
   ```

5. Try things without a bot: `/chatlink test spawn tier=low count=3`.

---

## In the game

**Status line** (top-left, movable): connection state, `PAUSED` when you pressed the panic key,
how many bits effects are queued and channel-point effects are waiting, and a countdown for every
timed effect.

**Keys** (Options › Controls › ChatLink):

| Key | Does |
|---|---|
| F8 | Pause / resume all chat effects (your bot is told, so it can hide rewards) |
| F9 | Remove every chat-spawned mob |
| (unbound) | Revive yourself in chat-revive mode |

**Commands** (no cheats needed):

| Command | Does |
|---|---|
| `/chatlink` or `/chatlink status` | Connection, pause state, queue, waiting effects, live chat mobs, grace time |
| `/chatlink config` | Open the settings screen |
| `/chatlink effects` | Every effect with its tier, and whether it is switched on |
| `/chatlink test <effect> [key=value …]` | Run an effect now as yourself (ignores rails and switches) |
| `/chatlink queue` / `queue fire` / `queue clear` | Show, run now, or throw away queued bits effects |
| `/chatlink pause` / `resume` / `revive` / `clearmobs` | Same as the keys |
| `/chatlink reconnect` | Reconnect to the bot now |
| `/chatlink stats` | Show the headline stats and re-send everything to the bot |

---

## Settings

Open with `/chatlink config`, Mod Menu's button (Fabric/Quilt), or the Config button in the Mods
screen (NeoForge/Forge). Saved in `config/chatlink/chatlink.json`. Hover a setting for help.

| Page | Settings |
|---|---|
| Connection | On/off, bot address (`ws://127.0.0.1:9000/`), retry interval (30 s), how often changed stats are sent (5 s), send coordinates or not, count non-hardcore worlds in lifetime stats |
| Chat effects | Which danger tiers chat may use (lethal is **off** by default), a switch per effect, default and longest effect length |
| Mobs | Low / medium / high / boss / passive switches (boss is **off** by default), the mob list of each tier, most mobs per redeem, spawn distance, whether chat mobs target you |
| Gifts | Junk, useful and rare item lists (`bread 8`), most items per redeem |
| Safety rails | On/off, grace after joining, revive or respawn, dimension change and sleeping, low-health threshold, gap between harmful effects, most live chat mobs |
| Queue | How long a channel-point effect may wait before it is refunded (60 s), wait while a menu is open, gap between bits effects (5 s), bits chaos mode |
| Revive | Hardcore revive mode, health after a revive, invulnerable seconds |
| Feedback & HUD | Chat line, toast, sound, name tags on chat mobs, "Gift from" on items, status line on/off, corner and offset |

Default hostile tiers (editable):

| Tier | Mobs |
|---|---|
| Low | zombie, skeleton, spider, slime, silverfish |
| Medium | creeper, witch, enderman, drowned, husk, stray, pillager, phantom |
| High | blaze, wither skeleton, vindicator, evoker, ravager, piglin brute, breeze, ghast |
| Boss | warden, wither, elder guardian |

---

## Stats

All stats are flat key/value pairs, so a bot can read any of them with a JSON path like `$.deaths`.
Keys for the current world have no prefix; lifetime keys start with `life_`.

| Group | Example keys |
|---|---|
| Headline | `deaths` `day` `days_since_death` `longest_streak` `best_streak_ever` `revives` `hardcore` `world` |
| Kills | `hostile_kills` `passive_kills` `bosses_killed` `top_kill_mob` `kills_zombie` `kills_ender_dragon` … (every mob) |
| Combat | `damage_dealt` `damage_taken` `closest_call` `deadliest_mob` `last_death_cause` `last_death_x/y/z` `totems_used` `health` `food` |
| Travel | `dist_total_km` `dist_walk_m` `dist_sprint_m` `dist_elytra_m` `dist_boat_m` … `biomes_found` `deepest_y` `highest_y` `biome` `dimension` `x` `y` `z` |
| Progress | `blocks_mined` `diamonds_mined` `debris_mined` `items_crafted` `food_eaten` `fish_caught` `trades` `adv_count` `last_adv` `xp_level` `play_time` |
| Fun | `jumps` `sleeps` `times_on_fire` `falls_survived` `creeper_blasts_survived` `menu_time` `cake_slices` `chests_opened` `bells_rung` |
| Chat | `chat_effects` `chat_damage` `chat_deaths` `chat_mobs_killed` `top_troublemaker` `top_helper` |
| Lifetime | `life_runs` `life_deaths` `life_hostile_kills` `life_play_time_s` `life_diamonds_mined` … |

"Day" is the world's own day number (the one on the F3 screen). The full list, and every message
the mod sends, is in **[docs/PROTOCOL.md](docs/PROTOCOL.md)**.

When stats are sent:

- **Full** (every key, zeros included): when you open a world, when the connection comes back,
  and when the bot asks (`get_all`).
- **Changes only**: every few seconds, only if something changed.
- **Events**: at once (death, record, boss kill, advancement…).
- **One stat on request**: `{"cmd":"get","key":"deaths"}` → `{"type":"stat","key":"deaths","value":3}`.

Where the numbers live: most come from Minecraft's own per-world statistics; ChatLink adds its own
in `saves/<world>/chatlink/run.json`, and lifetime totals in `config/chatlink/profile.json`.

---

## Effects chat can buy

Commands are JSON (`{"cmd":"heal","viewer":"bob"}`) or one line (`heal viewer=bob`). Optional
arguments are in brackets.

| Effect | Tier | Arguments |
|---|---|---|
| `give` | helpful (junk: harmless) | `tier=junk\|useful\|rare` or `item=<id>` (must be on a gift list), `[count]` |
| `heal` | helpful | `[amount]` hearts |
| `feed` | helpful | |
| `xp` | helpful | `[levels]` |
| `buff` | helpful | `[effect]` speed, haste, strength, regeneration, resistance, night_vision… `[seconds]` `[level]` |
| `pet` | helpful | `[mob]` wolf, cat, parrot |
| `golem` | helpful | |
| `repair_tool` | helpful | |
| `spawn` | by mob tier | `tier=low\|medium\|high\|boss` or `mob=<id>`, `[count]` |
| `spawn_passive` | harmless | `[mob]` `[count]` |
| `swap_hands` | harmless | |
| `rename_item` | harmless | `msg=<new name>` |
| `shuffle_hotbar` `shuffle_inventory` `drop_held` `junk_fill` `damage_tool` `hotbar_lock` | annoying | `[count]` / `[amount]` / `[seconds]` |
| `steal_item` | dangerous | never armour, off-hand or totems |
| `weather` | harmless (thunder: annoying) | `[type]` clear, rain, thunder |
| `time` | harmless (night: annoying) | `[to]` day, noon, night, midnight (always forward) |
| `potion` | annoying (levitation, poison: dangerous) | `[effect]` slowness, blindness, nausea… `[seconds]` |
| `freeze` `hunger_drain` `invert_mouse` `slow_mouse` `spin` | annoying | `[seconds]` / `[amount]` |
| `lightning` | dangerous (`direct=1`: lethal) | |
| `launch` | dangerous | `[power]` |
| `random_tp` | dangerous | `[radius]` |
| `fire` | dangerous | `[seconds]` |
| `tnt` | lethal | `[fuse]` |
| `creeper_hiss` | harmless | (it's fake) |
| `title` | harmless | `msg=<text>` shown big on screen |

Control commands: `ping`, `get key=<stat>`, `get_all`, `capabilities`, `pause`, `resume`,
`clear_mobs`, `revive`.

Every command can carry `viewer`, `rewardId`, `redemptionId`, `reqId` and `refundable`; they are
echoed back in the answer.

---

## Channel points, bits, refunds and safety

Every command gets an answer (`type: result`):

| `status` | Meaning |
|---|---|
| `done` | It happened. `detail` says what ("2× Zombie"). |
| `accepted` | Channel points: blocked for now (`reason`), will run within the wait time or be refused. |
| `queued` | Bits: saved; a `done` follows when it plays. |
| `refused` | It did not happen. For channel points, **refund it**. `reason` says why. |

- **Channel points** (`"refundable": true`, or a `redemptionId` is present) run at once if allowed.
  If blocked by something that passes (game paused, a grace period, low health, the gap between
  harmful effects, the mob cap, you are dead, a menu is open) they wait up to 60 s, then come back
  `refused` with `reason: timeout_…`. Switched-off effects and panic pause are refused at once.
- **Bits** (`"source": "bits"` or `"refundable": false`) are saved to `config/chatlink/queue.json`
  and play one every 5 s, or all at once in chaos mode. They **skip the safety rails** (they were
  paid for), but still wait while the game is paused, you are dead, a menu is open, effects are
  panic-paused, or their switch is off.
- The mod also sends `capabilities` whenever what chat may do changes (settings, pause), so your
  bot can hide or disable rewards that would be refused.

---

## Hardcore and revives

Hardcore normally ends the world on death. ChatLink counts every death, resets the streak, sends
a `death` event, and then, depending on **Revive mode**:

| Mode | What happens |
|---|---|
| `AUTO` | You respawn normally (items drop, back to your bed or spawn) instead of spectating. |
| `CHAT` | You stay a spectator until chat pays for a `revive` (or you press the revive key). The mod sends `awaiting_revive`. If the revive arrives while the Game Over screen is still open, the mod respawns you itself. |
| `IN_PLACE` | You stand back up where you fell, with your items, a few hearts and a short invulnerability. Totems still work first. |

In regular survival worlds you respawn the normal way, and a grace period keeps chat effects off
you for a moment. Lifetime stats only count hardcore worlds unless you switch that on, so test
worlds don't skew your series.

---

## Using it with Cuebot

Everything is ready-made in [`cuebot/`](cuebot/README.md).

1. **Apps › Servers › Custom WebSocket servers**: add a server named **ChatLink**, address
   `127.0.0.1`, port `9000`, path `/`, *Start with Cuebot*. Start it.
2. **Import the actions**: download [`cuebot/chatlink-actions.cuebot`](cuebot/chatlink-actions.cuebot)
   and open it on **Settings › Import / Export**, tab **Import**. You get:
   - **ChatLink - Ingest**: stores every stat as a global `~mc_<key>~` (`~mc_deaths~`,
     `~mc_days_since_death~`, `~mc_kills_zombie~`…) as real numbers, so overlay counters work. It
     also stores events and results, and **refunds refused channel-point effects automatically**.
   - **ChatLink - Connected / Disconnected**: `~mc_connected~`.
   - **ChatLink Tests**: 39 actions you run by hand to try every effect and command.
3. **Overlays**: use `~mc_deaths~`, `~mc_days_since_death~`, `~mc_longest_streak~`,
   `~mc_hostile_kills~`… in any text widget.
4. **Rewards**: on *Twitch › Reward redemption*, add *Custom server: send message* (server
   `ChatLink`):

   ```json
   {"cmd":"spawn","tier":"high","viewer":"%user%","rewardId":"%rewardId%","redemptionId":"%redemptionId%"}
   ```

   Rewards with typed text: put it **last**, e.g. `…,"msg":"%userInput%"}` for `rename_item` or
   `title`. The mod copes with quotes inside it.
5. **Bits**: on *Twitch › Cheer* (with a bits range): `{"cmd":"tnt","viewer":"%user%","source":"bits"}`.
6. **Chat commands**: `!deaths` → *Send chat message* `%user%: ~mc_deaths~ deaths, ~mc_days_since_death~ days since the last one (best ~mc_best_streak_ever~)`.
7. **Alerts**: add steps after the ingest code that check `%mcEvent%` (`death`, `record`,
   `boss_kill`, `advancement`, `revive`) and use `%mc_cause%`, `%mc_name%`…

Cuebot's MCP server can also build these for you: ask your AI app to "add a reward that sends
ChatLink a medium mob".

---

## Using it with Streamer.bot

Streamer.bot has custom WebSocket servers too
([trigger docs](https://docs.streamer.bot/api/triggers/core/websocket/custom-server/message),
[send method](https://docs.streamer.bot/api/csharp/methods/core/websocket/websocket-custom-server-broadcast)).

1. In Streamer.bot's **Servers/Clients** tab, add a custom **WebSocket server** on `127.0.0.1`,
   port `9000`, endpoint `/`, set it to auto-start, and start it. Note its position in the list
   (the first is `0`).
2. **Stats into globals**: an action with the trigger *Core › WebSocket › Custom Server › Message*
   and an *Execute C# Code* sub-action:

   ```csharp
   using System;
   using Newtonsoft.Json.Linq;

   public class CPHInline
   {
       public bool Execute()
       {
           if (!CPH.TryGetArg("data", out string data)) return false;
           var msg = JObject.Parse(data);
           var type = (string)msg["type"];

           // Remember who to talk back to.
           if (CPH.TryGetArg("sessionId", out string sessionId)) CPH.SetGlobalVar("mc_session", sessionId, false);

           if (type == "stats")
           {
               foreach (var p in msg.Properties())
                   if (p.Name != "type" && p.Name != "v" && p.Name != "scope" && p.Name != "reason")
                       CPH.SetGlobalVar("mc_" + p.Name, p.Value.ToObject<object>(), true);
           }
           else if (type == "event")
           {
               CPH.SetGlobalVar("mc_last_event", (string)msg["event"], false);
               CPH.SetArgument("mcEvent", (string)msg["event"]);
           }
           else if (type == "result" && (string)msg["status"] == "refused" && (bool?)msg["refundable"] == true)
           {
               var rewardId = (string)msg["rewardId"];
               var redemptionId = (string)msg["redemptionId"];
               if (!string.IsNullOrEmpty(rewardId) && !string.IsNullOrEmpty(redemptionId))
                   CPH.TwitchRedemptionCancel(rewardId, redemptionId);   // refunds the points
           }
           return true;
       }
   }
   ```

3. **Send commands**: on *Twitch › Channel Reward › Reward Redemption*, an *Execute C# Code*
   sub-action:

   ```csharp
   public bool Execute()
   {
       CPH.TryGetArg("user", out string user);
       CPH.TryGetArg("rewardId", out string rewardId);
       CPH.TryGetArg("redemptionId", out string redemptionId);
       var cmd = new Newtonsoft.Json.Linq.JObject
       {
           ["cmd"] = "spawn", ["tier"] = "medium", ["viewer"] = user,
           ["rewardId"] = rewardId, ["redemptionId"] = redemptionId, ["refundable"] = true
       };
       var session = CPH.GetGlobalVar<string>("mc_session", false);
       CPH.WebsocketCustomServerBroadcast(cmd.ToString(Newtonsoft.Json.Formatting.None), session, 0); // 0 = first server
       return true;
   }
   ```

   Building the JSON in C# escapes viewer text properly. For bits, use the *Cheer* trigger and
   `["source"] = "bits"`.
4. Overlays and chat commands read the globals: `~mc_deaths~`, `~mc_days_since_death~`…

Check the exact trigger variables in your Streamer.bot version (the docs list `data`, `sessionId`,
`wssIdx`, `wssName`); this section was checked against the docs, not a live Streamer.bot.

---

## Using it with anything else

Anything that can run a WebSocket server works: SAMMI, Mix It Up scripts, Node-RED, a Node or
Python script, a home-made dashboard. The protocol is plain JSON, described in
**[docs/PROTOCOL.md](docs/PROTOCOL.md)**.

A minimal Node.js bridge (prints stats, sends a test effect when the game connects):

```js
// npm install ws
import { WebSocketServer } from "ws";
const wss = new WebSocketServer({ host: "127.0.0.1", port: 9000 });
wss.on("connection", (game) => {
  game.on("message", (raw) => {
    const msg = JSON.parse(raw);
    if (msg.type === "stats") console.log("deaths:", msg.deaths, "streak:", msg.days_since_death);
    if (msg.type === "event") console.log("event:", msg.event, msg.cause ?? "");
    if (msg.type === "result") console.log("result:", msg.status, msg.effect, msg.reason ?? "");
  });
  game.send(JSON.stringify({ cmd: "give", tier: "useful", viewer: "script" }));
});
```

For testing, [`tools/mock_cuebot.py`](tools/mock_cuebot.py) is a stand-in bot (Python standard
library only): it prints everything the mod sends and sends what you type.

```bash
python3 tools/mock_cuebot.py
```

---

## Ideas

Things the protocol already supports:

- **Death counter and streak overlay**: deaths, days since the last death, best ever, and a
  "record!" banner on the `record` event.
- **Run history**: `life_runs`, `life_deaths`, `best_streak_world` for a "Hardcore run #7" scene.
- **"Who killed me?"**: the `death` event says when a chat mob did it and which viewer bought it;
  shame them in chat or give them a badge.
- **Chat leaderboards**: `top_troublemaker` and `top_helper`, or keep your own from `result` messages.
- **Pay to revive**: chat-revive mode plus a community goal, poll or bits target.
- **Hype train chaos**: switch the bits queue to chaos mode during a hype train.
- **Safe mode**: listen for `capabilities` and hide rewards while effects are paused or a tier is off.
- **Boss fight scene**: switch OBS scenes on `boss_kill`, or when `dimension` changes to `the_end`.
- **Clip it**: save the OBS replay buffer on every `death` and `record`.
- **Discord**: post each death cause and streak to a channel.
- **Bounties**: reward chat when you hit `diamonds_mined` or `kills_<mob>` milestones.
- **Viewer-named pets**: the `pet` effect names a tamed wolf after the viewer who bought it.
- **Votes**: run a poll for the next mob tier and send the winner as one `spawn` command.

---

## Building, testing, contributing

```bash
git clone https://github.com/TechDaddyKB/chatlink.git
cd chatlink
./gradlew collectJars              # Minecraft 26.3, every loader → dist/
./gradlew collectJars -Pmc=1.21.1  # another version (one of versions/*.properties)
tools/build-all.sh                 # every loader for every version → dist/
```

Gradle runs itself on Java 25 and downloads one if needed; starting it with any Java 17+ is fine.
It also downloads the Java 17 or 21 that older Minecraft versions compile against.
Every push to GitHub builds all jars; pushing a tag such as `v0.2.0` publishes them as a release
([workflow](.github/workflows/build.yml)).

| Command | Does |
|---|---|
| `./gradlew :common:test` | Unit tests (command parser, bits queue) |
| `./gradlew :fabric:runClient` / `:neoforge:runClient` / `:forge:runClient` | A development copy of the game with ChatLink (add `-Pmc=...` for another version) |
| `python3 tools/prod_smoke.py <loader> <mc> --jar <jar> ...` | One built jar in a real, production game of that loader (installed from the official installer or profile), straight into a world, against a mock bot: join snapshot, channel-point and bits effects, mob spawns, stat requests, broken JSON, tier refusal, mixins applied, status line drawn |
| `python3 tools/test-prod.py` | `prod_smoke.py` for every jar in `dist/` on every Minecraft version its range covers, on Fabric, Quilt, NeoForge and Forge |
| `tools/test-all.sh --gametest` | `build-all.sh`, then `test-prod.py`, plus the full Fabric game test on the 26.x versions |
| `tools/smoke-test.sh <loader> <mc>` | The same smoke checks in a development copy of the game (26.x) |
| `./gradlew :fabric:runClientGameTest` | Full end-to-end test: hardcore and survival worlds, every effect, the bits queue, reconnects, all revive modes |
| `./gradlew :fabric:runClientGameTest -PliveCuebot` | A hardcore world connected to a real bot on `ws://127.0.0.1:9000/` for a few minutes, so you can fire the bot's test actions at it |

On Linux the game tests need `xvfb-run`; their windows stay on a hidden display and they make no
sound. The first run downloads each game version and loader once (into `build/prod/`); a test
world is generated with that version's vanilla server (superflat, its EULA accepted for that
throwaway server).

Code layout:

- `common/`: everything shared: settings, protocol, WebSocket client, bits queue, stats, effects,
  safety rails, revives, `/chatlink`, the status line, keys and the settings screen.
  `ChatLinkHooks` is the one place game events come in.
- `fabric/`, `neoforge/`, `forge/`: a few small classes each that pass the loader's events to
  `ChatLinkHooks`. `fabric/src/gametest` holds the end-to-end test.
- `versions/`: one file per Minecraft version with the loader and API versions to build against.
  `fabric_jar_from=1.21.2` (or `neoforge_`/`forge_jar_from`) means that loader's jar for this
  version is the one built for 1.21.2, so one jar covers the range.
- One source tree serves every version. Code that differs is in `//? if >=1.21.2 {` blocks (the
  lines that are off are commented with `//:`), and class or method renames are listed in
  `version-renames.txt`. The build switches both for the version it compiles; sources are kept
  in the form for the default version (`mc=` in `gradle.properties`); after editing blocks, run
  `./gradlew versionBlocksNormalize`. Most differences live in `compat/Mc.java`.
- `cuebot/`: the Cuebot actions and their C# step. `tools/`: mock bot and test scripts.

Issues and pull requests are welcome.

---

## Limits and status

- **Version 0.3.0.** Minecraft 1.20 – 26.4 on Fabric, Quilt, NeoForge and Forge (see [Where it runs](#where-it-runs)).
- **Single-player only.** On a multiplayer server the mod does nothing yet; server support is planned.
- Tested end to end with Cuebot 1.1.0. Not yet tested alongside every popular mod; Sodium, Iris,
  Lithium and C2ME are expected to be fine but report anything odd.
- Refunds use your bot's Twitch connection. Twitch only lets an app refund rewards that the same
  app created, so create the rewards in your bot.

## License

[MIT](LICENSE).
