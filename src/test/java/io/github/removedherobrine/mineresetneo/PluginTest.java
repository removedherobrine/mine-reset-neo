// Copyright 2026 removedherobrine. Based on MineResetLite, see NOTICE.
// SPDX-License-Identifier: Apache-2.0

package io.github.removedherobrine.mineresetneo;

import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.ExplosionResult;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.block.Block;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Item;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockDropItemEvent;
import org.bukkit.inventory.ItemStack;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.mockbukkit.mockbukkit.MockBukkit;
import org.mockbukkit.mockbukkit.ServerMock;
import org.mockbukkit.mockbukkit.entity.PlayerMock;
import org.mockbukkit.mockbukkit.world.WorldMock;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.logging.Logger;

import static org.junit.jupiter.api.Assertions.*;

class PluginTest {
    /** A header without its colours; the lines beside the title are struck-through spaces. */
    private static final String HEADER = " ".repeat(13) + "%s" + " ".repeat(13) + "\n";

    private ServerMock server;
    private World world;
    private MineResetNeo plugin;
    private PlayerMock op;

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

    /** Runs /mrn and returns everything the player was told, without colours and without the prefix. */
    private String mrn(PlayerMock player, String args) {
        while (player.nextMessage() != null) {
            // Drop earlier messages.
        }
        assertTrue(player.performCommand("mrn " + args));
        List<String> lines = new ArrayList<>();
        for (String line = player.nextMessage(); line != null; line = player.nextMessage()) {
            lines.add(line.replaceAll("§.", "").replaceFirst("^MRN » ", ""));
        }
        String text = String.join("\n", lines);
        assertFalse(text.matches("(?s).*[{}].*"), "unfilled placeholder: " + text);
        return text;
    }

    private String mrn(String args) {
        return mrn(op, args);
    }

    /** A 5x5x5 mine from (0,10,0) to (4,14,4). */
    private Mine createMine(String name) {
        op.teleport(new Location(world, 4.5, 14, 0.5));
        mrn("pos1 -feet");
        op.teleport(new Location(world, 0.5, 10, 4.5));
        mrn("pos2 -feet");
        op.teleport(new Location(world, 50, 10, 50));
        assertEquals("Created " + name + ". Add blocks with /mrn set", mrn("create " + name));
        return plugin.findMine(name);
    }

    /** What the server does when the op mines a block. */
    private void breakAsOp(Block block) {
        if (new BlockBreakEvent(block, op).callEvent()) {
            block.setType(Material.AIR);
        }
    }

    private Path file(String name) {
        return plugin.getDataFolder().toPath().resolve("mines").resolve(name);
    }

    private Mine reloaded(Mine mine) {
        return new MineStore(plugin.getDataFolder().toPath().resolve("mines"), Logger.getAnonymousLogger())
                .loadAll().stream().filter(m -> m.getName().equals(mine.getName())).findFirst().orElseThrow();
    }

    private int count(Material material) {
        int count = 0;
        for (int x = 0; x <= 4; x++) {
            for (int y = 10; y <= 14; y++) {
                for (int z = 0; z <= 4; z++) {
                    count += world.getBlockAt(x, y, z).getType() == material ? 1 : 0;
                }
            }
        }
        return count;
    }

    @Test
    void createsNormalisedRegionAndSavesIt() {
        Mine mine = createMine("My Mine");
        assertEquals(new Region("world", 0, 10, 0, 4, 14, 4), mine.getRegion());
        assertEquals(mine.getRegion(), reloaded(mine).getRegion());
        assertTrue(mrn("create my mine").contains("There is already a mine called my mine."));
    }

    @Test
    void namesCannotEscapeTheFolder() {
        createMine("../../evil*");
        assertTrue(Files.exists(file("..%2F..%2Fevil%2A.mine.yml")));
    }

    @Test
    void compositionIsLimitedTo100PercentAndSaved() {
        Mine mine = createMine("a");
        assertEquals("a: 60% minecraft:stone (40% empty)", mrn("set a stone 60%"));
        assertEquals("That is over 100%. Only 40% is left.", mrn("set a dirt 40.1%"));
        assertEquals("a: 40% minecraft:dirt", mrn("set a minecraft:dirt 40%"));
        assertEquals("a: 10% minecraft:stone (50% empty)", mrn("set a stone 10%"));
        for (String bad : List.of("NaN%", "0%", "-5%", "150%", "abc")) {
            assertEquals("Percentage must be above 0 and at most 100.", mrn("set a stone " + bad), bad);
        }
        assertEquals("That is over 100%. Only 60% is left.", mrn("set a stone 60.5%"), "counts its own share");
        assertEquals("Unknown block nonsense. Example: minecraft:stone", mrn("set a nonsense 5%"));
        assertEquals("a has no minecraft:gravel.", mrn("unset a minecraft:gravel"));
        for (String old : List.of("35:14", "5", "log:2", "stone:0", "diamondore")) {
            assertTrue(mrn("set a " + old + " 5%").contains("Unknown block"), old);
        }
        assertTrue(mrn("set a minecraft:diamond 5%").contains("minecraft:diamond is not a block."));
        assertEquals("a: removed minecraft:stone (60% empty)", mrn("unset a stone"));
        assertEquals(mine.getComposition(), reloaded(mine).getComposition());
        assertTrue(mrn("info a").contains("Blocks: 40% minecraft:dirt"));
    }

    @Test
    void resetFillsMineAndMovesPlayersOut() {
        createMine("a");
        mrn("set a gold_ore 100%");
        mrn("flag a surface glass");
        PlayerMock miner = server.addPlayer();
        miner.teleport(new Location(world, 2.5, 11, 2.5, 90, 10));
        PlayerMock below = server.addPlayer();
        below.teleport(new Location(world, 1.5, 9, 1.5));
        mrn("reset a");
        assertEquals(100, count(Material.GOLD_ORE));
        assertEquals(25, count(Material.GLASS));
        assertEquals(new Location(world, 2.5, 15, 2.5, 90, 10), miner.getLocation());
        assertEquals(15, below.getLocation().getY());
        assertEquals(50, op.getLocation().getX());
        assertNotEquals(Material.GOLD_ORE, world.getBlockAt(5, 11, 0).getType());
    }

