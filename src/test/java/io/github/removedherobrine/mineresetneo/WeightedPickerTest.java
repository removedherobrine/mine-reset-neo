// Copyright 2026 removedherobrine. Based on MineResetLite, see NOTICE.
// SPDX-License-Identifier: Apache-2.0

package io.github.removedherobrine.mineresetneo;

import org.junit.jupiter.api.Test;

import java.util.LinkedHashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

class WeightedPickerTest {
    private static WeightedPicker<String> picker(double a, double b) {
        Map<String, Double> weights = new LinkedHashMap<>();
        weights.put("a", a);
        weights.put("b", b);
        return new WeightedPicker<>(weights, "air");
    }

    @Test
    void padsWithFiller() {
        WeightedPicker<String> picker = picker(0.5, 0.25);
        assertEquals("a", picker.pick(0));
        assertEquals("a", picker.pick(0.49));
        assertEquals("b", picker.pick(0.5));
        assertEquals("air", picker.pick(0.75));
        assertEquals("air", picker.pick(0.999));
    }

    @Test
    void fullCompositionNeverYieldsFiller() {
        assertEquals("b", picker(0.7, 0.3 - 1e-12).pick(Math.nextDown(1.0)));
    }

    @Test
    void scalesDownWhenOverFull() {
        assertEquals("a", picker(1, 1).pick(0.49));
        assertEquals("b", picker(1, 1).pick(0.51));
    }

    @Test
    void emptyCompositionIsAllFiller() {
        assertEquals("air", new WeightedPicker<>(Map.<String, Double>of(), "air").pick(0.3));
    }
}
