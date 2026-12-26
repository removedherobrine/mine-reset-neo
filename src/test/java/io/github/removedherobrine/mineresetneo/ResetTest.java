// Copyright 2026 removedherobrine. Based on MineResetLite, see NOTICE.
// SPDX-License-Identifier: Apache-2.0

package io.github.removedherobrine.mineresetneo;

import org.bukkit.Location;
import org.bukkit.Material;
import org.junit.jupiter.api.Test;
import org.mockbukkit.mockbukkit.entity.PlayerMock;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/** Refilling mines, at once or over several ticks, and telling players about it. */
class ResetTest extends PluginTestBase {
    @Test
    void resetFillsMineAndMovesPlayersOut() {
        createMine("a");
        mine("set a gold_ore 100%");
        mine("flag a surface glass");
        PlayerMock miner = server.addPlayer();
        miner.teleport(new Location(world, 2.5, 11, 2.5, 90, 10));
        PlayerMock below = server.addPlayer();
        below.teleport(new Location(world, 1.5, 9, 1.5));
        mine("reset a");
        assertEquals(100, count(Material.GOLD_ORE));
        assertEquals(25, count(Material.GLASS));
        assertEquals(new Location(world, 2.5, 15, 2.5, 90, 10), miner.getLocation());
        assertEquals(15, below.getLocation().getY());
        assertEquals(50, op.getLocation().getX());
        assertNotEquals(Material.GOLD_ORE, world.getBlockAt(5, 11, 0).getType());
    }

    @Test
    void teleportPointWorksBelowZeroButNotInsideTheMine() {
        Mine mine = createMine("a");
        op.teleport(new Location(world, 30.5, -40, 30.5));
        mine("settp a");
        assertEquals(mine.getTeleportPoint(), reloaded(mine).getTeleportPoint());
        PlayerMock miner = server.addPlayer();
        miner.teleport(new Location(world, 2.5, 11, 2.5));
        mine("reset a");
        assertEquals(-40, miner.getLocation().getY());

        op.teleport(new Location(world, 2.5, 12, 2.5));
        mine("settp a");
        mine("reset a");
        assertEquals(15, op.getLocation().getY());
    }

    @Test
    void fillOnlyAirAndLaddersKeepBlocks() {
        createMine("a");
        mine("reset a");
        world.getBlockAt(1, 11, 1).setType(Material.LADDER);
        world.getBlockAt(2, 11, 2).setType(Material.DIRT);
        mine("set a stone 100%");
        assertTrue(mine("flag a keepLadders true").contains("keepLadders is on"));
        mine("reset a");
        assertEquals(1, count(Material.LADDER));
        assertEquals(124, count(Material.STONE));

        world.getBlockAt(2, 11, 2).setType(Material.DIRT);
        world.getBlockAt(3, 11, 3).setType(Material.CAVE_AIR);
        mine("flag a keepLadders false");
        mine("flag a fillOnlyAir true");
        mine("reset a");
        assertEquals(1, count(Material.DIRT));
        assertEquals(1, count(Material.LADDER));
        assertEquals(123, count(Material.STONE));
    }

    @Test
    void announcementsReachEveryoneOrOnlyTheMine() {
        Mine mine = createMine("a");
        PlayerMock inside = server.addPlayer();
        inside.teleport(new Location(world, 2.5, 12, 2.5));
        PlayerMock elsewhere = server.addPlayer();
        elsewhere.teleport(new Location(server.addSimpleWorld("other"), 2.5, 12, 2.5));
        for (boolean nearbyOnly : new boolean[] {false, true}) {
            plugin.getConfig().set("broadcast-nearby-only", nearbyOnly);
            plugin.broadcast(mine, "hello");
            assertEquals("hello", inside.nextMessage());
            assertEquals(nearbyOnly ? null : "hello", elsewhere.nextMessage());
        }
    }

    @Test
    void resetStaysInsideTheWorldAndKeepsWhatFlagsSay() {
        createMine("tall", new Region("world", 0, 317, 0, 1, 400, 1));
        mine("set tall minecraft:dirt 100%");
        world.getBlockAt(0, 318, 0).setType(Material.LADDER);
        world.getBlockAt(1, 318, 1).setType(Material.GLASS);
        mine("flag tall keepLadders true");
        mine("reset tall");
        assertEquals(Material.LADDER, world.getBlockAt(0, 318, 0).getType());
        assertEquals(Material.DIRT, world.getBlockAt(1, 318, 1).getType());
        assertEquals(Material.DIRT, world.getBlockAt(1, 319, 0).getType());

        mine("flag tall fillOnlyAir true");
        world.getBlockAt(1, 318, 1).setType(Material.GLASS);
        world.getBlockAt(1, 319, 0).setType(Material.AIR);
        mine("reset tall");
        assertEquals(Material.GLASS, world.getBlockAt(1, 318, 1).getType());
        assertEquals(Material.DIRT, world.getBlockAt(1, 319, 0).getType());
    }

