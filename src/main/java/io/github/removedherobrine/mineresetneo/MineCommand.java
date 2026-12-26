// Copyright 2026 removedherobrine. Based on MineResetLite, see NOTICE.
// SPDX-License-Identifier: Apache-2.0

package io.github.removedherobrine.mineresetneo;

import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.block.data.BlockData;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/** The /mine command and its subcommands. */
final class MineCommand implements TabExecutor {
    private static final int ANY = Integer.MAX_VALUE;
    private static final int SELECT_RANGE = 100;
    private static final int MAX_NAME_LENGTH = 32;
    /** The names /mine flag offers: the flags with a value of their own, then the ones that are on or off. */
    private static final List<String> FLAGS = Stream.concat(
            Stream.of("resetDelay", "resetWarnings", "resetPercent", "surface"),
            Arrays.stream(MineFlag.values()).map(MineFlag::displayName)).toList();
    private static final List<String> BLOCK_NAMES = Arrays.stream(Material.values())
            .filter(material -> !material.isLegacy() && material.isBlock())
            .map(material -> material.getKey().toString())
            .toList();

    @FunctionalInterface
    private interface Handler {
        void run(CommandSender sender, String[] args) throws UserError;
    }

    @FunctionalInterface
    private interface Completer {
        /** @param before the arguments already typed, without the one being typed */
        Stream<String> options(CommandSender sender, String[] before);
    }

    /**
     * @param permissions any one of these is enough; none means everyone may use it
     * @param completer what to offer for the argument being typed
     * @param listed whether /mine help lists it
     */
    private record Sub(List<String> names, String usage, List<String> permissions, int min, int max,
                       boolean playerOnly, Handler handler, Completer completer, boolean listed) {
        Sub(List<String> names, String usage, List<String> permissions, int min, int max,
            boolean playerOnly, Handler handler, Completer completer) {
            this(names, usage, permissions, min, max, playerOnly, handler, completer, true);
        }

        Sub unlisted() {
            return new Sub(names, usage, permissions, min, max, playerOnly, handler, completer, false);
        }

        String syntax() {
            return (names.getFirst() + " " + usage).strip();
        }
    }

    private final MineResetNeo plugin;
    private final List<Sub> subs;
    // Weak, so the corners of players who left are forgotten.
    private final Map<Player, Location> firstPoints = new WeakHashMap<>();
    private final Map<Player, Location> secondPoints = new WeakHashMap<>();

