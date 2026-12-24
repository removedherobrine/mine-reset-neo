# MineResetNeo

Refills mines with a random mix of blocks, on command or on a timer.

MineResetNeo is a fork of [MineResetLite](https://dev.bukkit.org/projects/mineresetlite), rewritten for current servers
and block ids.

## Features

- Timed resets, with warnings before they happen
- Any mix of blocks, set in percentages
- Optional top layer, such as grass
- Mined items can go straight into the player's inventory
- Every message can be changed

## Requirements

- Spigot or Paper 1.21 or later, including 26.x
- Java 21 or later
- Optional: WorldEdit 7.3+ or FastAsyncWorldEdit, to select mines. Mines are always boxes, so other shapes use the box
  around them.

## Quick start

Put the jar in the server's `plugins` folder and restart. Then, in the game:

```
/mrn pos1                                 look at one corner
/mrn pos2                                 look at the opposite corner
/mrn create Coal
/mrn set Coal minecraft:stone 80%
/mrn set Coal minecraft:coal_ore 20%
/mrn flag Coal resetDelay 30              reset every 30 minutes
/mrn reset Coal                           fill it now
```

With WorldEdit, you can select the area with its wand instead of `pos1` and `pos2`.

## Commands

`/mrn help` lists the commands, and `/mrn help <command>` explains one. `/mineresetneo`, `/mr`, `/mine` and `/minereset`
work too.

Ops can use everything. For other players, each permission below starts with `mineresetneo.`, and `mineresetneo.*`
gives all of them.

| Command | What it does | Permission |
| --- | --- | --- |
| `list` | List all mines | `mine.list` |
| `info [mine]` | Show a mine's settings | `mine.info` |
| `pos1 [-feet]`, `pos2 [-feet]` | Set the corners | `mine.create` or `mine.redefine` |
| `create <mine>` | Create a mine | `mine.create` |
| `redefine <mine>` | Change a mine's area | `mine.redefine` |
| `set <mine> <block> <%>` | Set a block's share | `mine.composition` |
| `unset <mine> <block>` | Remove a block | `mine.composition` |
| `reset <mine>` | Reset a mine | `mine.reset` |
| `resetall` | Reset all mines | `mine.reset` |
| `flag <mine> <flag> <value>` | Change a setting | `mine.flag` |
| `reschedule` | Restart all countdowns | `mine.flag` |
| `tp <mine>` | Go to a mine | `mine.tp` |
| `settp <mine>` | Set where players go when it resets | `mine.settp` |
| `removetp <mine>` | Send them to the top of the mine again | `mine.removetp` |
| `rename <mine> <new name>` | Rename a mine | `mine.rename` |
| `delete <mine>` | Delete a mine; its blocks stay | `mine.delete` |
| `reload` | Load `config.yml` and `messages.yml` again | `reload` |

Mine names can have spaces and colour codes, like `&bDiamond Mine`. You can type the name with or without the codes.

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

Both files are in `plugins/MineResetNeo`. Use `/mrn reload` after changing them.

- `config.yml`: who sees reset announcements, whether big mines refill over several ticks, and whether untouched
  mines skip their automatic resets.
- `messages.yml`: every message, including the help texts. The comments at the top explain colours and placeholders.

To get all default messages back, delete `messages.yml` and use `/mrn reload`.

## Building

Needs JDK 25. Run `./gradlew build`, and find the jar in `build/libs`.

## License

Copyright 2026 removedherobrine. Licensed under the [Apache License 2.0](LICENSE), the same license as MineResetLite.

MineResetLite was written by jjkoletar and later maintained by VirtualByte, TWWSYesterday, Boomclaw and veesayshi. If you
share MineResetNeo or a modified version, include the [LICENSE](LICENSE) and [NOTICE](NOTICE) files. The jar already
contains both.