    @Test
    void resetAll() {
        assertEquals("Reset all mines (0).", mine("resetall"));
        createMine("a");
        mine("set a minecraft:dirt 100%");
        createMine("b", new Region("world", 30, 10, 0, 31, 14, 1));
        mine("set b minecraft:glass 100%");
        plugin.addMine(new Mine("elsewhere", new Region("not loaded", 0, 0, 0, 1, 1, 1)));

        PlayerMock inB = server.addPlayer();
        inB.teleport(new Location(world, 30.5, 12, 0.5));
        PlayerMock outside = server.addPlayer();
        plugin.getConfig().set("broadcast-nearby-only", true);
        assertEquals("Reset all mines (2).", mine("resetall"));
        assertEquals("§6§lMRN §8» §7All mines were reset by §e" + op.getName() + "§7.", inB.nextMessage());
        assertNull(outside.nextMessage());
        assertEquals(125, count(Material.DIRT));
        assertEquals(Material.GLASS, world.getBlockAt(31, 10, 1).getType());
        assertEquals(15, inB.getLocation().getBlockY(), "moved on top of the mine");

        world.getBlockAt(0, 10, 0).setType(Material.AIR);
        plugin.getConfig().set("broadcast-nearby-only", false);
        mine("flag a silent true");
        assertTrue(mine("resetall").endsWith("Reset all mines (2)."));
        assertNotNull(outside.nextMessage(), "b is not silent");
        mine("flag b silent true");
        assertEquals("Reset all mines (2).", mine("resetall"));
        assertNull(outside.nextMessage(), "all mines are silent");
        assertEquals(125, count(Material.DIRT));
        assertEquals("Usage: /mine resetall", mine("resetall x"));
        assertEquals(List.of(), complete("resetall", ""));
        assertEquals("You don't have permission.", mine(server.addPlayer(), "resetall"));
    }

    @Test
    void bigMinesFillOverSeveralTicks() {
        bigMine();
        PlayerMock inside = server.addPlayer();
        inside.teleport(new Location(world, 110.5, 20, 110.5));
        mine("reset big");
        assertEquals(MineResetNeo.MIN_BLOCKS_PER_TICK, count(BIG, Material.DIRT));
        assertEquals(30, inside.getLocation().getBlockY(), "moved out first");
        assertEquals(Material.DIRT, world.getBlockAt(100, 29, 100).getType(), "from the top down");
        assertEquals(Material.DIRT, world.getBlockAt(119, 20, 119).getType());
        assertNotEquals(Material.DIRT, world.getBlockAt(119, 10, 119).getType());

        // Someone who walks in while it fills is moved out too.
        inside.teleport(new Location(world, 110.5, 25, 110.5));
        server.getScheduler().performTicks(1);
        assertEquals(8000, count(BIG, Material.DIRT));
        assertEquals(30, inside.getLocation().getBlockY());

        // Finished: nothing more happens.
        world.getBlockAt(100, 10, 100).setType(Material.STONE);
        server.getScheduler().performTicks(5);
        assertEquals(7999, count(BIG, Material.DIRT));

        // The layer players stand on is finished in the first tick, however wide the mine is.
        createMine("wide", new Region("world", 200, 10, 100, 299, 11, 199));
        mine("set wide minecraft:dirt 100%");
        mine("reset wide");
        assertEquals(Material.DIRT, world.getBlockAt(299, 11, 199).getType());
        assertNotEquals(Material.DIRT, world.getBlockAt(299, 10, 199).getType());
    }

    @Test
    void unfinishedResetsEndCleanly() {
        Mine big = bigMine();
        // A mine that is deleted stops filling.
        world.getBlockAt(100, 29, 100).setType(Material.STONE);
        mine("reset big");
        mine("delete big");
        server.getScheduler().performTicks(5);
        assertEquals(MineResetNeo.MIN_BLOCKS_PER_TICK, count(BIG, Material.DIRT));

        // Starting again while it fills starts from the bottom, once.
        plugin.addMine(big);
        mine("reset big");
        mine("reset big");
        server.getScheduler().performTicks(1);
        assertEquals(8000, count(BIG, Material.DIRT));

        // A server that stops doesn't leave a mine half full.
        world.getBlockAt(100, 10, 100).setType(Material.STONE);
        mine("reset big");
        assertEquals(7999, count(BIG, Material.DIRT));
        plugin.onDisable();
        assertEquals(8000, count(BIG, Material.DIRT));
    }

    @Test
    void resetsCanBeDoneInOneGo() {
        bigMine();
        plugin.getConfig().set("spread-resets", false);
        mine("reset big");
        assertEquals(8000, count(BIG, Material.DIRT));
    }
}
