// Copyright 2026 removedherobrine. Based on MineResetLite, see NOTICE.
// SPDX-License-Identifier: Apache-2.0

package io.github.removedherobrine.mineresetneo;

import com.sk89q.worldedit.IncompleteRegionException;
import com.sk89q.worldedit.LocalSession;
import com.sk89q.worldedit.WorldEdit;
import com.sk89q.worldedit.bukkit.BukkitAdapter;
import com.sk89q.worldedit.math.BlockVector3;
import com.sk89q.worldedit.world.World;
import org.bukkit.entity.Player;
import org.bukkit.util.Vector;

/** Only load this class when WorldEdit (or FastAsyncWorldEdit) is enabled. */
final class WorldEditHook {
    private WorldEditHook() {
    }

    /** The bounding box of the player's selection, or null if they have none. */
    static Region selection(Player player) {
        LocalSession session = WorldEdit.getInstance().getSessionManager().getIfPresent(BukkitAdapter.adapt(player));
        World world = session == null ? null : session.getSelectionWorld();
        if (world == null) {
            return null;
        }
        try {
            com.sk89q.worldedit.regions.Region selected = session.getSelection(world);
            return Region.between(world.getName(), vector(selected.getMinimumPoint()), vector(selected.getMaximumPoint()));
        } catch (IncompleteRegionException e) {
            return null;
        }
    }

    private static Vector vector(BlockVector3 v) {
        return new Vector(v.x(), v.y(), v.z());
    }
}
