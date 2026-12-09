# ChatLink in Cuebot

The ready-made Cuebot setup for ChatLink. The full guide, with every step, is on the wiki:
**[Using with Cuebot](https://github.com/TechDaddyKB/chatlink/wiki/Using-with-Cuebot)**.

- [`chatlink-actions.cuebot`](chatlink-actions.cuebot): import it on Cuebot's **Import / Export**
  page (under Settings), tab **Import**, with **Open file…**. It brings the actions below and a
  queue named **ChatLink** that handles one message at a time.
- [`ingest.cs`](ingest.cs): the code of the **ChatLink - Ingest** action, for reading and diffs.

Needs a custom WebSocket server named **ChatLink** on port `9000` (Apps › Servers › Custom
WebSocket servers), started with Cuebot.

| Action | Started by | Does |
|---|---|---|
| ChatLink - Ingest | Custom server: message (ChatLink) | Stores everything the mod sends in `~mc_<key>~` globals; refunds refused channel-point redeems and completes done ones |
| ChatLink - Connected | Custom server: connection opened | `~mc_connected~` = true |
| ChatLink - Disconnected | Custom server: connection closed | `~mc_connected~`, `~mc_in_world~` = false |
| ChatLink Test - … (39) | run by hand | One test command each: effects, stats, pause, revive, protocol edge cases |

Every global and the message format are described on the wiki:
[Stats and Events](https://github.com/TechDaddyKB/chatlink/wiki/Stats-and-Events),
[Message Reference](https://github.com/TechDaddyKB/chatlink/wiki/Message-Reference).
