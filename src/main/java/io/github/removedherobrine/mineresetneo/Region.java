// Copyright 2026 removedherobrine. Based on MineResetLite, see NOTICE.
// SPDX-License-Identifier: Apache-2.0

package io.github.removedherobrine.mineresetneo;

import org.bukkit.Location;
import org.bukkit.block.Block;
import org.bukkit.util.BlockVector;
import org.bukkit.util.Vector;

/** An inclusive cuboid of blocks. The world is kept by name because it may not be loaded yet. */
public record Region(String world, int minX, int minY, int minZ, int maxX, int maxY, int maxZ) {

    static Region between(String world, Vector a, Vector b) {
        BlockVector min = Vector.getMinimum(a, b).toBlockVector();
        BlockVector max = Vector.getMaximum(a, b).toBlockVector();
        return new Region(world, min.getBlockX(), min.getBlockY(), min.getBlockZ(),
                max.getBlockX(), max.getBlockY(), max.getBlockZ());
    }

    /** The number of blocks in the region. */
    long volume() {
        return (long) (maxX - minX + 1) * (maxY - minY + 1) * (maxZ - minZ + 1);
    }

    boolean contains(Location l) {
        return l.getWorld() != null && contains(l.getWorld().getName(), l.getBlockX(), l.getBlockY(), l.getBlockZ());
    }

    boolean contains(Block block) {
        return contains(block.getWorld().getName(), block.getX(), block.getY(), block.getZ());
    }

    boolean contains(String world, int x, int y, int z) {
        return x >= minX && x <= maxX && y >= minY && y <= maxY && z >= minZ && z <= maxZ && world.equals(this.world);
    }
}
