// Copyright 2026 removedherobrine. Based on MineResetLite, see NOTICE.
// SPDX-License-Identifier: Apache-2.0

package io.github.removedherobrine.mineresetneo;

import org.bukkit.Location;
import org.bukkit.World;
import org.junit.jupiter.api.Test;
import org.mockbukkit.mockbukkit.entity.PlayerMock;
import org.mockbukkit.mockbukkit.world.WorldMock;

import java.nio.file.Files;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/** The /mine command: its replies, help, permissions and tab completion. */
class CommandTest extends PluginTestBase {
    @Test
    void compositionIsLimitedTo100PercentAndSaved() {
        Mine mine = createMine("a");
        assertEquals("a: 60% minecraft:stone (40% empty)", mine("set a stone 60%"));
        assertEquals("That is over 100%. Only 40% is left.", mine("set a dirt 40.1%"));
        assertEquals("a: 40% minecraft:dirt", mine("set a minecraft:dirt 40%"));
        assertEquals("a: 10% minecraft:stone (50% empty)", mine("set a stone 10%"));
        for (String bad : List.of("NaN%", "0%", "-5%", "150%", "abc")) {
            assertEquals("Percentage must be above 0 and at most 100.", mine("set a stone " + bad), bad);
        }
        assertEquals("That is over 100%. Only 60% is left.", mine("set a stone 60.5%"), "counts its own share");
        assertEquals("Unknown block nonsense. Example: minecraft:stone", mine("set a nonsense 5%"));
        assertEquals("a has no minecraft:gravel.", mine("unset a minecraft:gravel"));
        for (String old : List.of("35:14", "5", "log:2", "stone:0", "diamondore")) {
            assertTrue(mine("set a " + old + " 5%").contains("Unknown block"), old);
        }
        assertTrue(mine("set a minecraft:diamond 5%").contains("minecraft:diamond is not a block."));
        assertEquals("a: removed minecraft:stone (60% empty)", mine("unset a stone"));
        assertEquals(mine.getComposition(), reloaded(mine).getComposition());
        assertTrue(mine("info a").contains("Blocks: 40% minecraft:dirt"));
    }

    @Test
    void permissions() {
        createMine("a");
        PlayerMock player = server.addPlayer();
        assertTrue(mine(player, "delete a").contains("don't have permission"));
        player.addAttachment(plugin, "mineresetneo.delete", true);
        assertTrue(mine(player, "delete a").contains("Deleted a."));
        assertFalse(Files.exists(file("a.mine.yml")));

        createMine("b");
        player.addAttachment(plugin, "mineresetneo.delete", false);
        assertTrue(mine(player, "delete b").contains("don't have permission"));
    }

    @Test
    void completesNamesWithSpaces() {
        createMine("Big Mine");
        assertEquals(List.of("Big Mine"), complete("info", "b"));
        assertEquals(List.of("Mine"), complete("info", "big", "m"));
        assertEquals(List.of("resetDelay", "resetWarnings", "resetPercent"), complete("flag", "big", "mine", "reset"));
        assertEquals(List.of("true"), complete("flag", "big", "mine", "fillOnlyAir", "t"));
        assertTrue(complete("set", "big", "mine", "diamond_").contains("minecraft:diamond_ore"));
    }

    @Test
    void completesOnlyWhatACommandTakes() {
        createMine("a");
        mine("set a stone 50%");
        assertEquals(List.of(), complete("reload", ""), "takes nothing");
        assertEquals(List.of(), complete("create", ""), "a new name");
        assertEquals(List.of("-feet"), complete("pos1", ""));
        assertEquals(List.of("a"), complete("delete", ""));
        assertEquals(List.of("minecraft:stone"), complete("unset", "a", ""));
        assertEquals(List.of("flag"), complete("help", "fl"));
        assertEquals(List.of(), complete("help", "flag", ""));
        // The old and short names of a flag take the same values as its own name.
        for (String flag : List.of("keepLadders", "ignoreLadders", "ladders", "fill", "silence", "autopickup")) {
            assertEquals(List.of("true", "false"), complete("flag", "a", flag, ""), flag);
        }
        assertEquals(List.of(), complete("flag", "a", "resetDelay", ""));
        assertTrue(complete("flag", "a", "surface", "gla").contains("minecraft:glass"));
    }