    @Test
    void teleportPointWorksBelowZeroButNotInsideTheMine() {
        Mine mine = createMine("a");
        op.teleport(new Location(world, 30.5, -40, 30.5));
        mrn("settp a");
        assertEquals(mine.getTeleportPoint(), reloaded(mine).getTeleportPoint());
        PlayerMock miner = server.addPlayer();
        miner.teleport(new Location(world, 2.5, 11, 2.5));
        mrn("reset a");
        assertEquals(-40, miner.getLocation().getY());

        op.teleport(new Location(world, 2.5, 12, 2.5));
        mrn("settp a");
        mrn("reset a");
        assertEquals(15, op.getLocation().getY());
    }

    @Test
    void fillOnlyAirAndLaddersKeepBlocks() {
        createMine("a");
        mrn("reset a");
        world.getBlockAt(1, 11, 1).setType(Material.LADDER);
        world.getBlockAt(2, 11, 2).setType(Material.DIRT);
        mrn("set a stone 100%");
        assertTrue(mrn("flag a keepLadders true").contains("keepLadders is on"));
        mrn("reset a");
        assertEquals(1, count(Material.LADDER));
        assertEquals(124, count(Material.STONE));

        world.getBlockAt(2, 11, 2).setType(Material.DIRT);
        world.getBlockAt(3, 11, 3).setType(Material.CAVE_AIR);
        mrn("flag a keepLadders false");
        mrn("flag a fillOnlyAir true");
        mrn("reset a");
        assertEquals(1, count(Material.DIRT));
        assertEquals(1, count(Material.LADDER));
        assertEquals(123, count(Material.STONE));
    }

    @Test
    void automaticResetWarnsThenResets() {
        Mine mine = createMine("a");
        mrn("set a stone 100%");
        assertTrue(mrn("flag a resetWarnings 1").contains("Set resetDelay first"));
        mrn("flag a resetDelay 3");
        assertTrue(mrn("flag a resetWarnings 3").contains("Use minutes below"));
        mrn("flag a resetWarnings 2,1");
        mrn("reset a");
        breakAsOp(world.getBlockAt(0, 10, 0));
        mrn("list");
        server.getScheduler().performTicks(1200);
        assertTrue(op.nextMessage().contains("resets in"));
        server.getScheduler().performTicks(1200);
        assertTrue(op.nextMessage().contains("resets in"));
        assertEquals(124, count(Material.STONE));
        server.getScheduler().performTicks(1200);
        assertTrue(op.nextMessage().contains("was reset"));
        assertEquals(125, count(Material.STONE));
        assertEquals(3, mine.getMinutesUntilReset());

        mrn("flag a silent true");
        mrn("flag a resetWarnings 0");
        op.nextMessage();
        server.getScheduler().performTicks(3600);
        assertNull(op.nextMessage());
        assertEquals(List.of(), reloaded(mine).getResetWarnings());
        assertTrue(reloaded(mine).isSilent());
    }

    @Test
    void permissions() {
        createMine("a");
        PlayerMock player = server.addPlayer();
        assertTrue(mrn(player, "delete a").contains("don't have permission"));
        player.addAttachment(plugin, "mineresetneo.mine.delete", true);
        assertTrue(mrn(player, "delete a").contains("Deleted a."));
        assertFalse(Files.exists(file("a.mine.yml")));

        createMine("b");
        player.addAttachment(plugin, "mineresetneo.mine.delete", false);
        assertTrue(mrn(player, "delete b").contains("don't have permission"));
    }

    @Test
    void completesNamesWithSpaces() {
        createMine("Big Mine");
        assertEquals(List.of("Big Mine"), complete("info", "b"));
        assertEquals(List.of("Mine"), complete("info", "big", "m"));
        assertEquals(List.of("resetDelay", "resetWarnings", "resetPercent"), complete("flag", "big", "mine", "reset"));
        assertEquals(List.of("true"), complete("flag", "big", "mine", "fillOnlyAir", "t"));
        assertTrue(complete("set", "big", "mine", "diamond_").contains("minecraft:diamond_ore"));
    }

    private List<String> complete(String... args) {
        return plugin.getCommand("mineresetneo").getTabCompleter()
                .onTabComplete(op, plugin.getCommand("mineresetneo"), "mrn", args);
    }

    @Test
    void mineInUnloadedWorldIsKeptButNotUsed() throws Exception {
        Mine mine = new Mine("Far", new Region("not_loaded", 1, 2, 3, 4, 5, 6));
        mine.getComposition().put(Material.STONE.createBlockData(), 0.25);
        mine.setResetDelay(30);
        mine.setMinutesUntilReset(12);
        mine.setResetWarnings(List.of(10, 5));
        String yaml = MineStore.write(mine);
        assertTrue(yaml.contains("minecraft:stone: 0.25"));
        Mine read = plugin.getStore().read(yaml);
        assertEquals(yaml, MineStore.write(read));
        assertEquals(12, read.getMinutesUntilReset());
        assertNull(read.getWorld());
        plugin.getMines().add(read);
        assertTrue(mrn("reset far").contains("isn't loaded"));
        assertTrue(mrn("tp far").contains("isn't loaded"));
    }

    @Test
    void keepsOriginalFileWhenABlockIsUnknown() throws Exception {
        Mine mine = createMine("a");
        mrn("set a stone 50%");
        String original = Files.readString(file("a.mine.yml")).replace("minecraft:stone:", "minecraft:removed_block: 0.25\n    minecraft:stone:");
        Files.writeString(file("a.mine.yml"), original);
        assertEquals(1, reloaded(mine).getComposition().size());
        try (var files = Files.list(file(""))) {
            Path backup = files.filter(f -> f.toString().endsWith(".bak")).findFirst().orElseThrow();
            assertEquals(original, Files.readString(backup));
        }
    }

