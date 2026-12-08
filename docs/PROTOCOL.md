# ChatLink ↔ Cuebot protocol (v1)

ChatLink (the Minecraft mod) is a **WebSocket client**. Cuebot runs a **custom WebSocket server**
(Apps › Servers › Custom WebSocket servers). Default address: `ws://127.0.0.1:9000/`.

- Plain `ws://`, no password. Keep the Cuebot server on `127.0.0.1` unless Minecraft runs on another PC.
- If the connection drops, the mod tries again every 30 s (setting), forever.
- Every message from the mod is one flat JSON object with `type` and `v` (protocol version, `1`).
  Values are strings, numbers or booleans, never nested, so Cuebot's **JSON get value** step can read
  any of them with a path like `$.deaths`.

## When the mod sends what

| Moment | Messages |
|---|---|
| Connected (game open, no world) | `hello` (in_world=false), `capabilities`, `stats` (lifetime only) |
| World opened / player joined | `hello`, `capabilities`, `stats` scope=full |
| Reconnected while in a world | `hello`, `capabilities`, `stats` scope=full reason=reconnect |
| Every N seconds (setting, default 5) | `stats` scope=delta with only the keys that changed; nothing if nothing changed |
| Big moments | `event` (see below), followed by a delta right away |
| Every command | one or more `result` messages |
| World closed | `event` event=world_closed |

## Mod → Cuebot

### `hello`
`{"type":"hello","v":1,"mod":"chatlink","mod_version":"0.1.0","in_world":true,"world":"Run 7","hardcore":true,"revive_mode":"chat"}`

### `stats`
`scope` is `full` (every key) or `delta` (changed keys only). `reason` on full snapshots: `join`,
`reconnect`, `request`, `command`, `connect`.

Run keys (this world):

| Group | Keys |
|---|---|
| Headline | `world` `hardcore` `deaths` `day` `days_since_death` `longest_streak` `revives` `awaiting_revive` `paused` `queue_len` |
| Kills | `hostile_kills` `passive_kills` `mob_kills` `player_kills` `bosses_killed` `top_kill_mob` `top_kill_count` `kills_<mob>` for every mob in the game, 0 included (e.g. `kills_zombie`, `kills_ender_dragon`) |
| Combat | `damage_dealt` `damage_taken` `damage_blocked` (hearts) `closest_call` (lowest hearts survived) `deadliest_mob` `deadliest_mob_kills` `last_death_cause` `last_death_killer` `last_death_x/y/z` `last_death_dim` `totems_used` `health` `max_health` `food` |
| Travel | `dist_total_m` `dist_total_km` `dist_walk_m` `dist_sprint_m` `dist_crouch_m` `dist_swim_m` `dist_walk_on_water_m` `dist_walk_under_water_m` `dist_climb_m` `dist_fall_m` `dist_fly_m` `dist_elytra_m` `dist_boat_m` `dist_horse_m` `dist_minecart_m` `dist_pig_m` `dist_strider_m` `dist_happy_ghast_m` `dist_nautilus_m` |
| Exploring | `dimension` `biome` `x` `y` `z` (empty if "Send coordinates" is off) `biomes_found` `deepest_y` `highest_y` `time_overworld_min` `time_nether_min` `time_end_min` |
| Progress | `blocks_mined` `diamonds_mined` `debris_mined` `iron_mined` `items_crafted` `food_eaten` `animals_bred` `fish_caught` `trades` `enchants` `adv_count` `adv_total` `last_adv` `xp_level` `play_time_s` `play_time` ("3h 12m") |
| Fun | `jumps` `sleeps` `times_on_fire` `falls_survived` `creeper_blasts_survived` `menu_time_s` `menu_time` `cake_slices` `chests_opened` `items_dropped` `bells_rung` `records_played` `villagers_talked` `flowers_potted` `crouch_time_s` |
| Chat | `chat_effects` `chat_helpful` `chat_harmful` `chat_damage` (hearts) `chat_deaths` `chat_mobs_killed` `top_troublemaker` `top_helper` |

Lifetime keys (all worlds that count; non-hardcore worlds are left out unless the setting is on):
`life_runs` `best_streak_ever` `best_streak_world` and `life_<key>` for `deaths`, `hostile_kills`,
`passive_kills`, `mob_kills`, `player_kills`, `bosses_killed`, `totems_used`, `damage_dealt`,
`damage_taken`, `play_time_s`, `dist_total_m`, `dist_walk_m`, `dist_sprint_m`, `dist_swim_m`,
`dist_elytra_m`, `dist_boat_m`, `dist_horse_m`, `dist_fall_m`, `jumps`, `blocks_mined`,
`diamonds_mined`, `debris_mined`, `items_crafted`, `food_eaten`, `animals_bred`, `fish_caught`,
`trades`, `adv_count`, `sleeps`, `times_on_fire`, `falls_survived`, `creeper_blasts_survived`,
`chat_effects`, `chat_damage`, `chat_deaths`, `chat_mobs_killed`, `revives`, `biomes_found`,
`menu_time_s`, `enchants`.

