// Copyright 2026 removedherobrine. Based on MineResetLite, see NOTICE.
// SPDX-License-Identifier: Apache-2.0

package io.github.removedherobrine.mineresetneo;

import org.bukkit.ExplosionResult;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/** Resets that happen by themselves: on a timer, or when a mine is mined out. */
class AutoResetTest extends PluginTestBase {
    @Test
    void automaticResetWarnsThenResets() {
        Mine mine = createMine("a");
        mine("set a stone 100%");
        assertTrue(mine("flag a resetWarnings 1").contains("Set resetDelay first"));
        mine("flag a resetDelay 3");
        assertTrue(mine("flag a resetWarnings 3").contains("Use minutes below"));
        mine("flag a resetWarnings 2,1");
        mine("reset a");
        breakAsOp(world.getBlockAt(0, 10, 0));
        mine("list");
        server.getScheduler().performTicks(1200);
        assertTrue(op.nextMessage().contains("resets in"));
        server.getScheduler().performTicks(1200);
        assertTrue(op.nextMessage().contains("resets in"));
        assertEquals(124, count(Material.STONE));
        server.getScheduler().performTicks(1200);
        assertTrue(op.nextMessage().contains("was reset"));
        assertEquals(125, count(Material.STONE));
        assertEquals(3, mine.getMinutesUntilReset());

        mine("flag a silent true");
        mine("flag a resetWarnings 0");
        op.nextMessage();
        server.getScheduler().performTicks(3600);
        assertNull(op.nextMessage());
        assertEquals(List.of(), reloaded(mine).getResetWarnings());
        assertTrue(reloaded(mine).has(MineFlag.SILENT));
    }

    @Test
    void untouchedMinesSkipAutomaticResets() {
        Mine mine = createMine("a");
        mine("set a minecraft:dirt 100%");
        mine("flag a resetDelay 2");
        mine("flag a resetWarnings 1");
        op.nextMessage();

        // New settings count as a change, so the first reset happens.
        server.getScheduler().performTicks(2400);
        assertTrue(op.nextMessage().contains("resets in"));
        assertTrue(op.nextMessage().contains("was reset"));
        assertEquals(125, count(Material.DIRT));

        // Nothing happened in the mine: no warning, no reset, and the countdown starts over.
        world.getBlockAt(0, 10, 0).setType(Material.AIR);
        server.getScheduler().performTicks(2400);
        assertNull(op.nextMessage());
        assertEquals(124, count(Material.DIRT));
        assertEquals(2, mine.getMinutesUntilReset());

        // A player mined, placed, or something exploded.
        breakAsOp(world.getBlockAt(1, 10, 1));
        server.getScheduler().performTicks(2400);
        assertTrue(op.nextMessage().contains("resets in"));
        assertTrue(op.nextMessage().contains("was reset"));
        assertEquals(125, count(Material.DIRT));
        new BlockPlaceEvent(world.getBlockAt(0, 10, 0), world.getBlockAt(0, 10, 0).getState(), world.getBlockAt(0, 9, 0),
                new ItemStack(Material.DIRT), op, true, EquipmentSlot.HAND).callEvent();
        assertTrue(mine.isTouched());
        mine("reset a");
        new EntityExplodeEvent(op, op.getLocation(), new ArrayList<>(List.of(world.getBlockAt(2, 12, 2))), 1,
                ExplosionResult.DESTROY).callEvent();
        assertTrue(mine.isTouched());
        mine("reset a");
        breakAsOp(world.getBlockAt(40, 10, 40));
        assertFalse(mine.isTouched(), "outside the mine");

        // Turned off, mines reset on every timer.
        plugin.getConfig().set("skip-untouched-resets", false);
        world.getBlockAt(0, 10, 0).setType(Material.AIR);
        op.nextMessage();
        server.getScheduler().performTicks(2400);
        assertEquals(125, count(Material.DIRT));
    }

