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
import java.util.Collections;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ThreadLocalRandom;

/** A region that is refilled with a random mix of blocks. */
public final class Mine {
    private static final double EPSILON = 1e-9;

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
    private final Set<MineFlag> flags = EnumSet.noneOf(MineFlag.class);
    private TeleportPoint teleportPoint;
    private int resetDelay;
    private int minutesUntilReset;
    private List<Integer> resetWarnings = new ArrayList<>();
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

    /** The mine's world, for commands that can't do without it. */
    World requireWorld() throws UserError {
        World world = getWorld();
        if (world == null) {
            throw new UserError("worldNotLoaded", "world", region.world());
        }
        return world;
    }

    /** Block to fraction (0-1) of the mine. Read-only: change it with {@link #setBlock} and {@link #removeBlock}. */
    Map<BlockData, Double> getComposition() {
        return Collections.unmodifiableMap(composition);
    }

    /**
     * Sets the fraction (0-1) of the mine that is this block.
     *
     * @throws UserError if the blocks would add up to more than the whole mine
     */
    void setBlock(BlockData block, double fraction) throws UserError {
        double others = getCompositionTotal() - composition.getOrDefault(block, 0.0);
        if (others + fraction > 1 + EPSILON) {
            throw new UserError("over100Percent", "left", (1 - others) * 100);
        }
        composition.put(block, fraction);
    }

    /**
     * Sets a fraction that was read from a mine file. Unlike {@link #setBlock} it accepts anything, because a file
     * edited by hand may add up to more than the whole mine; a reset then scales the blocks down.
     */
    void loadBlock(BlockData block, double fraction) {
        composition.put(block, fraction);
    }

    /** @return whether the mine had this block */
    boolean removeBlock(BlockData block) {
        return composition.remove(block) != null;
    }

