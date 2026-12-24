// Copyright 2026 removedherobrine. Based on MineResetLite, see NOTICE.
// SPDX-License-Identifier: Apache-2.0

package io.github.removedherobrine.mineresetneo;

import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.command.PluginCommand;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitTask;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.logging.Level;

public class MineResetNeo extends JavaPlugin {
    private static final long TICKS_PER_MINUTE = 20L * 60;

    private final List<Mine> mines = new ArrayList<>();
    private MineStore store;
    private Phrases phrases;

    // With spread-resets, resets and block counts together get this much of each 50 ms tick, but every tick at least
    // MIN_BLOCKS_PER_TICK blocks. So small mines fill at once, and big ones can't stall the server.
    static final int MIN_BLOCKS_PER_TICK = 4096;
    long resetNanosPerTick = 10_000_000;
    /** Jobs started less than this after the last tick's work began are in that same tick. */
    private static final long SAME_TICK_NANOS = 40_000_000;
    private final Map<Mine, Mine.Job> unfinishedJobs = new LinkedHashMap<>();
    private BukkitTask jobTask;
    /** Mines about to reset because of their resetPercent. */
    private final Set<Mine> minedOut = new HashSet<>();
    private long jobDeadline;

    @Override
    public void onEnable() {
        Path folder = getDataFolder().toPath();
        Path mineFolder = folder.resolve("mines");
        store = new MineStore(mineFolder, getLogger());

        try {
            Files.createDirectories(mineFolder);
        } catch (IOException e) {
            getLogger().log(Level.SEVERE, "Could not set up the plugin folder", e);
            getServer().getPluginManager().disablePlugin(this);
            return;
        }
        saveDefaultConfig();
        phrases = Phrases.load(folder.resolve("messages.yml"), getLogger());

        mines.addAll(store.loadAll());

        PluginCommand command = getCommand("mineresetneo");
        MineCommand executor = new MineCommand(this);
        command.setExecutor(executor);
        command.setTabCompleter(executor);
        getServer().getPluginManager().registerEvents(new AutoPickupListener(this), this);
        getServer().getPluginManager().registerEvents(new MineChangeListener(this), this);
        getServer().getScheduler().runTaskTimer(this, this::tickMinute, TICKS_PER_MINUTE, TICKS_PER_MINUTE);
    }

    /** Reads config.yml and messages.yml again. Changes nothing if either has a mistake. */
    void reload() throws UserError {
        saveDefaultConfig();
        Path folder = getDataFolder().toPath();
        String file = "config.yml";
        try {
            new YamlConfiguration().load(folder.resolve(file).toFile());
            file = "messages.yml";
            phrases = Phrases.read(folder.resolve(file));
        } catch (IOException | InvalidConfigurationException e) {
            getLogger().severe("Could not reload " + file + ": " + e.getMessage());
            throw new UserError("reloadFailed", "file", file);
        }
        reloadConfig();
    }

    @Override
    public void onDisable() {
        // Don't leave mines half full.
        unfinishedJobs.values().stream().filter(Mine.Job::mustFinish).forEach(Mine.Job::runToEnd);
        unfinishedJobs.clear();
        // Everything else is saved when it changes; this keeps the countdowns.
        mines.forEach(store::save);
    }

    /** Refills a mine, over several ticks if it is big and spread-resets is on. Does nothing if its world isn't loaded. */
    void reset(Mine mine) {
        Mine.Reset reset = mine.startReset();
        if (reset != null) {
            // This reset replaces whatever is still going on in the mine.
            unfinishedJobs.remove(mine);
            start(mine, reset);
        }
    }

    /** Does a part of a job now, and the rest over the next ticks. */
    private void start(Mine mine, Mine.Job job) {
        if (!getConfig().getBoolean("spread-resets")) {
            job.runToEnd();
            job.afterwards();
            return;
        }
        long now = System.nanoTime();
        // Jobs started in the same tick, as /mrn resetall does, share one tick's time.
        if (now - jobDeadline > SAME_TICK_NANOS) {
            jobDeadline = now + resetNanosPerTick;
        }
        if (job.step(jobDeadline, MIN_BLOCKS_PER_TICK)) {
            job.afterwards();
        } else {
            unfinishedJobs.put(mine, job);
            if (jobTask == null) {
                jobTask = getServer().getScheduler().runTaskTimer(this, this::continueJobs, 1, 1);
            }
        }
    }


