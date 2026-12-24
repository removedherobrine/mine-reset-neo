// Copyright 2026 removedherobrine. Based on MineResetLite, see NOTICE.
// SPDX-License-Identifier: Apache-2.0

package io.github.removedherobrine.mineresetneo;

import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.block.data.BlockData;
import org.bukkit.block.data.type.Leaves;

import java.util.Locale;

/** Converts between block names, as typed or stored, and block data. */
final class Blocks {
    private Blocks() {
    }

    /** Parses a current block id, optionally with states: "minecraft:oak_planks", "minecraft:oak_log[axis=x]". */
    static BlockData parse(String input) throws UserError {
        String text = input.toLowerCase(Locale.ROOT);
        Material material = Material.matchMaterial(text);
        if (material != null && !material.isBlock()) {
            throw new UserError("notABlock", "block", input);
        }
        BlockData data = modern(text);
        if (data == null) {
            throw new UserError("unknownBlock", "block", input);
        }
        // Leaves placed without a nearby log would otherwise decay right after a reset.
        if (data instanceof Leaves leaves && !text.contains("persistent=")) {
            leaves.setPersistent(true);
        }
        return data;
    }

    private static BlockData modern(String text) {
        try {
            return Bukkit.createBlockData(text);
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    /** The full id, with states only if they matter. {@link #parse} turns it back into the same block data. */
    static String describe(BlockData data) {
        String id = data.getMaterial().getKey().toString();
        try {
            if (parse(id).equals(data)) {
                return id;
            }
        } catch (UserError e) {
            // Fall through to the full form.
        }
        return data.getAsString(false);
    }
}
