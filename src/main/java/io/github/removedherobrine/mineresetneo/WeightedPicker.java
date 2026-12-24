// Copyright 2026 removedherobrine. Based on MineResetLite, see NOTICE.
// SPDX-License-Identifier: Apache-2.0

package io.github.removedherobrine.mineresetneo;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** Picks values by weight. Weights adding up to less than 1 are padded with a filler value. */
final class WeightedPicker<T> {
    private static final double TOLERANCE = 1e-9;

    private final List<T> values = new ArrayList<>();
    private final double[] upperBounds;

    WeightedPicker(Map<T, Double> weights, T filler) {
        double total = weights.values().stream().mapToDouble(Double::doubleValue).sum();
        double scale = Math.max(total, 1);
        upperBounds = new double[weights.size() + 1];
        double bound = 0;
        for (Map.Entry<T, Double> entry : weights.entrySet()) {
            bound += entry.getValue() / scale;
            upperBounds[values.size()] = bound;
            values.add(entry.getKey());
        }
        // Rounding can leave a full composition a hair under 1; that must not produce filler.
        if (total < 1 - TOLERANCE) {
            values.add(filler);
        }
    }

    /** @param roll a random number in [0, 1) */
    T pick(double roll) {
        int last = values.size() - 1;
        for (int i = 0; i < last; i++) {
            if (roll < upperBounds[i]) {
                return values.get(i);
            }
        }
        return values.get(last);
    }
}
