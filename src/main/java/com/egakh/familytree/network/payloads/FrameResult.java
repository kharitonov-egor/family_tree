package com.egakh.familytree.network.payloads;

import net.minecraft.core.UUIDUtil;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import java.util.UUID;

/** {@code maps} is how many maps the picture has: the ones the player received, or the empty maps it needs. */
public record FrameResult(UUID requestId, int status, int maps) implements CustomPacketPayload {
    /** The network sends the ordinal, so add new statuses at the end. */
    public enum Status { FRAMED, NOT_ALLOWED, NEED_MAPS, BUSY, INVALID }

    public static final Type<FrameResult> TYPE = new Type<>(Identifier.fromNamespaceAndPath("familytree", "frame_result_v1"));
    public static final StreamCodec<RegistryFriendlyByteBuf, FrameResult> STREAM_CODEC = StreamCodec.composite(
            UUIDUtil.STREAM_CODEC, FrameResult::requestId,
            ByteBufCodecs.VAR_INT, FrameResult::status,
            ByteBufCodecs.VAR_INT, FrameResult::maps, FrameResult::new);

    public FrameResult(UUID requestId, Status status, int maps) {
        this(requestId, status.ordinal(), maps);
    }

    public Status statusValue() {
        Status[] values = Status.values();
        return status >= 0 && status < values.length ? values[status] : Status.INVALID;
    }

    @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
}
