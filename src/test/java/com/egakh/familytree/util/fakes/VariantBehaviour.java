package com.egakh.familytree.util.fakes;

public class VariantBehaviour {
    private final int count;
    private int variant;

    public VariantBehaviour(int count) {
        this.count = count;
    }

    public int getVariant() {
        return variant;
    }

    public void setVariant(int variant) {
        this.variant = Math.max(0, Math.min(variant, count - 1));
    }
}
