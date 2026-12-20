package com.egakh.familytree.util.fakes;

import java.util.Optional;

/** Shaped like the behaviour container in Critters and Companions. */
public class Behaviours {
    private final Object behaviour;

    public Behaviours(Object behaviour) {
        this.behaviour = behaviour;
    }

    public <T> Optional<T> optional(Class<T> type) {
        return type.isInstance(behaviour) ? Optional.of(type.cast(behaviour)) : Optional.empty();
    }
}