    /** Breaks a block that drops the given items, and returns what is left to fall on the ground. */
    private List<ItemStack> mined(PlayerMock player, int x, ItemStack... drops) {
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

        assertTrue(mrn("flag a autoPickup true").contains("autoPickup is on"));
        assertTrue(reloaded(mine).isAutoPickup());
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

        mrn("flag a autoPickup false");
        miner.getInventory().clear();
        assertEquals(List.of(coal), mined(miner, 1, coal));
    }

    @Test
    void helpFitsInChat() {
        List<String> lines = mrn("help").lines().toList();
        assertEquals(20, lines.size());
        assertEquals(HEADER.formatted("MineResetNeo"), lines.getFirst() + "\n");
        assertEquals("» /mrn help [command] - Explain a command", lines.getLast());
        assertEquals(lines, mrn("").lines().toList(), "plain /mrn");
        assertTrue(lines.contains("» /mrn list - List all mines"));
        // An open chat shows 20 lines of roughly 53 characters.
        lines.forEach(line -> assertTrue(line.length() <= 53, line));

        String flag = mrn("help flag");
        assertTrue(flag.startsWith("» /mrn flag <mine> <flag> <value> - Change a setting"));
        createMine("a");
        assertFalse(complete("flag", "a", "").isEmpty());
        for (String name : complete("flag", "a", "")) {
            assertTrue(flag.contains(name + ":"), name);
        }

        assertEquals(2, mrn(server.addPlayer(), "help").lines().count(), "no permissions: header and help");
    }

    @Test
    void generalMessages() {
        assertEquals("Unknown command. Try /mrn help", mrn("abc"));
        assertEquals("Unknown command. Try /mrn help", mrn("+ a minecraft:stone 5"));
        assertEquals("Unknown command. Try /mrn help", mrn("changeboundaries a"));
        assertEquals("Usage: /mrn create <mine>", mrn("create"));
        assertEquals("Usage: /mrn list", mrn("list x"));
        assertEquals("Usage: /mrn pos1 [-feet]", mrn("pos1 x"));
        assertEquals("You don't have permission.", mrn(server.addPlayer(), "list"));
        assertEquals(HEADER.formatted("MineResetNeo") + """
                » Version: %s
                » Author: removedherobrine
                » Commands: /mrn help""".formatted(plugin.getDescription().getVersion()), mrn("about"));
        server.dispatchCommand(server.getConsoleSender(), "mrn create a");
        String last = null;
        for (String line = server.getConsoleSender().nextMessage(); line != null;
                line = server.getConsoleSender().nextMessage()) {
            last = line;
        }
        assertEquals("§6§lMRN §8» §cOnly players can use this command.", last);
    }

    @Test
    void findingMinesMessages() {
        assertEquals("No mines yet.", mrn("list"));
        createMine("test");
        createMine("Big Mine");
        assertEquals("Mines (2): test, Big Mine", mrn("list"));
        assertEquals("No mine called small mine.", mrn("info small mine"));
        assertEquals("No mine called small mine.", mrn("set small mine minecraft:stone 5%"));
        assertEquals("You aren't in a mine. Use /mrn info <mine>", mrn("info"));
        op.teleport(new Location(world, 1.5, 11, 1.5));
        assertTrue(mrn("info").contains("test"));
    }

    @Test
    void selectingMessages() {
        createMine("test");
        PlayerMock other = server.addPlayer();
        other.setOp(true);
        assertEquals("Select an area first, with WorldEdit or /mrn pos1 and pos2.", mrn(other, "create x"));
        other.teleport(new Location(world, -128.5, -10, 7.5));
        assertEquals("First corner set: -129, -10, 7", mrn(other, "pos1 -feet"));
        assertEquals("Second corner set: -129, -10, 7", mrn(other, "pos2 -feet"));
        assertEquals("Changed the area of test.", mrn(other, "redefine test"));
        assertEquals(new Region("world", -129, -10, 7, -129, -10, 7), plugin.findMine("test").getRegion());

        WorldMock second = new WorldMock();
        second.setName("second");
        server.addWorld(second);
        other.teleport(new Location(second, 0, 10, 0));
        mrn(other, "pos2 -feet");
        assertEquals("Both corners must be in the same world.", mrn(other, "create x"));

        assertEquals("Unknown command. Try /mrn help", mrn("erase test"));
        assertEquals("Deleted test.", mrn("delete test"));
        assertNull(plugin.findMine("test"));
    }

    @Test
    void helpColours() {
        op.performCommand("mrn help flag");
        assertEquals("§8» §6/mrn flag <mine> <flag> <value> §8- §7Change a setting", op.nextMessage());
        assertEquals("§7  §6resetDelay§7: minutes between resets, 0 for never", op.nextMessage());
    }

    @Test
    void infoShowsOnlyWhatIsSet() {
        createMine("test");
        assertEquals(HEADER.formatted("test") + """
                » World: world
                » Area: 0, 10, 0 to 4, 14, 4 (125 blocks)
                » Blocks: none
                » Resets: manual only""", mrn("info test"));
        mrn("set test minecraft:stone 80%");
        mrn("set test minecraft:oak_planks 20%");
        mrn("flag test surface minecraft:glass");
        mrn("flag test resetDelay 30");
        mrn("flag test resetWarnings 10,5,1");
        mrn("flag test autoPickup true");
        mrn("flag test silent true");
        assertEquals(HEADER.formatted("test") + """
                » World: world
                » Area: 0, 10, 0 to 4, 14, 4 (125 blocks)
                » Blocks: 80% minecraft:stone, 20% minecraft:oak_planks
                » Surface: minecraft:glass
                » Resets: every 30m, next in 30m
                » Warnings: 10m, 5m, 1m
                » Flags: silent, autoPickup""", mrn("info test"));
    }

