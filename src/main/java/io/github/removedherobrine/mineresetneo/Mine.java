// Copyright 2026 removedherobrine. Based on MineResetLite, see NOTICE.
// SPDX-License-Identifier: Apache-2.0

package io.github.removedherobrine.mineresetneo;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;

/** A region that is refilled with a random mix of blocks. */
public final class Mine {
    static final double EPSILON = 1e-9;

    /** Where to send players on reset. The world is by name because it may not be loaded yet. */
    record TeleportPoint(String world, double x, double y, double z, float yaw, float pitch) {
        static TeleportPoint of(Location l) {
            return new TeleportPoint(l.getWorld().getName(), l.getX(), l.getY(), l.getZ(), l.getYaw(), l.getPitch());
        }

        Location toLocation() {
            World loaded = Bukkit.getWorld(world);
            return loaded == null ? null : new Location(loaded, x, y, z, yaw, pitch);
        }
    }

    private String name;
    private Region region;
    /** Block to fraction (0-1) of the mine. */
    private final Map<BlockData, Double> composition = new LinkedHashMap<>();
    private BlockData surface;
    private boolean fillMode;
    private boolean ignoreLadders;
    private boolean silent;
    private boolean autoPickup;
    private TeleportPoint teleportPoint;
    private int resetDelay;
    private int minutesUntilReset;
    private List<Integer> resetWarnings = new ArrayList<>();
    private boolean unknownBlocks;
    /** Whether anything changed since the last reset. Not saved: after a restart we can't know. */
    private boolean touched = true;
    private int resetPercent;
    /** Blocks in the mine right after its last reset, or -1 if that isn't known. */
    private long blocksAtReset = -1;
    private long blocksMined;

    Mine(String name, Region region) {
        this.name = name;
        this.region = region;
    }

    public String getName() {
        return name;
    }

    void setName(String name) {
        this.name = name;
    }

    public Region getRegion() {
        return region;
    }

    void setRegion(Region region) {
        this.region = region;
    }

    /** The mine's world, or null while it isn't loaded. */
    public World getWorld() {
        return Bukkit.getWorld(region.world());
    }

    Map<BlockData, Double> getComposition() {
        return composition;
    }

    double getCompositionTotal() {
        return composition.values().stream().mapToDouble(Double::doubleValue).sum();
    }

    BlockData getSurface() {
        return surface;
    }

    void setSurface(BlockData surface) {
        this.surface = surface;
    }

    boolean isFillMode() {
        return fillMode;
    }

    void setFillMode(boolean fillMode) {
        this.fillMode = fillMode;
    }

    boolean isIgnoreLadders() {
        return ignoreLadders;
    }

    void setIgnoreLadders(boolean ignoreLadders) {
        this.ignoreLadders = ignoreLadders;
    }

    boolean isSilent() {
        return silent;
    }

    void setSilent(boolean silent) {
        this.silent = silent;
    }

    boolean isAutoPickup() {
        return autoPickup;
    }

    void setAutoPickup(boolean autoPickup) {
        this.autoPickup = autoPickup;
    }

    TeleportPoint getTeleportPoint() {
        return teleportPoint;
    }

    void setTeleportPoint(TeleportPoint teleportPoint) {
        this.teleportPoint = teleportPoint;
    }

    int getResetDelay() {
        return resetDelay;
    }

    /** Sets the minutes between automatic resets (0 for none) and restarts the countdown. */
    void setResetDelay(int minutes) {
        resetDelay = minutes;
        minutesUntilReset = minutes;
    }

    int getMinutesUntilReset() {
        return minutesUntilReset;
    }

    void setMinutesUntilReset(int minutes) {
        minutesUntilReset = minutes;
    }

    List<Integer> getResetWarnings() {
        return resetWarnings;
    }

    void setResetWarnings(List<Integer> resetWarnings) {
        this.resetWarnings = resetWarnings;
    }

    /** Whether blocks were left out while loading because this server doesn't know them. */
    boolean hasUnknownBlocks() {
        return unknownBlocks;
    }

    void setHasUnknownBlocks() {
        unknownBlocks = true;
    }

    int getResetPercent() {
        return resetPercent;
    }

    /** Sets the percentage of blocks left at which the mine resets by itself, 0 for never. */
    void setResetPercent(int resetPercent) {
        this.resetPercent = resetPercent;
    }

    long getBlocksAtReset() {
        return blocksAtReset;
    }

    long getBlocksMined() {
        return blocksMined;
    }

    void setBlockCounts(long atReset, long mined) {
        blocksAtReset = atReset;
        blocksMined = Math.max(0, mined);
    }

    /** Counts blocks mined in the mine; a negative number for blocks put back. */
    void blocksMined(int count) {
        touched = true;
        blocksMined = Math.max(0, blocksMined + count);
    }

    /** How much is left of the blocks the mine had after its last reset, from 0 to 100. */
    double percentLeft() {
        long full = blocksAtReset;
        if (full < 0) {
            // Not counted, such as while it is filling: what the composition should give.
            full = Math.round(region.volume() * Math.min(1, getCompositionTotal()));
        }
        return full <= 0 ? 100 : Math.max(0, full - blocksMined) * 100.0 / full;
    }