    @Test
    void resetsWhenMinedDownToAPercentage() {
        Mine mine = createMine("a");
        mine("set a minecraft:dirt 100%");
        mine("reset a");
        assertEquals("Use a whole percentage from 0 to 99.", mine("flag a resetPercent 100"));
        assertEquals("Use a whole percentage from 0 to 99.", mine("flag a resetPercent x"));
        assertEquals("a now resets when 80% of its blocks are left.", mine("flag a resetPercent 80%"));
        assertEquals(80, reloaded(mine).getResetPercent());
        assertTrue(mine("info a").contains("» Resets at: 80% left, now 100%"));
        assertFalse(mine("info a").contains("manual only"));

        // 125 blocks: with 24 mined, 80.8% is left.
        for (int i = 0; i < 24; i++) {
            breakAsOp(world.getBlockAt(i % 5, 10, i / 5));
        }
        op.nextMessage();
        server.getScheduler().performTicks(1);
        assertNull(op.nextMessage());
        assertTrue(mine("info a").contains("now 80.8%"));
        // The counts are saved when the server stops, like the countdown.
        plugin.getStore().save(mine);
        assertEquals(24, reloaded(mine).getBlocksMined());
        assertEquals(125, reloaded(mine).getBlocksAtReset());

        // A block put back counts too.
        new BlockPlaceEvent(world.getBlockAt(0, 10, 0), world.getBlockAt(0, 10, 0).getState(), world.getBlockAt(0, 9, 0),
                new ItemStack(Material.DIRT), op, true, EquipmentSlot.HAND).callEvent();
        breakAsOp(world.getBlockAt(4, 10, 4));
        server.getScheduler().performTicks(1);
        assertEquals(24, mine.getBlocksMined());
        assertEquals(100, count(Material.DIRT), "not reset");

        // One more makes it 80%, and the mine resets, like on its timer.
        breakAsOp(world.getBlockAt(0, 11, 0));
        assertEquals(99, count(Material.DIRT));
        op.nextMessage();
        server.getScheduler().performTicks(1);
        assertEquals("a was reset.", plain(op.nextMessage()));
        assertNull(op.nextMessage(), "once");
        assertEquals(125, count(Material.DIRT));
        assertTrue(mine("info a").contains("now 100%"));

        // Explosions count, and a silent mine resets without telling.
        mine("flag a silent true");
        List<Block> blown = new ArrayList<>();
        for (int i = 0; i < 25; i++) {
            blown.add(world.getBlockAt(i % 5, 12, i / 5));
        }
        new EntityExplodeEvent(op, op.getLocation(), blown, 1, ExplosionResult.DESTROY).callEvent();
        blown.forEach(block -> block.setType(Material.AIR));
        op.nextMessage();
        server.getScheduler().performTicks(1);
        assertNull(op.nextMessage());
        assertEquals(125, count(Material.DIRT));

        // Turned off, nothing happens. A mine that is partly air counts only its blocks.
        assertEquals("a no longer resets by blocks left.", mine("flag a resetPercent 0"));
        mine("set a minecraft:dirt 40%");
        mine("reset a");
        long blocks = count(Material.DIRT);
        assertEquals(blocks, mine.getBlocksAtReset());
        assertTrue(blocks > 20 && blocks < 90, "about 50 of 125");
        for (int i = 0; i < 125; i++) {
            Block block = world.getBlockAt(i % 5, 10 + i / 25, i / 5 % 5);
            if (block.getType() == Material.DIRT) {
                breakAsOp(block);
            }
        }
        server.getScheduler().performTicks(1);
        assertEquals(0, count(Material.DIRT));
        assertEquals(0, mine.percentLeft());
    }

    @Test
    void silentMinesDontWarn() {
        createMine("a");
        mine("flag a resetDelay 2");
        mine("flag a resetWarnings 1");
        mine("flag a silent true");
        op.nextMessage();
        server.getScheduler().performTicks(2400);
        assertNull(op.nextMessage());
    }

    @Test
    void blocksRemovedWithoutMiningAreCountedEachMinute() {
        Mine mine = createMine("a");
        mine("set a minecraft:dirt 100%");
        mine("reset a");
        mine("flag a resetPercent 50");

        // Nobody is near: the mine isn't looked at, which would load its chunks.
        world.getBlockAt(0, 14, 0).setType(Material.AIR);
        assertFalse(mine.isLoaded());
        server.getScheduler().performTicks(1200);
        assertEquals(0, mine.getBlocksMined());
        world.getBlockAt(0, 14, 0).setType(Material.DIRT);
        world.loadChunk(0, 0);
        assertTrue(mine.isLoaded());

        // As WorldEdit does: no events. 25 of 125 gone is noticed, but not enough for a reset.
        for (int i = 0; i < 25; i++) {
            world.getBlockAt(i % 5, 14, i / 5).setType(Material.AIR);
        }
        assertTrue(mine("info a").contains("now 100%"));
        op.nextMessage();
        server.getScheduler().performTicks(1201);
        assertNull(op.nextMessage());
        assertTrue(mine("info a").contains("now 80%"));
        assertEquals(100, count(Material.DIRT));

        // Blocks that came back are noticed too.
        world.getBlockAt(0, 14, 0).setType(Material.STONE);
        server.getScheduler().performTicks(1200);
        assertEquals(24, mine.getBlocksMined());

        // The whole mine emptied: it resets within the minute.
        for (int i = 0; i < 125; i++) {
            world.getBlockAt(i % 5, 10 + i / 25, i / 5 % 5).setType(Material.AIR);
        }
        op.nextMessage();
        server.getScheduler().performTicks(1200);
        assertEquals("a was reset.", plain(op.nextMessage()));
        assertEquals(125, count(Material.DIRT));
        assertEquals(0, mine.getBlocksMined());

        // Without the flag, nobody counts.
        mine("flag a resetPercent 0");
        world.getBlockAt(0, 14, 0).setType(Material.AIR);
        server.getScheduler().performTicks(2400);
        assertEquals(0, mine.getBlocksMined());
        assertEquals(124, count(Material.DIRT));
    }

    @Test
    void bigMinesAreCountedOverSeveralTicks() {
        Mine big = bigMine();
        plugin.getConfig().set("spread-resets", false);
        mine("reset big");
        plugin.getConfig().set("spread-resets", true);
        mine("flag big resetPercent 10");
        for (int chunk = 6; chunk <= 7; chunk++) {
            world.loadChunk(chunk, 6);
            assertFalse(big.isLoaded(), "only when all of it is loaded");
            world.loadChunk(chunk, 7);
        }
        assertTrue(big.isLoaded());
        for (int x = 100; x <= 119; x++) {
            for (int z = 100; z <= 119; z++) {
                world.getBlockAt(x, 10, z).setType(Material.AIR);
            }
        }
        server.getScheduler().performTicks(1200);
        assertEquals(0, big.getBlocksMined(), "the bottom layer is counted last");
        server.getScheduler().performTicks(1);
        assertEquals(400, big.getBlocksMined());
    }
}
