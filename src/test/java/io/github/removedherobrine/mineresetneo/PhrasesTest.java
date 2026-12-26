// Copyright 2026 removedherobrine. Based on MineResetLite, see NOTICE.
// SPDX-License-Identifier: Apache-2.0

package io.github.removedherobrine.mineresetneo;

import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.logging.Logger;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;

/** The messages file, and reloading it. */
class PhrasesTest extends PluginTestBase {
    Phrases phrases(Path file) {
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
    void everyMessageTheCodeUsesExists() throws Exception {
        YamlConfiguration defaults = new YamlConfiguration();
        defaults.loadFromString(new String(
                MineResetNeo.class.getResourceAsStream("/messages.yml").readAllBytes(), StandardCharsets.UTF_8));
        // The first argument after these is a message's name, or a choice between two.
        Pattern use = Pattern.compile("(?:\\btell\\(\\w+, |new UserError\\(|[pP]hrases(?:\\(\\))?\\.get\\("
                + "|selectPoint\\(s, a, \\w+, |parseMinutes\\(\\w+, )([^,;]*)");
        Pattern name = Pattern.compile("\"(\\w+)\"");
        Set<String> used = new TreeSet<>();
        List<Path> sources;
        try (Stream<Path> files = Files.walk(Path.of("src/main/java"))) {
            sources = files.filter(file -> file.toString().endsWith(".java")).toList();
        }
        for (Path source : sources) {
            Matcher uses = use.matcher(Files.readString(source));
            while (uses.find()) {
                Matcher names = name.matcher(uses.group(1));
                while (names.find()) {
                    used.add(names.group(1));
                }
            }
        }
        assertTrue(used.containsAll(List.of("mineCreated", "blockSetFull", "firstCornerSet", "badWarnings",
                "flagOff", "warningsSet", "unknownBlock", "announceWarning", "saveFailed")), "finds every way a message is named: " + used);
        assertEquals(List.of(), used.stream().filter(key -> !defaults.isString(key)).toList(), "not in messages.yml");
    }

    @Test
    void placeholdersNeedAValue() {
        assertThrows(IllegalArgumentException.class, () -> plugin.getPhrases().get("mineDeleted", "mine"));
    }

    @Test
    void reload() throws Exception {
        Mine mine = createMine("a");
        Path messages = plugin.getDataFolder().toPath().resolve("messages.yml");
        Path config = plugin.getDataFolder().toPath().resolve("config.yml");
        String original = Files.readString(messages);

        Files.writeString(messages, original.replace("&6&lMRN &8» ", "&b[Mines] ").replace("&7Reloaded", "&7Hi, reloaded"));
        Files.writeString(config, Files.readString(config).replace("nearby-only: false", "nearby-only: true"));
        assertEquals("[Mines] Hi, reloaded config.yml and messages.yml.", mine("reload"));
        assertTrue(plugin.getConfig().getBoolean("broadcast-nearby-only"));
        assertEquals("§b[Mines] §ea §7was reset.", plugin.getPhrases().get("announceAutoReset", "mine", "a"));
        assertSame(mine, plugin.findMine("a"), "mines are left alone");

        // A mistake in either file keeps everything as it was.
        String custom = Files.readString(messages);
        Files.writeString(messages, "prefix: \"unclosed");
        assertEquals("[Mines] messages.yml has a mistake, so nothing was reloaded. See the console.", mine("reload"));
        assertEquals("prefix: \"unclosed", Files.readString(messages));
        Files.writeString(messages, custom);
        String goodConfig = Files.readString(config);
        Files.writeString(config, "broadcast-nearby-only: \"unclosed");
        assertEquals("[Mines] config.yml has a mistake, so nothing was reloaded. See the console.", mine("reload"));
        assertTrue(plugin.getConfig().getBoolean("broadcast-nearby-only"));

        // A deleted messages.yml comes back with the default messages.
        Files.writeString(config, goodConfig);
        Files.delete(messages);
        assertEquals("Reloaded config.yml and messages.yml.", mine("reload"));
        assertEquals(original, Files.readString(messages));

        assertEquals("You don't have permission.", mine(server.addPlayer(), "reload"));
    }
}