    boolean isTouched() {
        return touched;
    }

    /** Call when a block or a setting of the mine changed, so that the next automatic reset isn't skipped. */
    void touch() {
        touched = true;
    }

    boolean contains(Player player) {
        return region.contains(player.getLocation());
    }

    /** A refill of the mine that can be done in parts. Settings changed after it started don't affect it. */
    final class Reset {
        private final World world;
        private final Region area = region;
        private final BlockData air = Material.AIR.createBlockData();
        private final WeightedPicker<BlockData> picker = new WeightedPicker<>(composition, air);
        private final BlockData top = surface;
        private final boolean keepsFilled = fillMode;
        private final boolean keepsLadders = ignoreLadders;
        private final int minY;
        private final int maxY;
        private int x;
        private int y;
        private int z;
        private boolean done;
        private long blocks;

        private Reset(World world) {
            this.world = world;
            // Nothing can be placed outside the world's height.
            minY = Math.max(area.minY(), world.getMinHeight());
            maxY = Math.min(area.maxY(), world.getMaxHeight() - 1);
            x = area.minX();
            y = maxY;
            z = area.minZ();
            done = minY > maxY || area.minX() > area.maxX() || area.minZ() > area.maxZ();
            if (done) {
                blocksAtReset = 0;
            }
        }

        /**
         * Fills in blocks, layer by layer from the top, until the time is up. The top layer is always
         * finished in one go, because that is where players are moved to.
         *
         * @param deadline a {@link System#nanoTime} to stop at
         * @param atLeast blocks to fill in even when that takes longer
         * @return whether the mine is full
         */
        boolean step(long deadline, int atLeast) {
            // The world was unloaded in the meantime.
            if (!done && Bukkit.getWorld(area.world()) != world) {
                done = true;
            }
            if (done) {
                return true;
            }
            moveOut(world, area);
            if (y == maxY) {
                long layer = (long) (area.maxX() - area.minX() + 1) * (area.maxZ() - area.minZ() + 1);
                atLeast = (int) Math.max(atLeast, Math.min(layer, Integer.MAX_VALUE));
            }
            ThreadLocalRandom random = ThreadLocalRandom.current();
            boolean keepsBlocks = keepsFilled || keepsLadders;
            for (int filled = 1; ; filled++) {
                Block block = world.getBlockAt(x, y, z);
                // Looking at the old block is only needed when some are kept.
                Material old = keepsBlocks ? block.getType() : null;
                if (!keepsBlocks || !(keepsFilled && !old.isAir() || keepsLadders && old == Material.LADDER)) {
                    BlockData data = y == area.maxY() && top != null ? top : picker.pick(random.nextDouble());
                    block.setBlockData(data, false);
                    if (data != air) {
                        blocks++;
                    }
                } else {
                    blocks++;
                }
                if (++z > area.maxZ()) {
                    z = area.minZ();
                    if (++x > area.maxX()) {
                        x = area.minX();
                        if (--y < minY) {
                            done = true;
                            blocksAtReset = blocks;
                            return true;
                        }
                    }
                }
                // Reading the clock for every block would cost more than placing it.
                if (filled >= atLeast && (filled & 63) == 0 && System.nanoTime() - deadline >= 0) {
                    return false;
                }
            }
        }
    }

    /** Starts refilling the mine and moves players out of it. Null if the world isn't loaded. */
    Reset startReset() {
        World world = getWorld();
        if (world == null) {
            return null;
        }
        // Now, not when it's full, so that blocks mined while it fills count as a change.
        touched = false;
        blocksAtReset = -1;
        blocksMined = 0;
        return new Reset(world);
    }

    /** Moves out everyone standing in the mine, who would otherwise be buried. */
    private void moveOut(World world, Region area) {
        for (Player player : world.getPlayers()) {
            // Someone standing just below the mine would get their head stuck in it.
            if (area.contains(player.getLocation()) || area.contains(player.getEyeLocation())) {
                player.teleport(evacuationPoint(player));
            }
        }
    }

    private Location evacuationPoint(Player player) {
        Location custom = teleportPoint == null ? null : teleportPoint.toLocation();
        // A point inside the mine would bury the player.
        if (custom != null && !region.contains(custom)) {
            return custom;
        }
        return above(player.getLocation());
    }

    /** The middle of the mine, just above it. Only valid while the world is loaded. */
    Location topCenter() {
        return above(new Location(getWorld(),
                (region.minX() + region.maxX() + 1) / 2.0, 0, (region.minZ() + region.maxZ() + 1) / 2.0));
    }

    /** Moves a location to right above the mine, or on top of whatever is in the way there. */
    private Location above(Location from) {
        Location to = from.clone();
        to.setY(region.maxY() + 1);
        Block feet = to.getBlock();
        if (isObstructed(feet) || isObstructed(feet.getRelative(BlockFace.UP))) {
            to.setY(to.getWorld().getHighestBlockYAt(to) + 1);
        }
        return to;
    }

    private static boolean isObstructed(Block block) {
        return block.getType().isSolid() || block.isLiquid();
    }
}
