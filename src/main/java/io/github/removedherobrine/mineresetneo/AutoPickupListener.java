// Copyright 2026 removedherobrine. Based on MineResetLite, see NOTICE.
// SPDX-License-Identifier: Apache-2.0

package io.github.removedherobrine.mineresetneo;

import org.bukkit.block.Block;
import org.bukkit.entity.Item;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockDropItemEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;

import java.util.Iterator;
import java.util.Map;

/** Puts what players mine straight into their inventory, in mines with the autoPickup flag. */
final class AutoPickupListener implements Listener {
    private final MineResetNeo plugin;

    AutoPickupListener(MineResetNeo plugin) {
        this.plugin = plugin;
    }

    // Late, so that other plugins can change or cancel the drops first.
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onBlockDropItem(BlockDropItemEvent event) {
        if (!isInAutoPickupMine(event.getBlock())) {
            return;
        }
        Inventory inventory = event.getPlayer().getInventory();
        for (Iterator<Item> items = event.getItems().iterator(); items.hasNext(); ) {
            Item item = items.next();
            Map<Integer, ItemStack> leftover = inventory.addItem(item.getItemStack().clone());
            if (leftover.isEmpty()) {
                items.remove();
            } else {
                // Whatever doesn't fit drops as usual.
                item.setItemStack(leftover.values().iterator().next());
            }
        }
        // Left to itself, the server sends each changed slot, and the client makes those items jump in the
        // hotbar. Sending the whole inventory now doesn't animate, and leaves no changed slots to send.
        event.getPlayer().updateInventory();
    }

    /** Runs for every block mined on the server, so it avoids creating objects. */
    private boolean isInAutoPickupMine(Block block) {
        String world = null;
        for (Mine mine : plugin.getMines()) {
            if (!mine.isAutoPickup()) {
                continue;
            }
            if (world == null) {
                world = block.getWorld().getName();
            }
            if (mine.getRegion().contains(world, block.getX(), block.getY(), block.getZ())) {
                return true;
            }
        }
        return false;
    }
}
