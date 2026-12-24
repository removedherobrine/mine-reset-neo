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
import java.util.stream.Collectors;
import java.util.stream.Stream;

/** The /mrn command and its subcommands. */
final class MineCommand implements TabExecutor {
    private static final int ANY = Integer.MAX_VALUE;
    private static final int SELECT_RANGE = 100;
    private static final int MAX_NAME_LENGTH = 32;
    private static final List<String> FLAGS =
            List.of("resetDelay", "resetWarnings", "resetPercent", "surface", "fillOnlyAir", "silent", "keepLadders", "autoPickup");
    private static final List<String> BLOCK_NAMES = Arrays.stream(Material.values())
            .filter(material -> !material.isLegacy() && material.isBlock())
            .map(material -> material.getKey().toString())
            .toList();

    @FunctionalInterface
    private interface Handler {
        void run(CommandSender sender, String[] args) throws UserError;
    }

    /** @param permissions any one of these is enough; none means everyone may use it */
    private record Sub(List<String> names, String usage, List<String> permissions,
                       int min, int max, boolean playerOnly, Handler handler) {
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
        List<String> select = List.of("mine.create", "mine.redefine");
        // In the order help lists them. The descriptions are in messages.yml.
        this.subs = List.of(
                new Sub(List.of("list", "l"), "", List.of("mine.list"), 0, 0, false, this::list),
                new Sub(List.of("info", "i"), "[mine]", List.of("mine.info"), 0, ANY, false, this::info),
                new Sub(List.of("pos1", "p1"), "[-feet]", select, 0, 1, true,
                        (s, a) -> selectPoint(s, a, firstPoints, "firstCornerSet")),
                new Sub(List.of("pos2", "p2"), "[-feet]", select, 0, 1, true,
                        (s, a) -> selectPoint(s, a, secondPoints, "secondCornerSet")),
                new Sub(List.of("create", "save"), "<mine>", List.of("mine.create"), 1, ANY, true, this::create),
                new Sub(List.of("redefine", "define"), "<mine>",
                        List.of("mine.redefine"), 1, ANY, true, this::redefine),
                new Sub(List.of("set", "add"), "<mine> <block> <%>",
                        List.of("mine.composition"), 3, ANY, false, this::setBlock),
                new Sub(List.of("unset", "remove", "-"), "<mine> <block>",
                        List.of("mine.composition"), 2, ANY, false, this::unsetBlock),
                new Sub(List.of("reset", "r"), "<mine>", List.of("mine.reset"), 1, ANY, false, this::reset),
                new Sub(List.of("resetall"), "", List.of("mine.reset"), 0, 0, false, this::resetAll),
                new Sub(List.of("flag", "f"), "<mine> <flag> <value>", List.of("mine.flag"), 3, ANY, false, this::flag),
                new Sub(List.of("reschedule"), "", List.of("mine.flag"), 0, 0, false, this::reschedule),
                new Sub(List.of("tp", "teleport"), "<mine>", List.of("mine.tp"), 1, ANY, true, this::teleport),
                new Sub(List.of("settp", "stp"), "<mine>", List.of("mine.settp"), 1, ANY, true, this::setTeleport),
                new Sub(List.of("removetp", "rtp"), "<mine>",
                        List.of("mine.removetp"), 1, ANY, false, this::removeTeleport),
                new Sub(List.of("rename"), "<mine> <new name>", List.of("mine.rename"), 2, ANY, false, this::rename),
                new Sub(List.of("delete"), "<mine>", List.of("mine.delete"), 1, ANY, false, this::delete),
                new Sub(List.of("reload"), "", List.of("reload"), 0, 0, false, this::reload),
                new Sub(List.of("about"), "", List.of(), 0, 0, false, this::about),
                new Sub(List.of("help", "?"), "[command]", List.of(), 0, ANY, false, this::help));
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
            } catch (UserError e) {
                if (e.phraseKey().equals("usage")) {
                    tellUsage(sender, sub);
                } else {
                    tell(sender, e.phraseKey(), e.args());
                }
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
            if (mayUse(sender, sub) && (!sub.playerOnly() || sender instanceof Player)
                    && !sub.names().contains("about")) {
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
            throw new UserError("usage");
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
        plugin.getMines().add(mine);
        plugin.getStore().save(mine);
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
            plugin.getStore().delete(mine);
            mine.setName(name);
            plugin.getStore().save(mine);
            tell(sender, "mineRenamed", "old", old, "mine", mine);
            return;
        }
        throw new UserError("unknownMine", "mine", join(args, args.length - 1));
    }

