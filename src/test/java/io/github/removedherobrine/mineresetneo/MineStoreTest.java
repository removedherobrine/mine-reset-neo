// Copyright 2026 removedherobrine. Based on MineResetLite, see NOTICE.
// SPDX-License-Identifier: Apache-2.0

package io.github.removedherobrine.mineresetneo;

import org.bukkit.Material;
import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/** How mines are saved, loaded and renamed. */
class MineStoreTest extends PluginTestBase {
    @Test
    void createsNormalisedRegionAndSavesIt() {
        Mine mine = createMine("My Mine");
        assertEquals(new Region("world", 0, 10, 0, 4, 14, 4), mine.getRegion());
        assertEquals(mine.getRegion(), reloaded(mine).getRegion());
        assertTrue(mine("create my mine").contains("There is already a mine called my mine."));
    }

    @Test
    void namesCannotEscapeTheFolder() {
        createMine("../../evil*");
        assertTrue(Files.exists(file("..%2F..%2Fevil%2A.mine.yml")));
    }

    @Test
    void mineInUnloadedWorldIsKeptButNotUsed() throws Exception {
        Mine mine = new Mine("Far", new Region("not_loaded", 1, 2, 3, 4, 5, 6));
        mine.setBlock(Material.STONE.createBlockData(), 0.25);
        mine.setResetDelay(30);
        mine.setMinutesUntilReset(12);
        mine.setResetWarnings(List.of(10, 5));
        String yaml = MineStore.write(mine);
        assertTrue(yaml.contains("minecraft:stone: 0.25"));
        Mine read = plugin.getStore().read(yaml);
        assertEquals(yaml, MineStore.write(read));
        assertEquals(12, read.getMinutesUntilReset());
        assertNull(read.getWorld());
        plugin.addMine(read);
        assertTrue(mine("reset far").contains("isn't loaded"));
        assertTrue(mine("tp far").contains("isn't loaded"));
    }

    @Test
    void keepsOriginalFileWhenABlockIsUnknown() throws Exception {
        Mine mine = createMine("a");
        mine("set a stone 50%");
        String original = Files.readString(file("a.mine.yml")).replace("minecraft:stone:", "minecraft:removed_block: 0.25\n    minecraft:stone:");
        Files.writeString(file("a.mine.yml"), original);
        assertEquals(1, reloaded(mine).getComposition().size());
        try (var files = Files.list(file(""))) {
            Path backup = files.filter(f -> f.toString().endsWith(".bak")).findFirst().orElseThrow();
            assertEquals(original, Files.readString(backup));
        }
    }

    @Test
    void renamesMines() {
        Mine big = createMine("Big");
        Mine bigMine = createMine("Big Mine");
        mine("flag Big Mine resetDelay 5");
        assertEquals("Renamed Big Mine to Deep Hole.", mine("rename big mine Deep Hole"));
        assertSame(bigMine, plugin.findMine("deep hole"));
        assertSame(big, plugin.findMine("big"));
        assertNull(plugin.findMine("Big Mine"));
        assertFalse(plugin.getStore().exists("Big Mine"));
        assertEquals(5, reloaded(bigMine).getResetDelay());
        assertEquals(2, store().loadAll().size());

        assertEquals("Renamed Big to BIG.", mine("rename Big BIG"));
        assertEquals("BIG", reloaded(big).getName());
        assertEquals("Renamed BIG to Red.", mine("rename big &4Red"));
        assertEquals("Renamed Red to Coal.", mine("rename Red Coal"));

        assertEquals("There is already a mine called deep hole.", mine("rename Coal deep hole"));
        assertEquals("Mine names can have at most 32 characters.", mine("rename Coal " + "a".repeat(33)));
        assertEquals("No mine called Nothing.", mine("rename Nothing x"));
        assertEquals("Usage: /mine rename <mine> <new name>", mine("rename Coal"));
        assertEquals("You don't have permission.", mine(server.addPlayer(), "rename Coal x"));
    }

    @Test
    void failedSavesAreReportedAndLoseNothing() throws Exception {
        Mine mine = createMine("a");
        String saved = Files.readString(file("a.mine.yml"));
        // A folder where the file is written first makes every save of that mine fail.
        Files.createDirectory(file("b.mine.yml.tmp"));
        String failed = "Could not save a. See the console.";
        assertEquals(failed, mine("rename a b"));
        assertSame(mine, plugin.findMine("a"), "keeps its name");
        assertNull(plugin.findMine("b"));
        assertEquals(saved, Files.readString(file("a.mine.yml")), "and its file");
        assertFalse(Files.exists(file("b.mine.yml")));

        Files.createDirectory(file("a.mine.yml.tmp"));
        assertEquals("a: silent is on\n" + failed, mine("flag a silent true"));
        assertEquals("Restarted all countdowns.\n" + failed, mine("reschedule"));
        assertEquals(saved, Files.readString(file("a.mine.yml")));
        Files.delete(file("a.mine.yml.tmp"));
        assertEquals("a: silent is off", mine("flag a silent false"));
    }

    @Test
    void oldFlagNamesStillWork() throws Exception {
        Mine mine = createMine("a");
        assertEquals("a: silent is on", mine("flag a isSilent true"));
        assertEquals("a: keepLadders is on", mine("flag a ignoreLadders true"));
        assertEquals("a: fillOnlyAir is on", mine("flag a fillMode true"));
        String saved = Files.readString(file("a.mine.yml"));
        assertTrue(saved.contains("silent: true") && saved.contains("keepLadders: true") && saved.contains("fillOnlyAir: true"));
        assertFalse(saved.contains("isSilent"));

        // A file from before the rename.
        Mine old = plugin.getStore().read(saved.replace("silent:", "isSilent:").replace("keepLadders:", "ignoreLadders:")
                .replace("fillOnlyAir:", "fillMode:"));
        assertTrue(old.has(MineFlag.SILENT) && old.has(MineFlag.KEEP_LADDERS) && old.has(MineFlag.FILL_ONLY_AIR));
        assertEquals(mine.getName(), old.getName());
    }
}
