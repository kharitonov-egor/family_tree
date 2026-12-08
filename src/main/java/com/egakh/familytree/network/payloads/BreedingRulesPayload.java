package com.egakh.familytree.network.payloads;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/** The server's data pack breeding rules as JSON, so the client's planner screen uses the same odds. */
public record BreedingRulesPayload(String rules) implements CustomPacketPayload {
    public static final int MAX_CHARS = 262144;
    public static final Type<BreedingRulesPayload> TYPE = new Type<>(Identifier.fromNamespaceAndPath("familytree", "breeding_rules_v1"));
    public static final StreamCodec<RegistryFriendlyByteBuf, BreedingRulesPayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.stringUtf8(MAX_CHARS), BreedingRulesPayload::rules, BreedingRulesPayload::new);
    @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
}
