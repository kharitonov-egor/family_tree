package com.egakh.familytree.network.payloads;

import com.egakh.familytree.data.HorseStats;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import java.util.Optional;
import java.util.UUID;

/**
 * A mount's live base stats and its parents' recorded stats, in Minecraft's attribute units. It names no animal and
 * carries no position. Parents the viewer may not see are empty, like unknown ones.
 */
public record AppraisalResult(UUID requestId, UUID target, int status, String species, Optional<HorseStats> stats,
                              Parents parents) implements CustomPacketPayload {
    /** The network sends the ordinal, so add new statuses at the end. */
    public enum Status { SHOWN, NOT_MOUNT, HIDDEN, BUSY, NOT_ALLOWED }

    public record Parents(Optional<HorseStats> parentA, Optional<HorseStats> parentB) {
        public static final Parents UNKNOWN = new Parents(Optional.empty(), Optional.empty());
        public static final StreamCodec<FriendlyByteBuf, Parents> STREAM_CODEC = StreamCodec.composite(
                ByteBufCodecs.optional(HorseStats.STREAM_CODEC), Parents::parentA,
                ByteBufCodecs.optional(HorseStats.STREAM_CODEC), Parents::parentB, Parents::new);
    }

    public static final Type<AppraisalResult> TYPE = new Type<>(Identifier.fromNamespaceAndPath("familytree", "appraisal_result_v1"));
    public static final StreamCodec<RegistryFriendlyByteBuf, AppraisalResult> STREAM_CODEC = StreamCodec.composite(
            UUIDUtil.STREAM_CODEC, AppraisalResult::requestId,
            UUIDUtil.STREAM_CODEC, AppraisalResult::target,
            ByteBufCodecs.VAR_INT, AppraisalResult::status,
            ByteBufCodecs.stringUtf8(256), AppraisalResult::species,
            ByteBufCodecs.optional(HorseStats.STREAM_CODEC), AppraisalResult::stats,
            Parents.STREAM_CODEC, AppraisalResult::parents, AppraisalResult::new);

    public static AppraisalResult empty(UUID requestId, UUID target, Status status) {
        return new AppraisalResult(requestId, target, status.ordinal(), "", Optional.empty(), Parents.UNKNOWN);
    }

    public Status statusValue() {
        Status[] values = Status.values();
        return status >= 0 && status < values.length ? values[status] : Status.NOT_MOUNT;
    }

    @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
}
