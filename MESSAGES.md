# Messages

The defaults are in `src/main/resources/messages.yml`, and servers change them in `plugins/MineResetNeo/messages.yml`.
Colours: `&6` labels and commands, `&e` names, `&7` other text, `&8` arrows and lines, `&c` errors.




## General

- [x] `prefix`: `&6&lMRN &8» `
- [x] `header`: `&8&m            &r &6&lMineResetNeo &8&m            `
- [x] `usage`: `{prefix}&cUsage: /mrn {command}`
- [x] `unknownCommand`: `{prefix}&cUnknown command. Try /mrn help`
- [x] `noPermission`: `{prefix}&cYou don't have permission.`
- [x] `playersOnly`: `{prefix}&cOnly players can use this command.`
- [x] `helpLine`: `&8» &6/mrn {command} &8- &7{description}`
- [x] `helpDetail`: `&7  {text}`
- [x] `aboutVersion`: `&8» &6Version: &7{version}`
- [x] `aboutAuthor`: `&8» &6Author: &7{author}`
- [x] `aboutHelp`: `&8» &6Commands: &7/mrn help`

## Finding mines

- [x] `mineList`: `{prefix}&6Mines ({count}): &7{mines}`
- [x] `mineListEmpty`: `{prefix}&7No mines yet.`
- [x] `unknownMine`: `{prefix}&cNo mine called {mine}.`
- [x] `notInsideAMine`: `{prefix}&cYou aren't in a mine. Use /mrn info <mine>`
- [x] `worldNotLoaded`: `{prefix}&cWorld {world} isn't loaded.`

## Selecting, creating and deleting

- [x] `firstCornerSet`: `{prefix}&6First corner set: &7{x}, {y}, {z}`
- [x] `secondCornerSet`: `{prefix}&6Second corner set: &7{x}, {y}, {z}`
- [x] `noTargetBlock`: `{prefix}&cLook at a block, or use -feet.`
- [x] `noSelection`: `{prefix}&cSelect an area first, with WorldEdit or /mrn pos1 and pos2.`
- [x] `differentWorlds`: `{prefix}&cBoth corners must be in the same world.`
- [x] `mineExists`: `{prefix}&cThere is already a mine called {mine}.`
- [x] `nameTooLong`: `{prefix}&cMine names can have at most {max} characters.`
- [x] `mineCreated`: `{prefix}&7Created &e{mine}&7. Add blocks with &6/mrn set`
- [x] `mineRedefined`: `{prefix}&7Changed the area of &e{mine}&7.`
- [x] `mineRenamed`: `{prefix}&7Renamed &e{old}&7 to &e{mine}&7.`
- [x] `mineDeleted`: `{prefix}&7Deleted &e{mine}&7.`

## Blocks

- [x] `blockSet`: `{prefix}&e{mine}: &7{percent}% {block} ({empty}% empty)`
- [x] `blockSetFull`: `{prefix}&e{mine}: &7{percent}% {block}`
- [x] `blockRemoved`: `{prefix}&e{mine}: &7removed {block} ({empty}% empty)`
- [x] `blockNotInMine`: `{prefix}&c{mine} has no {block}.`
- [x] `unknownBlock`: `{prefix}&cUnknown block {block}. Example: minecraft:stone`
- [x] `notABlock`: `{prefix}&c{block} is not a block.`
- [x] `badPercentage`: `{prefix}&cPercentage must be above 0 and at most 100.`
- [x] `over100Percent`: `{prefix}&cThat is over 100%. Only {left}% is left.`

## /mrn info

- [x] `infoHeader`: `&8&m            &r &6&l{mine} &8&m            `
- [x] `infoWorld`: `&8» &6World: &7{world}`
- [x] `infoArea`: `&8» &6Area: &7{from} to {to} ({blocks} blocks)`
- [x] `infoBlocks`: `&8» &6Blocks: &7{blocks}`
- [x] `infoBlock`: `{percent}% {block}`
- [x] `infoNoBlocks`: `&8» &6Blocks: &7none`
- [x] `infoSurface`: `&8» &6Surface: &7{block}`
- [x] `infoResets`: `&8» &6Resets: &7every {minutes}m, next in {left}m`
- [x] `infoResetPercent`: `&8» &6Resets at: &7{percent}% left, now {left}%`
- [x] `infoNoResets`: `&8» &6Resets: &7manual only`
- [x] `infoWarnings`: `&8» &6Warnings: &7{minutes}`
- [x] `infoExit`: `&8» &6Exit: &7{world}, {x}, {y}, {z}`
- [x] `infoFlags`: `&8» &6Flags: &7{flags}`

## Resets

- [x] `announceReset`: `{prefix}&e{mine} &7was reset by &e{player}&7.`
- [x] `announceResetAll`: `{prefix}&7All mines were reset by &e{player}&7.`
- [x] `announceAutoReset`: `{prefix}&e{mine} &7was reset.`
- [x] `announceWarning`: `{prefix}&e{mine} &7resets in &e{minutes}m&7.`
- [x] `silentReset`: `{prefix}&7Reset &e{mine}&7 silently.`
- [x] `resetAll`: `{prefix}&7Reset all mines ({count}).`
- [x] `console`: `Console`

## Flags

- [x] `unknownFlag`: `{prefix}&cUnknown flag {flag}. See /mrn help flag`
- [x] `flagOn`: `{prefix}&e{mine}: &7{flag} is on`
- [x] `flagOff`: `{prefix}&e{mine}: &7{flag} is off`
- [x] `badBoolean`: `{prefix}&cUse true or false.`
- [x] `resetDelaySet`: `{prefix}&e{mine} &7now resets every {minutes}m.`
- [x] `resetDelayCleared`: `{prefix}&e{mine} &7no longer resets automatically.`
- [x] `resetPercentSet`: `{prefix}&e{mine} &7now resets when {percent}% of its blocks are left.`
- [x] `resetPercentCleared`: `{prefix}&e{mine} &7no longer resets by blocks left.`
- [x] `badResetPercent`: `{prefix}&cUse a whole percentage from 0 to 99.`
- [x] `badResetDelay`: `{prefix}&cMinutes must be a whole number, 0 or more.`
- [x] `warningsSet`: `{prefix}&e{mine} &7now warns at {minutes}.`
- [x] `warningsCleared`: `{prefix}&e{mine} &7no longer warns before a reset.`
- [x] `badWarnings`: `{prefix}&cUse minutes below the reset delay, like 5,1`
- [x] `warningsNeedDelay`: `{prefix}&cSet resetDelay first.`
- [x] `surfaceSet`: `{prefix}&e{mine} &7is now topped with {block}.`
- [x] `surfaceCleared`: `{prefix}&e{mine} &7no longer has a surface block.`
- [x] `rescheduled`: `{prefix}&7Restarted all countdowns.`
- [x] `reloaded`: `{prefix}&7Reloaded config.yml and messages.yml.`
- [x] `reloadFailed`: `{prefix}&c{file} has a mistake, so nothing was reloaded. See the console.`

## Where players go when a mine resets

- [x] `exitPointSet`: `{prefix}&7Set the exit point of &e{mine}&7 to where you stand.`
- [x] `exitPointRemoved`: `{prefix}&7Removed the exit point of &e{mine}&7.`

## Help texts

- [x] Description and details of all 20 commands, under `help` in `messages.yml`

## Server console only

- [x] Warnings and errors for admins, in English