    private void continueJobs() {
        jobDeadline = System.nanoTime() + resetNanosPerTick;
        int atLeast = MIN_BLOCKS_PER_TICK;
        for (Iterator<Map.Entry<Mine, Mine.Job>> jobs = unfinishedJobs.entrySet().iterator(); jobs.hasNext(); ) {
            Map.Entry<Mine, Mine.Job> job = jobs.next();
            if (job.getValue().step(jobDeadline, atLeast)) {
                jobs.remove();
                job.getValue().afterwards();
            }
            atLeast = 0;
            if (System.nanoTime() - jobDeadline >= 0) {
                break;
            }
        }
        if (unfinishedJobs.isEmpty()) {
            jobTask.cancel();
            jobTask = null;
        }
    }

    private void autoReset(Mine mine) {
        if (!mine.has(MineFlag.SILENT)) {
            broadcast(mine, phrases.get("announceAutoReset", "mine", mine));
        }
        reset(mine);
        mine.restartCountdown();
    }

    /** Resets a mine that has its resetPercent or less left. Call after blocks were mined in it. */
    void resetIfMinedOut(Mine mine) {
        if (mine.getResetPercent() == 0 || mine.percentLeft() > mine.getResetPercent() || !minedOut.add(mine)) {
            return;
        }
        // A tick later, when the server is done with the block that is being mined right now.
        getServer().getScheduler().runTask(this, () -> {
            minedOut.remove(mine);
            if (mines.contains(mine) && mine.percentLeft() <= mine.getResetPercent()) {
                autoReset(mine);
            }
        });
    }

    private void tickMinute() {
        for (Mine mine : mines) {
            if (mine.getWorld() == null) {
                continue;
            }
            if (mine.getResetDelay() > 0) {
                tickCountdown(mine);
            }
            // Blocks can go without the plugin noticing, such as with WorldEdit, so count what is really there.
            // Not while the mine is filling, and not in unloaded chunks, where nobody can be mining.
            if (mine.getResetPercent() > 0 && !unfinishedJobs.containsKey(mine) && mine.isLoaded()) {
                start(mine, mine.startCount(() -> resetIfMinedOut(mine)));
            }
        }
    }

    private void tickCountdown(Mine mine) {
        int left = mine.getMinutesUntilReset() - 1;
        mine.setMinutesUntilReset(left);
        if (!mine.isTouched() && getConfig().getBoolean("skip-untouched-resets")) {
            // Nothing to refill, so no warnings and no reset; only the countdown goes on.
            if (left <= 0) {
                mine.restartCountdown();
            }
        } else if (left <= 0) {
            autoReset(mine);
        } else if (!mine.has(MineFlag.SILENT) && mine.getResetWarnings().contains(left)) {
            broadcast(mine, phrases.get("announceWarning", "mine", mine, "minutes", left));
        }
    }

    void broadcast(Mine mine, String message) {
        broadcast(List.of(mine), message);
    }

    /** Tells everyone, or with broadcast-nearby-only the players inside one of these mines. */
    void broadcast(Collection<Mine> about, String message) {
        if (message.isEmpty()) {
            return; // Turned off in messages.yml.
        }
        boolean nearbyOnly = getConfig().getBoolean("broadcast-nearby-only");
        Collection<? extends Player> players = Bukkit.getOnlinePlayers();
        for (Player player : players) {
            if (!nearbyOnly || about.stream().anyMatch(mine -> mine.contains(player))) {
                player.sendMessage(message);
            }
        }
        if (getConfig().getBoolean("consoleLogMineReset")) {
            Bukkit.getConsoleSender().sendMessage(message);
        }
    }

    /** Finds a mine by its full name, with or without its colour codes, ignoring case. Null if there is none. */
    Mine findMine(String name) {
        for (Mine mine : mines) {
            if (mine.getName().equalsIgnoreCase(name)) {
                return mine;
            }
        }
        for (Mine mine : mines) {
            if (ChatColor.stripColor(Phrases.colored(mine.getName())).equalsIgnoreCase(name)) {
                return mine;
            }
        }
        return null;
    }

    /** All mines, read-only: see {@link #addMine} and {@link #removeMine}. */
    List<Mine> getMines() {
        return Collections.unmodifiableList(mines);
    }

    /** Adds a mine to the server. Saving it is up to the caller. */
    void addMine(Mine mine) {
        mines.add(mine);
    }

    /** Takes a mine off the server and stops what is going on in it. Its file is left alone. */
    void removeMine(Mine mine) {
        mines.remove(mine);
        unfinishedJobs.remove(mine);
    }

    MineStore getStore() {
        return store;
    }

    Phrases getPhrases() {
        return phrases;
    }

    boolean hasWorldEdit() {
        return getServer().getPluginManager().isPluginEnabled("WorldEdit")
                || getServer().getPluginManager().isPluginEnabled("FastAsyncWorldEdit");
    }
}
