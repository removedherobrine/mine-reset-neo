// Copyright 2026 removedherobrine. Based on MineResetLite, see NOTICE.
// SPDX-License-Identifier: Apache-2.0

package io.github.removedherobrine.mineresetneo;

import java.util.List;

/** The settings of a mine that are on or off, in the order they are listed and saved. */
enum MineFlag {
    FILL_ONLY_AIR("fillOnlyAir", "fillMode", "fill"),
    SILENT("silent", "isSilent", "silence"),
    KEEP_LADDERS("keepLadders", "ignoreLadders", "ladders", "ladder"),
    AUTO_PICKUP("autoPickup", null);

    private final String name;
    private final String oldName;
    private final List<String> otherNames;

    /**
     * @param name as shown, typed and saved
     * @param oldName what it was called before the flags were renamed, in commands and in mine files; null if nothing
     * @param otherNames more names that /mine flag accepts
     */
    MineFlag(String name, String oldName, String... otherNames) {
        this.name = name;
        this.oldName = oldName;
        this.otherNames = List.of(otherNames);
    }

    String displayName() {
        return name;
    }

    /** The key in mine files written before the flags were renamed, or null. */
    String oldName() {
        return oldName;
    }

    /** Finds the flag by any of its names, ignoring case. Null if there is none. */
    static MineFlag find(String typed) {
        for (MineFlag flag : values()) {
            if (flag.name.equalsIgnoreCase(typed) || typed.equalsIgnoreCase(flag.oldName)
                    || flag.otherNames.stream().anyMatch(typed::equalsIgnoreCase)) {
                return flag;
            }
        }
        return null;
    }
}
