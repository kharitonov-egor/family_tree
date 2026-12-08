package com.egakh.familytree.api;

import java.util.Map;

/**
 * Relative weights for each variant a baby can get. Family Tree divides each weight by the total, so {@code 3} and
 * {@code 1} read as 75% and 25%. {@code unpredictable} is the weight of outcomes the rule can't name, such as a pick
 * the biome makes at birth. Weights must be finite and not negative, and at least one must be above zero.
 */
public record OffspringVariants(Map<String, Double> weights, double unpredictable) {
    public static OffspringVariants of(Map<String, Double> weights) {
        return new OffspringVariants(weights, 0);
    }
}