    private void redefine(CommandSender sender, String[] args) throws UserError {
        Mine mine = mine(args, 0);
        mine.setRegion(selection((Player) sender));
        mine.touch();
        plugin.getStore().save(mine);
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
        List<String> flags = new ArrayList<>();
        if (mine.isFillMode()) {
            flags.add("fillOnlyAir");
        }
        if (mine.isSilent()) {
            flags.add("silent");
        }
        if (mine.isIgnoreLadders()) {
            flags.add("keepLadders");
        }
        if (mine.isAutoPickup()) {
            flags.add("autoPickup");
        }
        if (!flags.isEmpty()) {
            tell(sender, "infoFlags", "flags", String.join(", ", flags));
        }
    }

    private static String minuteList(List<Integer> minutes) {
        return minutes.stream().map(minute -> minute + "m").collect(Collectors.joining(", "));
    }

    private void setBlock(CommandSender sender, String[] args) throws UserError {
        Mine mine = mine(args, 2);
        BlockData block = Blocks.parse(args[args.length - 2]);
        double percentage = parsePercentage(args[args.length - 1]);
        double others = mine.getCompositionTotal() - mine.getComposition().getOrDefault(block, 0.0);
        if (others + percentage / 100 > 1 + Mine.EPSILON) {
            throw new UserError("over100Percent", "left", (1 - others) * 100);
        }
        mine.getComposition().put(block, percentage / 100);
        mine.touch();
        plugin.getStore().save(mine);
        double empty = percentEmpty(mine);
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

    private static double percentEmpty(Mine mine) {
        return (1 - mine.getCompositionTotal()) * 100;
    }

    private void unsetBlock(CommandSender sender, String[] args) throws UserError {
        Mine mine = mine(args, 1);
        BlockData block = Blocks.parse(args[args.length - 1]);
        if (mine.getComposition().remove(block) == null) {
            throw new UserError("blockNotInMine", "mine", mine, "block", Blocks.describe(block));
        }
        mine.touch();
        plugin.getStore().save(mine);
        tell(sender, "blockRemoved",
                "mine", mine, "block", Blocks.describe(block), "empty", percentEmpty(mine));
    }

    private void reset(CommandSender sender, String[] args) throws UserError {
        Mine mine = mine(args, 0);
        if (mine.getWorld() == null) {
            throw new UserError("worldNotLoaded", "world", mine.getRegion().world());
        }
        if (!mine.isSilent()) {
            // Before the reset, so that players still in the mine count as nearby.
            plugin.broadcast(mine, plugin.getPhrases().get("announceReset", "mine", mine, "player", sender));
        }
        plugin.reset(mine);
        if (mine.isSilent()) {
            tell(sender, "silentReset", "mine", mine);
        }
    }

    private void resetAll(CommandSender sender, String[] args) {
        List<Mine> mines = plugin.getMines().stream().filter(mine -> mine.getWorld() != null).toList();
        List<Mine> announced = mines.stream().filter(mine -> !mine.isSilent()).toList();
        if (!announced.isEmpty()) {
            // Before the resets, so that players still in a mine count as nearby.
            plugin.broadcast(announced, plugin.getPhrases().get("announceResetAll", "player", sender));
        }
        mines.forEach(plugin::reset);
        tell(sender, "resetAll", "count", mines.size());
    }

    private void flag(CommandSender sender, String[] args) throws UserError {
        Mine mine = mine(args, 2);
        String value = args[args.length - 1];
        switch (args[args.length - 2].toLowerCase(Locale.ROOT)) {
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
            case "fillonlyair", "fillmode", "fill" -> {
                mine.setFillMode(parseBoolean(value));
                tellFlag(sender, mine, "fillOnlyAir", mine.isFillMode());
            }
            case "issilent", "silent", "silence" -> {
                mine.setSilent(parseBoolean(value));
                tellFlag(sender, mine, "silent", mine.isSilent());
            }
            case "keepladders", "ignoreladders", "ladders", "ladder" -> {
                mine.setIgnoreLadders(parseBoolean(value));
                tellFlag(sender, mine, "keepLadders", mine.isIgnoreLadders());
            }
            case "autopickup" -> {
                mine.setAutoPickup(parseBoolean(value));
                tellFlag(sender, mine, "autoPickup", mine.isAutoPickup());
            }
            default -> throw new UserError("unknownFlag", "flag", args[args.length - 2]);
        }
        mine.touch();
        plugin.getStore().save(mine);
    }

    private void tellFlag(CommandSender sender, Mine mine, String flag, boolean on) {
        tell(sender, on ? "flagOn" : "flagOff", "mine", mine, "flag", flag);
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
        plugin.getMines().remove(mine);
        plugin.cancelReset(mine);
        plugin.getStore().delete(mine);
        tell(sender, "mineDeleted", "mine", mine);
    }

    private void reschedule(CommandSender sender, String[] args) {
        for (Mine mine : plugin.getMines()) {
            mine.setResetDelay(mine.getResetDelay());
            plugin.getStore().save(mine);
        }
        tell(sender, "rescheduled");
    }

    private void teleport(CommandSender sender, String[] args) throws UserError {
        Mine mine = mine(args, 0);
        if (mine.getWorld() == null) {
            throw new UserError("worldNotLoaded", "world", mine.getRegion().world());
        }
        ((Player) sender).teleport(mine.topCenter());
    }

    private void setTeleport(CommandSender sender, String[] args) throws UserError {
        Mine mine = mine(args, 0);
        mine.setTeleportPoint(Mine.TeleportPoint.of(((Player) sender).getLocation()));
        plugin.getStore().save(mine);
        tell(sender, "exitPointSet", "mine", mine);
    }

    private void removeTeleport(CommandSender sender, String[] args) throws UserError {
        Mine mine = mine(args, 0);
        mine.setTeleportPoint(null);
        plugin.getStore().save(mine);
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
            return subs.stream().filter(sub -> mayUse(sender, sub)).map(sub -> sub.names().getFirst());
        }
        Sub sub = findSub(input[0]);
        if (sub == null || !mayUse(sender, sub)) {
            return Stream.empty();
        }
        String name = sub.names().getFirst();
        String[] before = Arrays.copyOfRange(input, 1, input.length - 1);
        switch (name) {
            case "help":
                return before.length > 0 ? Stream.empty() : subs.stream()
                        .filter(other -> mayUse(sender, other)).map(other -> other.names().getFirst());
            case "pos1", "pos2":
                return Stream.of("-feet");
            case "about", "list", "reschedule", "resetall", "create":
                return Stream.empty();
            default:
                return Stream.concat(remainingNames(before), values(name, before));
        }
    }

