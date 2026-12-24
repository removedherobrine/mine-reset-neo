// Copyright 2026 removedherobrine. Based on MineResetLite, see NOTICE.
// SPDX-License-Identifier: Apache-2.0

package io.github.removedherobrine.mineresetneo;

import org.bukkit.ChatColor;
import org.bukkit.command.BlockCommandSender;
import org.bukkit.command.CommandSender;
import org.bukkit.command.ConsoleCommandSender;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.IOException;
import java.io.InputStream;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Collection;
import java.util.List;
import java.util.logging.Level;
import java.util.logging.Logger;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/** User-visible messages, from the server's messages.yml. */
final class Phrases {
    private static final Pattern COLOUR_CODE = Pattern.compile("&([&0-9a-fk-orxA-FK-ORX])");
    private static final Pattern PLACEHOLDER = Pattern.compile("\\{(\\w+)}");

    private final YamlConfiguration messages;

    private Phrases(YamlConfiguration messages) {
        this.messages = messages;
    }

    /** Like {@link #read}, but uses the default messages if the file has a mistake. */
    static Phrases load(Path file, Logger logger) {
        try {
            return read(file);
        } catch (IOException | InvalidConfigurationException e) {
            logger.log(Level.SEVERE, "Could not use " + file + ", using the default messages", e);
        }
        try {
            return new Phrases(parse(defaults()));
        } catch (InvalidConfigurationException e) {
            throw new IllegalStateException("Broken plugin jar", e);
        }
    }

    /** Reads the messages file, or creates it if it doesn't exist yet. */
    static Phrases read(Path file) throws IOException, InvalidConfigurationException {
        YamlConfiguration messages = parse(defaults());
        if (Files.exists(file)) {
            YamlConfiguration custom = parse(Files.readString(file));
            if (addMissing(messages, custom)) {
                Files.writeString(file, custom.saveToString());
            }
            messages = custom;
        } else {
            Files.writeString(file, defaults());
        }
        return new Phrases(messages);
    }

    /** Adds messages that were deleted, or are new in this version of the plugin. */
    private static boolean addMissing(YamlConfiguration defaults, YamlConfiguration custom) {
        boolean added = false;
        for (String key : defaults.getKeys(true)) {
            if (!defaults.isConfigurationSection(key) && !custom.contains(key)) {
                custom.set(key, defaults.get(key));
                added = true;
            }
        }
        return added;
    }

    private static YamlConfiguration parse(String yaml) throws InvalidConfigurationException {
        YamlConfiguration config = new YamlConfiguration();
        config.options().width(Integer.MAX_VALUE);
        config.loadFromString(yaml);
        return config;
    }

    private static String defaults() {
        try (InputStream in = Phrases.class.getResourceAsStream("/messages.yml")) {
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new IllegalStateException("Broken plugin jar", e);
        }
    }

    /**
     * Formats a message.
     *
     * @param args placeholder names, each followed by its value
     * @return the text, empty if the server turned this message off
     */
    String get(String key, Object... args) {
        if (args.length % 2 != 0) {
            throw new IllegalArgumentException("Message " + key + " got a placeholder name without a value");
        }
        // Colours are applied before the values go in, so an & in something a player typed stays an &.
        String text = colored(raw(key));
        return PLACEHOLDER.matcher(text).replaceAll(match -> {
            for (int i = 0; i + 1 < args.length; i += 2) {
                if (args[i].equals(match.group(1))) {
                    String colours = ChatColor.getLastColors(text.substring(0, match.start()));
                    return Matcher.quoteReplacement(display(args[i + 1], colours.isEmpty() ? "§r" : colours));
                }
            }
            return Matcher.quoteReplacement(match.group(1).equals("prefix") ? colored(raw("prefix")) : match.group());
        });
    }

    /** Turns colour codes like &6 into colours, and && into a normal &. Any other & is left alone. */
    static String colored(String text) {
        return COLOUR_CODE.matcher(text).replaceAll(match -> match.group(1).equals("&") ? "&" : "§" + match.group(1));
    }

    /** Sends a message, unless the server turned it off. */
    void send(CommandSender to, String key, Object... args) {
        String text = get(key, args);
        if (!text.isEmpty()) {
            to.sendMessage(text);
        }
    }

    private String raw(String key) {
        return messages.getString(key, key);
    }

    /** The lines of a list message, with colours. */
    List<String> list(String key) {
        return messages.getStringList(key).stream().map(Phrases::colored).toList();
    }

    /** @param colours the colours of the message at this point, to return to after a coloured mine name */
    private String display(Object o, String colours) {
        if (o instanceof Mine mine) {
            String name = colored(mine.getName());
            return name.equals(mine.getName()) ? name : name + colours;
        }
        if (o instanceof Collection<?> items) {
            return items.stream().map(item -> display(item, colours)).collect(Collectors.joining(", "));
        }
        if (o instanceof ConsoleCommandSender) {
            return colored(raw("console"));
        }
        if (o instanceof BlockCommandSender block) {
            return block.getBlock().getType().getKey().getKey();
        }
        if (o instanceof CommandSender sender) {
            return sender.getName();
        }
        if (o instanceof Double number) {
            BigDecimal rounded = BigDecimal.valueOf(number).setScale(4, RoundingMode.HALF_UP);
            return rounded.signum() == 0 ? "0" : rounded.stripTrailingZeros().toPlainString();
        }
        return String.valueOf(o);
    }
}