    MineCommand(MineResetNeo plugin) {
        this.plugin = plugin;
        List<String> select = List.of("create", "redefine");
        Completer nothing = (sender, before) -> Stream.empty();
        Completer feet = (sender, before) -> Stream.of("-feet");
        Completer mine = (sender, before) -> remainingNames(before);
        // In the order help lists them. The descriptions are in messages.yml.
        this.subs = List.of(
                new Sub(List.of("list", "l"), "", List.of("list"), 0, 0, false, this::list, nothing),
                new Sub(List.of("info", "i"), "[mine]", List.of("info"), 0, ANY, false, this::info, mine),
                new Sub(List.of("pos1", "p1"), "[-feet]", select, 0, 1, true,
                        (s, a) -> selectPoint(s, a, firstPoints, "firstCornerSet"), feet),
                new Sub(List.of("pos2", "p2"), "[-feet]", select, 0, 1, true,
                        (s, a) -> selectPoint(s, a, secondPoints, "secondCornerSet"), feet),
                new Sub(List.of("create", "save"), "<mine>", List.of("create"), 1, ANY, true, this::create, nothing),
                new Sub(List.of("redefine", "define"), "<mine>",
                        List.of("redefine"), 1, ANY, true, this::redefine, mine),
                new Sub(List.of("set", "add"), "<mine> <block> <%>", List.of("composition"), 3, ANY, false,
                        this::setBlock, mineThen(named -> BLOCK_NAMES.stream())),
                new Sub(List.of("unset", "remove", "-"), "<mine> <block>", List.of("composition"), 2, ANY, false,
                        this::unsetBlock,
                        mineThen(named -> named.getComposition().keySet().stream().map(Blocks::describe))),
                new Sub(List.of("reset", "r"), "<mine>", List.of("reset"), 1, ANY, false, this::reset, mine),
                new Sub(List.of("resetall"), "", List.of("reset"), 0, 0, false, this::resetAll, nothing),
                new Sub(List.of("flag", "f"), "<mine> <flag> <value>", List.of("flag"), 3, ANY, false, this::flag,
                        (sender, before) -> Stream.concat(remainingNames(before), flagOptions(before))),
                new Sub(List.of("reschedule"), "", List.of("flag"), 0, 0, false, this::reschedule, nothing),
                new Sub(List.of("tp", "teleport"), "<mine>", List.of("tp"), 1, ANY, true, this::teleport, mine),
                new Sub(List.of("settp", "stp"), "<mine>", List.of("settp"), 1, ANY, true, this::setTeleport, mine),
                new Sub(List.of("removetp", "rtp"), "<mine>",
                        List.of("removetp"), 1, ANY, false, this::removeTeleport, mine),
                new Sub(List.of("rename"), "<mine> <new name>", List.of("rename"), 2, ANY, false, this::rename, mine),
                new Sub(List.of("delete"), "<mine>", List.of("delete"), 1, ANY, false, this::delete, mine),
                new Sub(List.of("reload"), "", List.of("reload"), 0, 0, false, this::reload, nothing),
                new Sub(List.of("about"), "", List.of(), 0, 0, false, this::about, nothing).unlisted(),
                new Sub(List.of("help", "?"), "[command]", List.of(), 0, ANY, false, this::help,
                        (sender, before) -> before.length > 0 ? Stream.empty() : subNames(sender)));
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] input) {
        Sub sub = findSub(input.length == 0 ? "help" : input[0]);
        String[] args = input.length == 0 ? input : Arrays.copyOfRange(input, 1, input.length);
        if (sub == null) {
            tell(sender, "unknownCommand");
        } else if (!mayUse(sender, sub)) {
            tell(sender, "noPermission");
        } else if (sub.playerOnly() && !(sender instanceof Player)) {
            tell(sender, "playersOnly");
        } else if (args.length < sub.min() || args.length > sub.max()) {
            tellUsage(sender, sub);
        } else {
            try {
                sub.handler().run(sender, args);
            } catch (UserError.Usage e) {
                tellUsage(sender, sub);
            } catch (UserError e) {
                tell(sender, e.phraseKey(), e.args());
            }
        }
        return true;
    }

    private Sub findSub(String name) {
        String wanted = name.toLowerCase(Locale.ROOT);
        return subs.stream().filter(sub -> sub.names().contains(wanted)).findFirst().orElse(null);
    }

    private static boolean mayUse(CommandSender sender, Sub sub) {
        return sub.permissions().isEmpty() || sub.permissions().stream().anyMatch(node -> sender.hasPermission("mineresetneo." + node));
    }

    private void tell(CommandSender sender, String key, Object... args) {
        plugin.getPhrases().send(sender, key, args);
    }

    private void tellUsage(CommandSender sender, Sub sub) {
        tell(sender, "usage", "command", sub.syntax());
    }

    /** Saves a mine that a command changed, and tells the user if that didn't work. */
    private void save(Mine mine) throws UserError {
        if (!plugin.getStore().save(mine)) {
            throw new UserError("saveFailed", "mine", mine);
        }
    }

    // --- Subcommands

    private void help(CommandSender sender, String[] args) {
        Sub topic = args.length == 0 ? null : findSub(args[0]);
        if (topic != null) {
            tellHelpEntry(sender, topic);
            for (String line : plugin.getPhrases().list("help." + topic.names().getFirst() + ".details")) {
                tell(sender, "helpDetail", "text", line);
            }
            return;
        }
        tell(sender, "header");
        for (Sub sub : subs) {
            if (sub.listed() && mayUse(sender, sub) && (!sub.playerOnly() || sender instanceof Player)) {
                tellHelpEntry(sender, sub);
            }
        }
    }

    private void tellHelpEntry(CommandSender sender, Sub sub) {
        tell(sender, "helpLine", "command", sub.syntax(),
                "description", plugin.getPhrases().get("help." + sub.names().getFirst() + ".description"));
    }

    private void reload(CommandSender sender, String[] args) throws UserError {
        plugin.reload();
        tell(sender, "reloaded");
    }

    private void about(CommandSender sender, String[] args) {
        tell(sender, "header");
        tell(sender, "aboutVersion", "version", plugin.getDescription().getVersion());
        tell(sender, "aboutAuthor", "author", String.join(", ", plugin.getDescription().getAuthors()));
        tell(sender, "aboutHelp");
    }

    private void list(CommandSender sender, String[] args) {
        List<Mine> mines = plugin.getMines();
        if (mines.isEmpty()) {
            tell(sender, "mineListEmpty");
            return;
        }
        tell(sender, "mineList", "count", mines.size(), "mines", mines);
    }

    private void selectPoint(CommandSender sender, String[] args, Map<Player, Location> points, String phrase)
            throws UserError {
        Player player = (Player) sender;
        Location point;
        if (args.length == 0) {
            Block target = player.getTargetBlockExact(SELECT_RANGE);
            if (target == null) {
                throw new UserError("noTargetBlock");
            }
            point = target.getLocation();
        } else if (args[0].equalsIgnoreCase("-feet")) {
            point = player.getLocation();
        } else {
            throw new UserError.Usage();
        }
        points.put(player, point);
        tell(sender, phrase, "x", point.getBlockX(), "y", point.getBlockY(), "z", point.getBlockZ());
    }

    private Region selection(Player player) throws UserError {
        Region selected = plugin.hasWorldEdit() ? WorldEditHook.selection(player) : null;
        if (selected != null) {
            return selected;
        }
        Location first = firstPoints.get(player);
        Location second = secondPoints.get(player);
        if (first == null || second == null || first.getWorld() == null) {
            throw new UserError("noSelection");
        }
        if (!first.getWorld().equals(second.getWorld())) {
            throw new UserError("differentWorlds");
        }
        return Region.between(first.getWorld().getName(), first.toVector(), second.toVector());
    }

    private void create(CommandSender sender, String[] args) throws UserError {
        String name = String.join(" ", args);
        checkNewName(name, null);
        Region region = selection((Player) sender);
        Mine mine = new Mine(name, region);
        plugin.addMine(mine);
        save(mine);
        tell(sender, "mineCreated", "mine", mine);
    }

    /** @param renamed the mine that is getting this name, which may keep it in other capitals; null for a new mine */
    private void checkNewName(String name, Mine renamed) throws UserError {
        // Longer names may not fit in a file name, and the mine would be gone after a restart.
        if (name.length() > MAX_NAME_LENGTH) {
            throw new UserError("nameTooLong", "max", MAX_NAME_LENGTH);
        }
        Mine taken = plugin.findMine(name);
        boolean same = renamed != null && (taken == renamed || name.equalsIgnoreCase(renamed.getName()));
        if (!same && (taken != null || plugin.getStore().exists(name))) {
            throw new UserError("mineExists", "mine", name);
        }
    }

    private void rename(CommandSender sender, String[] args) throws UserError {
        // Both names can have spaces: the mine is the longest existing name the words start with.
        for (int words = args.length - 1; words >= 1; words--) {
            Mine mine = plugin.findMine(join(args, words));
            if (mine == null) {
                continue;
            }
            String name = String.join(" ", Arrays.copyOfRange(args, words, args.length));
            checkNewName(name, mine);
            // Only for showing the old name, with its colours.
            Mine old = new Mine(mine.getName(), mine.getRegion());
            if (!plugin.getStore().rename(mine, name)) {
                throw new UserError("saveFailed", "mine", mine);
            }
            tell(sender, "mineRenamed", "old", old, "mine", mine);
            return;
        }
        throw new UserError("unknownMine", "mine", join(args, args.length - 1));
    }

    private void redefine(CommandSender sender, String[] args) throws UserError {
        Mine mine = mine(args, 0);
        mine.setRegion(selection((Player) sender));
        mine.touch();
        save(mine);
        tell(sender, "mineRedefined", "mine", mine);
    }

    private void info(CommandSender sender, String[] args) throws UserError {
        Mine mine;
        if (args.length > 0) {
            mine = mine(args, 0);
        } else {
            mine = plugin.getMines().stream()
                    .filter(m -> sender instanceof Player player && m.contains(player)).findFirst()
                    .orElseThrow(() -> new UserError("notInsideAMine"));
        }
        tell(sender, "infoHeader", "mine", mine);
        Region area = mine.getRegion();
        tell(sender, "infoWorld", "world", area.world());
        tell(sender, "infoArea", "from", area.minX() + ", " + area.minY() + ", " + area.minZ(),
                "to", area.maxX() + ", " + area.maxY() + ", " + area.maxZ(), "blocks", area.volume());
        if (mine.getComposition().isEmpty()) {
            tell(sender, "infoNoBlocks");
        } else {
            tell(sender, "infoBlocks", "blocks", mine.getComposition().entrySet().stream()
                    .map(entry -> plugin.getPhrases().get("infoBlock",
                            "percent", entry.getValue() * 100, "block", Blocks.describe(entry.getKey())))
                    .collect(Collectors.joining(", ")));
        }
        if (mine.getSurface() != null) {
            tell(sender, "infoSurface", "block", Blocks.describe(mine.getSurface()));
        }
        if (mine.getResetPercent() > 0) {
            tell(sender, "infoResetPercent", "percent", mine.getResetPercent(),
                    "left", Math.round(mine.percentLeft() * 10) / 10.0);
        }
        if (mine.getResetDelay() == 0) {
            if (mine.getResetPercent() == 0) {
                tell(sender, "infoNoResets");
            }
        } else {
            tell(sender, "infoResets", "minutes", mine.getResetDelay(), "left", mine.getMinutesUntilReset());
        }
        if (!mine.getResetWarnings().isEmpty()) {
            tell(sender, "infoWarnings", "minutes", minuteList(mine.getResetWarnings()));
        }
        Mine.TeleportPoint exit = mine.getTeleportPoint();
        if (exit != null) {
            tell(sender, "infoExit", "world", exit.world(), "x", (int) Math.floor(exit.x()),
                    "y", (int) Math.floor(exit.y()), "z", (int) Math.floor(exit.z()));
        }
        String flags = Arrays.stream(MineFlag.values()).filter(mine::has).map(MineFlag::displayName)
                .collect(Collectors.joining(", "));
        if (!flags.isEmpty()) {
            tell(sender, "infoFlags", "flags", flags);
        }
    }

    private static String minuteList(List<Integer> minutes) {
        return minutes.stream().map(minute -> minute + "m").collect(Collectors.joining(", "));
    }

    private void setBlock(CommandSender sender, String[] args) throws UserError {
        Mine mine = mine(args, 2);
        BlockData block = Blocks.parse(args[args.length - 2]);
        double percentage = parsePercentage(args[args.length - 1]);
        mine.setBlock(block, percentage / 100);
        mine.touch();
        save(mine);
        double empty = mine.emptyFraction() * 100;
        // Below this it would be shown as 0% empty.
        tell(sender, empty < 0.00005 ? "blockSetFull" : "blockSet",
                "mine", mine, "percent", percentage, "block", Blocks.describe(block), "empty", empty);
    }

    private static double parsePercentage(String text) throws UserError {
        double percentage;
        try {
            percentage = Double.parseDouble(text.endsWith("%") ? text.substring(0, text.length() - 1) : text);
        } catch (NumberFormatException e) {
            throw new UserError("badPercentage");
        }
        // Written so that NaN is rejected as well.
        if (!(percentage > 0 && percentage <= 100)) {
            throw new UserError("badPercentage");
        }
        return percentage;
    }

    private void unsetBlock(CommandSender sender, String[] args) throws UserError {
        Mine mine = mine(args, 1);
        BlockData block = Blocks.parse(args[args.length - 1]);
        if (!mine.removeBlock(block)) {
            throw new UserError("blockNotInMine", "mine", mine, "block", Blocks.describe(block));
        }
        mine.touch();
        save(mine);
        tell(sender, "blockRemoved",
                "mine", mine, "block", Blocks.describe(block), "empty", mine.emptyFraction() * 100);
    }

    private void reset(CommandSender sender, String[] args) throws UserError {
        Mine mine = mine(args, 0);
        mine.requireWorld();
        if (!mine.has(MineFlag.SILENT)) {
            // Before the reset, so that players still in the mine count as nearby.
            plugin.broadcast(mine, plugin.getPhrases().get("announceReset", "mine", mine, "player", sender));
        }
        plugin.reset(mine);
        if (mine.has(MineFlag.SILENT)) {
            tell(sender, "silentReset", "mine", mine);
        }
    }

    private void resetAll(CommandSender sender, String[] args) {
        List<Mine> mines = plugin.getMines().stream().filter(mine -> mine.getWorld() != null).toList();
        List<Mine> announced = mines.stream().filter(mine -> !mine.has(MineFlag.SILENT)).toList();
        if (!announced.isEmpty()) {
            // Before the resets, so that players still in a mine count as nearby.
            plugin.broadcast(announced, plugin.getPhrases().get("announceResetAll", "player", sender));
        }
        mines.forEach(plugin::reset);
        tell(sender, "resetAll", "count", mines.size());
    }

    private void flag(CommandSender sender, String[] args) throws UserError {
        Mine mine = mine(args, 2);
        String name = args[args.length - 2];
        String value = args[args.length - 1];
        MineFlag onOrOff = MineFlag.find(name);
        if (onOrOff != null) {
            mine.set(onOrOff, parseBoolean(value));
            tell(sender, mine.has(onOrOff) ? "flagOn" : "flagOff", "mine", mine, "flag", onOrOff.displayName());
        } else {
            setValueFlag(sender, mine, name, value);
        }
        mine.touch();
        save(mine);
    }

    /** The flags that have a value of their own kind, each with its own messages. */
    private void setValueFlag(CommandSender sender, Mine mine, String name, String value) throws UserError {
        switch (name.toLowerCase(Locale.ROOT)) {
            case "resetdelay", "resetevery" -> {
                int delay = parseMinutes(value, "badResetDelay");
                mine.setResetDelay(delay);
                tell(sender, delay == 0 ? "resetDelayCleared" : "resetDelaySet", "mine", mine, "minutes", delay);
            }
            case "resetpercent" -> {
                int percent = parseResetPercent(value);
                mine.setResetPercent(percent);
                tell(sender, percent == 0 ? "resetPercentCleared" : "resetPercentSet", "mine", mine, "percent", percent);
            }
            case "resetwarnings", "resetwarning" -> {
                List<Integer> warnings = parseWarnings(value, mine.getResetDelay());
                mine.setResetWarnings(warnings);
                tell(sender, warnings.isEmpty() ? "warningsCleared" : "warningsSet",
                        "mine", mine, "minutes", minuteList(warnings));
            }
            case "surface" -> {
                BlockData surface = Blocks.parse(value);
                boolean clear = surface.getMaterial().isAir();
                mine.setSurface(clear ? null : surface);
                tell(sender, clear ? "surfaceCleared" : "surfaceSet",
                        "mine", mine, "block", Blocks.describe(surface));
            }
            default -> throw new UserError("unknownFlag", "flag", name);
        }
    }

    private static int parseResetPercent(String text) throws UserError {
        try {
            int percent = Integer.parseInt(text.endsWith("%") ? text.substring(0, text.length() - 1) : text);
            if (percent >= 0 && percent < 100) {
                return percent;
            }
        } catch (NumberFormatException e) {
            // Reported below.
        }
        throw new UserError("badResetPercent");
    }

    private static int parseMinutes(String text, String errorPhrase) throws UserError {
        try {
            int minutes = Integer.parseInt(text.trim());
            if (minutes >= 0) {
                return minutes;
            }
        } catch (NumberFormatException e) {
            // Reported below.
        }
        throw new UserError(errorPhrase);
    }

    private static List<Integer> parseWarnings(String text, int resetDelay) throws UserError {
        List<Integer> warnings = new ArrayList<>();
        if (text.equals("0")) {
            return warnings;
        }
        if (resetDelay == 0) {
            throw new UserError("warningsNeedDelay");
        }
        for (String part : text.split(",")) {
            int warning = parseMinutes(part, "badWarnings");
            if (warning == 0 || warning >= resetDelay) {
                throw new UserError("badWarnings");
            }
            warnings.add(warning);
        }
        return warnings;
    }

    private static boolean parseBoolean(String text) throws UserError {
        return switch (text.toLowerCase(Locale.ROOT)) {
            case "true", "yes", "enabled" -> true;
            case "false", "no", "disabled" -> false;
            default -> throw new UserError("badBoolean");
        };
    }

    private void delete(CommandSender sender, String[] args) throws UserError {
        Mine mine = mine(args, 0);
        plugin.removeMine(mine);
        plugin.getStore().delete(mine);
        tell(sender, "mineDeleted", "mine", mine);
    }

    private void reschedule(CommandSender sender, String[] args) throws UserError {
        List<Mine> unsaved = new ArrayList<>();
        for (Mine mine : plugin.getMines()) {
            mine.restartCountdown();
            if (!plugin.getStore().save(mine)) {
                unsaved.add(mine);
            }
        }
        tell(sender, "rescheduled");
        if (!unsaved.isEmpty()) {
            throw new UserError("saveFailed", "mine", unsaved);
        }
    }

    private void teleport(CommandSender sender, String[] args) throws UserError {
        Mine mine = mine(args, 0);
        mine.requireWorld();
        ((Player) sender).teleport(mine.topCenter());
    }

    private void setTeleport(CommandSender sender, String[] args) throws UserError {
        Mine mine = mine(args, 0);
        mine.setTeleportPoint(Mine.TeleportPoint.of(((Player) sender).getLocation()));
        save(mine);
        tell(sender, "exitPointSet", "mine", mine);
    }

    private void removeTeleport(CommandSender sender, String[] args) throws UserError {
        Mine mine = mine(args, 0);
        mine.setTeleportPoint(null);
        save(mine);
        tell(sender, "exitPointRemoved", "mine", mine);
    }

    /** Finds the mine named by all arguments except the last few. */
    private Mine mine(String[] args, int trailing) throws UserError {
        String name = join(args, args.length - trailing);
        Mine mine = plugin.findMine(name);
        if (mine == null) {
            throw new UserError("unknownMine", "mine", name);
        }
        return mine;
    }

    private static String join(String[] args, int count) {
        return Arrays.stream(args).limit(count).collect(Collectors.joining(" "));
    }

    // --- Tab completion

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String label, String[] input) {
        String typing = input[input.length - 1].toLowerCase(Locale.ROOT);
        return suggestions(sender, input)
                .filter(option -> {
                    String text = option.toLowerCase(Locale.ROOT);
                    // Like vanilla, offer minecraft:stone when "sto" is typed.
                    return text.startsWith(typing) || text.startsWith("minecraft:" + typing);
                })
                .toList();
    }

    private Stream<String> suggestions(CommandSender sender, String[] input) {
        if (input.length == 1) {
            return subNames(sender);
        }
        Sub sub = findSub(input[0]);
        if (sub == null || !mayUse(sender, sub)) {
            return Stream.empty();
        }
        return sub.completer().options(sender, Arrays.copyOfRange(input, 1, input.length - 1));
    }

    private Stream<String> subNames(CommandSender sender) {
        return subs.stream().filter(sub -> mayUse(sender, sub)).map(sub -> sub.names().getFirst());
    }

    /** Mine names can have spaces; this offers what is left of those matching the words typed so far. */
    private Stream<String> remainingNames(String[] before) {
        String typed = before.length == 0 ? "" : join(before, before.length) + " ";
        return plugin.getMines().stream().map(Mine::getName)
                .filter(name -> name.regionMatches(true, 0, typed, 0, typed.length()))
                .map(name -> name.substring(typed.length()));
    }

    /** Offers the rest of a mine's name, and once the words typed so far name a mine, also what comes after it. */
    private Completer mineThen(Function<Mine, Stream<String>> next) {
        return (sender, before) -> {
            Mine mine = plugin.findMine(join(before, before.length));
            return Stream.concat(remainingNames(before), mine == null ? Stream.empty() : next.apply(mine));
        };
    }

    /** What can follow the mine in /mine flag: a flag, or after a flag its values. */
    private Stream<String> flagOptions(String[] before) {
        if (plugin.findMine(join(before, before.length)) != null) {
            return FLAGS.stream();
        }
        if (before.length > 1 && plugin.findMine(join(before, before.length - 1)) != null) {
            String flag = before[before.length - 1];
            if (flag.equalsIgnoreCase("surface")) {
                return BLOCK_NAMES.stream();
            }
            if (MineFlag.find(flag) != null) {
                return Stream.of("true", "false");
            }
        }
        return Stream.empty();
    }
}
