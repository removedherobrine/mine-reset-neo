// Copyright 2026 removedherobrine. Based on MineResetLite, see NOTICE.
// SPDX-License-Identifier: Apache-2.0

package io.github.removedherobrine.mineresetneo;

import org.bukkit.block.Block;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockExplodeEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.EntityExplodeEvent;

/** Keeps track of the blocks mined in each mine, for the resetPercent flag and skip-untouched-resets. */
final class MineChangeListener implements Listener {
    private final MineResetNeo plugin;

    MineChangeListener(MineResetNeo plugin) {
        this.plugin = plugin;
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBlockBreak(BlockBreakEvent event) {
        changed(event.getBlock(), 1);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBlockPlace(BlockPlaceEvent event) {
        changed(event.getBlock(), -1);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onEntityExplode(EntityExplodeEvent event) {
        event.blockList().forEach(block -> changed(block, 1));
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBlockExplode(BlockExplodeEvent event) {
        event.blockList().forEach(block -> changed(block, 1));
    }

    /** Runs for every block mined on the server, so it avoids creating objects. */
    private void changed(Block block, int mined) {
        String world = null;
        for (Mine mine : plugin.getMines()) {
            if (world == null) {
                world = block.getWorld().getName();
            }
            if (mine.getRegion().contains(world, block.getX(), block.getY(), block.getZ())) {
                mine.blocksMined(mined);
                plugin.resetIfMinedOut(mine);
            }
        }
    }
}