"Day" is the world's own day number (the one on the F3 screen; sleeping moves it forward).

### `event`

| `event` | Extra fields |
|---|---|
| `death` | `cause` (death message), `killer`, `by_chat`, `viewer` (if a chat mob/TNT did it), `x` `y` `z` `dimension`, `day`, `streak_lost`, `longest_streak`, `deaths`, `hardcore`, `revive_mode` |
| `awaiting_revive` | `deaths` (chat revive mode: the streamer is spectating until a `revive`) |
| `revive` | `mode` (`auto`, `chat`, `in_place`), `by`, `revives`, `deaths` |
| `new_day` | `day`, `days_since_death`, `longest_streak` |
| `record` | `days`, `previous_best` (current streak just beat the best ever) |
| `boss_kill` | `boss`, `name`, `by_chat` |
| `advancement` | `name`, `id`, `kind` (`task`, `goal`, `challenge`) |
| `paused` / `resumed` | `by` |
| `world_closed` | `world` |

### `capabilities`
What chat may do right now. Re-sent when settings change, on pause/resume and on connect.
`paused`, `in_world`, `effects` (comma list), `effect_count`, `tiers`, `mob_tiers`, `passive_mobs`,
`tier_<helpful|harmless|annoying|dangerous|lethal>`, `mob_<low|medium|high|boss>`, and one
`fx_<effect>` true/false per effect, plus `queue_len`. Use it to hide or disable rewards.

### `result`
Every command gets answers with the ids it carried, so Cuebot can refund:
`{"type":"result","v":1,"status":"done","effect":"spawn","viewer":"bob","refundable":true,"rewardId":"…","redemptionId":"…","reqId":"","reason":"","detail":"2× Zombie","tier":"annoying","queue_len":0}`

| `status` | Meaning |
|---|---|
| `done` | It happened. `detail` says what. |
| `accepted` | Channel points: blocked for now (`reason`), will run within the wait time or be refused. |
| `queued` | Bits: saved to the queue; a `done` follows when it runs. |
| `refused` | Did not happen. For channel points, **refund** (`twitch.updateRedemption` → Cancel). |

Refusal reasons include `unknown_effect`, `disabled`, `tier_disabled`, `paused`, `no_world`,
`mob_not_allowed`, `item_not_allowed`, `effect_not_allowed`, `nothing_held`, `parse`, and
`timeout_<why>` (it waited the full time: `timeout_grace_join`, `timeout_grace_respawn`, `timeout_low_health`,
`timeout_cooldown`, `timeout_mob_cap`, `timeout_player_dead`, `timeout_game_paused`, `timeout_in_menu`…).

### `stat`
Answer to `get`: `{"type":"stat","v":1,"key":"deaths","value":3,"found":true,"reqId":"…","viewer":"…"}`

### `pong`, `error`
`pong` answers `ping` (with `reqId`). `error` reason=parse when no world is open and a command could not be read.

## Cuebot → Mod

Two forms are accepted, because Cuebot fills variables into the text **without escaping**:

1. JSON: `{"cmd":"spawn","tier":"medium","viewer":"%user%","rewardId":"%rewardId%","redemptionId":"%redemptionId%"}`
2. Line: `spawn tier=medium viewer=%user% rewardId=%rewardId% redemptionId=%redemptionId% | free text to the end`

The mod repairs JSON broken by quotes in viewer text. Still: put anything a viewer typed **last**
(`"msg":"%userInput%"}` or after the `|` in the line form).

Common fields: `cmd` (required), `viewer`, `rewardId`, `redemptionId`, `reqId`, `msg`, and
`refundable` (`true` for channel points, `false` for bits). If `refundable` is left out:
`source=bits` means not refundable, `source=points` means refundable, otherwise a non-empty
`redemptionId` means refundable.

### Control commands
`ping`, `hello`, `capabilities`, `get key=<stat>`, `get_all`, `pause`, `resume`, `clear_mobs`, `revive`.

### Effects
Run `/chatlink effects` in game for the live list with tiers. Arguments in brackets are optional.