    @Test
    void helpFitsInChat() {
        List<String> lines = mine("help").lines().toList();
        assertEquals(20, lines.size());
        assertEquals(HEADER.formatted("MineResetNeo"), lines.getFirst() + "\n");
        assertEquals("» /mine help [command] - Explain a command", lines.getLast());
        assertEquals(lines, mine("").lines().toList(), "plain /mine");
        assertTrue(lines.contains("» /mine list - List all mines"));
        // An open chat shows 20 lines of roughly 53 characters.
        lines.forEach(line -> assertTrue(line.length() <= 53, line));

        String flag = mine("help flag");
        assertTrue(flag.startsWith("» /mine flag <mine> <flag> <value> - Change a setting"));
        createMine("a");
        assertFalse(complete("flag", "a", "").isEmpty());
        for (String name : complete("flag", "a", "")) {
            assertTrue(flag.contains(name + ":"), name);
        }

        assertEquals(2, mine(server.addPlayer(), "help").lines().count(), "no permissions: header and help");
    }

    @Test
    void oldCommandNamesStillWork() {
        createMine("a");
        String expected = mine("list");
        assertEquals("Mines (1): a", expected);
        for (String name : List.of("mrn", "mineresetneo")) {
            assertTrue(op.performCommand(name + " list"), name);
            assertEquals(expected, plain(op.nextMessage()), name);
        }
    }

    @Test
    void generalMessages() {
        assertEquals("Unknown command. Try /mine help", mine("abc"));
        assertEquals("Unknown command. Try /mine help", mine("+ a minecraft:stone 5"));
        assertEquals("Unknown command. Try /mine help", mine("changeboundaries a"));
        assertEquals("Usage: /mine create <mine>", mine("create"));
        assertEquals("Usage: /mine list", mine("list x"));
        assertEquals("Usage: /mine pos1 [-feet]", mine("pos1 x"));
        assertEquals("You don't have permission.", mine(server.addPlayer(), "list"));
        assertEquals(HEADER.formatted("MineResetNeo") + """
                » Version: %s
                » Author: removedherobrine
                » Commands: /mine help""".formatted(plugin.getDescription().getVersion()), mine("about"));
        server.dispatchCommand(server.getConsoleSender(), "mine create a");
        String last = null;
        for (String line = server.getConsoleSender().nextMessage(); line != null;
                line = server.getConsoleSender().nextMessage()) {
            last = line;
        }
        assertEquals("§6§lMRN §8» §cOnly players can use this command.", last);
    }

    @Test
    void findingMinesMessages() {
        assertEquals("No mines yet.", mine("list"));
        createMine("test");
        createMine("Big Mine");
        assertEquals("Mines (2): test, Big Mine", mine("list"));
        assertEquals("No mine called small mine.", mine("info small mine"));
        assertEquals("No mine called small mine.", mine("set small mine minecraft:stone 5%"));
        assertEquals("You aren't in a mine. Use /mine info <mine>", mine("info"));
        op.teleport(new Location(world, 1.5, 11, 1.5));
        assertTrue(mine("info").contains("test"));
    }

    @Test
    void selectingMessages() {
        createMine("test");
        PlayerMock other = server.addPlayer();
        other.setOp(true);
        assertEquals("Select an area first, with WorldEdit or /mine pos1 and pos2.", mine(other, "create x"));
        other.teleport(new Location(world, -128.5, -10, 7.5));
        assertEquals("First corner set: -129, -10, 7", mine(other, "pos1 -feet"));
        assertEquals("Second corner set: -129, -10, 7", mine(other, "pos2 -feet"));
        assertEquals("Changed the area of test.", mine(other, "redefine test"));
        assertEquals(new Region("world", -129, -10, 7, -129, -10, 7), plugin.findMine("test").getRegion());

        WorldMock second = new WorldMock();
        second.setName("second");
        server.addWorld(second);
        other.teleport(new Location(second, 0, 10, 0));
        mine(other, "pos2 -feet");
        assertEquals("Both corners must be in the same world.", mine(other, "create x"));

        assertEquals("Unknown command. Try /mine help", mine("erase test"));
        assertEquals("Deleted test.", mine("delete test"));
        assertNull(plugin.findMine("test"));
    }

    @Test
    void helpColours() {
        op.performCommand("mine help flag");
        assertEquals("§8» §6/mine flag <mine> <flag> <value> §8- §7Change a setting", op.nextMessage());
        assertEquals("§7  §6resetDelay§7: minutes between resets, 0 for never", op.nextMessage());
    }