    @Test
    void flagMessages() {
        createMine("a");
        assertEquals("Set resetDelay first.", mrn("flag a resetWarnings 5"));
        assertEquals("Minutes must be a whole number, 0 or more.", mrn("flag a resetDelay x"));
        assertEquals("a now resets every 10m.", mrn("flag a resetDelay 10"));
        assertEquals("Use minutes below the reset delay, like 5,1", mrn("flag a resetWarnings 10"));
        assertEquals("a now warns at 5m, 1m.", mrn("flag a resetWarnings 5,1"));
        assertEquals("a no longer warns before a reset.", mrn("flag a resetWarnings 0"));
        assertEquals("a no longer resets automatically.", mrn("flag a resetDelay 0"));
        assertEquals("a is now topped with minecraft:glass.", mrn("flag a surface minecraft:glass"));
        assertEquals("a no longer has a surface block.", mrn("flag a surface minecraft:air"));
        for (String flag : List.of("fillOnlyAir", "silent", "keepLadders", "autoPickup")) {
            assertEquals("a: " + flag + " is on", mrn("flag a " + flag + " true"));
            assertEquals("a: " + flag + " is off", mrn("flag a " + flag + " false"));
            assertEquals("Use true or false.", mrn("flag a " + flag + " x"));
        }
        assertEquals("Unknown flag x. See /mrn help flag", mrn("flag a x true"));
        assertEquals("Restarted all countdowns.", mrn("reschedule"));
        assertEquals("Set the exit point of a to where you stand.", mrn("settp a"));
        assertEquals("Removed the exit point of a.", mrn("removetp a"));
        assertEquals("a was reset by " + op.getName() + ".", mrn("reset a"));
        mrn("flag a silent true");
        assertEquals("Reset a silently.", mrn("reset a"));
        assertEquals("Usage: /mrn resetall", mrn("resetall -s"));
        assertEquals("No mine called a -s.", mrn("reset a -s"));
    }

    private Phrases phrases(Path file) {
        return Phrases.load(file, Logger.getAnonymousLogger());
    }

    @Test
    void messagesFileCanBeCustomised(@TempDir Path folder) throws Exception {
        assertTrue(Files.exists(plugin.getDataFolder().toPath().resolve("messages.yml")), "created on start");

        Path file = folder.resolve("messages.yml");
        phrases(file);
        String original = Files.readString(file);
        Files.writeString(file, original
                .replace("{prefix}&7No mines yet.", "&aNothing && here")
                .replace("{prefix}&7Deleted &e{mine}&7.", "{mine} é gone, {mine}!")
                .replace("{prefix}&7Restarted all countdowns.", "")
                .replaceFirst("(?m)^noPermission: .*\\R", ""));
        Phrases custom = phrases(file);
        assertEquals("§aNothing & here", custom.get("mineListEmpty"));
        assertEquals("x é gone, x!", custom.get("mineDeleted", "mine", "x"));
        op.nextMessage();
        custom.send(op, "rescheduled");
        assertNull(op.nextMessage(), "turned off");

        // The deleted message is back, and the changes and comments survived that.
        assertEquals("§6§lMRN §8» §cYou don't have permission.", custom.get("noPermission"));
        String saved = Files.readString(file);
        assertTrue(saved.contains("noPermission:") && saved.contains("&aNothing && here"));
        assertTrue(saved.contains("# All messages of MineResetNeo"));
        assertEquals("x é gone, x!", phrases(file).get("mineDeleted", "mine", "x"));
        assertEquals(saved, Files.readString(file), "only rewritten when something is missing");
    }

    @Test
    void brokenMessagesFileIsLeftAlone(@TempDir Path folder) throws Exception {
        Path file = folder.resolve("messages.yml");
        Files.writeString(file, "header: \"unclosed");
        assertEquals("§6§lMRN §8» §7No mines yet.", phrases(file).get("mineListEmpty"));
        assertEquals("header: \"unclosed", Files.readString(file));
    }

    @Test
    void repliesErrorsAndAnnouncementsHaveThePrefix() throws Exception {
        YamlConfiguration defaults = new YamlConfiguration();
        defaults.loadFromString(new String(
                MineResetNeo.class.getResourceAsStream("/messages.yml").readAllBytes(), StandardCharsets.UTF_8));
        List<String> without = new ArrayList<>();
        for (String key : defaults.getKeys(false)) {
            if (defaults.isString(key) && !defaults.getString(key).startsWith("{prefix}")) {
                without.add(key);
            }
        }
        // Only the prefix itself, headers, list lines and the console's name.
        assertEquals(List.of("prefix", "header", "helpLine", "helpDetail", "aboutVersion", "aboutAuthor", "aboutHelp",
                "infoHeader", "infoWorld", "infoArea", "infoBlocks", "infoBlock", "infoNoBlocks", "infoSurface", "infoResets", "infoResetPercent",
                "infoNoResets", "infoWarnings", "infoExit", "infoFlags", "console"), without);

        Phrases phrases = plugin.getPhrases();
        assertEquals("§6§lMRN §8» §ea §7was reset.", phrases.get("announceAutoReset", "mine", "a"));
        assertEquals("§6§lMRN §8» §cNo mine called a.", phrases.get("unknownMine", "mine", "a"));
        assertEquals("§6§lMRN §8» §7Restarted all countdowns.", phrases.get("rescheduled"));
        assertEquals("§8» §6World: §7world", phrases.get("infoWorld", "world", "world"));
    }

    @Test
    void announcementsReachEveryoneOrOnlyTheMine() {
        Mine mine = createMine("a");
        PlayerMock inside = server.addPlayer();
        inside.teleport(new Location(world, 2.5, 12, 2.5));
        PlayerMock elsewhere = server.addPlayer();
        elsewhere.teleport(new Location(server.addSimpleWorld("other"), 2.5, 12, 2.5));
        for (boolean nearbyOnly : new boolean[] {false, true}) {
            plugin.getConfig().set("broadcast-nearby-only", nearbyOnly);
            plugin.broadcast(mine, "hello");
            assertEquals("hello", inside.nextMessage());
            assertEquals(nearbyOnly ? null : "hello", elsewhere.nextMessage());
        }
    }