| Effect | Tier | Arguments |
|---|---|---|
| `give` | helpful (junk: harmless) | `tier=junk\|useful\|rare` or `item=<id>` (must be on a gift list) `[count]` |
| `heal` | helpful | `[amount]` hearts, default full |
| `feed` | helpful | |
| `xp` | helpful | `[levels]` 1–30, default 5 |
| `buff` | helpful | `[effect]` speed, haste, strength, regeneration, resistance, fire_resistance, water_breathing, night_vision, jump_boost, absorption, health_boost, saturation, luck, slow_falling, dolphins_grace, conduit_power, hero_of_the_village; `[seconds]` `[level]` 1–3 |
| `pet` | helpful | `[mob]` wolf, cat, parrot |
| `golem` | helpful | |
| `repair_tool` | helpful | |
| `spawn` | by mob tier | `tier=low\|medium\|high\|boss` (random mob from that list) or `mob=<id>` (must be on a switched-on tier list); `[count]` (bosses: 1) |
| `spawn_passive` | harmless | `[mob]` from the passive list; `[count]` |
| `shuffle_hotbar`, `shuffle_inventory`, `drop_held`, `junk_fill`, `damage_tool` (`[amount]` %), `hotbar_lock` (`[seconds]`) | annoying | |
| `swap_hands`, `rename_item` (`msg` = new name) | harmless | |
| `steal_item` | dangerous | (never armor, off-hand or totems) |
| `weather` | harmless (thunder: annoying) | `[type]` clear, rain, thunder |
| `time` | harmless (night/midnight: annoying) | `[to]` day, noon, night, midnight — always skips **forward** |
| `lightning` | dangerous (`direct=1`: lethal) | `[direct]` |
| `potion` | annoying (levitation, poison: dangerous) | `[effect]` slowness, mining_fatigue, nausea, blindness, hunger, weakness, glowing, darkness, bad_omen, unluck, infested, oozing, weaving, wind_charged, levitation, poison; `[seconds]` `[level]` |
| `launch` | dangerous | `[power]` 0.5–4 |
| `random_tp` | dangerous | `[radius]` 8–256 |
| `tnt` | lethal | `[fuse]` seconds |
| `fire` | dangerous | `[seconds]` 1–8 |
| `freeze`, `hunger_drain` (`[amount]`), `invert_mouse`, `spin`, `slow_mouse` (`[seconds]`) | annoying | |
| `creeper_hiss`, `title` (`msg` = text) | harmless | |

Aliases: `gift`/`give_item` → give, `mob`/`spawn_mob`/`spawn_hostile` → spawn, `passive` →
spawn_passive, `effect` → potion, `teleport` → random_tp, `hiss` → creeper_hiss.

### Channel points vs bits

- **Channel points** (`refundable`): runs at once if allowed. If only blocked for now (game
  paused, grace period, low health, cooldown, mob cap, you are dead, a menu is open) the mod
  answers `accepted` and waits up to 60 s (setting). Then `done`, or `refused` with
  `reason=timeout_…` → refund. Switched-off effects and panic pause are refused immediately.
- **Bits** (`refundable=false`): answered `queued`, saved to `config/chatlink/queue.json`
  (survives quitting), and run one at a time every N seconds (or all at once in chaos mode).
  They **skip the safety rails**, but still wait while the game is paused, you are dead or in a
  menu, chat effects are panic-paused, or their switch is off.

## Cuebot setup

1. **Apps › Servers › Custom WebSocket servers**: add one named `Minecraft`, address `127.0.0.1`,
   port `9000`, path `/`, start with Cuebot. Start it.
2. In Minecraft: **Mod Menu › ChatLink › Connection** — the address must match
   (`ws://127.0.0.1:9000/`). The ChatLink line in the top-left corner turns green when connected.
3. **Stats into overlay variables** — an action on trigger *WebSocket › Custom server: message*:
   - *JSON get value* `%message%` path `$.type` → if it equals `stats`:
   - for each stat you show: *JSON get value* path `$.deaths` → *Set global variable* `deaths`.
     On a `delta` the key may be missing; skip setting the variable when the value is empty.
   - Overlays read `~deaths~`, `~days_since_death~`, `~longest_streak~`, `~hostile_kills~`,
     `~passive_kills~`, … and update on change.
4. **Chat commands** (`!deaths`, `!stats`): reply from the globals, or send
   `get key=<stat> reqId=%user%` and answer when the `stat` message comes back.
5. **Channel-point reward → effect**: on trigger *Twitch › Reward redemption*, step
   *Custom server: send message* (server `Minecraft`):
   `{"cmd":"spawn","tier":"medium","viewer":"%user%","rewardId":"%rewardId%","redemptionId":"%redemptionId%"}`
6. **Bits → effect**: on trigger *Twitch › Cheer* with your bit amount:
   `{"cmd":"tnt","viewer":"%user%","source":"bits"}`
7. **Refunds**: in the message action, when `$.type` is `result` and `$.status` is `refused` and
   `$.refundable` is `true`, run *Reward: fulfil or cancel redemption* with `$.rewardId` and
   `$.redemptionId` → Cancel. (Twitch may only allow this for rewards Cuebot created.)
8. **Hide rewards that are off**: on `capabilities`, read `$.fx_tnt`, `$.paused`, … and pause or
   enable the matching rewards.
9. **Alerts**: on `event` messages show alerts for `death` (with `$.cause`), `record`,
   `boss_kill`, `advancement` (`$.name`), `revive`.

## Testing without Cuebot

```bash
python3 tools/mock_cuebot.py
```

Prints everything the mod sends; type commands to send them (JSON or line form). See the
`--script` option for automated runs.
