// Copyright 2026 removedherobrine. Based on MineResetLite, see NOTICE.
// SPDX-License-Identifier: Apache-2.0

package io.github.removedherobrine.mineresetneo;

import org.bukkit.block.data.BlockData;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.logging.Level;
import java.util.logging.Logger;
import java.util.stream.Stream;

/** Reads and writes one file per mine. */
final class MineStore {
    private static final String EXTENSION = ".mine.yml";

    private final Path folder;
    private final Logger logger;

    MineStore(Path folder, Logger logger) {
        this.folder = folder;
        this.logger = logger;
    }

    List<Mine> loadAll() {
        List<Path> files;
        try (Stream<Path> stream = Files.list(folder)) {
            files = stream.filter(file -> file.getFileName().toString().endsWith(EXTENSION)).sorted().toList();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        List<Mine> mines = new ArrayList<>();
        for (Path file : files) {
            try {
                List<String> unknownBlocks = new ArrayList<>();
                Mine mine = read(Files.readString(file), unknownBlocks);
                if (mines.stream().anyMatch(other -> other.getName().equalsIgnoreCase(mine.getName()))) {
                    throw new InvalidConfigurationException("another mine is already called " + mine.getName());
                }
                mines.add(mine);
                if (!unknownBlocks.isEmpty()) {
                    backUp(file, mine);
                }
            } catch (IOException | InvalidConfigurationException | RuntimeException e) {
                logger.log(Level.SEVERE, "Could not load mine from " + file, e);
            }
        }
        return mines;
    }

    /** Saving the mine will drop blocks this server doesn't know, so keep the original for the user to fix. */
    private void backUp(Path file, Mine mine) throws IOException {
        Path backup = file.resolveSibling(file.getFileName() + "." + System.currentTimeMillis() + ".bak");
        Files.copy(file, backup);
        logger.warning("The original file of mine '" + mine.getName() + "' was kept as " + backup.getFileName());
    }

    Mine read(String yaml) throws InvalidConfigurationException {
        return read(yaml, new ArrayList<>());
    }

    /** @param unknownBlocks gets the blocks in the file that this server doesn't know, which are left out */
    private Mine read(String yaml, List<String> unknownBlocks) throws InvalidConfigurationException {
        YamlConfiguration config = new YamlConfiguration();
        config.loadFromString(yaml);
        ConfigurationSection data = config.getConfigurationSection("mine");
        if (data == null) {
            throw new InvalidConfigurationException("no 'mine' section");
        }
        for (String key : List.of("name", "world", "minX", "minY", "minZ", "maxX", "maxY", "maxZ")) {
            if (!data.contains(key)) {
                throw new InvalidConfigurationException("missing '" + key + "'");
            }
        }

        Mine mine = new Mine(data.getString("name"), new Region(data.getString("world"),
                data.getInt("minX"), data.getInt("minY"), data.getInt("minZ"),
                data.getInt("maxX"), data.getInt("maxY"), data.getInt("maxZ")));

        ConfigurationSection composition = data.getConfigurationSection("composition");
        if (composition != null) {
            for (String key : composition.getKeys(false)) {
                BlockData block = readBlock(mine, key, unknownBlocks);
                if (block != null) {
                    mine.loadBlock(block, composition.getDouble(key));
                }
            }
        }
        String surface = data.getString("surface", "");
        if (!surface.isEmpty()) {
            mine.setSurface(readBlock(mine, surface, unknownBlocks));
        }
        for (MineFlag flag : MineFlag.values()) {
            boolean before = flag.oldName() != null && data.getBoolean(flag.oldName());
            mine.set(flag, data.getBoolean(flag.displayName(), before));
        }

        mine.setResetDelay(Math.max(0, data.getInt("resetDelay")));
        int clock = data.getInt("resetClock");
        if (clock > 0 && clock < mine.getResetDelay()) {
            mine.setMinutesUntilReset(clock);
        }
        mine.setResetPercent(Math.clamp(data.getInt("resetPercent"), 0, 99));
        mine.setBlockCounts(data.getLong("blocksAtReset", -1), data.getLong("blocksMined"));
        mine.setResetWarnings(new ArrayList<>(data.getIntegerList("resetWarnings")));
        mine.setTeleportPoint(readTeleportPoint(data, mine.getRegion().world()));
        return mine;
    }

    private BlockData readBlock(Mine mine, String text, List<String> unknownBlocks) {
        try {
            return Blocks.parse(text);
        } catch (UserError e) {
            logger.warning("Mine '" + mine.getName() + "' uses unknown block '" + text + "', leaving it out.");
            unknownBlocks.add(text);
            return null;
        }
    }

    private static Mine.TeleportPoint readTeleportPoint(ConfigurationSection data, String mineWorld) {
        ConfigurationSection point = data.getConfigurationSection("teleport");
        if (point == null) {
            return null;
        }
        return new Mine.TeleportPoint(point.getString("world", mineWorld),
                point.getDouble("x"), point.getDouble("y"), point.getDouble("z"),
                (float) point.getDouble("yaw"), (float) point.getDouble("pitch"));
    }

    static String write(Mine mine) {
        YamlConfiguration config = new YamlConfiguration();
        ConfigurationSection data = config.createSection("mine");
        Region region = mine.getRegion();
        data.set("name", mine.getName());
        data.set("world", region.world());
        data.set("minX", region.minX());
        data.set("minY", region.minY());
        data.set("minZ", region.minZ());
        data.set("maxX", region.maxX());
        data.set("maxY", region.maxY());
        data.set("maxZ", region.maxZ());
        Map<String, Double> composition = new LinkedHashMap<>();
        mine.getComposition().forEach((block, fraction) -> composition.put(Blocks.describe(block), fraction));
        data.createSection("composition", composition);
        data.set("surface", mine.getSurface() == null ? "" : Blocks.describe(mine.getSurface()));
        for (MineFlag flag : MineFlag.values()) {
            data.set(flag.displayName(), mine.has(flag));
        }
        data.set("resetDelay", mine.getResetDelay());
        data.set("resetClock", mine.getMinutesUntilReset());
        data.set("resetPercent", mine.getResetPercent());
        data.set("blocksAtReset", mine.getBlocksAtReset());
        data.set("blocksMined", mine.getBlocksMined());
        data.set("resetWarnings", mine.getResetWarnings());
        Mine.TeleportPoint point = mine.getTeleportPoint();
        if (point != null) {
            data.set("teleport.world", point.world());
            data.set("teleport.x", point.x());
            data.set("teleport.y", point.y());
            data.set("teleport.z", point.z());
            data.set("teleport.yaw", (double) point.yaw());
            data.set("teleport.pitch", (double) point.pitch());
        }
        return config.saveToString();
    }

    /** @return whether the mine is in its file now; if not, the reason was logged */
    boolean save(Mine mine) {
        Path file = fileOf(mine.getName());
        Path temporary = file.resolveSibling(file.getFileName() + ".tmp");
        try {
            Files.createDirectories(folder);
            // Write to the side first so a crash can't leave a half-written mine behind.
            Files.writeString(temporary, write(mine));
            Files.move(temporary, file, StandardCopyOption.REPLACE_EXISTING);
            return true;
        } catch (IOException e) {
            logger.log(Level.SEVERE, "Could not save mine '" + mine.getName() + "'", e);
            return false;
        }
    }

    /**
     * Gives the mine another name and moves it to the file for that name.
     *
     * @return whether that worked; if not, the mine keeps its name and its file
     */
    boolean rename(Mine mine, String newName) {
        String oldName = mine.getName();
        Path oldFile = fileOf(oldName);
        mine.setName(newName);
        // The new file first, so that there is no moment without a file.
        if (!save(mine)) {
            mine.setName(oldName);
            return false;
        }
        try {
            // Where file names ignore case, a name that only changed its capitals is still the same file.
            if (Files.exists(oldFile) && !Files.isSameFile(oldFile, fileOf(newName))) {
                Files.delete(oldFile);
            }
        } catch (IOException e) {
            logger.log(Level.SEVERE, "Could not delete the old file of mine '" + newName + "', " + oldFile, e);
        }
        return true;
    }

    void delete(Mine mine) {
        try {
            Files.deleteIfExists(fileOf(mine.getName()));
        } catch (IOException e) {
            logger.log(Level.SEVERE, "Could not delete mine '" + mine.getName() + "'", e);
        }
    }

    /** Whether a file for this name exists, even if it could not be loaded. */
    boolean exists(String mineName) {
        return Files.exists(fileOf(mineName));
    }

    /** Names are free text, so everything that could be special in a path is escaped. */
    private Path fileOf(String mineName) {
        return folder.resolve(URLEncoder.encode(mineName, StandardCharsets.UTF_8).replace("*", "%2A") + EXTENSION);
    }
}