    @Test
    void namesAreShownAsTypedAndFitInAFile() {
        createMine("plain");
        assertEquals("Created Red Mine. Add blocks with /mrn set", mrn("create &4Red &lMine"));
        Mine mine = plugin.findMine("&4red &lmine");
        assertSame(mine, plugin.findMine("red mine"));
        // The name's colours show, and the message's own colours return after it.
        assertEquals("§6§lMRN §8» §e§4Red §lMine§e §7was reset.",
                plugin.getPhrases().get("announceAutoReset", "mine", mine));
        assertEquals("§8§m            §r §6§l§4Red §lMine§6§l §8§m            ", plugin.getPhrases().get("infoHeader", "mine", mine));
        assertEquals("§6§lMRN §8» §6Mines (2): §7plain, §4Red §lMine§7", plugin.getPhrases().get("mineList", "count", 2, "mines", plugin.getMines()));
        mrn("flag Red Mine silent true");
        assertEquals("Reset Red Mine silently.", mrn("reset Red Mine"));
        assertEquals("There is already a mine called red mine.", mrn("create red mine"));
        assertEquals("§eTom & Bob &z §7was reset.",
                plugin.getPhrases().get("announceAutoReset", "mine", new Mine("Tom & Bob &z", mine.getRegion())).substring(12));
        assertEquals("§6§lMRN §8» §cNo mine called {prefix}{mine}.", plugin.getPhrases().get("unknownMine", "mine", "{prefix}{mine}"));
        assertEquals("No mine called &kzz.", mrn("info &kzz"));
        assertEquals(mine.getName(), reloaded(mine).getName());

        assertEquals("Mine names can have at most 32 characters.", mrn("create " + "a".repeat(33)));
        assertNull(plugin.findMine("a".repeat(33)));
        assertEquals("a".repeat(32), reloaded(createMine("a".repeat(32))).getName());
    }

    @Test
    void resetStaysInsideTheWorldAndKeepsWhatFlagsSay() {
        op.teleport(new Location(world, 0.5, 400, 0.5));
        mrn("pos1 -feet");
        op.teleport(new Location(world, 1.5, 317, 1.5));
        mrn("pos2 -feet");
        mrn("create tall");
        op.teleport(new Location(world, 50, 10, 50));
        mrn("set tall minecraft:dirt 100%");
        world.getBlockAt(0, 318, 0).setType(Material.LADDER);
        world.getBlockAt(1, 318, 1).setType(Material.GLASS);
        mrn("flag tall keepLadders true");
        mrn("reset tall");
        assertEquals(Material.LADDER, world.getBlockAt(0, 318, 0).getType());
        assertEquals(Material.DIRT, world.getBlockAt(1, 318, 1).getType());
        assertEquals(Material.DIRT, world.getBlockAt(1, 319, 0).getType());

        mrn("flag tall fillOnlyAir true");
        world.getBlockAt(1, 318, 1).setType(Material.GLASS);
        world.getBlockAt(1, 319, 0).setType(Material.AIR);
        mrn("reset tall");
        assertEquals(Material.GLASS, world.getBlockAt(1, 318, 1).getType());
        assertEquals(Material.DIRT, world.getBlockAt(1, 319, 0).getType());
    }

    @Test
    void resetAll() {
        assertEquals("Reset all mines (0).", mrn("resetall"));
        createMine("a");
        mrn("set a minecraft:dirt 100%");
        op.teleport(new Location(world, 30.5, 14, 0.5));
        mrn("pos1 -feet");
        op.teleport(new Location(world, 31.5, 10, 1.5));
        mrn("pos2 -feet");
        mrn("create b");
        mrn("set b minecraft:glass 100%");
        op.teleport(new Location(world, 50, 10, 50));
        plugin.getMines().add(new Mine("elsewhere", new Region("not loaded", 0, 0, 0, 1, 1, 1)));

        PlayerMock inB = server.addPlayer();
        inB.teleport(new Location(world, 30.5, 12, 0.5));
        PlayerMock outside = server.addPlayer();
        plugin.getConfig().set("broadcast-nearby-only", true);
        assertEquals("Reset all mines (2).", mrn("resetall"));
        assertEquals("§6§lMRN §8» §7All mines were reset by §e" + op.getName() + "§7.", inB.nextMessage());
        assertNull(outside.nextMessage());
        assertEquals(125, count(Material.DIRT));
        assertEquals(Material.GLASS, world.getBlockAt(31, 10, 1).getType());
        assertEquals(15, inB.getLocation().getBlockY(), "moved on top of the mine");

        world.getBlockAt(0, 10, 0).setType(Material.AIR);
        plugin.getConfig().set("broadcast-nearby-only", false);
        mrn("flag a silent true");
        assertTrue(mrn("resetall").endsWith("Reset all mines (2)."));
        assertNotNull(outside.nextMessage(), "b is not silent");
        mrn("flag b silent true");
        assertEquals("Reset all mines (2).", mrn("resetall"));
        assertNull(outside.nextMessage(), "all mines are silent");
        assertEquals(125, count(Material.DIRT));
        assertEquals("Usage: /mrn resetall", mrn("resetall x"));
        assertEquals(List.of(), complete("resetall", ""));
        assertEquals("You don't have permission.", mrn(server.addPlayer(), "resetall"));
    }