    /** Mine names can have spaces; this offers what is left of those matching the words typed so far. */
    private Stream<String> remainingNames(String[] before) {
        String typed = before.length == 0 ? "" : join(before, before.length) + " ";
        return plugin.getMines().stream().map(Mine::getName)
                .filter(name -> name.regionMatches(true, 0, typed, 0, typed.length()))
                .map(name -> name.substring(typed.length()));
    }

    private Stream<String> values(String sub, String[] before) {
        Mine mine = plugin.findMine(join(before, before.length));
        if (mine != null) {
            return switch (sub) {
                case "set" -> BLOCK_NAMES.stream();
                case "unset" -> mine.getComposition().keySet().stream().map(Blocks::describe);
                case "flag" -> FLAGS.stream();
                default -> Stream.empty();
            };
        }
        if (sub.equals("flag") && before.length > 1 && plugin.findMine(join(before, before.length - 1)) != null) {
            return switch (before[before.length - 1].toLowerCase(Locale.ROOT)) {
                case "surface" -> BLOCK_NAMES.stream();
                case "fillonlyair", "silent", "keepladders", "autopickup", "fillmode", "issilent", "ignoreladders" ->
                        Stream.of("true", "false");
                default -> Stream.empty();
            };
        }
        return Stream.empty();
    }
}
