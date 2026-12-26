<div align="center">
  <img src="assets/icon.png" alt="" width="128">
  <h1>MineResetNeo</h1>
  <p>A Minecraft server plugin that keeps your mines full.</p>
</div>

MineResetNeo turns any region of your world into a mine that refills itself. Choose the area and its blocks, and the plugin resets it on a schedule, when it runs low, or on command. Built primarily for prison servers; runs on Spigot and Paper.

MineResetNeo is an open-source fork of [MineResetLite](https://dev.bukkit.org/projects/mineresetlite), rewritten for current
Minecraft versions.

## Features

- **Unlimited mines**: mark two corners and you have a mine
- **Custom block mixes**: any blocks, each with its own percentage
- **Automatic resets**: on a timer, or when a mine runs low
- **Manual resets**: one mine or all of them, with a single command
- **Reset warnings**: announced in chat before a mine refills
- **Player safety**: anyone inside is moved out as the mine refills
- **Auto pickup**: mined items go straight to the inventory
- **No lag spikes**: big mines refill gradually
- **Surface layer**: top a mine with grass, or any other block
- **Custom messages**: every line can be changed in `messages.yml`
- **Permissions**: one for each command
- **WorldEdit support**: use a selection instead of two corners

## Requirements

- Spigot or Paper 1.21 or later, including 26.x
- Java 21 or later
- Optional: WorldEdit 7.3+ or FastAsyncWorldEdit, to select mines. Mines are always boxes, so other shapes use the box
  around them.

## Quick start

Download the jar of the [latest release](https://github.com/removedherobrine/mine-reset-neo/releases/latest), put it in
the server's `plugins` folder and restart. Then, in the game:

```
/mine pos1                                 look at one corner
/mine pos2                                 look at the opposite corner
/mine create Coal
/mine set Coal minecraft:stone 80%
/mine set Coal minecraft:coal_ore 20%
/mine flag Coal resetDelay 30              reset every 30 minutes
/mine reset Coal                           fill it now
```

With WorldEdit, you can select the area with its wand instead of `pos1` and `pos2`.

## Commands

`/mine help` lists the commands, and `/mine help <command>` explains one. `/mrn` and `/mineresetneo` work too.

Ops can use everything. For other players, give the permission of each command, or `mineresetneo.*` for all of them.

| Command | What it does | Permission |
| --- | --- | --- |
| `list` | List all mines | `mineresetneo.list` |
| `info [mine]` | Show a mine's settings | `mineresetneo.info` |
| `pos1 [-feet]`, `pos2 [-feet]` | Set the corners | `mineresetneo.create` or `mineresetneo.redefine` |
| `create <mine>` | Create a mine | `mineresetneo.create` |
| `redefine <mine>` | Change a mine's area | `mineresetneo.redefine` |
| `set <mine> <block> <%>` | Set a block's share | `mineresetneo.composition` |
| `unset <mine> <block>` | Remove a block | `mineresetneo.composition` |
| `reset <mine>` | Reset a mine | `mineresetneo.reset` |
| `resetall` | Reset all mines | `mineresetneo.reset` |
| `flag <mine> <flag> <value>` | Change a setting | `mineresetneo.flag` |
| `reschedule` | Restart all countdowns | `mineresetneo.flag` |
| `tp <mine>` | Go to a mine | `mineresetneo.tp` |
| `settp <mine>` | Set where players go when it resets | `mineresetneo.settp` |
| `removetp <mine>` | Send them to the top of the mine again | `mineresetneo.removetp` |
| `rename <mine> <new name>` | Rename a mine | `mineresetneo.rename` |
| `delete <mine>` | Delete a mine; its blocks stay | `mineresetneo.delete` |
| `reload` | Load `config.yml` and `messages.yml` again | `mineresetneo.reload` |

Blocks use current ids such as `minecraft:oak_planks`, optionally with states, like `minecraft:oak_log[axis=x]`.

## Flags

| Flag | Value |
| --- | --- |
| `resetDelay` | Minutes between resets, `0` for never |
| `resetPercent` | Reset when this percentage of the blocks, or less, is left; `0` for never. Mined blocks count at once, and anything else, like WorldEdit, within a minute. |
| `resetWarnings` | Minutes to warn at, like `5,1`, or `0` for none |
| `surface` | Block for the top layer, `air` for none |
| `fillOnlyAir` | `true` to only fill in air blocks |
| `silent` | `true` to not announce resets or warnings |
| `keepLadders` | `true` to keep ladders |
| `autoPickup` | `true` to put mined items in the inventory. What doesn't fit drops normally. |

## Configuration

Both files are in `plugins/MineResetNeo`. Use `/mine reload` after changing them.

- `config.yml`: who sees reset announcements, whether big mines refill over several ticks, and whether untouched
  mines skip their automatic resets.
- `messages.yml`: every message, including the help texts. The comments at the top explain colours and placeholders.

To get all default messages back, delete `messages.yml` and use `/mine reload`.

## Building

Needs JDK 25. Run `./gradlew build`, and find the jar in `build/libs`.

## License

Copyright 2026 removedherobrine. Licensed under the [Apache License 2.0](LICENSE), the same license as MineResetLite.

MineResetLite was written by jjkoletar and later maintained by VirtualByte, TWWSYesterday, Boomclaw and veesayshi. If you
share MineResetNeo or a modified version, include the [LICENSE](LICENSE) and [NOTICE](NOTICE) files. The jar already
contains both.