    @Test
    void untouchedMinesSkipAutomaticResets() {
        Mine mine = createMine("a");
        mrn("set a minecraft:dirt 100%");
        mrn("flag a resetDelay 2");
        mrn("flag a resetWarnings 1");
        op.nextMessage();

        // New settings count as a change, so the first reset happens.
        server.getScheduler().performTicks(2400);
        assertTrue(op.nextMessage().contains("resets in"));
        assertTrue(op.nextMessage().contains("was reset"));
        assertEquals(125, count(Material.DIRT));

        // Nothing happened in the mine: no warning, no reset, and the countdown starts over.
        world.getBlockAt(0, 10, 0).setType(Material.AIR);
        server.getScheduler().performTicks(2400);
        assertNull(op.nextMessage());
        assertEquals(124, count(Material.DIRT));
        assertEquals(2, mine.getMinutesUntilReset());

        // A player mined, placed, or something exploded.
        breakAsOp(world.getBlockAt(1, 10, 1));
        server.getScheduler().performTicks(2400);
        assertTrue(op.nextMessage().contains("resets in"));
        assertTrue(op.nextMessage().contains("was reset"));
        assertEquals(125, count(Material.DIRT));
        new BlockPlaceEvent(world.getBlockAt(0, 10, 0), world.getBlockAt(0, 10, 0).getState(), world.getBlockAt(0, 9, 0),
                new ItemStack(Material.DIRT), op, true, EquipmentSlot.HAND).callEvent();
        assertTrue(mine.isTouched());
        mrn("reset a");
        new EntityExplodeEvent(op, op.getLocation(), new ArrayList<>(List.of(world.getBlockAt(2, 12, 2))), 1,
                ExplosionResult.DESTROY).callEvent();
        assertTrue(mine.isTouched());
        mrn("reset a");
        breakAsOp(world.getBlockAt(40, 10, 40));
        assertFalse(mine.isTouched(), "outside the mine");

        // Turned off, mines reset on every timer.
        plugin.getConfig().set("skip-untouched-resets", false);
        world.getBlockAt(0, 10, 0).setType(Material.AIR);
        op.nextMessage();
        server.getScheduler().performTicks(2400);
        assertEquals(125, count(Material.DIRT));
    }

    /** A 20x20x20 mine of dirt, which is more than is filled in one tick, with no time to do more. */
    private Mine bigMine() {
        plugin.resetNanosPerTick = 0;
        op.teleport(new Location(world, 100.5, 10, 100.5));
        mrn("pos1 -feet");
        op.teleport(new Location(world, 119.5, 29, 119.5));
        mrn("pos2 -feet");
        op.teleport(new Location(world, 50, 10, 50));
        mrn("create big");
        mrn("set big minecraft:dirt 100%");
        return plugin.findMine("big");
    }

    private int dirtInBigMine() {
        int count = 0;
        for (int x = 100; x <= 119; x++) {
            for (int y = 10; y <= 29; y++) {
                for (int z = 100; z <= 119; z++) {
                    count += world.getBlockAt(x, y, z).getType() == Material.DIRT ? 1 : 0;
                }
            }
        }
        return count;
    }

    @Test
    void bigMinesFillOverSeveralTicks() {
        bigMine();
        PlayerMock inside = server.addPlayer();
        inside.teleport(new Location(world, 110.5, 20, 110.5));
        mrn("reset big");
        assertEquals(MineResetNeo.MIN_BLOCKS_PER_TICK, dirtInBigMine());
        assertEquals(30, inside.getLocation().getBlockY(), "moved out first");
        assertEquals(Material.DIRT, world.getBlockAt(100, 29, 100).getType(), "from the top down");
        assertEquals(Material.DIRT, world.getBlockAt(119, 20, 119).getType());
        assertNotEquals(Material.DIRT, world.getBlockAt(119, 10, 119).getType());

        // Someone who walks in while it fills is moved out too.
        inside.teleport(new Location(world, 110.5, 25, 110.5));
        server.getScheduler().performTicks(1);
        assertEquals(8000, dirtInBigMine());
        assertEquals(30, inside.getLocation().getBlockY());

        // Finished: nothing more happens.
        world.getBlockAt(100, 10, 100).setType(Material.STONE);
        server.getScheduler().performTicks(5);
        assertEquals(7999, dirtInBigMine());

        // The layer players stand on is finished in the first tick, however wide the mine is.
        op.teleport(new Location(world, 200.5, 10, 100.5));
        mrn("pos1 -feet");
        op.teleport(new Location(world, 299.5, 11, 199.5));
        mrn("pos2 -feet");
        op.teleport(new Location(world, 50, 10, 50));
        mrn("create wide");
        mrn("set wide minecraft:dirt 100%");
        mrn("reset wide");
        assertEquals(Material.DIRT, world.getBlockAt(299, 11, 199).getType());
        assertNotEquals(Material.DIRT, world.getBlockAt(299, 10, 199).getType());
    }

    @Test
    void unfinishedResetsEndCleanly() {
        Mine big = bigMine();
        // A mine that is deleted stops filling.
        world.getBlockAt(100, 29, 100).setType(Material.STONE);
        mrn("reset big");
        mrn("delete big");
        server.getScheduler().performTicks(5);
        assertEquals(MineResetNeo.MIN_BLOCKS_PER_TICK, dirtInBigMine());

        // Starting again while it fills starts from the bottom, once.
        plugin.getMines().add(big);
        mrn("reset big");
        mrn("reset big");
        server.getScheduler().performTicks(1);
        assertEquals(8000, dirtInBigMine());

        // A server that stops doesn't leave a mine half full.
        world.getBlockAt(100, 10, 100).setType(Material.STONE);
        mrn("reset big");
        assertEquals(7999, dirtInBigMine());
        plugin.onDisable();
        assertEquals(8000, dirtInBigMine());
    }

    @Test
    void resetsCanBeDoneInOneGo() {
        bigMine();
        plugin.getConfig().set("spread-resets", false);
        mrn("reset big");
        assertEquals(8000, dirtInBigMine());
    }

