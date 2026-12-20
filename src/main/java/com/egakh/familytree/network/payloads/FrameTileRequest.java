package com.egakh.familytree.network.payloads;

import com.egakh.familytree.frame.FrameGrid;
import com.egakh.familytree.frame.FrameUploads;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import java.util.UUID;

/**
 * One map of a framed tree, as 128 by 128 map color bytes. The client sends every tile of a picture with the same
 * request id; the server answers once, after the last one. A tile stays under Minecraft 1.20.1's limit of 32,767
 * bytes for a payload sent to the server.
 */
public record FrameTileRequest(UUID requestId, int columns, int rows, int index, String title, byte[] colors)
        implements CustomPacketPayload {
    public static final Type<FrameTileRequest> TYPE = new Type<>(Identifier.fromNamespaceAndPath("familytree", "frame_request_v1"));
    public static final StreamCodec<RegistryFriendlyByteBuf, FrameTileRequest> STREAM_CODEC = new StreamCodec<>() {
        @Override public FrameTileRequest decode(RegistryFriendlyByteBuf buf) {
            return new FrameTileRequest(buf.readUUID(), buf.readVarInt(), buf.readVarInt(), buf.readVarInt(),
                    buf.readUtf(FrameUploads.MAX_TITLE), buf.readByteArray(FrameGrid.TILE_BYTES));
        }
        @Override public void encode(RegistryFriendlyByteBuf buf, FrameTileRequest tile) {
            buf.writeUUID(tile.requestId());
            buf.writeVarInt(tile.columns());
            buf.writeVarInt(tile.rows());
            buf.writeVarInt(tile.index());
            buf.writeUtf(tile.title(), FrameUploads.MAX_TITLE);
            buf.writeByteArray(tile.colors());
        }
    };
    @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
}