    /** The fraction (0-1) of the mine that is left as air. */
    double emptyFraction() {
        return 1 - getCompositionTotal();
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

    boolean has(MineFlag flag) {
        return flags.contains(flag);
    }

    void set(MineFlag flag, boolean on) {
        if (on) {
            flags.add(flag);
        } else {
            flags.remove(flag);
        }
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
        restartCountdown();
    }

    /** Makes the next automatic reset a full reset delay away. */
    void restartCountdown() {
        minutesUntilReset = resetDelay;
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
    void recordMined(int count) {
        touched = true;
        blocksMined = Math.max(0, blocksMined + count);
    }

    /** How much is left of the blocks the mine had after its last reset, from 0 to 100. */
    double percentLeft() {
        long full = blocksWhenFull();
        return full <= 0 ? 100 : Math.max(0, full - blocksMined) * 100.0 / full;
    }

    private long blocksWhenFull() {
        // If they weren't counted, such as while the mine is filling: what the composition should give.
        return blocksAtReset >= 0 ? blocksAtReset : Math.round(region.volume() * Math.min(1, getCompositionTotal()));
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

    /** Work on every block of the mine, from the top layer down, that can be done in parts. */
    abstract class Job {
        final World world;
        final Region area = region;
        private final int minY;
        private final int maxY;
        private int x;
        private int y;
        private int z;
        private boolean done;

        private Job(World world) {
            this.world = world;
            // There are no blocks outside the world's height.
            minY = Math.max(area.minY(), world.getMinHeight());
            maxY = Math.min(area.maxY(), world.getMaxHeight() - 1);
            x = area.minX();
            y = maxY;
            z = area.minZ();
            done = minY > maxY || area.minX() > area.maxX() || area.minZ() > area.maxZ();
        }

        /**
         * Works until the time is up.
         *
         * @param deadline a {@link System#nanoTime} to stop at
         * @param atLeast blocks to do even when that takes longer
         * @return whether all blocks are done
         */
        boolean step(long deadline, int atLeast) {
            // The world was unloaded in the meantime.
            if (!done && Bukkit.getWorld(area.world()) != world) {
                done = true;
            }
            if (done) {
                return true;
            }
            for (int count = 1; ; count++) {
                visit(world.getBlockAt(x, y, z));
                if (++z > area.maxZ()) {
                    z = area.minZ();
                    if (++x > area.maxX()) {
                        x = area.minX();
                        if (--y < minY) {
                            done = true;
                            finish();
                            return true;
                        }
                    }
                }
                // Reading the clock for every block would cost more than the block itself.
                if (count >= atLeast && (count & 63) == 0 && System.nanoTime() - deadline >= 0) {
                    return false;
                }
            }
        }

        /** Does all that is left, however long it takes. */
        void runToEnd() {
            step(0, Integer.MAX_VALUE);
        }

        boolean isDone() {
            return done;
        }

        boolean isOnFirstLayer() {
            return y == maxY;
        }

        abstract void visit(Block block);

        /** Called after the last block. Not if the job ended early because its world was unloaded. */
        abstract void finish();

        /** Whether the job is still completed when the server stops, because half of it is worse than none. */
        boolean mustFinish() {
            return false;
        }

        /** Called by whoever runs the job once it has ended, in whatever way. */
        void afterwards() {
        }
    }

    /** A refill of the mine. Settings changed after it started don't affect it. */
    final class Reset extends Job {
        private final BlockData air = Material.AIR.createBlockData();
        private final WeightedPicker<BlockData> picker = new WeightedPicker<>(composition, air);
        private final BlockData top = surface;
        private final boolean keepsFilled = has(MineFlag.FILL_ONLY_AIR);
        private final boolean keepsLadders = has(MineFlag.KEEP_LADDERS);
        private long blocks;

        private Reset(World world) {
            super(world);
        }

        @Override
        boolean step(long deadline, int atLeast) {
            if (!isDone()) {
                moveOut(world, area);
                // The top layer is finished in one go, because that is where players are moved to.
                if (isOnFirstLayer()) {
                    long layer = (long) (area.maxX() - area.minX() + 1) * (area.maxZ() - area.minZ() + 1);
                    atLeast = (int) Math.max(atLeast, Math.min(layer, Integer.MAX_VALUE));
                }
            }
            return super.step(deadline, atLeast);
        }

        @Override
        void visit(Block block) {
            // Looking at the old block is only needed when some are kept.
            if (keepsFilled || keepsLadders) {
                Material old = block.getType();
                if (keepsFilled && !old.isAir() || keepsLadders && old == Material.LADDER) {
                    blocks++;
                    return;
                }
            }
            // The mine's own top layer, even where that is above the world and so never reached.
            boolean isTop = top != null && block.getY() == area.maxY();
            BlockData data = isTop ? top : picker.pick(ThreadLocalRandom.current().nextDouble());
            block.setBlockData(data, false);
            if (data != air) {
                blocks++;
            }
        }

        @Override
        void finish() {
            blocksAtReset = blocks;
        }

        @Override
        boolean mustFinish() {
            return true;
        }
    }

    /** A count of the blocks really in the mine, which corrects the number of blocks mined. */
    final class Count extends Job {
        private final Runnable whenCounted;
        private long blocks;

        private Count(World world, Runnable whenCounted) {
            super(world);
            this.whenCounted = whenCounted;
        }

        @Override
        void visit(Block block) {
            if (!block.getType().isAir()) {
                blocks++;
            }
        }

        @Override
        void finish() {
            blocksMined = Math.max(0, blocksWhenFull() - blocks);
        }

        @Override
        void afterwards() {
            whenCounted.run();
        }
    }

    /**
     * Starts counting the blocks in the mine. Null if the world isn't loaded.
     *
     * @param whenCounted what to do once the count has ended
     */
    Count startCount(Runnable whenCounted) {
        World world = getWorld();
        return world == null ? null : new Count(world, whenCounted);
    }

    /** Whether all of the mine is in loaded chunks. Looking at a block elsewhere would load its chunk. */
    boolean isLoaded() {
        World world = getWorld();
        if (world == null) {
            return false;
        }
        for (int x = region.minX() >> 4; x <= region.maxX() >> 4; x++) {
            for (int z = region.minZ() >> 4; z <= region.maxZ() >> 4; z++) {
                if (!world.isChunkLoaded(x, z)) {
                    return false;
                }
            }
        }
        return true;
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