    @Test
    void infoShowsOnlyWhatIsSet() {
        createMine("test");
        assertEquals(HEADER.formatted("test") + """
                » World: world
                » Area: 0, 10, 0 to 4, 14, 4 (125 blocks)
                » Blocks: none
                » Resets: manual only""", mine("info test"));
        mine("set test minecraft:stone 80%");
        mine("set test minecraft:oak_planks 20%");
        mine("flag test surface minecraft:glass");
        mine("flag test resetDelay 30");
        mine("flag test resetWarnings 10,5,1");
        mine("flag test autoPickup true");
        mine("flag test silent true");
        assertEquals(HEADER.formatted("test") + """
                » World: world
                » Area: 0, 10, 0 to 4, 14, 4 (125 blocks)
                » Blocks: 80% minecraft:stone, 20% minecraft:oak_planks
                » Surface: minecraft:glass
                » Resets: every 30m, next in 30m
                » Warnings: 10m, 5m, 1m
                » Flags: silent, autoPickup""", mine("info test"));
    }

    @Test
    void flagMessages() {
        createMine("a");
        assertEquals("Set resetDelay first.", mine("flag a resetWarnings 5"));
        assertEquals("Minutes must be a whole number, 0 or more.", mine("flag a resetDelay x"));
        assertEquals("a now resets every 10m.", mine("flag a resetDelay 10"));
        assertEquals("Use minutes below the reset delay, like 5,1", mine("flag a resetWarnings 10"));
        assertEquals("a now warns at 5m, 1m.", mine("flag a resetWarnings 5,1"));
        assertEquals("a no longer warns before a reset.", mine("flag a resetWarnings 0"));
        assertEquals("a no longer resets automatically.", mine("flag a resetDelay 0"));
        assertEquals("a is now topped with minecraft:glass.", mine("flag a surface minecraft:glass"));
        assertEquals("a no longer has a surface block.", mine("flag a surface minecraft:air"));
        for (String flag : List.of("fillOnlyAir", "silent", "keepLadders", "autoPickup")) {
            assertEquals("a: " + flag + " is on", mine("flag a " + flag + " true"));
            assertEquals("a: " + flag + " is off", mine("flag a " + flag + " false"));
            assertEquals("Use true or false.", mine("flag a " + flag + " x"));
        }
        assertEquals("Unknown flag x. See /mine help flag", mine("flag a x true"));
        assertEquals("Restarted all countdowns.", mine("reschedule"));
        assertEquals("Set the exit point of a to where you stand.", mine("settp a"));
        assertEquals("Removed the exit point of a.", mine("removetp a"));
        assertEquals("a was reset by " + op.getName() + ".", mine("reset a"));
        mine("flag a silent true");
        assertEquals("Reset a silently.", mine("reset a"));
        assertEquals("Usage: /mine resetall", mine("resetall -s"));
        assertEquals("No mine called a -s.", mine("reset a -s"));
    }

    @Test
    void namesAreShownAsTypedAndFitInAFile() {
        createMine("plain");
        assertEquals("Created Red Mine. Add blocks with /mine set", mine("create &4Red &lMine"));
        Mine mine = plugin.findMine("&4red &lmine");
        assertSame(mine, plugin.findMine("red mine"));
        // The name's colours show, and the message's own colours return after it.
        assertEquals("§6§lMRN §8» §e§4Red §lMine§e §7was reset.",
                plugin.getPhrases().get("announceAutoReset", "mine", mine));
        assertEquals("§8§m            §r §6§l§4Red §lMine§6§l §8§m            ", plugin.getPhrases().get("infoHeader", "mine", mine));
        assertEquals("§6§lMRN §8» §6Mines (2): §7plain, §4Red §lMine§7", plugin.getPhrases().get("mineList", "count", 2, "mines", plugin.getMines()));
        mine("flag Red Mine silent true");
        assertEquals("Reset Red Mine silently.", mine("reset Red Mine"));
        assertEquals("There is already a mine called red mine.", mine("create red mine"));
        assertEquals("§eTom & Bob &z §7was reset.",
                plugin.getPhrases().get("announceAutoReset", "mine", new Mine("Tom & Bob &z", mine.getRegion())).substring(12));
        assertEquals("§6§lMRN §8» §cNo mine called {prefix}{mine}.", plugin.getPhrases().get("unknownMine", "mine", "{prefix}{mine}"));
        assertEquals("No mine called &kzz.", mine("info &kzz"));
        assertEquals(mine.getName(), reloaded(mine).getName());

        assertEquals("Mine names can have at most 32 characters.", mine("create " + "a".repeat(33)));
        assertNull(plugin.findMine("a".repeat(33)));
        assertEquals("a".repeat(32), reloaded(createMine("a".repeat(32))).getName());
    }

    @Test
    void infoShowsTheExitPoint() {
        createMine("a");
        assertFalse(mine("info a").contains("Exit"));
        op.teleport(new Location(world, -20.5, 64.2, 7.9));
        mine("settp a");
        assertTrue(mine("info a").endsWith("» Exit: world, -21, 64, 7"));
        mine("removetp a");
        assertFalse(mine("info a").contains("Exit"));
    }
}
