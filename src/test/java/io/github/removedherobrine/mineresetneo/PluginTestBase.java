// Copyright 2026 removedherobrine. Based on MineResetLite, see NOTICE.
// SPDX-License-Identifier: Apache-2.0

package io.github.removedherobrine.mineresetneo;

import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.event.block.BlockBreakEvent;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.mockbukkit.mockbukkit.MockBukkit;
import org.mockbukkit.mockbukkit.ServerMock;
import org.mockbukkit.mockbukkit.entity.PlayerMock;
import org.mockbukkit.mockbukkit.world.WorldMock;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.logging.Logger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** A server with the plugin loaded, a stone world and an op, plus what the tests do with them. */
abstract class PluginTestBase {
    /** A header without its colours; the lines beside the title are struck-through spaces. */
    static final String HEADER = " ".repeat(13) + "%s" + " ".repeat(13) + "\n";
    /** Where {@link #createMine(String)} puts its 5x5x5 mine. */
    static final Region SMALL = new Region("world", 0, 10, 0, 4, 14, 4);
    /** Where {@link #bigMine} puts its 20x20x20 mine. */
    static final Region BIG = new Region("world", 100, 10, 100, 119, 29, 119);

    ServerMock server;
    World world;
    MineResetNeo plugin;
    PlayerMock op;

    @BeforeEach
    void setUp() {
        server = MockBukkit.mock();
        world = new WorldMock(Material.STONE, -64, 320, 4);
        ((WorldMock) world).setName("world");
        server.addWorld((WorldMock) world);
        plugin = MockBukkit.load(MineResetNeo.class);
        op = server.addPlayer();
        op.setOp(true);
        op.teleport(new Location(world, 50, 10, 50));
    }

    @AfterEach
    void tearDown() {
        MockBukkit.unmock();
    }

    /** A chat line without its colours and without the prefix. */
    static String plain(String line) {
        return line.replaceAll("§.", "").replaceFirst("^MRN » ", "");
    }

    /** Runs /mrn and returns everything the player was told, as {@link #plain} text. */
    String mrn(PlayerMock player, String args) {
        while (player.nextMessage() != null) {
            // Drop earlier messages.
        }
        assertTrue(player.performCommand("mrn " + args));
        List<String> lines = new ArrayList<>();
        for (String line = player.nextMessage(); line != null; line = player.nextMessage()) {
            lines.add(plain(line));
        }
        String text = String.join("\n", lines);
        assertFalse(text.matches("(?s).*[{}].*"), "unfilled placeholder: " + text);
        return text;
    }

    String mrn(String args) {
        return mrn(op, args);
    }

    Mine createMine(String name) {
        return createMine(name, SMALL);
    }

    /** Selects the region's corners as the op, who ends up back at (50, 10, 50), and creates the mine. */
    Mine createMine(String name, Region region) {
        op.teleport(new Location(world, region.maxX() + 0.5, region.maxY(), region.minZ() + 0.5));
        mrn("pos1 -feet");
        op.teleport(new Location(world, region.minX() + 0.5, region.minY(), region.maxZ() + 0.5));
        mrn("pos2 -feet");
        op.teleport(new Location(world, 50, 10, 50));
        assertEquals("Created " + name + ". Add blocks with /mrn set", mrn("create " + name));
        return plugin.findMine(name);
    }

    /** A 20x20x20 mine of dirt, which is more than is filled in one tick, with no time to do more. */
    Mine bigMine() {
        plugin.resetNanosPerTick = 0;
        Mine big = createMine("big", BIG);
        mrn("set big minecraft:dirt 100%");
        return big;
    }

    /** What the server does when the op mines a block. */
    void breakAsOp(Block block) {
        if (new BlockBreakEvent(block, op).callEvent()) {
            block.setType(Material.AIR);
        }
    }

    /** A file in the folder of the mines. */
    Path file(String name) {
        return plugin.getDataFolder().toPath().resolve("mines").resolve(name);
    }

    /** A second store on the plugin's folder, to see what is really in the files. */
    MineStore store() {
        return new MineStore(file(""), Logger.getAnonymousLogger());
    }

    Mine reloaded(Mine mine) {
        return store().loadAll().stream().filter(m -> m.getName().equals(mine.getName())).findFirst().orElseThrow();
    }

    /** Blocks of this material in the {@link #SMALL} mine. */
    int count(Material material) {
        return count(SMALL, material);
    }

    int count(Region region, Material material) {
        int count = 0;
        for (int x = region.minX(); x <= region.maxX(); x++) {
            for (int y = region.minY(); y <= region.maxY(); y++) {
                for (int z = region.minZ(); z <= region.maxZ(); z++) {
                    count += world.getBlockAt(x, y, z).getType() == material ? 1 : 0;
                }
            }
        }
        return count;
    }

    List<String> complete(String... args) {
        return plugin.getCommand("mineresetneo").getTabCompleter()
                .onTabComplete(op, plugin.getCommand("mineresetneo"), "mrn", args);
    }
}
