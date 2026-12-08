package com.egakh.familytree.network.payloads;

import net.minecraft.core.UUIDUtil;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import java.util.UUID;

/** Asks for the stats of the mount the player looks at or rides. */
public record AppraisalRequest(UUID requestId, UUID target) implements CustomPacketPayload {
    public static final Type<AppraisalRequest> TYPE = new Type<>(Identifier.fromNamespaceAndPath("familytree", "appraisal_request_v1"));
    public static final StreamCodec<RegistryFriendlyByteBuf, AppraisalRequest> STREAM_CODEC = StreamCodec.composite(
            UUIDUtil.STREAM_CODEC, AppraisalRequest::requestId,
            UUIDUtil.STREAM_CODEC, AppraisalRequest::target, AppraisalRequest::new);
    @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
}
