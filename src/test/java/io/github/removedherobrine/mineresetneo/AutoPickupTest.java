// Copyright 2026 removedherobrine. Based on MineResetLite, see NOTICE.
// SPDX-License-Identifier: Apache-2.0

package io.github.removedherobrine.mineresetneo;

import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.entity.Item;
import org.bukkit.event.block.BlockDropItemEvent;
import org.bukkit.inventory.ItemStack;
import org.junit.jupiter.api.Test;
import org.mockbukkit.mockbukkit.MockBukkit;
import org.mockbukkit.mockbukkit.entity.PlayerMock;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/** The autoPickup flag. */
class AutoPickupTest extends PluginTestBase {
    /** Breaks a block that drops the given items, and returns what is left to fall on the ground. */
    List<ItemStack> mined(PlayerMock player, int x, ItemStack... drops) {
        Block block = world.getBlockAt(x, 11, 1);
        List<Item> items = new ArrayList<>();
        for (ItemStack drop : drops) {
            items.add(world.dropItem(block.getLocation(), drop));
        }
        server.getPluginManager().callEvent(new BlockDropItemEvent(block, block.getState(), player, items));
        return items.stream().map(Item::getItemStack).toList();
    }

    @Test
    void autoPickupFillsInventoryThenDrops() {
        Mine mine = createMine("a");
        PlayerMock miner = server.addPlayer();
        ItemStack coal = new ItemStack(Material.COAL, 3);
        ItemStack stick = new ItemStack(Material.STICK);

        assertEquals(List.of(coal), mined(miner, 1, coal));
        assertTrue(miner.getInventory().isEmpty());

        assertTrue(mine("flag a autoPickup true").contains("autoPickup is on"));
        assertTrue(reloaded(mine).has(MineFlag.AUTO_PICKUP));
        assertEquals(List.of(), mined(miner, 1, coal, stick));
        assertTrue(miner.getInventory().contains(Material.COAL, 3));
        assertTrue(miner.getInventory().contains(Material.STICK, 1));
        assertEquals(List.of(coal), mined(miner, 9, coal), "outside the mine");

        // One slot has room for two more coal; everything else is full.
        // Unlike a real server, MockBukkit also adds items to the armour and offhand slots, so fill those too.
        for (int slot = 0; slot < miner.getInventory().getSize(); slot++) {
            miner.getInventory().setItem(slot, new ItemStack(Material.DIRT, 64));
        }
        miner.getInventory().setItem(5, new ItemStack(Material.COAL, 62));
        assertEquals(List.of(new ItemStack(Material.COAL, 1), stick), mined(miner, 1, coal, stick));
        assertEquals(64, miner.getInventory().getItem(5).getAmount());

        mine("flag a autoPickup false");
        miner.getInventory().clear();
        assertEquals(List.of(coal), mined(miner, 1, coal));
    }
}