    @Test
    void resetsWhenMinedDownToAPercentage() {
        Mine mine = createMine("a");
        mrn("set a minecraft:dirt 100%");
        mrn("reset a");
        assertEquals("Use a whole percentage from 0 to 99.", mrn("flag a resetPercent 100"));
        assertEquals("Use a whole percentage from 0 to 99.", mrn("flag a resetPercent x"));
        assertEquals("a now resets when 80% of its blocks are left.", mrn("flag a resetPercent 80%"));
        assertEquals(80, reloaded(mine).getResetPercent());
        assertTrue(mrn("info a").contains("» Resets at: 80% left, now 100%"));
        assertFalse(mrn("info a").contains("manual only"));

        // 125 blocks: with 24 mined, 80.8% is left.
        for (int i = 0; i < 24; i++) {
            breakAsOp(world.getBlockAt(i % 5, 10, i / 5));
        }
        op.nextMessage();
        server.getScheduler().performTicks(1);
        assertNull(op.nextMessage());
        assertTrue(mrn("info a").contains("now 80.8%"));
        // The counts are saved when the server stops, like the countdown.
        plugin.getStore().save(mine);
        assertEquals(24, reloaded(mine).getBlocksMined());
        assertEquals(125, reloaded(mine).getBlocksAtReset());

        // A block put back counts too.
        new BlockPlaceEvent(world.getBlockAt(0, 10, 0), world.getBlockAt(0, 10, 0).getState(), world.getBlockAt(0, 9, 0),
                new ItemStack(Material.DIRT), op, true, EquipmentSlot.HAND).callEvent();
        breakAsOp(world.getBlockAt(4, 10, 4));
        server.getScheduler().performTicks(1);
        assertEquals(24, mine.getBlocksMined());
        assertEquals(100, count(Material.DIRT), "not reset");

        // One more makes it 80%, and the mine resets, like on its timer.
        breakAsOp(world.getBlockAt(0, 11, 0));
        assertEquals(99, count(Material.DIRT));
        op.nextMessage();
        server.getScheduler().performTicks(1);
        assertEquals("a was reset.", op.nextMessage().replaceAll("§.", "").replaceFirst("^MRN » ", ""));
        assertNull(op.nextMessage(), "once");
        assertEquals(125, count(Material.DIRT));
        assertTrue(mrn("info a").contains("now 100%"));

        // Explosions count, and a silent mine resets without telling.
        mrn("flag a silent true");
        List<Block> blown = new ArrayList<>();
        for (int i = 0; i < 25; i++) {
            blown.add(world.getBlockAt(i % 5, 12, i / 5));
        }
        new EntityExplodeEvent(op, op.getLocation(), blown, 1, ExplosionResult.DESTROY).callEvent();
        blown.forEach(block -> block.setType(Material.AIR));
        op.nextMessage();
        server.getScheduler().performTicks(1);
        assertNull(op.nextMessage());
        assertEquals(125, count(Material.DIRT));

        // Turned off, nothing happens. A mine that is partly air counts only its blocks.
        assertEquals("a no longer resets by blocks left.", mrn("flag a resetPercent 0"));
        mrn("set a minecraft:dirt 40%");
        mrn("reset a");
        long blocks = count(Material.DIRT);
        assertEquals(blocks, mine.getBlocksAtReset());
        assertTrue(blocks > 20 && blocks < 90, "about 50 of 125");
        for (int i = 0; i < 125; i++) {
            Block block = world.getBlockAt(i % 5, 10 + i / 25, i / 5 % 5);
            if (block.getType() == Material.DIRT) {
                breakAsOp(block);
            }
        }
        server.getScheduler().performTicks(1);
        assertEquals(0, count(Material.DIRT));
        assertEquals(0, mine.percentLeft());
    }

    @Test
    void renamesMines() {
        Mine big = createMine("Big");
        Mine bigMine = createMine("Big Mine");
        mrn("flag Big Mine resetDelay 5");
        assertEquals("Renamed Big Mine to Deep Hole.", mrn("rename big mine Deep Hole"));
        assertSame(bigMine, plugin.findMine("deep hole"));
        assertSame(big, plugin.findMine("big"));
        assertNull(plugin.findMine("Big Mine"));
        assertFalse(plugin.getStore().exists("Big Mine"));
        assertEquals(5, reloaded(bigMine).getResetDelay());
        assertEquals(2, new MineStore(plugin.getDataFolder().toPath().resolve("mines"), Logger.getAnonymousLogger())
                .loadAll().size());

        assertEquals("Renamed Big to BIG.", mrn("rename Big BIG"));
        assertEquals("BIG", reloaded(big).getName());
        assertEquals("Renamed BIG to Red.", mrn("rename big &4Red"));
        assertEquals("Renamed Red to Coal.", mrn("rename Red Coal"));

        assertEquals("There is already a mine called deep hole.", mrn("rename Coal deep hole"));
        assertEquals("Mine names can have at most 32 characters.", mrn("rename Coal " + "a".repeat(33)));
        assertEquals("No mine called Nothing.", mrn("rename Nothing x"));
        assertEquals("Usage: /mrn rename <mine> <new name>", mrn("rename Coal"));
        assertEquals("You don't have permission.", mrn(server.addPlayer(), "rename Coal x"));
    }

    @Test
    void infoShowsTheExitPoint() {
        createMine("a");
        assertFalse(mrn("info a").contains("Exit"));
        op.teleport(new Location(world, -20.5, 64.2, 7.9));
        mrn("settp a");
        assertTrue(mrn("info a").endsWith("» Exit: world, -21, 64, 7"));
        mrn("removetp a");
        assertFalse(mrn("info a").contains("Exit"));
    }

    @Test
    void oldFlagNamesStillWork() throws Exception {
        Mine mine = createMine("a");
        assertEquals("a: silent is on", mrn("flag a isSilent true"));
        assertEquals("a: keepLadders is on", mrn("flag a ignoreLadders true"));
        assertEquals("a: fillOnlyAir is on", mrn("flag a fillMode true"));
        String saved = Files.readString(file("a.mine.yml"));
        assertTrue(saved.contains("silent: true") && saved.contains("keepLadders: true") && saved.contains("fillOnlyAir: true"));
        assertFalse(saved.contains("isSilent"));

        // A file from before the rename.
        Mine old = plugin.getStore().read(saved.replace("silent:", "isSilent:").replace("keepLadders:", "ignoreLadders:")
                .replace("fillOnlyAir:", "fillMode:"));
        assertTrue(old.isSilent() && old.isIgnoreLadders() && old.isFillMode());
        assertEquals(mine.getName(), old.getName());
    }

    @Test
    void silentMinesDontWarn() {
        createMine("a");
        mrn("flag a resetDelay 2");
        mrn("flag a resetWarnings 1");
        mrn("flag a silent true");
        op.nextMessage();
        server.getScheduler().performTicks(2400);
        assertNull(op.nextMessage());
    }

    @Test
    void blocksRemovedWithoutMiningAreCountedEachMinute() {
        Mine mine = createMine("a");
        mrn("set a minecraft:dirt 100%");
        mrn("reset a");
        mrn("flag a resetPercent 50");

        // Nobody is near: the mine isn't looked at, which would load its chunks.
        world.getBlockAt(0, 14, 0).setType(Material.AIR);
        assertFalse(mine.isLoaded());
        server.getScheduler().performTicks(1200);
        assertEquals(0, mine.getBlocksMined());
        world.getBlockAt(0, 14, 0).setType(Material.DIRT);
        world.loadChunk(0, 0);
        assertTrue(mine.isLoaded());

        // As WorldEdit does: no events. 25 of 125 gone is noticed, but not enough for a reset.
        for (int i = 0; i < 25; i++) {
            world.getBlockAt(i % 5, 14, i / 5).setType(Material.AIR);
        }
        assertTrue(mrn("info a").contains("now 100%"));
        op.nextMessage();
        server.getScheduler().performTicks(1201);
        assertNull(op.nextMessage());
        assertTrue(mrn("info a").contains("now 80%"));
        assertEquals(100, count(Material.DIRT));

        // Blocks that came back are noticed too.
        world.getBlockAt(0, 14, 0).setType(Material.STONE);
        server.getScheduler().performTicks(1200);
        assertEquals(24, mine.getBlocksMined());

        // The whole mine emptied: it resets within the minute.
        for (int i = 0; i < 125; i++) {
            world.getBlockAt(i % 5, 10 + i / 25, i / 5 % 5).setType(Material.AIR);
        }
        op.nextMessage();
        server.getScheduler().performTicks(1200);
        assertEquals("a was reset.", op.nextMessage().replaceAll("§.", "").replaceFirst("^MRN » ", ""));
        assertEquals(125, count(Material.DIRT));
        assertEquals(0, mine.getBlocksMined());

        // Without the flag, nobody counts.
        mrn("flag a resetPercent 0");
        world.getBlockAt(0, 14, 0).setType(Material.AIR);
        server.getScheduler().performTicks(2400);
        assertEquals(0, mine.getBlocksMined());
        assertEquals(124, count(Material.DIRT));
    }

    @Test
    void bigMinesAreCountedOverSeveralTicks() {
        Mine big = bigMine();
        plugin.getConfig().set("spread-resets", false);
        mrn("reset big");
        plugin.getConfig().set("spread-resets", true);
        mrn("flag big resetPercent 10");
        for (int chunk = 6; chunk <= 7; chunk++) {
            world.loadChunk(chunk, 6);
            assertFalse(big.isLoaded(), "only when all of it is loaded");
            world.loadChunk(chunk, 7);
        }
        assertTrue(big.isLoaded());
        for (int x = 100; x <= 119; x++) {
            for (int z = 100; z <= 119; z++) {
                world.getBlockAt(x, 10, z).setType(Material.AIR);
            }
        }
        server.getScheduler().performTicks(1200);
        assertEquals(0, big.getBlocksMined(), "the bottom layer is counted last");
        server.getScheduler().performTicks(1);
        assertEquals(400, big.getBlocksMined());
    }

    @Test
    void reload() throws Exception {
        Mine mine = createMine("a");
        Path messages = plugin.getDataFolder().toPath().resolve("messages.yml");
        Path config = plugin.getDataFolder().toPath().resolve("config.yml");
        String original = Files.readString(messages);

        Files.writeString(messages, original.replace("&6&lMRN &8» ", "&b[Mines] ").replace("&7Reloaded", "&7Hi, reloaded"));
        Files.writeString(config, Files.readString(config).replace("nearby-only: false", "nearby-only: true"));
        assertEquals("[Mines] Hi, reloaded config.yml and messages.yml.", mrn("reload"));
        assertTrue(plugin.getConfig().getBoolean("broadcast-nearby-only"));
        assertEquals("§b[Mines] §ea §7was reset.", plugin.getPhrases().get("announceAutoReset", "mine", "a"));
        assertSame(mine, plugin.findMine("a"), "mines are left alone");

        // A mistake in either file keeps everything as it was.
        String custom = Files.readString(messages);
        Files.writeString(messages, "prefix: \"unclosed");
        assertEquals("[Mines] messages.yml has a mistake, so nothing was reloaded. See the console.", mrn("reload"));
        assertEquals("prefix: \"unclosed", Files.readString(messages));
        Files.writeString(messages, custom);
        String goodConfig = Files.readString(config);
        Files.writeString(config, "broadcast-nearby-only: \"unclosed");
        assertEquals("[Mines] config.yml has a mistake, so nothing was reloaded. See the console.", mrn("reload"));
        assertTrue(plugin.getConfig().getBoolean("broadcast-nearby-only"));

        // A deleted messages.yml comes back with the default messages.
        Files.writeString(config, goodConfig);
        Files.delete(messages);
        assertEquals("Reloaded config.yml and messages.yml.", mrn("reload"));
        assertEquals(original, Files.readString(messages));

        assertEquals("You don't have permission.", mrn(server.addPlayer(), "reload"));
    }
}
